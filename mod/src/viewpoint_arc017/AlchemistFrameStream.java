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
    private final MethodHandle setBuffer, setSize, setHead, setFrameBytes;
    private int active, alignment;
    private long bytes, rotations, waits, totalWaitNs, maxWaitNs;

    AlchemistFrameStream(Class<?> stream) throws ReflectiveOperationException {
        var lookup = MethodHandles.privateLookupIn(stream, MethodHandles.lookup());
        setBuffer = lookup.findStaticSetter(stream, "buffer", int.class);
        setSize = lookup.findStaticSetter(stream, "size", long.class);
        setHead = lookup.findStaticSetter(stream, "head", long.class);
        setFrameBytes = lookup.findStaticSetter(stream, "frameBytes", long.class);
    }

    private Slot current() throws Throwable {
        // A live master toggle may have handed the current buffer back to stock grow.
        Slot slot = slots[active];
        slot.bufferId = FrameStreamSync.buffer();
        slot.sizeBytes = FrameStreamSync.size();
        return slot;
    }

    public void frameStarted() throws Throwable {
        alignment = 0;
        Slot outgoing = current();
        if (outgoing.bufferId == 0 || FrameStreamSync.head() < outgoing.sizeBytes - (outgoing.sizeBytes >> 2)) return;

        Slot incoming = slots[active ^ 1];
        if (incoming.bufferId == 0) allocate(incoming, 0, 0);
        long start = Capture.captureArmed ? System.nanoTime() : 0;
        outgoing.lastFenceSync = GL32.glFenceSync(GL32.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
        if (start != 0) Capture.fence(System.nanoTime() - start);
        if (outgoing.lastFenceSync == 0) GL11.glFinish();
        if (incoming.lastFenceSync != 0) await(incoming);
        active ^= 1;
        rotations++;
        setHead.invokeExact(0L);
        setFrameBytes.invokeExact(0L);
        publish(incoming);
    }

    private void await(Slot slot) {
        long start = System.nanoTime();
        int result;
        try {
            result = GL32.glClientWaitSync(slot.lastFenceSync, GL32.GL_SYNC_FLUSH_COMMANDS_BIT, FrameStreamSync.WAIT_TIMEOUT_NS);
        } catch (RuntimeException | LinkageError failure) {
            result = GL32.GL_WAIT_FAILED;
        }
        if (result != GL32.GL_ALREADY_SIGNALED && result != GL32.GL_CONDITION_SATISFIED) GL11.glFinish();
        long elapsed = System.nanoTime() - start;
        waits++;
        totalWaitNs += elapsed;
        maxWaitNs = Math.max(maxWaitNs, elapsed);
        GL32.glDeleteSync(slot.lastFenceSync);
        slot.lastFenceSync = 0;
    }

    // reserve(JI) calls grow with a rounded 4x frame budget. Preserve the actual write instead.
    void request(long bytes, int alignment) {
        this.bytes = bytes;
        this.alignment = alignment;
    }

    public boolean grow(long needed) throws Throwable {
        Slot slot = current();
        long head = FrameStreamSync.head();
        if (alignment > 0) {
            needed = (head + alignment - 1) / alignment * alignment + bytes;
            alignment = 0;
        }
        if (slot.bufferId != 0 && needed <= slot.sizeBytes) return false;
        int replaced = slot.bufferId;
        allocate(slot, needed, head);
        publish(slot);
        if (replaced != 0) Retirement.retireDrawing(() -> GL15.glDeleteBuffers(replaced));
        return true;
    }

    private void publish(Slot slot) throws Throwable {
        setBuffer.invokeExact(slot.bufferId);
        setSize.invokeExact(slot.sizeBytes);
        ArcDiagnostics.poolStats = new ArcDiagnostics.PoolStats(slots[0].sizeBytes, slots[1].sizeBytes,
                rotations, waits, totalWaitNs, maxWaitNs);
    }

    private static void allocate(Slot slot, long needed, long head) {
        long minimum = Math.max(8L << 20, needed);
        long capacity = Math.max(minimum, slot.bufferId == 0 ? TARGET : 2 * slot.sizeBytes);
        // Do not attribute a previous pass's GL error to this allocation.
        for (int i = 0; i < 16 && GL11.glGetError() != GL11.GL_NO_ERROR; i++) {}
        int read = GL11.glGetInteger(READ), write = GL11.glGetInteger(WRITE);
        int id = 0;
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
                GL15.glBindBuffer(READ, slot.bufferId);
                GL31.glCopyBufferSubData(READ, WRITE, 0, 0, head);
                int error = GL11.glGetError();
                if (error != GL11.GL_NO_ERROR) throw new IllegalStateException("FrameStream copy: GL error " + error);
            }
            slot.bufferId = id;
            slot.sizeBytes = capacity;
            id = 0;
        } finally {
            GL15.glBindBuffer(READ, read);
            GL15.glBindBuffer(WRITE, write);
            if (id != 0) GL15.glDeleteBuffers(id);
        }
    }
}
