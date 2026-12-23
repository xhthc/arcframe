package viewpoint_arc017;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.IntBuffer;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicLongArray;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL32;
import org.lwjgl.opengl.GL33;
import org.lwjgl.opengl.GL42;
import org.lwjgl.opengl.GL43;
import viewpoint.platform.DrawCounts;
import viewpoint.platform.Gl;
import viewpoint.platform.GlProgram;
import viewpoint.platform.Profile;
import viewpoint.render.Meshes;
import zombie.core.textures.Texture;
import zombie.core.textures.TextureID;

import static org.lwjgl.opengl.GL11.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL11.GL_TRIANGLES;
import static org.lwjgl.opengl.GL11.GL_UNSIGNED_INT;
import static org.lwjgl.opengl.GL13.GL_TEXTURE0;
import static org.lwjgl.opengl.GL15.GL_STREAM_DRAW;
import static org.lwjgl.opengl.GL31.GL_COPY_WRITE_BUFFER;
import static org.lwjgl.opengl.GL31.GL_TEXTURE_BUFFER;
import static org.lwjgl.opengl.GL40.GL_DRAW_INDIRECT_BUFFER;
import static org.lwjgl.opengl.GL40.GL_DRAW_INDIRECT_BUFFER_BINDING;
import static org.lwjgl.opengl.GL42.GL_COMMAND_BARRIER_BIT;

/** GL-thread replacements for the five Viewpoint 0.1.7.2 indirect draw sites. */
public final class AlchemistIndirect {
    private static final int MESH = 0, SLOTS = 1, MODELS = 2, PACKS = 3, SHELLS = 4;
    private static final String[] SITE_NAMES = {
            "meshMultiDraw", "meshMultiDrawSlots", "modelBatchesIssue", "packDrawsMultiDraw", "shellArenaIssue"
    };
    private static final int COMMAND_INTS = 5, COMMAND_STRIDE_BYTES = 20;
    private static final AtomicLongArray siteCalls = new AtomicLongArray(SITE_NAMES.length);
    private static final AtomicLongArray siteDraws = new AtomicLongArray(SITE_NAMES.length);
    private static final Totals DIRECT = new Totals(), DEDICATED = new Totals();

    // One writer (GL thread). Preserve each mode's session totals across live switches.
    private static final class Totals {
        volatile long submissions, commands, uploads, bytes;

        @Override public String toString() {
            return "[submissions=" + submissions + ",commands=" + commands + ",uploads=" + uploads + ",bytes=" + bytes
                    + (this == DEDICATED ? ",ringBytes=" + slotBytes * fences.length + ",offsetMax=" + offsetMax
                    + ",wraps=" + wraps + ",orphans=" + orphans + ",fenceWaits=" + fenceWaits + ",waitMs=" + waitNs / 1e6 : "") + "]";
        }
    }

    // Only the GL thread installs handles and owns these reusable buffers.
    private static int indirectVbo, modelInstanceVbo, instanceCapacity;
    private static final long[] fences = new long[3];
    private static int slot;
    private static long used, frame;
    private static volatile long slotBytes, offsetMax, wraps, orphans, fenceWaits, waitNs;
    private static IntBuffer stagingInts;
    private static MethodHandle meshCommands;
    private static MethodHandle modelInstances, modelCommands, modelRuns, modelRunCount, modelHeld, modelSlotDraws;
    private static MethodHandle heldLayout, layoutVao, stateSet, stateTexture;
    private static MethodHandle packBucketCount, packBuckets, packUpload, bucketMeshPage, bucketArtPage, bucketCount, bucketCommands;
    private static MethodHandle meshBindForModels, meshUnbindForModels, packModelsTable, packArenaBind, packArtTexture;
    private static MethodHandle textureFilterGet, textureFilterSampler, textureFilterApply, frameStreamBuffer;
    private static Object textureFilterModels, textureFilterSprites;
    private static MethodHandle shellRecordBytes, shellInstanceBuffer, shellInstancesAt, shellCommands, shellPages;
    private static MethodHandle shellSpans, shellKeys, shellAtlasUnit, shellAtlasesBound, setAtlasesBound;
    private static MethodHandle intListA, intListN, shellPageVao, shellPageArrays;
    private static MethodHandle shellBindRecords, atlasGroupsBind, atlasGroupsRelease, meshesBindFloorArray;

