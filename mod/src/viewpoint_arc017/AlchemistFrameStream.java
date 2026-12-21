package viewpoint_arc017;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL32;
import org.lwjgl.opengl.GL44;
import viewpoint.render.Retirement;

/** Render-thread owner of the two FrameStream buffers. */
public final class AlchemistFrameStream {
    private static final long TARGET = (long) Math.clamp(Integer.getInteger("arcframe.alchemistSlotMiB", 128), 32, 256) << 20;
    private static final int READ = GL31.GL_COPY_READ_BUFFER, WRITE = GL31.GL_COPY_WRITE_BUFFER;

    private static final class Slot {
        int bufferId;
        long sizeBytes, lastFenceSync;
    }

    private final Slot[] slots = {new Slot(), new Slot()};
    private final MethodHandle setBuffer, setSize, setHead;
    private int active;
    private long rotations, waits, totalWaitNs, maxWaitNs;
    private static volatile long fenceAttempts, fencesCreated, waitAttempts, signaled, satisfied, timeouts, failed;
    private static volatile long finishEntered, finishReturned, failures;
    private static volatile int lastResult;
    private static volatile String phase = "idle";
    volatile boolean blocked;
    boolean putPrepared;

    AlchemistFrameStream(Class<?> stream) throws ReflectiveOperationException {
        var lookup = MethodHandles.privateLookupIn(stream, MethodHandles.lookup());
        setBuffer = lookup.findStaticSetter(stream, "buffer", int.class);
        setSize = lookup.findStaticSetter(stream, "size", long.class);
        setHead = lookup.findStaticSetter(stream, "head", long.class);
    }

    private Slot current() throws Throwable {
        // A live master toggle may have handed the current buffer back to stock grow.
        Slot slot = slots[active];
        int buffer = FrameStreamSync.buffer();
        slot.sizeBytes = FrameStreamSync.size();
        slot.bufferId = buffer;
        return slot;
    }

    static String events() {
        return "rotation phase=" + phase + " fenceAttempts=" + fenceAttempts + " created=" + fencesCreated
                + " clientWait=" + waitAttempts + " lastResult=" + (lastResult == 0 ? "N/A" : FrameFields.hex(lastResult))
                + " alreadySignaled=" + signaled + " satisfied=" + satisfied + " timeout=" + timeouts + " failed=" + failed
                + " finishEntered=" + finishEntered + " finishReturned=" + finishReturned + " failures=" + failures;
    }

    private void phase(String value) {
        phase = value;
        ArcDiagnostics.phase(value);
    }

    private void finish() {
        finishEntered++;
        phase("ping-pong:glFinish");
        GL11.glFinish();
        finishReturned++;
    }

    private void failure(Throwable t) {
        if (++failures == 1) System.out.println("[ArcFrame] FrameStream " + phase + " failed: " + t.getClass().getSimpleName());
        phase("ping-pong:failed");
    }

