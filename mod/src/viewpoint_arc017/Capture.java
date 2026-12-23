package viewpoint_arc017;

import java.io.PrintWriter;
import java.util.concurrent.TimeUnit;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import zombie.core.opengl.RenderThread;

/** Only transitions hold the class monitor. No GL, file access or logging under it. */
public final class Capture {
    public static volatile boolean captureArmed;
    private static volatile boolean frameTainted;
    static volatile String status = "Ready";
    static volatile Capture pending;
    private static long sequence;
    final long id = ++sequence;
    final String source;
    final boolean in3D;
    final long[] intervals;
    final String intervalMode;
    long[] hits;
    private String[] sessionShaders;
    boolean hookSeen;
    private volatile String stage = "waiting";
    private long deadline;
    private volatile Thread owner;
    private Object scene;
    private long context;
    private Long frameIndex;
    private FrameSnapshot data;
    private boolean began, writing;

    private Capture(String source, boolean in3D) {
        this.source = source;
        this.in3D = in3D;
        var selection = ArcConfig.indirect;
        intervalMode = selection.label();
        intervals = selection.intervals.copy();
    }

    static boolean abi() { return ArcCompatibility.status() == ArcCompatibility.Status.CANDIDATE_42_23_0172; }

    static String inactive() {
        if (!abi()) return ArcCompatibility.supported() ? "legacy ABI" : ArcCompatibility.status().detail;
        if (!ArcConfig.enabled) return "enabled=false";
        if (!ArcConfig.GL_PLATFORM) return "GL bypassed on non-Windows";
        if (FrameStreamSync.layoutFailed()) return "FrameStream layout failed";
        if (ArcConfig.intelOnly && (ArcGpu.detected() == null || !ArcGpu.detected().family().isArc()))
            return "intelOnly: Arc not confirmed";
        return null;
    }

    private static boolean view() {
        try { return ArcCompatibility.supported() && viewpoint.core.View.enabled; }
        catch (LinkageError | RuntimeException missing) { return false; }
    }

    static synchronized String request(String source) {
        if (pending != null) {
            String busy = "busy id=" + pending.id;
            if (!status.equals(busy)) notifyPanel(busy);
            return busy;
        }
        var r = new Capture(source, view());
        pending = r;
        notifyPanel("id=" + r.id + " accepted source=" + source + " in3D=" + r.in3D);
        String reason = inactive();
        if (!r.in3D && abi() && ArcConfig.enabled && !FrameStreamSync.layoutFailed()) reason = "2D / View.enabled=false";
        if (reason != null) r.end("skipped", reason, null);
        else {
            r.arm(2);
            captureArmed = true;
        }
        return status;
    }

    private static void notifyPanel(String line) {
        status = line;
        ArcDiagnostics.IO.execute(() -> System.out.println("[ArcFrame][Report] " + line));
    }

    private void arm(int seconds) {
        deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
        ArcDiagnostics.IO.schedule(() -> expire(System.nanoTime()), seconds, TimeUnit.SECONDS);
    }

    void expire(long now) {
        synchronized (Capture.class) {
            if (pending != this || !captureArmed || now - deadline < 0) return;
            if (!view()) end("aborted", "left 3D", null);
            else if (owner == null) end("timed out / no 3D frame", "no begin within 2 s", null);
            else end("aborted", "finish timeout", null);
        }
    }

    // A timeout only publishes the last confirmed stage. Never inspect render-owned data there.
    private void end(String result, String reason, FrameSnapshot snapshot) {
        synchronized (Capture.class) {
            if (pending != this || writing) return;
            writing = true;
            captureArmed = false;
            String detail = reason + "; lastStage=" + stage;
            stage = "writing";
            owner = null;
            scene = null;
            // A timeout or basic report has no frozen frame and must not read render-owned data.
            hits = snapshot == null ? ArcDiagnostics.snapshotHits() : snapshot.totals;
            sessionShaders = snapshot == null ? ShaderFix.snapshot() : snapshot.shaders;
            hookSeen = ArcBridge.hookSeen(hits);
            ArcDiagnostics.IO.execute(() -> ArcDiagnostics.writeReport(this, result, detail, snapshot));
        }
    }

