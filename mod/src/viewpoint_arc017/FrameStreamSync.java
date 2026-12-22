package viewpoint_arc017;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL32;
import org.lwjgl.opengl.GL42;
import org.lwjgl.opengl.GL43;

public final class FrameStreamSync {
    public static final int BARRIERS =
            GL42.GL_VERTEX_ATTRIB_ARRAY_BARRIER_BIT
            | GL42.GL_UNIFORM_BARRIER_BIT
            | GL42.GL_TEXTURE_FETCH_BARRIER_BIT
            | GL42.GL_COMMAND_BARRIER_BIT
            | GL42.GL_BUFFER_UPDATE_BARRIER_BIT
            | GL43.GL_SHADER_STORAGE_BARRIER_BIT;

    // FrameStream.put runs ~78x/frame and is bound only as VBO, TBO, Indirect, and SSBO (never UBO/shader-write).
    public static final int BARRIERS_PUT =
            GL42.GL_VERTEX_ATTRIB_ARRAY_BARRIER_BIT
            | GL42.GL_TEXTURE_FETCH_BARRIER_BIT
            | GL42.GL_COMMAND_BARRIER_BIT
            | GL43.GL_SHADER_STORAGE_BARRIER_BIT;

    static final long WAIT_TIMEOUT_NS = 50_000_000L;
    private static final int FENCE_RING = 3;

    private static volatile Field bufferField;
    private static Field sizeField;
    private static Field headField;
    private static Field frameBytesField;
    private static MethodHandle bufferGetter, sizeGetter, headGetter, frameBytesGetter;
    private static volatile boolean layoutFailed;
    private static volatile boolean waitFailed;

    private static final long[] fences = new long[FENCE_RING];
    private static final long[] fenceBytes = new long[FENCE_RING];
    private static int fenceCursor;
    private static volatile AlchemistFrameStream pool;
    private static Thread drawing;
    private static boolean preparedGrow;
    private static final RuntimeException ABORT_FRAME = new IllegalStateException("FrameStream reservation unavailable");

    private FrameStreamSync() {}

    static boolean layoutKnown() {
        return !layoutFailed && bufferField != null;
    }

    static boolean layoutFailed() { return layoutFailed; }

    static boolean waitFailed() { return waitFailed; }

    public static boolean layoutOk() {
        return ensureLayout();
    }