    public void frameStarted() {
        blocked = putPrepared = false;
        long fence = 0;
        try {
            Slot outgoing = current();
            long head = FrameStreamSync.head();
            if (outgoing.bufferId == 0 || head < outgoing.sizeBytes - (outgoing.sizeBytes >> 2)) return;
            Slot incoming = slots[active ^ 1];
            if (incoming.bufferId == 0) {
                incoming = allocate(incoming, 0, 0);
                slots[active ^ 1] = incoming;
            }
            fenceAttempts++;
            phase("ping-pong:fence");
            long start = Capture.captureArmed ? System.nanoTime() : 0;
            try {
                fence = GL32.glFenceSync(GL32.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
            } catch (Throwable unavailable) { /* A missing fence requires a completed finish. */ }
            if (start != 0) Capture.fence(System.nanoTime() - start);
            if (fence == 0) finish();
            else fencesCreated++;
            if (incoming.lastFenceSync != 0) await(incoming);
            publish(outgoing, incoming, head, true);
            outgoing.lastFenceSync = fence;
            fence = 0;
            active ^= 1;
            rotations++;
            phase("ping-pong:ready");
            stats();
        } catch (Throwable t) {
            // Keep appending to the outgoing buffer. Never wrap it to recover a failed rotation.
            failure(t);
            if (fence != 0) try { GL32.glDeleteSync(fence); } catch (Throwable ignored) {}
        }
    }

    private void await(Slot slot) {
        long start = System.nanoTime();
        int result;
        waitAttempts++;
        phase("ping-pong:glClientWaitSync");
        try {
            result = GL32.glClientWaitSync(slot.lastFenceSync, GL32.GL_SYNC_FLUSH_COMMANDS_BIT, FrameStreamSync.WAIT_TIMEOUT_NS);
        } catch (Throwable failure) {
            result = GL32.GL_WAIT_FAILED;
        }
        lastResult = result;
        switch (result) {
            case GL32.GL_ALREADY_SIGNALED -> signaled++;
            case GL32.GL_CONDITION_SATISFIED -> satisfied++;
            case GL32.GL_TIMEOUT_EXPIRED -> { timeouts++; finish(); }
            default -> { failed++; finish(); }
        }
        long elapsed = System.nanoTime() - start;
        waits++;
        totalWaitNs += elapsed;
        maxWaitNs = Math.max(maxWaitNs, elapsed);
        GL32.glDeleteSync(slot.lastFenceSync);
        slot.lastFenceSync = 0;
    }

    // Stock reserve can wrap even without calling grow. Check the real write before either path.
    boolean prepare(long bytes, int alignment) {
        if (blocked) return false;
        try {
            Slot old = current();
            long head = FrameStreamSync.head();
            if (bytes < 0 || alignment <= 0 || head < 0 || head > old.sizeBytes) throw new IllegalStateException();
            long needed = Math.addExact(Math.addExact(head, alignment - 1L) / alignment * alignment, bytes);
            if (old.bufferId != 0 && needed <= old.sizeBytes) return true;
            Slot next = allocate(old, needed, head);
            try {
                publish(old, next, head, false);
            } catch (Throwable t) {
                GL15.glDeleteBuffers(next.bufferId);
                throw t;
            }
            slots[active] = next;
            stats();
            FrameStreamSync.afterUpload(ArcDiagnostics.P_FRAMESTREAM_GROW);
            if (old.bufferId != 0) Retirement.retireDrawing(() -> GL15.glDeleteBuffers(old.bufferId));
            phase("ping-pong:ready");
            return true;
        } catch (Throwable t) {
            blocked = true;
            failure(t);
            return false;
        }
    }

    private void publish(Slot old, Slot next, long head, boolean rotate) throws Throwable {
        phase("ping-pong:publish");
        try {
            setBuffer.invokeExact(next.bufferId);
            setSize.invokeExact(next.sizeBytes);
            if (rotate) setHead.invokeExact(0L);
        } catch (Throwable failure) {
            FrameStreamSync.restore(old.bufferId, old.sizeBytes, head);
            throw failure;
        }
    }

    private void stats() {
        ArcDiagnostics.poolStats = new ArcDiagnostics.PoolStats(slots[0].sizeBytes, slots[1].sizeBytes,
                rotations, waits, totalWaitNs, maxWaitNs);
    }

    private Slot allocate(Slot slot, long needed, long head) {
        phase("ping-pong:allocate");
        long minimum = Math.max(8L << 20, needed);
        long capacity = Math.max(minimum, slot.bufferId == 0 ? TARGET : 2 * slot.sizeBytes);
        // Do not attribute a previous pass's GL error to this allocation.
        for (int i = 0; i < 16 && GL11.glGetError() != GL11.GL_NO_ERROR; i++) {}
        int read = GL11.glGetInteger(READ), write = GL11.glGetInteger(WRITE);
        int id = 0;
        try {
            try {
                while (true) {
                    id = GL15.glGenBuffers();
                    if (id == 0) throw new IllegalStateException("FrameStream: glGenBuffers failed");
                    GL15.glBindBuffer(WRITE, id);
                    GL44.glBufferStorage(WRITE, capacity, GL44.GL_DYNAMIC_STORAGE_BIT);
                    int error = GL11.glGetError();
                    if (error == GL11.GL_NO_ERROR) break;
                    if (error != GL11.GL_OUT_OF_MEMORY || capacity == minimum)
                        throw new IllegalStateException("FrameStream storage " + capacity + ": GL error " + error);
                    GL15.glDeleteBuffers(id);
                    id = 0;
                    capacity = Math.max(minimum, capacity >> 1);
                }
                if (head > 0) {
                    phase("ping-pong:copy");
                    GL15.glBindBuffer(READ, slot.bufferId);
                    GL31.glCopyBufferSubData(READ, WRITE, 0, 0, head);
                    int error = GL11.glGetError();
                    if (error != GL11.GL_NO_ERROR) throw new IllegalStateException("FrameStream copy: GL error " + error);
                }
            } finally {
                try { GL15.glBindBuffer(READ, read); }
                finally { GL15.glBindBuffer(WRITE, write); }
            }
            Slot allocated = new Slot();
            allocated.bufferId = id;
            allocated.sizeBytes = capacity;
            id = 0;
            return allocated;
        } finally {
            if (id != 0) GL15.glDeleteBuffers(id);
        }
    }
}