    void published(String message, java.nio.file.Path saved) {
        String line = "id=" + id + " " + message;
        synchronized (Capture.class) {
            if (pending != this) return;
            status = saved == null ? line : line + " file=" + saved;
            pending = null;
        }
        System.out.println("[ArcFrame][Report] " + line + (saved == null ? "" : " file=" + saved.getFileName()));
    }

    static long currentContext() {
        try {
            if (Thread.currentThread() == RenderThread.renderThread && GL.getCapabilities().OpenGL43)
                return GLFW.glfwGetCurrentContext();
        } catch (Throwable unavailable) { /* missing capability or no current context */ }
        return 0;
    }

    static boolean consumeFrameTainted() {
        if (!frameTainted) return false;
        frameTainted = false;
        return true;
    }

    public static long begin(Object scene) {
        long start = System.nanoTime();
        Capture r;
        synchronized (Capture.class) {
            r = pending;
            if (!captureArmed || r == null) return 0;
            if (r.owner != null) {
                if (r.owner == Thread.currentThread()) r.end("aborted", "next begin before finish", null);
                return 0;
            }
            if (start - r.deadline >= 0) { r.expire(start); return 0; }
            r.stage = "begin";
            r.scene = scene;
            r.owner = Thread.currentThread();
            r.arm(5);
            notifyPanel("id=" + r.id + " capturing");
        }
        r.context = currentContext();
        if (r.context == 0) { r.end("skipped", "render context unavailable", null); return 0; }
        if (!r.valid()) return 0;
        frameTainted = true;
        try { r.data = new FrameSnapshot(start); }
        catch (Throwable unavailable) { r.end("aborted", "snapshot initialization failed", null); return 0; }
        return r.id;
    }

    private boolean valid() {
        if (owner != Thread.currentThread() || pending != this || !captureArmed) return false;
        long now = System.nanoTime();
        if (now - deadline >= 0) { expire(now); return false; }
        String reason = inactive();
        if (reason == null && !view()) reason = "left 3D";
        if (reason == null && currentContext() != context) reason = "context changed";
        if (reason != null) end("aborted", reason, null);
        return reason == null && pending == this && owner == Thread.currentThread();
    }

    static FrameSnapshot active() {
        Capture r = pending;
        return r != null && r.owner == Thread.currentThread() ? r.data : null;
    }

    static boolean canRead(FrameSnapshot frame) {
        Capture r = pending;
        return r != null && r.owner == Thread.currentThread() && r.data == frame && r.valid();
    }

    public static void began(long id, boolean ok, Throwable thrown) {
        long now = System.nanoTime();
        Capture r = pending;
        if (r == null || r.id != id || !r.valid()) return;
        r.data.stop(0, now);
        if (!ok || thrown != null) { r.end("aborted", thrown == null ? "begin=false" : "begin exception", null); return; }
        r.began = true;
        r.stage = "begin.exit";
        Object frame = FrameFields.get("render.WorldRenderer","frame");
        Object liveScene = FrameFields.get(frame,"scene");
        if (liveScene != FrameFields.NA && liveScene != r.scene) { r.end("aborted", "scene changed", null); return; }
        if (FrameFields.get(frame,"index") instanceof Long index) {
            r.frameIndex = index;
            synchronized (Capture.class) {
                if (r != pending || r.writing) return;
                notifyPanel("id=" + id + " capturing frame=" + index);
            }
        } else r.data.missing("frame index unavailable");
        try { r.data.runtime(); } catch (Throwable failure) { r.data.missing("runtime probe failed"); }
    }

    public static long finishing(Object scene) {
        Capture r = pending;
        if (r == null || !r.began || !r.valid()) return 0;
        if (scene != r.scene) { r.end("aborted", "scene changed", null); return 0; }
        if (r.frameIndex != null && !r.frameIndex.equals(FrameFields.get(FrameFields.get("render.WorldRenderer","frame"),"index"))) {
            r.end("aborted", "frame index changed", null); return 0;
        }
        r.stage = "finish";
        r.data.start(5);
        return r.id;
    }

    public static void finishFailed(long id) {
        Capture r = pending;
        if (r != null && id==r.id && r.owner==Thread.currentThread()) r.end("aborted", "finish exception", null);
    }

    public static void finished(long id, long beforeSync) {
        long now = System.nanoTime();
        Capture r = pending;
        if (r == null || id != r.id || !r.valid()) return;
        var f = r.data;
        f.stop(5, beforeSync);
        f.ns[6] = now - beforeSync;
        r.stage = "frameEnded";
        try { f.freeze(); } catch (Throwable failure) { f.missing("snapshot incomplete"); }
        r.end(f.problem == null ? "complete" : "partial", f.problem == null ? "paired frame" : f.problem, f);
    }

