package viewpoint_arc017;

import static viewpoint_arc017.HookAbiSmoke.weave;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.FutureTask;
import org.lwjgl.opengl.*;
import viewpoint.platform.ShaderPack;
import viewpoint.render.Retirement;
import zombie.core.opengl.RenderThread;

/** Woven 0.1.7.2 methods in a disposable JVM with a recording GL driver. */
public final class AlchemistFrameStreamSmoke {
    private static final long MIB = 1L << 20;
    private static final String FILE = "glass_water.comp";

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message + ": " + GL11.calls);
    }

    private static Field field(Class<?> owner, String name) throws Exception {
        var field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static void vehicleCapture() throws Exception {
        java.nio.file.Files.createDirectories(OneFrameCaptureSmoke.dir);
        ArcGpu.ensureProbed();
        check(FrameStreamSync.pool() != null, "missing forced ping-pong pool");
        OneFrameCaptureSmoke.set(ArcBridge.class, "addonLookupDone", true);
        OneFrameCaptureSmoke.set(ArcBridge.class, "addonLookupFailed", true);
        var type = weave("viewpoint.render.ModelBatches", Patch_AlchemistModelBatchesIssue.class);
        var ctor = type.getDeclaredConstructor();
        ctor.setAccessible(true);
        Object batch = ctor.newInstance();
        var layout = Class.forName("viewpoint.render.ModelMeshes$Layout").getDeclaredConstructor(int.class, int[].class, int.class);
        layout.setAccessible(true);
        Object vao = layout.newInstance(4, new int[0], 0);
        field(vao.getClass(), "vao").setInt(vao, 42);
        var held = Class.forName("viewpoint.render.ModelMeshes$Held");
        var mesh = held.getDeclaredConstructor();
        mesh.setAccessible(true);
        Object[] meshes = (Object[]) java.lang.reflect.Array.newInstance(held, 2);
        IntBuffer instances = (IntBuffer) field(type, "instances").get(batch);
        IntBuffer commands = (IntBuffer) field(type, "commands").get(batch);
        instances.put(0).put(1);
        commands.put(new int[]{1320,1,100,-4,0,180,1,1,1,1});
        for (int i = 0; i < 2; i++) {
            meshes[i] = mesh.newInstance();
            field(held,"layout").set(meshes[i], vao);
            field(held,"elements").setInt(meshes[i], commands.get(5*i));
            field(held,"firstIndex").setInt(meshes[i], commands.get(5*i+2));
            field(held,"firstVertex").setInt(meshes[i], commands.get(5*i+3));
        }
        field(type,"held").set(batch, meshes);
        field(type,"runCount").setInt(batch, 2);
        field(type,"runs").set(batch, new int[]{0,1,0,0,1, 1,1,1,1,1});
        var state = Class.forName("viewpoint.render.ModelBatches$State");
        var issue = type.getDeclaredMethod("issue", state);
        issue.setAccessible(true);
        Object callback = Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{state}, (p,m,a) -> {
            if (m.getName().equals("set")) Patch_Capture.Material.exit();
            return null;
        });
        OneFrameCaptureSmoke.full(() -> {
            boolean dedicated = ArcConfig.alchemistDedicatedIndirectActive();
            if (dedicated) GL11.state.put(0x8F4F, 1310);
            try { issue.invoke(batch, callback); }
            catch (ReflectiveOperationException e) { throw new AssertionError(e); }
            var v = Capture.active().vehicles;
            check(!v.issuing && v.issueSeen && v.materialSeen, "missing issue or material probe");
            check(instances.position() == 0 && instances.limit() == 2 && commands.position() == 0 && commands.limit() == 10,
                    "issue must leave both buffers flipped once");
            check(GL11.state.get(0x8F43) == (dedicated ? 1303 : 0) && GL11.state.get(0x85B5) == (dedicated ? 10 : 0)
                    && GL11.state.get(0x8F4F) == (dedicated ? 1310 : 0), "stale indirect buffer, binding 6 or VAO");
            String mode = ArcConfig.alchemistIndirectMode();
            check(GL11.calls.containsAll(List.of(mode + " 0", mode + " 1")), "two model runs");
        });
        System.out.println("PASS: forced B580 woven ModelBatches.issue + complete vehicle capture " + ArcConfig.alchemistIndirectMode());
    }

    private static String worker(Method read) throws Exception {
        var job = new FutureTask<>(() -> (String) read.invoke(null, FILE, null, new boolean[1]));
        new Thread(job, "Viewpoint shaders ahead").start();
        return job.get();
    }

    private static void ahead(String model, boolean guarded) throws Exception {
        GL11.renderer = "Intel Arc " + model;
        field(ArcGpu.class,"probed").setBoolean(null, false);
        GL11.calls.clear();
        var discover = Class.forName("viewpoint.platform.ShaderPacks").getDeclaredMethod("discover", java.io.File.class);
        discover.setAccessible(true);
        discover.invoke(null, (Object) null);
        var type = weave("viewpoint.platform.ProgramsAhead", Patch_ProgramsAheadBegin.class);
        var begin = type.getDeclaredMethod("begin", List.class);
        begin.setAccessible(true);
        var program = Class.forName("viewpoint.platform.AheadPlan$Program").getDeclaredConstructor(String.class,String[].class);
        program.setAccessible(true);
        String[] paths = new String[((int[]) field(Class.forName("viewpoint.platform.ProgramLinker"),"STAGES").get(null)).length];
        paths[5] = FILE;
        begin.invoke(null, List.of(program.newInstance("glass water", paths)));
        check(ArcGpu.isProbed(), "ProgramsAhead started without GL probe");
        var planning = (java.util.concurrent.Future<?>) field(type,"planning").get(null);
        var jobs = (List<?>) planning.get(10, java.util.concurrent.TimeUnit.SECONDS);
        check(!jobs.isEmpty(), "no shader jobs");
        var sources = jobs.getFirst().getClass().getDeclaredMethod("sources");
        sources.setAccessible(true);
        Object compute = ((Object[])sources.invoke(jobs.getFirst()))[5];
        String text = (String)field(compute.getClass(), "text").get(compute);
        check(text.contains("Drop drops[];") && text.contains("uint raw = imageLoad(uLists,") == guarded, "worker shader");
        ArcGpu.ensureProbed();
        check(Collections.frequency(GL11.calls, "get:34930") == 1, "duplicate GL probe");
        System.out.println("PASS: ProgramsAhead before first frame: " + model + " glass_water.comp guarded=" + guarded + ", one probe");
    }

    private static String key(Class<?> shaders) throws Exception {
        var expand = shaders.getDeclaredMethod("expand", String.class, ShaderPack.class);
        expand.setAccessible(true);
        Object body = expand.invoke(null, FILE, null);
        var with = body.getClass().getDeclaredMethod("with", String.class, Map.class);
        with.setAccessible(true);
        Object source = with.invoke(body, "", Map.of());
        var key = Class.forName("viewpoint.platform.ProgramCache").getDeclaredMethod("key", String.class, int[].class, String[].class);
        key.setAccessible(true);
        int[] stages = (int[]) field(Class.forName("viewpoint.platform.ProgramLinker"), "STAGES").get(null);
        String[] texts = new String[stages.length];
        texts[5] = (String) field(source.getClass(), "text").get(source);
        check(texts[5].contains("Drop drops[];") && !texts[5].contains("#include"), "shader expansion");
        return (String) key.invoke(null, "offline", stages, texts);
    }

    private static void shader(Method read, String stock, String before) throws Exception {
        String fixed = (String) read.invoke(null, FILE, null, new boolean[1]);
        check(fixed.equals(worker(read)) && !fixed.equals(stock), "render/worker sources");
        for (String guard : List.of("uint raw = imageLoad(uLists,", "if (raw == 0u) continue;", "uint j = raw - 1u;",
                "if (j >= uint(drops.length())) continue;", "isnan(", "isinf(", "clamp(", "0.0, 32.0)",
                "at < uint(glassTexels.length())", "at >= uint(drops.length())", "uint(taken.length())"))
            check(fixed.contains(guard), guard);
        check(fixed.indexOf("j >= uint(drops.length())") < fixed.indexOf("drops[j]")
                && fixed.indexOf("j >= uint(drops.length())") < fixed.indexOf("atomicAdd(taken[j]")
                && fixed.indexOf("at >= uint(drops.length())") < fixed.indexOf("drops[at]")
                && fixed.indexOf("clamp(") < fixed.indexOf("dy = -reach"), "guard ordering");
        String after = key(read.getDeclaringClass());
        viewpoint.platform.ShaderPacks.useBuiltIn("default");
        var pack = viewpoint.platform.ShaderPacks.active().pack;
        check(ArcBridge.shaderWarning("glass_water").equals("NOT SEEN"), "session read leaked into pack");
        check(before.matches("[a-f0-9]{64}") && !before.equals(after) && after.equals(key(read.getDeclaringClass())), "cache key");
        for (String anchor : List.of("uint j = imageLoad", "int reach = int", "glassTexels[at] =", "uint at = uint(from")) {
            String drift = stock.replace(anchor, "changed");
            check(ShaderFix.patchGlassWater(drift, pack) == drift && ArcDiagnostics.glassWaterStatus.equals("SKIPPED")
                    && ArcBridge.shaderWarning("glass_water").contains("pattern mismatch"), anchor);
        }
        String duplicate = stock + "  int reach = int(ceil(d.size.x / WIPE_CELL));\n";
        check(ShaderFix.patchGlassWater(duplicate, pack) == duplicate && ArcBridge.shaderWarning("glass_water").contains("pattern mismatch"), "ambiguous anchor");
        check(ShaderFix.patchGlassWater(fixed, pack).equals(fixed) && ArcBridge.shaderWarning("glass_water").equals("already present"), "double patch");
        check(read.invoke(null, FILE, pack, new boolean[1]).equals(fixed) && ArcDiagnostics.glassWaterStatus.equals("APPLIED")
                && ArcBridge.shaderWarning("glass_water").equals("APPLIED (gen " + viewpoint.platform.ShaderPacks.active().generation + ")"), "status");
        ArcConfig.enabled = false;
        check(ShaderFix.patchGlassWater(stock, pack) == stock && ArcDiagnostics.glassWaterStatus.equals("SKIPPED")
                && ArcBridge.shaderWarning("glass_water").equals("stock"), "disabled reload");
        ArcConfig.enabled = true;
        System.out.println("PASS: stock glass_water.comp, four guards, worker, ProgramCache.key " + before + " -> " + after);
    }

    private static void faults(Class<?> fs, Method start, Method room) throws Exception {
        GL11.renderer = "Intel Arc A750";
        ArcGpu.ensureProbed();
        var buffer = field(fs,"buffer"); var size = field(fs,"size"); var head = field(fs,"head");
        var put = fs.getDeclaredMethod("put", IntBuffer.class, int.class);
        var write = fs.getDeclaredMethod("write", long.class, java.nio.FloatBuffer.class);
        put.setAccessible(true); write.setAccessible(true);
        GL44.limit = 0;
        weave("viewpoint.SceneDrawer", Patch_SceneDrawerFrame.class);
        var scene = new viewpoint.SceneDrawer();
        var reserve = java.lang.invoke.MethodHandles.lookup().unreflect(room);
        viewpoint.SceneDrawer.draw = () -> reserve.invoke(64L, 4);
        scene.guarded();
        check(viewpoint.core.View.enabled && !viewpoint.SceneDrawer.submitted && viewpoint.render.WorldRenderer.restores == 1,
                "unreserved offset reached draw submission or disabled View");
        viewpoint.SceneDrawer.draw = () -> { throw new IllegalStateException("unrelated failure"); };
        scene.guarded();
        check(!viewpoint.core.View.enabled && viewpoint.render.WorldRenderer.restores == 1, "unrelated exception swallowed");
        viewpoint.core.View.enabled = true;
        ArcBridge.setGeneral(false, true, false, true);
        viewpoint.SceneDrawer.draw = () -> {
            CompletableFuture.runAsync(() -> ArcBridge.setGeneral(true, true, false, true)).join();
            start.invoke(null);
            reserve.invoke(64L, 4);
        };
        scene.guarded();
        check(viewpoint.core.View.enabled && !viewpoint.SceneDrawer.submitted && viewpoint.render.WorldRenderer.restores == 2,
                "live enable during drawFrame OOM: blocked=" + FrameStreamSync.writesBlocked()
                        + " submitted=" + viewpoint.SceneDrawer.submitted + " restores=" + viewpoint.render.WorldRenderer.restores);
        start.invoke(null);
        put.invoke(null, IntBuffer.allocate(4), 4);
        check(buffer.getInt(null) == 0 && head.getLong(null) == 0 && GL11.calls.stream().noneMatch(s -> s.startsWith("put ")), "initial OOM wrote data");
        GL44.limit = Long.MAX_VALUE;
        start.invoke(null);
        room.invoke(null, 96*MIB, 4);
        int first = buffer.getInt(null);
        GL44.limit = 0;
        start.invoke(null);
        check(first != 0 && buffer.getInt(null) == first && head.getLong(null) == 96*MIB, "rotation OOM lost slot");
        GL44.limit = Long.MAX_VALUE;
        GL32.fenceFailure = 2; GL11.failFinish = true;
        start.invoke(null);
        check(buffer.getInt(null) == first && head.getLong(null) == 96*MIB && GL11.calls.contains("finish"), "failed finish allowed rotation");
        GL11.failFinish = false; GL32.fenceFailure = 1;
        start.invoke(null);
        int second = buffer.getInt(null);
        check(second != first && head.getLong(null) == 0 && Collections.frequency(GL11.calls,"finish") == 2, "zero fence fallback");
        GL32.fenceFailure = 0;
        room.invoke(null, 96*MIB, 4);
        var pool = FrameStreamSync.pool();
        var setter = field(AlchemistFrameStream.class, "setHead");
        Object saved = setter.get(pool);
        setter.set(pool, java.lang.invoke.MethodHandles.constant(int.class, 1));
        start.invoke(null);
        check(buffer.getInt(null) == second && head.getLong(null) == 96*MIB && size.getLong(null) == 128*MIB, "partial publication");
        setter.set(pool, saved);
        start.invoke(null);
        check(buffer.getInt(null) == first && head.getLong(null) == 0, "retry after rollback");
        room.invoke(null, 96*MIB, 4);
        GL32.result = 0x911D; GL11.failFinish = true;
        start.invoke(null);
        check(buffer.getInt(null) == first && head.getLong(null) == 96*MIB, "busy slot reuse");
        GL11.failFinish = false; GL32.result = 0x911C;
        start.invoke(null);
        check(buffer.getInt(null) == second && GL11.calls.stream().filter(s -> s.startsWith("wait ")).count() == 2, "lost incoming fence");
        room.invoke(null, 128*MIB-4, 4);
        GL31.failCopy = true;
        put.invoke(null, IntBuffer.allocate(8), 4);
        room.invoke(null, 8L, 4);
        write.invoke(null, 0L, java.nio.FloatBuffer.allocate(2));
        check(Patch_BakedPoseExpand.enter() && ArcBridge.bufferOwnership().contains("writes blocked"), "compute write gate");
        check(buffer.getInt(null) == second && head.getLong(null) == 128*MIB-4 && size.getLong(null) == 128*MIB
                && !GL15.deleted.contains(second) && GL11.calls.stream().anyMatch(s -> s.startsWith("copy "))
                && GL11.calls.stream().noneMatch(s -> s.startsWith("put ") || s.startsWith("write ")), "copy failure clobbered prefix");
        GL31.failCopy = false;
        start.invoke(null);
        put.invoke(null, IntBuffer.allocate(4), 4);
        check(GL11.calls.contains("put " + first + " 0"), "next-frame recovery");
        String events = AlchemistFrameStream.events();
        check(events.contains("fenceAttempts=7 created=5 clientWait=3") && events.contains("lastResult=0x911C")
                && events.contains("satisfied=2 timeout=0 failed=1 finishEntered=3 finishReturned=1"), events);
        ArcConfig.frameStreamSync = false;
        check(ArcBridge.bufferOwnership().equals("Ping-pong; barriers=off"), "ping-pong ownership with barriers off");
        System.out.println("PASS: woven allocation/rotation OOM, fence throw/zero, finish failure, rollback, failed wait, copy failure, blocked writes and recovery");
    }

    public static void main(String[] args) throws Exception {
        System.setProperty("arcframe.allowNonWindowsGl", "true");
        RenderThread.renderThread = Thread.currentThread();
        if (args.length > 0 && args[0].equals("capture")) { vehicleCapture(); return; }
        var fs = weave("viewpoint.render.FrameStream", Patch_FrameStreamFrameStarted.class, Patch_FrameStreamReserve.class,
                Patch_FrameStreamGrow.class, Patch_FrameStreamPut.class, Patch_FrameStreamWrite.class);
        var start = fs.getDeclaredMethod("frameStarted");
        var room = fs.getDeclaredMethod("room", long.class, int.class);
        start.setAccessible(true);
        room.setAccessible(true);
        if (args.length > 0 && args[0].equals("faults")) { faults(fs,start,room); return; }
        var buffer = field(fs, "buffer"); var size = field(fs, "size");
        var head = field(fs, "head"); var used = field(fs, "frameBytes");
        var shaders = weave("viewpoint.platform.Shaders", Patch_ShaderRead.class, Patch_ShadersReadPack.class);
        var read = shaders.getDeclaredMethod("read", String.class, ShaderPack.class, boolean[].class);
        read.setAccessible(true);
        String stock;
        try (var in = shaders.getResourceAsStream("/viewpoint/shaders/" + FILE)) {
            stock = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        }
        check(worker(read).equals(stock) && !ArcGpu.isProbed() && GL11.calls.isEmpty(), "worker initiated GL probe");
        var compatibility = field(Class.forName("viewpoint_arc017.ArcCompatibility$Runtime"), "current");
        var build = compatibility.get(null);
        compatibility.set(null, ArcCompatibility.Status.VIEWPOINT_UNSUPPORTED);
        check(ShaderFix.patchGlassWater(stock, null) == stock && GL11.calls.isEmpty() && !ArcGpu.isProbed(), "unknown build probed GL");
        compatibility.set(null, build);
        read.invoke(null, "screen.vert", null, new boolean[1]);
        check(!ArcGpu.isProbed() && GL11.calls.isEmpty(), "unrelated shader initiated GL probe");
        if (args.length > 0) {
            boolean off = args[0].equals("off");
            if (!off) ahead("B580", true);
            check(read.invoke(null, FILE, null, new boolean[1]).equals(stock) == off, "forced shader");
            check(ArcGpu.isBattlemage() && ArcConfig.alchemistActive(), "forced B580");
            if (off) {
                check(!ArcConfig.alchemistPingPongActive() && !ArcConfig.alchemistGlassWaterActive()
                        && !ArcConfig.alchemistDirectDrawActive() && !ArcConfig.alchemistDedicatedIndirectActive()
                        && ArcConfig.alchemistIndirectMode().equals("stock"), "opt-outs");
                System.out.println("PASS: forced B580 with ping-pong and glass disabled, stock mode");
                return;
            }
            check(ArcConfig.alchemistDedicatedIndirectActive() && !ArcConfig.alchemistDirectDrawActive(), "dedicated mode");
            GL44.limit = 8 * MIB;
            // A reservation before the first frame must also use the real request as its lower bound.
            room.invoke(null, 3*MIB, 4);
            check(GL44.storage.equals(List.of(32*MIB, 16*MIB, 8*MIB)) && GL15.deleted.equals(List.of(1, 2))
                    && size.getLong(null) == 8*MIB && buffer.getInt(null) == 3, "OOM halve and cleanup");
            // Schedule a live enable between stock reserve's entry advice and its grow call at BCI 45.
            GL44.limit = Long.MAX_VALUE;
            var grow = fs.getDeclaredMethod("grow", long.class);
            grow.setAccessible(true);
            ArcBridge.setGeneral(false, true, false, true);
            check(!Patch_FrameStreamReserve.enter(9*MIB, 4), "disabled reserve skipped stock");
            CompletableFuture.runAsync(() -> ArcBridge.setGeneral(true, true, false, true)).join();
            grow.invoke(null, 64*MIB);
            check(size.getLong(null) >= 9*MIB, "live enable skipped required stock grow: capacity=" + size.getLong(null));
            System.out.println("PASS: forced B580, dedicated_bo, slot clamp and OOM fallback to 8 MiB");
            return;
        }
        for (String model : List.of("B570", "B580")) {
            ahead(model, false);
            GL11.calls.clear();
            check(!ArcConfig.alchemistActive() && !ArcConfig.alchemistPingPongActive() && !ArcConfig.alchemistGlassWaterActive()
                    && !ArcConfig.alchemistDirectDrawActive() && !ArcConfig.alchemistDedicatedIndirectActive(), model);
            start.invoke(null);
            check(read.invoke(null, FILE, null, new boolean[1]).equals(stock) && GL11.calls.isEmpty(), "Battlemage side effects");
        }
        check((long)room.invoke(null, 64L, 4) == 0 && size.getLong(null) == 256*MIB, "B580 ring");
        check(GL44.storage.equals(List.of(256*MIB)) && GL11.calls.contains("barrier 224d"), "B580 growth");
        System.out.println("PASS: B580/B570 gates, unmodified shader and stock 256 MiB ring");

        String before = key(shaders);
        ahead("A750", true);
        check(ArcConfig.alchemistDirectDrawActive() && !ArcConfig.alchemistDedicatedIndirectActive(), "default direct mode");
        shader(read, stock, before);
        buffer.setInt(null, 0); size.setLong(null, 0); head.setLong(null, 0);
        GL44.storage.clear(); GL11.calls.clear();
        start.invoke(null);
        GL15.glBindBuffer(0x8F36, 77);
        GL15.glBindBuffer(0x8F37, 88);
        GL11.error = 0x502; // stale error from a different pass
        room.invoke(null, 96*MIB-1, 1);
        int first = buffer.getInt(null);
        check(first != 0 && size.getLong(null) == 128*MIB, "initial capacity");
        FrameStreamSync.frameEnded();
        check(GL11.calls.stream().noneMatch(s -> s.startsWith("fence")), "stock frame-end fence on Alchemist");
        start.invoke(null);
        check(buffer.getInt(null) == first && used.getLong(null) == 0 && head.getLong(null) == 96*MIB-1, "early rotation");
        room.invoke(null, 1L, 1);
        start.invoke(null);
        int second = buffer.getInt(null);
        check(first != second && second != 0 && head.getLong(null) == 0 && used.getLong(null) == 0, "75% rotation");
        check(GL44.storage.equals(List.of(128*MIB, 128*MIB)) && GL11.calls.contains("fence 1"), "two slots");
        room.invoke(null, 96*MIB, 4);
        GL11.calls.clear();
        start.invoke(null);
        check(buffer.getInt(null) == first && GL11.calls.equals(List.of("fence 2", "wait 1 50000000", "delete 1")), "first reuse");
        room.invoke(null, 96*MIB, 4);
        GL11.calls.clear(); GL32.result = 0x911B;
        start.invoke(null);
        check(buffer.getInt(null) == second && GL11.calls.equals(List.of("fence 3", "wait 2 50000000", "finish", "delete 2")), "timeout");
        check(GL44.storage.size() == 2 && GL15.deleted.isEmpty(), "steady-state allocation or deletion");
        var stats = ArcDiagnostics.poolStats;
        check(stats.first() == 128*MIB && stats.second() == 128*MIB && stats.rotations() == 3 && stats.waits() == 2
                && stats.totalNs() >= stats.maxNs(), "pool diagnostics");
        check(AlchemistFrameStream.events().contains("alreadySignaled=1 satisfied=0 timeout=1 failed=0 finishEntered=1 finishReturned=1"), "timeout diagnostics");
        GL32.result = 0x911C;
        GL11.calls.clear();
        FrameStreamSync.afterPut(ArcDiagnostics.P_FRAMESTREAM_PUT);
        FrameStreamSync.afterUpload(ArcDiagnostics.P_FRAMESTREAM_WRITE);
        check(GL11.calls.equals(List.of("barrier 2049", "barrier 224d")), "A750 barriers");
        System.out.println("PASS: 75% rotation, two reusable slots, ready/timeout wait and delete, Alchemist barriers");

        room.invoke(null, 100*MIB-1, 4);
        long offset = (long) room.invoke(null, 29*MIB, 64);
        int larger = buffer.getInt(null);
        check(larger != first && larger != second && size.getLong(null) >= 129*MIB && offset == 100*MIB
                && head.getLong(null) == 129*MIB && used.getLong(null) == 129*MIB + 67, "mid-frame growth");
        check(GL11.calls.contains("copy " + second + " " + larger + " " + (100*MIB-1)) && GL15.deleted.isEmpty(), "prefix copy");
        check(GL11.state.get(0x8F36) == 77 && GL11.state.get(0x8F37) == 88, "copy binding restoration");
        room.invoke(null, 4L, 4);
        Retirement.drawn(1); Retirement.collect();
        check(GL44.storage.size() == 3 && GL15.deleted.equals(List.of(second)), "retire only replaced ID once");
        System.out.println("PASS: aligned emergency growth, prefix preservation and deferred retirement");
    }
}