    private AlchemistIndirect() {}

    public static long siteCalls(int site) { return siteCalls.get(site); }
    public static long siteDraws(int site) { return siteDraws.get(site); }
    public static boolean isSiteDisabled(int site) { return (ArcConfig.indirect.disabledSites & (1 << site)) != 0; }

    public static String statusSummary() {
        var selection = ArcConfig.indirect;
        boolean active = !selection.mode.equals("stock") && ArcConfig.alchemistActive();
        return "alchemistIndirect=" + selection.mode + (ArcConfig.FORCE_ALCHEMIST ? "(forced)" : "")
                + " active=" + active + " source=" + selection.source + " calls[" + counts(siteCalls) + "] draws[" + counts(siteDraws)
                + "] disabled=" + disabledNames(selection.disabledSites) + " direct" + DIRECT + " dedicated_bo" + DEDICATED;
    }

    static String disabledNames(int mask) {
        if (mask == 0) return "none";
        StringBuilder disabled = new StringBuilder();
        for (int i = 0; i < SITE_NAMES.length; i++) if ((mask & (1 << i)) != 0) {
            if (!disabled.isEmpty()) disabled.append(',');
            disabled.append(SITE_NAMES[i]);
        }
        return disabled.toString();
    }

    private static String counts(AtomicLongArray values) {
        return "mesh=" + values.get(MESH) + ",slots=" + values.get(SLOTS) + ",models=" + values.get(MODELS)
                + ",packs=" + values.get(PACKS) + ",shells=" + values.get(SHELLS);
    }

    private static ArcConfig.Indirect activeMode(int site) {
        if (!ArcConfig.alchemistActive()) return null;
        var selection = ArcConfig.indirect;
        return selection.mode.equals("stock") || (selection.disabledSites & (1 << site)) != 0 ? null : selection;
    }

    private static boolean completed(ArcConfig.Indirect selection, int site, int issued) {
        if (selection.mode.equals("direct")) {
            DIRECT.submissions += issued;
            DIRECT.commands += issued;
        } else DEDICATED.commands += issued;
        siteCalls.incrementAndGet(site);
        siteDraws.addAndGet(site, issued);
        return true;
    }

    private static boolean failed(ArcConfig.Indirect selection, int site, int issued, Throwable failure) {
        selection.disabledSites |= 1 << site;
        System.out.println("[ArcFrame] AlchemistIndirect disabled " + SITE_NAMES[site] + ": " + failure);
        // Never replay a partially submitted pass via the original method.
        return issued != 0 && completed(selection, site, issued);
    }

    static long indexByteOffset(int firstIndex) {
        return Integer.toUnsignedLong(firstIndex) * 4L;
    }

    private static int drawElements(IntBuffer commands, int i, int mode) {
        int count = commands.get(i), instances = commands.get(i + 1);
        if (count <= 0 || instances <= 0) return 0;
        GL42.glDrawElementsInstancedBaseVertexBaseInstance(mode, count, GL_UNSIGNED_INT,
                indexByteOffset(commands.get(i + 2)), instances, commands.get(i + 3), commands.get(i + 4));
        return 1;
    }

    private static int newBuffer() {
        int id = GL15.glGenBuffers();
        if (id == 0) throw new IllegalStateException("glGenBuffers returned 0");
        return id;
    }

    private static void beginAllocation() {
        // Establish an error boundary before creating or binding the BO on allocation or orphaning.
        for (int i = 0; i < 16 && GL11.glGetError() != GL11.GL_NO_ERROR; i++) {}
    }

    private static void upload(int target, long offset, IntBuffer src, int first, int length, Totals totals) {
        if (first < 0 || length < 0 || first > src.limit() - length) throw new IndexOutOfBoundsException();
        if (!src.isDirect()) {
            if (stagingInts == null || stagingInts.capacity() < length)
                stagingInts = BufferUtils.createIntBuffer(Math.max(256, length));
            stagingInts.clear().put(0, src, first, length).limit(length);
            src = stagingInts;
            first = 0;
        }
        int pos = src.position(), limit = src.limit();
        try {
            src.limit(first + length).position(first);
            if (target == GL_COPY_WRITE_BUFFER && length > instanceCapacity) {
                instanceCapacity = 0;
                GL15.glBufferData(target, src, GL_STREAM_DRAW);
                int error = GL11.glGetError();
                if (error != GL11.GL_NO_ERROR) throw new IllegalStateException("Buffer allocation: GL error " + error);
                instanceCapacity = length;
            } else if (length > 0) {
                GL15.glBufferSubData(target, offset, src);
            } else return;
            totals.uploads++;
            totals.bytes += length * 4L;
        } finally {
            src.limit(limit).position(pos);
        }
    }