    public static void fence(long elapsed) { var f = active(); if (f != null) f.ns[7] = elapsed; }
    static void waitTime(long elapsed) { var f = active(); if (f != null) f.waitNs += elapsed; }
    static void waitResult(int status) { var f = active(); if (f != null) f.waitResult = status; }

    // Arguments are read directly by the inlined advice; no arrays or boxing at the call site.
    public static void event(int point, Object object, int value) {
        long now = System.nanoTime();
        Capture r = pending;
        if (r == null || r.owner != Thread.currentThread() || r.data == null || r.began) return;
        FrameSnapshot f = r.data;
        VehicleProbe v = f.vehicles;
        if ((point==10 || point==11) && !f.surface.inside || point==16 && (!v.issuing || v.materialSeen)) return;
        boolean inspect = point==2 || point==-2 || point==10 || point==11 || point==16 || point==-15 && v.issuing;
        if (inspect && !f.glStopped && !r.valid()) return;
        long read = f.readNs;
        try {
            switch (point) {
                case 1, 2, 3, 4 -> {
                    if (f.starts[point] != 0) return;
                    r.stage = FrameSnapshot.TIMES[point];
                    try { if (point == 2) f.surface.enter(object); }
                    finally { f.start(point); }
                }
                case -1,-2,-3,-4 -> {
                    if (f.ns[-point] >= 0) return;
                    f.stop(-point,now);
                    if (point == -2) f.surface.exit();
                }
                case 10,11 -> { if (f.surface.inside) f.surface.bind(point==11,value); }
                case 12 -> { if (!v.modelSeen) { r.stage = "ModelPass.gbuffer"; v.models(object); } }
                case -12 -> v.model = false;
                case 13 -> { if (v.model && !v.vehicleSeen) { r.stage = "VehiclePass.gbuffer"; v.vehicle = v.vehicleSeen = true; } }
                case -13 -> { if (v.vehicle) { v.vehicleResult = value; v.vehicle = false; } }
                case 14 -> { if (v.vehicle) v.selected = value; }
                case 15 -> { if (v.vehicle && !v.issueSeen) { r.stage = "issue"; v.issue(object); } }
                case -15 -> { if (v.issuing) v.endIssue(object == null, !f.glStopped); }
                case 16 -> {
                    if (v.vehicle && v.issuing && !v.materialSeen && !f.glStopped) {
                        r.stage = "material.exit";
                        v.material(f);
                    }
                }
            }
        } catch (Throwable error) { f.missing("unavailable probe " + point); }
        finally {
            long elapsed = System.nanoTime()-now;
            if (inspect) f.glNs += elapsed-(f.readNs-read);
            else f.otherNs += elapsed;
        }
    }

    public static void post(boolean skipped) {
        var r = pending;
        if (r != null && r.owner == Thread.currentThread() && r.data != null) {
            if (skipped) r.data.fgSkipped = true;
            else r.data.upscaleSeen = true;
        }
    }

    public static void upload(java.nio.IntBuffer source, long offset) {
        var f = active();
        if (f != null && f.vehicles.issuing) try { f.vehicles.uploaded(source,offset); }
        catch (Throwable error) { f.missing("FrameStream upload"); }
    }

    void print(PrintWriter w, String result, String reason, FrameSnapshot f) {
        w.println("[One-Frame Capture]");
        w.println("requestId=" + id + " capture=" + result + (f!=null && frameIndex!=null ? " frameIndex="+frameIndex : "")
                + " source=" + source + " reason=" + reason);
        w.println("window=WorldRenderer.begin..finish 3D=" + in3D + " scope=first surface pass, first vehicle batch/run, CPU intervals");
        FrameSnapshot.print(w, f, reason);
        FrameIntervals.report(w, intervalMode, intervals);
        ShaderFix.report(w, sessionShaders);
        w.println("vehicleGlassEarlyZ=" + hits[ArcDiagnostics.P_SHADER_VEHICLE_GLASS_EARLY_Z]
                + " vehicleMaterialOpt=" + hits[ArcDiagnostics.P_SHADER_VEHICLE_MATERIAL_OPT]);
    }
}