    public static AlchemistFrameStream pool() {
        if (ArcGpu.isProbed()) {
            if (!ArcGpu.isAlchemist() && !ArcConfig.FORCE_ALCHEMIST) return null;
        } else if (ArcConfig.alchemistSupported()) {
            ArcGpu.ensureProbed();
        }
        if (!ArcConfig.alchemistPingPongActive() || !ensureLayout()) return null;
        if (pool == null) {
            try {
                pool = new AlchemistFrameStream(bufferField.getDeclaringClass());
            } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
                layoutFailed = true;
                System.out.println("[ArcFrame] FrameStream setters unavailable: " + failure);
            }
        }
        return pool;
    }

    public static long minimumCapacity(long need) {
        if (!ArcConfig.groupActive(ArcConfig.GRP_FRAMESTREAM)) {
            return need;
        }
        long minBytes = (long) ArcConfig.ringSizeMiB * 1024L * 1024L;
        return Math.max(minBytes, need);
    }

    public static boolean wouldWrap(int buffer, long size, long head, long frameBytes, long bytes, int align) {
        if (buffer == 0 || (frameBytes + bytes + align) * 4L > size) {
            return false;
        }
        long a = Math.max(1L, align);
        long aligned = ((head + a - 1L) / a) * a;
        return aligned + bytes > size;
    }

    static void restore(int buffer, long size, long head) throws IllegalAccessException {
        bufferField.setInt(null, buffer);
        sizeField.setLong(null, size);
        headField.setLong(null, head);
    }

    static String ownership() {
        if (!ArcConfig.alchemistPingPongActive() || layoutFailed) return "Viewpoint ring";
        if (pool == null) return "Ping-pong pending";
        return writesBlocked() ? "Ping-pong (writes blocked)" : "Ping-pong";
    }

    public static boolean writesBlocked() {
        var buffers = pool;
        return buffers != null && buffers.blocked && ArcConfig.alchemistPingPongActive();
    }

    // Offset zero is valid indirect data. A failed reservation must unwind before its caller can submit a draw.
    public static boolean guardDrawing() {
        // The live master switch can turn on after drawFrame enters but before the first reservation.
        if (drawing != null || !ArcConfig.alchemistPingPong || !ArcConfig.GL_PLATFORM || !Capture.abi()
                || (ArcGpu.isProbed() && !ArcGpu.isAlchemist() && !ArcConfig.FORCE_ALCHEMIST)) return false;
        drawing = Thread.currentThread();
        return true;
    }

    public static boolean endDrawing(Throwable thrown) {
        drawing = null;
        if (thrown != ABORT_FRAME) return false;
        try { viewpoint.render.WorldRenderer.restoreOutput(); }
        catch (Throwable unavailable) { ArcDiagnostics.phase("ping-pong:restore-failed"); }
        return true;
    }

    // put calls reserve internally and then writes unconditionally, even if reserve returns zero.
    public static boolean skipPut(Object data, int align) {
        if (drawing == Thread.currentThread()) return false;
        var buffers = pool();
        if (buffers == null) return false;
        long bytes = ((java.nio.Buffer) data).remaining() * (data instanceof java.nio.ByteBuffer ? 1L : 4L);
        buffers.putPrepared = buffers.prepare(bytes, align);
        return !buffers.putPrepared;
    }

    // Only reserve calls grow. Keep its ownership decision across a concurrent settings change.
    public static boolean preparedGrow() { return preparedGrow; }

    public static boolean beforeReserve(long bytes, int align) {
        preparedGrow = false;
        var existing = pool;
        if (existing != null && existing.putPrepared) {
            existing.putPrepared = false;
            preparedGrow = true;
            return false;
        }
        var buffers = pool();
        if (buffers != null) {
            preparedGrow = buffers.prepare(bytes, align);
            if (!preparedGrow && drawing == Thread.currentThread()) throw ABORT_FRAME;
            return !preparedGrow;
        }
        if (!ArcConfig.groupActive(ArcConfig.GRP_FRAMESTREAM)) {
            return false;
        }
        if (!ensureLayout()) {
            return false;
        }
        int buf;
        long sz;
        long hd;
        long fb;
        try {
            buf = buffer();
            sz = size();
            hd = head();
            fb = frameBytes();
        } catch (Throwable t) {
            layoutFailed = true;
            System.out.println("[Viewpoint ArcB580] FrameStreamSync reflection disabled: " + t);
            return false;
        }
        if (wouldWrap(buf, sz, hd, fb, bytes, align)) {
            ArcDiagnostics.hit(ArcDiagnostics.P_FRAMESTREAM_RESERVE_WRAP);
            waitForWrapFence(sz, fb + bytes);
        }
        return false;
    }

    public static void afterUpload(int patchId) {
        ArcBarriers.barrier(ArcConfig.GRP_FRAMESTREAM, patchId, BARRIERS);
    }

    public static void afterPut(int patchId) {
        if (ArcConfig.frameStreamPutBarrier) ArcBarriers.barrier(ArcConfig.GRP_FRAMESTREAM, patchId, BARRIERS_PUT);
    }

    public static void frameEnded() {
        if (!ArcCompatibility.supported()) return;
        ArcGpu.ensureProbed();
        ArcBridge.pollAddonSettings();
        ArcDiagnostics.onFrameEnd(Capture.consumeFrameTainted());
        ArcDiagnostics.logStartupSelfCheckOnce(layoutOk(), ArcConfig.frameBetweenBlocked());
        if (!ArcConfig.groupActive(ArcConfig.GRP_FRAMESTREAM)) {
            retireFences();
            return;
        }
        ArcDiagnostics.hit(ArcDiagnostics.P_WORLD_FINISH);
        long usedBytes = 0L;
        if (ensureLayout()) {
            try {
                usedBytes = frameBytes();
                long sz = size();
                ArcDiagnostics.recordRingUsage(usedBytes, sz);
            } catch (Throwable e) {
                if (!layoutFailed) System.out.println("[ArcFrame] FrameStream layout read failed: " + e);
                layoutFailed = true;
            }
        }
        // The two-slot pool fences only on rotation, never on an ordinary frame.
        if (pool != null && ArcConfig.alchemistPingPongActive()) {
            if (Capture.captureArmed) {
                var frame = Capture.active();
                if (frame != null) frame.rotationFences = true;
            }
            return;
        }
        long start;
        try {
            deleteFence(fenceCursor);
            start = Capture.captureArmed ? System.nanoTime() : 0;
            long fence = GL32.glFenceSync(GL32.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
            if (fence == 0L) throw new IllegalStateException("glFenceSync returned 0");
            fences[fenceCursor] = fence;
        } catch (Throwable failure) {
            ArcConfig.disableGroup(ArcConfig.GRP_FRAMESTREAM, failure);
            retireFences();
            return;
        }
        if (start != 0) Capture.fence(System.nanoTime() - start);
        fenceBytes[fenceCursor] = Math.max(1L, usedBytes);
        fenceCursor = (fenceCursor + 1) % FENCE_RING;
    }

    private static void deleteFence(int slot) {
        if (fences[slot] == 0L) return;
        try {
            GL32.glDeleteSync(fences[slot]);
        } finally {
            fences[slot] = 0L;
            fenceBytes[slot] = 0L;
        }
    }

    private static void retireFences() {
        boolean current = false;
        for (int i = 0; i < FENCE_RING; i++) {
            if (fences[i] == 0L) continue;
            if (!current && Capture.currentContext() == 0L) return;
            current = true;
            try {
                deleteFence(i);
            } catch (Throwable failure) {
                ArcConfig.disableGroup(ArcConfig.GRP_FRAMESTREAM, failure);
            }
        }
        fenceCursor = 0;
    }

    static int buffer() throws Throwable {
        return bufferGetter != null ? (int) bufferGetter.invokeExact() : bufferField.getInt(null);
    }

    static long head() throws Throwable {
        return headGetter != null ? (long) headGetter.invokeExact() : headField.getLong(null);
    }

    static long size() throws Throwable {
        return sizeGetter != null ? (long) sizeGetter.invokeExact() : sizeField.getLong(null);
    }

    private static long frameBytes() throws Throwable {
        return frameBytesGetter != null ? (long) frameBytesGetter.invokeExact() : frameBytesField.getLong(null);
    }

    private static boolean ensureLayout() {
        if (layoutFailed) {
            return false;
        }
        if (bufferField != null) {
            return true;
        }
        try {
            Class<?> fs = Class.forName("viewpoint.render.FrameStream");
            Field b = fs.getDeclaredField("buffer");
            Field s = fs.getDeclaredField("size");
            Field h = fs.getDeclaredField("head");
            Field f = fs.getDeclaredField("frameBytes");
            b.setAccessible(true);
            s.setAccessible(true);
            h.setAccessible(true);
            f.setAccessible(true);
            sizeField = s;
            headField = h;
            frameBytesField = f;
            try {
                var lookup = MethodHandles.privateLookupIn(fs, MethodHandles.lookup());
                bufferGetter = lookup.findStaticGetter(fs, "buffer", int.class);
                sizeGetter = lookup.findStaticGetter(fs, "size", long.class);
                headGetter = lookup.findStaticGetter(fs, "head", long.class);
                frameBytesGetter = lookup.findStaticGetter(fs, "frameBytes", long.class);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                // A restricted lookup can still use the accessible fields above.
            }
            bufferField = b;
            return true;
        } catch (Throwable t) {
            layoutFailed = true;
            System.out.println("[Viewpoint ArcB580] FrameStreamSync layout init failed: " + t);
            return false;
        }
    }

    /**
     * Picks the oldest fence that safely covers the ring region being overwritten on wrap.
     * For normal frames (~20-40 MiB in a 256 MiB ring) this waits on N-3 (almost always already retired).
     * For unusually huge frames it falls back to N-2 or N-1 so in-flight GPU reads are never clobbered.
     */
    private static long selectWrapFence(long ringSize, long currentNeed) {
        long accum = Math.max(0L, currentNeed);
        long fallback = 0L;
        for (int step = 1; step <= FENCE_RING; step++) {
            int idx = (fenceCursor - step + FENCE_RING) % FENCE_RING;
            long f = fences[idx];
            if (f == 0L) {
                continue;
            }
            fallback = f;
            accum += fenceBytes[idx];
            if (accum >= ringSize) {
                return f;
            }
        }
        return fallback;
    }

    private static void waitForWrapFence(long ringSize, long currentNeed) {
        long target = selectWrapFence(ringSize, currentNeed);
        if (target == 0L) {
            ArcDiagnostics.noWrapFence();
            return;
        }
        ArcDiagnostics.beginWrapWait();
        long t0 = System.nanoTime();
        boolean needFinishFallback = false;
        try {
            try {
                int status = GL32.glClientWaitSync(target, GL32.GL_SYNC_FLUSH_COMMANDS_BIT, WAIT_TIMEOUT_NS);
                if (Capture.captureArmed) Capture.waitTime(System.nanoTime() - t0);
                ArcDiagnostics.waitStatus(status);
                needFinishFallback = (status == GL32.GL_TIMEOUT_EXPIRED || status == GL32.GL_WAIT_FAILED);
            } catch (Throwable t) {
                waitFailed = true;
                ArcDiagnostics.waitException();
                needFinishFallback = true;
            }
            if (needFinishFallback) {
                try {
                    ArcDiagnostics.beforeFinishFallback();
                    GL11.glFinish();
                    ArcDiagnostics.finishFallbackReturned();
                } catch (Throwable t) {
                    waitFailed = true;
                    ArcDiagnostics.waitException();
                }
            }
        } finally {
            ArcDiagnostics.recordWrapWait(System.nanoTime() - t0);
            ArcDiagnostics.phase("framestream:reserve");
        }
    }
}