    // Seal the outgoing slot after its last draw. A busy or unverifiable slot requires a new data store.
    private static boolean rotate() {
        int next = (slot + 1) % fences.length;
        if (next == 0) wraps++;
        try {
            fences[slot] = GL32.glFenceSync(GL32.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
            if (fences[slot] == 0) return false;
            if (fences[next] != 0) {
                long start = System.nanoTime();
                int status;
                fenceWaits++;
                try { status = GL32.glClientWaitSync(fences[next], 0, 0L); }
                finally { waitNs += System.nanoTime() - start; }
                if (status != GL32.GL_ALREADY_SIGNALED && status != GL32.GL_CONDITION_SATISFIED) return false;
                GL32.glDeleteSync(fences[next]);
                fences[next] = 0;
            }
        } catch (RuntimeException | LinkageError unavailable) { return false; }
        slot = next;
        used = 0;
        return true;
    }

    private static long bindCommands(IntBuffer commands, int first, int count) {
        if (first < 0 || count < 0 || (long) first + count > commands.limit() / COMMAND_INTS)
            throw new IndexOutOfBoundsException("indirect commands");
        if (count == 0) return 0;
        long bytes = count * (long) COMMAND_STRIDE_BYTES, current = ArcDiagnostics.frameCount;
        long size = slotBytes;
        boolean allocate = bytes > size;
        if (!allocate && used > 0 && (current != frame || bytes > size - used)) allocate = !rotate();
        if (allocate) {
            slotBytes = 0; // Even a smaller upload must retry storage after a failed allocation.
            for (int i = 0; i < fences.length; i++) if (fences[i] != 0) {
                GL32.glDeleteSync(fences[i]);
                fences[i] = 0;
            }
            beginAllocation();
        }
        if (indirectVbo == 0) indirectVbo = newBuffer();
        GL15.glBindBuffer(GL_DRAW_INDIRECT_BUFFER, indirectVbo);
        if (allocate) {
            long capacity = Math.max(16384L * COMMAND_STRIDE_BYTES, Math.max(bytes, size));
            GL15.glBufferData(GL_DRAW_INDIRECT_BUFFER, capacity * fences.length, GL_STREAM_DRAW);
            int error = GL11.glGetError();
            if (error != GL11.GL_NO_ERROR) throw new IllegalStateException("Command allocation: GL error " + error);
            if (size != 0) orphans++;
            slotBytes = capacity;
            slot = 0;
            used = 0;
        }
        long offset = slot * slotBytes + used;
        upload(GL_DRAW_INDIRECT_BUFFER, offset, commands, first * COMMAND_INTS, count * COMMAND_INTS, DEDICATED);
        frame = current;
        used += bytes;
        offsetMax = Math.max(offsetMax, offset + bytes - COMMAND_STRIDE_BYTES);
        GL42.glMemoryBarrier(GL_COMMAND_BARRIER_BIT);
        return offset;
    }

    private static long runOffset(long base, IntBuffer commands, int first, int count) {
        if (first < 0 || count < 0 || (long) first + count > commands.limit() / COMMAND_INTS)
            throw new IndexOutOfBoundsException("indirect run");
        return base + (long) first * COMMAND_STRIDE_BYTES;
    }

    // Resolve once, including the interface dispatch for lambda-backed ModelBatches.State.
    // An incompatible member disables its site before drawing; no boxed Method.invoke fallback.
    private static Field declaredField(Class<?> type, String name) throws ReflectiveOperationException {
        Field f = type.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static MethodHandle getter(Class<?> type, String name, Class<?> result) throws ReflectiveOperationException {
        var handle = MethodHandles.lookup().unreflectGetter(declaredField(type, name));
        var signature = handle.type().changeReturnType(result);
        if (signature.parameterCount() != 0) signature = signature.changeParameterType(0, Object.class);
        return handle.asType(signature);
    }

    private static MethodHandle method(Class<?> type, String name, Class<?>... params) throws ReflectiveOperationException {
        var m = type.getDeclaredMethod(name, params);
        m.setAccessible(true);
        var handle = MethodHandles.lookup().unreflect(m);
        return Modifier.isStatic(m.getModifiers()) ? handle : handle.asType(handle.type().changeParameterType(0, Object.class));
    }

    private static void ensureMeshArena() throws ReflectiveOperationException {
        if (meshCommands != null) return;
        Class<?> cls = Class.forName("viewpoint.render.MeshArena");
        meshCommands = getter(cls, "commands", IntBuffer.class);
    }

    public static boolean meshMultiDraw(int first, int count) {
        return meshDraw(MESH, first, count);
    }

    public static boolean meshMultiDrawSlots(int first, int count) {
        return meshDraw(SLOTS, first, count);
    }

    private static boolean meshDraw(int site, int first, int count) {
        var selection = activeMode(site);
        if (selection == null) return false;
        int issued = 0;
        try {
            ensureMeshArena();
            IntBuffer cmds = (IntBuffer) meshCommands.invokeExact();
            if (first < 0 || count < 0 || ((long) first + count) * COMMAND_INTS > cmds.limit())
                throw new IllegalStateException("MeshArena.commands out of bounds");
            int mode = Gl.triangles();
            if (selection.mode.equals("direct")) {
                // Direct calls ignore the indirect binding. Leave beginDraws' buffer in place for stock siblings.
                for (int k = 0; k < count; k++) {
                    int i = (first + k) * COMMAND_INTS;
                    if (site == MESH) {
                        issued += drawElements(cmds, i, mode);
                    } else {
                        int vertices = cmds.get(i), instances = cmds.get(i + 1);
                        if (vertices <= 0 || instances <= 0) continue;
                        GL42.glDrawArraysInstancedBaseInstance(mode, cmds.get(i + 2), vertices, instances, cmds.get(i + 3));
                        issued++;
                    }
                }
            } else if (count > 0) {
                int original = GL11.glGetInteger(GL_DRAW_INDIRECT_BUFFER_BINDING);
                try {
                    long offset = bindCommands(cmds, first, count);
                    if (site == MESH) GL43.glMultiDrawElementsIndirect(mode, GL_UNSIGNED_INT, offset, count, COMMAND_STRIDE_BYTES);
                    else GL43.glMultiDrawArraysIndirect(mode, offset, count, COMMAND_STRIDE_BYTES);
                    DEDICATED.submissions++;
                    issued = count;
                } finally {
                    GL15.glBindBuffer(GL_DRAW_INDIRECT_BUFFER, original);
                }
            }
            DrawCounts.draw(0);
            Profile.meshDraws += count;
            return completed(selection, site, issued);
        } catch (Throwable t) {
            return failed(selection, site, issued, t);
        }
    }

    private static void ensureModelBatches() throws ReflectiveOperationException {
        if (stateTexture != null) return;
        Class<?> mb = Class.forName("viewpoint.render.ModelBatches");
        Class<?> state = Class.forName("viewpoint.render.ModelBatches$State");
        modelInstances = getter(mb, "instances", IntBuffer.class);
        modelCommands = getter(mb, "commands", IntBuffer.class);
        modelRuns = getter(mb, "runs", int[].class);
        modelRunCount = getter(mb, "runCount", int.class);
        modelHeld = getter(mb, "held", Object[].class);
        modelSlotDraws = getter(mb, "slotDraws", int[].class);
        heldLayout = getter(Class.forName("viewpoint.render.ModelMeshes$Held"), "layout", Object.class);
        layoutVao = getter(Class.forName("viewpoint.render.ModelMeshes$Layout"), "vao", int.class);
        stateSet = method(state, "set", int.class);
        stateTexture = method(state, "texture", int.class, int.class);
    }

    public static boolean modelBatchesIssue(Object batch, Object state) {
        var selection = activeMode(MODELS);
        if (selection == null) return false;
        int issued = 0;
        boolean direct = selection.mode.equals("direct");
        VehicleProbe probe = null;
        try {
            ensureModelBatches();
            IntBuffer instances = (IntBuffer) modelInstances.invokeExact(batch);
            IntBuffer commands = (IntBuffer) modelCommands.invokeExact(batch);
            int[] runs = (int[]) modelRuns.invokeExact(batch);
            int runCount = (int) modelRunCount.invokeExact(batch);
            Object[] held = (Object[]) modelHeld.invokeExact(batch);
            int[] slotDraws = (int[]) modelSlotDraws.invokeExact(batch);
            if (state == null || runCount < 0 || commands.position() % COMMAND_INTS != 0)
                throw new IllegalStateException("Invalid ModelBatches state");
            int instPos = instances.position(), instLim = instances.limit();
            int cmdPos = commands.position(), cmdLim = commands.limit();
            int original = direct ? 0 : GL11.glGetInteger(GL_DRAW_INDIRECT_BUFFER_BINDING);
            int vao = direct ? 0 : GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
            int copy = direct ? 0 : GL11.glGetInteger(GL_COPY_WRITE_BUFFER);
            instances.flip();
            commands.flip();
            try {
                if (instPos > instanceCapacity) beginAllocation();
                if (modelInstanceVbo == 0) modelInstanceVbo = newBuffer();
                // Match FrameStream.put's scratch target; leave GL_ARRAY_BUFFER untouched.
                try {
                    GL15.glBindBuffer(GL_COPY_WRITE_BUFFER, modelInstanceVbo);
                    upload(GL_COPY_WRITE_BUFFER, 0, instances, 0, instPos, direct ? DIRECT : DEDICATED);
                } finally {
                    GL15.glBindBuffer(GL_COPY_WRITE_BUFFER, copy);
                }
                long commandBase = 0;
                if (direct) GL15.glBindBuffer(GL_DRAW_INDIRECT_BUFFER, 0);
                else commandBase = bindCommands(commands, 0, cmdPos / COMMAND_INTS);
                if (Capture.captureArmed) {
                    var frame = Capture.active();
                    if (frame != null && frame.vehicles.issuing) {
                        probe = frame.vehicles;
                        probe.modelBuffers(modelInstanceVbo, direct ? 0 : indirectVbo, commandBase);
                    }
                }
                for (int r = 0; r < runCount; r++) {
                    int base = r * 5;
                    int first = runs[base], count = runs[base + 1], draw = runs[base + 2];
                    int slotStart = runs[base + 3], slotCount = runs[base + 4];
                    Object layout = heldLayout.invokeExact(held[draw]);
                    GL30.glBindVertexArray((int) layoutVao.invokeExact(layout));
                    int previous = direct ? 0 : GL30.glGetIntegeri(GL43.GL_VERTEX_BINDING_BUFFER, 6);
                    long offset = direct ? 0 : GL32.glGetInteger64i(GL43.GL_VERTEX_BINDING_OFFSET, 6);
                    int stride = direct ? 4 : GL30.glGetIntegeri(GL43.GL_VERTEX_BINDING_STRIDE, 6);
                    try {
                        GL43.glBindVertexBuffer(6, modelInstanceVbo, 0L, 4);
                        stateSet.invokeExact(state, draw);
                        for (int s = 0; s < slotCount; s++) stateTexture.invokeExact(state, s, slotDraws[slotStart + s]);
                        if (direct) {
                            for (int k = 0; k < count; k++) issued += drawElements(commands, (first + k) * COMMAND_INTS, GL_TRIANGLES);
                        } else if (count > 0) {
                            GL43.glMultiDrawElementsIndirect(GL_TRIANGLES, GL_UNSIGNED_INT, runOffset(commandBase, commands, first, count),
                                    count, COMMAND_STRIDE_BYTES);
                            DEDICATED.submissions++;
                            issued += count;
                        }
                    } finally {
                        // Binding 6 belongs to this VAO, even after glBindVertexArray(0).
                        GL43.glBindVertexBuffer(6, previous, offset, stride);
                    }
                    DrawCounts.draw(3);
                }
            } catch (Throwable t) {
                if (issued == 0) {
                    instances.limit(instLim).position(instPos);
                    commands.limit(cmdLim).position(cmdPos);
                    if (probe != null) probe.modelBuffers(0, 0, 0);
                }
                throw t;
            } finally {
                try { GL30.glBindVertexArray(vao); }
                finally { GL15.glBindBuffer(GL_DRAW_INDIRECT_BUFFER, original); }
            }
            return completed(selection, MODELS, issued);
        } catch (Throwable t) {
            return failed(selection, MODELS, issued, t);
        }
    }

    private static void ensurePackDraws() throws ReflectiveOperationException {
        if (frameStreamBuffer != null) return;
        Class<?> pd = Class.forName("viewpoint.render.PackDraws");
        Class<?> bucket = Class.forName("viewpoint.render.PackDraws$Bucket");
        Class<?> mesh = Class.forName("viewpoint.render.MeshArena");
        Class<?> filter = Class.forName("viewpoint.render.TextureFilter");
        packBucketCount = getter(pd, "bucketCount", int.class);
        packBuckets = getter(pd, "buckets", List.class);
        packUpload = getter(pd, "upload", IntBuffer.class);
        bucketMeshPage = getter(bucket, "meshPage", int.class);
        bucketArtPage = getter(bucket, "artPage", int.class);
        bucketCount = getter(bucket, "count", int.class);
        bucketCommands = getter(bucket, "commands", int[].class);
        meshBindForModels = method(mesh, "bindForModels", int.class, int.class);
        meshUnbindForModels = method(mesh, "unbindForModels", int.class, int.class);
        packModelsTable = method(Class.forName("viewpoint.render.PackModels"), "table");
        packArenaBind = method(Class.forName("viewpoint.render.PackArena"), "bind", int.class, int.class, long.class);
        packArtTexture = method(Class.forName("viewpoint.render.PackArt"), "texture", int.class);
        textureFilterModels = declaredField(filter, "MODELS").get(null);
        textureFilterSprites = declaredField(filter, "SPRITES").get(null);
        textureFilterGet = method(filter, "get");
        textureFilterSampler = method(filter, "sampler", int.class);
        textureFilterApply = method(filter, "apply", GlProgram.class);
        frameStreamBuffer = method(Class.forName("viewpoint.render.FrameStream"), "buffer");
    }

    private static void unbindPackDraws(GlProgram program, boolean hasFilter, int vao) throws Throwable {
        try {
            try { GL30.glBindVertexArray(vao); }
            finally { GL33.glBindSampler(0, 0); }
        } finally {
            try {
                try { GL11.glBindTexture(GL_TEXTURE_2D, Meshes.offlineAtlas); }
                finally { bindPackTable(0); }
            } finally {
                try { meshUnbindForModels.invokeExact(89, 48); }
                finally {
                    try { program.setInt("uModels", 0); }
                    finally { if (hasFilter) textureFilterApply.invokeExact(textureFilterSprites, program); }
                }
            }
        }
    }

    private static void bindPackTable(int table) {
        try {
            GL13.glActiveTexture(GL_TEXTURE0 + 88);
            GL11.glBindTexture(GL_TEXTURE_BUFFER, table);
        } finally { GL13.glActiveTexture(GL_TEXTURE0); }
    }

    public static boolean packDrawsMultiDraw(GlProgram program, int runBuf, long runOffset, long cmdOffset) {
        var selection = activeMode(PACKS);
        if (selection == null) return false;
        int issued = 0;
        boolean direct = selection.mode.equals("direct");
        try {
            ensurePackDraws();
            int bucketsUsed = (int) packBucketCount.invokeExact();
            List<?> buckets = (List<?>) packBuckets.invokeExact();
            if (bucketsUsed < 0 || bucketsUsed > buckets.size()) throw new IllegalStateException("Invalid PackDraws buckets");
            boolean hasFilter = program.has("uSpriteFilter");
            int original = direct ? (int) frameStreamBuffer.invokeExact() : GL11.glGetInteger(GL_DRAW_INDIRECT_BUFFER_BINDING);
            int vao = direct ? 0 : GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
            boolean setup = false, complete = false;
            try {
                long commandBase = 0;
                IntBuffer commands = null;
                if (direct) GL15.glBindBuffer(GL_DRAW_INDIRECT_BUFFER, 0);
                else {
                    // issue() has already packed every bucket into this flipped, contiguous buffer.
                    commands = (IntBuffer) packUpload.invokeExact();
                    commandBase = bindCommands(commands, 0, commands.limit() / COMMAND_INTS);
                }
                setup = true;
                program.setInt("uModels", 1);
                if (hasFilter) program.setInt("uSpriteFilter", (int) textureFilterGet.invokeExact(textureFilterModels));
                program.sampler("uPackTable", 88);
                program.sampler("uMeshRecords", 89);
                program.sampler("uPlantSlots", 48);
                meshBindForModels.invokeExact(89, 48);
                bindPackTable((int) packModelsTable.invokeExact());
                int mode = Gl.triangles();
                int first = 0;
                for (int i = 0; i < bucketsUsed; i++) {
                    Object bucket = buckets.get(i);
                    int count = (int) bucketCount.invokeExact(bucket);
                    packArenaBind.invokeExact((int) bucketMeshPage.invokeExact(bucket), runBuf, runOffset);
                    int tex = (int) packArtTexture.invokeExact((int) bucketArtPage.invokeExact(bucket));
                    GL11.glBindTexture(GL_TEXTURE_2D, tex);
                    Texture.lastTextureID = -1;
                    GL33.glBindSampler(0, (int) textureFilterSampler.invokeExact(textureFilterModels, tex));
                    if (direct) {
                        int[] cmds = (int[]) bucketCommands.invokeExact(bucket);
                        for (int k = 0; k < count; k++) {
                            int ci = k * COMMAND_INTS;
                            if (cmds[ci] <= 0 || cmds[ci + 1] <= 0) continue;
                            GL42.glDrawElementsInstancedBaseVertexBaseInstance(mode, cmds[ci], GL_UNSIGNED_INT,
                                    indexByteOffset(cmds[ci + 2]), cmds[ci + 1], cmds[ci + 3], cmds[ci + 4]);
                            issued++;
                        }
                    } else if (count > 0) {
                        GL43.glMultiDrawElementsIndirect(mode, GL_UNSIGNED_INT, runOffset(commandBase, commands, first, count), count, COMMAND_STRIDE_BYTES);
                        DEDICATED.submissions++;
                        first += count;
                        issued += count;
                    }
                    DrawCounts.draw(4);
                    Profile.meshDraws += count;
                }
                complete = true;
            } finally {
                try {
                    if (setup) unbindPackDraws(program, hasFilter, vao);
                } finally {
                    GL15.glBindBuffer(GL_DRAW_INDIRECT_BUFFER, direct && (complete || issued > 0) ? 0 : original);
                }
            }
            return completed(selection, PACKS, issued);
        } catch (Throwable t) {
            return failed(selection, PACKS, issued, t);
        }
    }

    private static void ensureShellArena() throws ReflectiveOperationException {
        if (meshesBindFloorArray != null) return;
        Class<?> sa = Class.forName("viewpoint.render.ShellArena");
        Class<?> list = Class.forName("viewpoint.render.ShellArena$IntList");
        Class<?> page = Class.forName("viewpoint.render.ShellArena$Page");
        Class<?> groups = Class.forName("viewpoint.render.AtlasGroups");
        shellRecordBytes = getter(sa, "recordBytes", long.class);
        shellInstanceBuffer = getter(sa, "instanceBuffer", int.class);
        shellInstancesAt = getter(sa, "instancesAt", long.class);
        shellCommands = getter(sa, "commands", IntBuffer.class);
        shellPages = getter(sa, "pages", Object[].class);
        shellSpans = getter(sa, "spans", Object.class);
        shellKeys = getter(sa, "keys", List.class);
        shellAtlasUnit = getter(sa, "atlasUnit", int.class);
        shellAtlasesBound = getter(sa, "atlasesBound", int.class);
        setAtlasesBound = MethodHandles.lookup().unreflectSetter(declaredField(sa, "atlasesBound"));
        intListA = getter(list, "a", int[].class);
        intListN = getter(list, "n", int.class);
        shellPageVao = getter(page, "vao", int.class);
        shellPageArrays = getter(page, "arrays", IdentityHashMap.class);
        shellBindRecords = method(sa, "bindRecords", long.class);
        atlasGroupsBind = method(groups, "bind", int.class, List.class, int.class, int.class, int.class);
        atlasGroupsRelease = method(groups, "release", int.class, int.class);
        meshesBindFloorArray = method(Class.forName("viewpoint.render.Meshes"), "bindFloorArray", int.class);
    }

    public static boolean shellArenaIssue() {
        var selection = activeMode(SHELLS);
        if (selection == null) return false;
        int issued = 0;
        boolean direct = selection.mode.equals("direct");
        try {
            ensureShellArena();
            IntBuffer commands = (IntBuffer) shellCommands.invokeExact();
            Object[] pages = (Object[]) shellPages.invokeExact();
            Object spans = shellSpans.invokeExact();
            int[] data = (int[]) intListA.invokeExact(spans);
            int length = (int) intListN.invokeExact(spans);
            List<?> keys = (List<?>) shellKeys.invokeExact();
            int instanceBuffer = (int) shellInstanceBuffer.invokeExact();
            long instancesAt = (long) shellInstancesAt.invokeExact();
            int atlasUnit = (int) shellAtlasUnit.invokeExact();
            int bound = (int) shellAtlasesBound.invokeExact();
            int original = direct ? 0 : GL11.glGetInteger(GL_DRAW_INDIRECT_BUFFER_BINDING);
            int vao = direct ? 0 : GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
            try {
                long commandBase = 0;
                if (direct) GL15.glBindBuffer(GL_DRAW_INDIRECT_BUFFER, 0);
                else commandBase = bindCommands(commands, 0, commands.limit() / COMMAND_INTS);
                shellBindRecords.invokeExact((long) shellRecordBytes.invokeExact());
                DrawCounts.pass(1);
                for (int i = 0; i < length; i += 5) {
                    Object page = pages[data[i]];
                    int keyStart = data[i + 1], keyCount = data[i + 2];
                    int first = data[i + 3], count = data[i + 4];
                    GL30.glBindVertexArray((int) shellPageVao.invokeExact(page));
                    int previous = direct ? 0 : GL30.glGetIntegeri(GL43.GL_VERTEX_BINDING_BUFFER, 6);
                    long offset = direct ? 0 : GL32.glGetInteger64i(GL43.GL_VERTEX_BINDING_OFFSET, 6);
                    int stride = direct ? 4 : GL30.glGetIntegeri(GL43.GL_VERTEX_BINDING_STRIDE, 6);
                    try {
                        GL43.glBindVertexBuffer(6, instanceBuffer, instancesAt, 4);
                        Object key = keys.get(keyStart);
                        if (key instanceof TextureID) {
                            bound = Math.max(bound, keyCount);
                            setAtlasesBound.invokeExact(bound);
                            atlasGroupsBind.invokeExact(atlasUnit, keys, keyStart, keyCount, 1);
                        } else {
                            IdentityHashMap<?, ?> arrays = (IdentityHashMap<?, ?>) shellPageArrays.invokeExact(page);
                            meshesBindFloorArray.invokeExact(((Integer) arrays.get(key)).intValue());
                        }
                        if (direct) {
                            for (int k = 0; k < count; k++) issued += drawElements(commands, (first + k) * COMMAND_INTS, GL_TRIANGLES);
                        } else if (count > 0) {
                            GL43.glMultiDrawElementsIndirect(GL_TRIANGLES, GL_UNSIGNED_INT, runOffset(commandBase, commands, first, count),
                                    count, COMMAND_STRIDE_BYTES);
                            DEDICATED.submissions++;
                            issued += count;
                        }
                    } finally {
                        if (!direct) GL43.glBindVertexBuffer(6, previous, offset, stride);
                    }
                    DrawCounts.draw(1);
                }
            } finally {
                try {
                    try { meshesBindFloorArray.invokeExact(0); }
                    finally {
                        try { atlasGroupsRelease.invokeExact(atlasUnit, bound); }
                        finally { setAtlasesBound.invokeExact(0); }
                    }
                } finally {
                    try { shellBindRecords.invokeExact(0L); }
                    finally {
                        try { GL30.glBindVertexArray(vao); }
                        finally { GL15.glBindBuffer(GL_DRAW_INDIRECT_BUFFER, original); }
                    }
                }
            }
            return completed(selection, SHELLS, issued);
        } catch (Throwable t) {
            return failed(selection, SHELLS, issued, t);
        }
    }
}
