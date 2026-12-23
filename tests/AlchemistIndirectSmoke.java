package viewpoint_arc017;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Properties;
import javax.tools.ToolProvider;

/** Self-contained smoke test for AlchemistIndirect and all 5 Patch_Alchemist* hooks. */
public final class AlchemistIndirectSmoke {
    private static final int GL_COPY_WRITE_BUFFER = 36663;
    private static final int GL_DRAW_INDIRECT_BUFFER = 36671;
    private static final int GL_STREAM_DRAW = 35040;
    private static final int GL_COMMAND_BARRIER_BIT = 0x40;

    private static final class ChildFirstLoader extends URLClassLoader {
        ChildFirstLoader(URL[] urls) {
            super(urls, ClassLoader.getPlatformClassLoader());
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (name.startsWith("java.") || name.startsWith("javax.")
                    || name.startsWith("jdk.") || name.startsWith("sun.")) {
                return super.loadClass(name, resolve);
            }
            synchronized (getClassLoadingLock(name)) {
                Class<?> loaded = findLoadedClass(name);
                if (loaded == null) {
                    try {
                        loaded = findClass(name);
                    } catch (ClassNotFoundException missing) {
                        loaded = super.loadClass(name, false);
                    }
                }
                if (resolve) resolveClass(loaded);
                return loaded;
            }
        }
    }

    private static Path write(Path root, String relative, String content) throws IOException {
        Path file = root.resolve(relative);
        Files.createDirectories(file.getParent());
        return Files.writeString(file, content);
    }

    private static Path compileDoubles(Path dir) throws IOException {
        Path src = Files.createDirectory(dir.resolve("src"));
        Path out = Files.createDirectory(dir.resolve("classes"));
        List<Path> files = List.of(
                write(src, "org/lwjgl/BufferUtils.java", """
                        package org.lwjgl;
                        import java.nio.ByteBuffer;
                        import java.nio.ByteOrder;
                        import java.nio.IntBuffer;
                        public final class BufferUtils {
                            public static IntBuffer createIntBuffer(int size) {
                                return ByteBuffer.allocateDirect(size * 4)
                                        .order(ByteOrder.nativeOrder()).asIntBuffer();
                            }
                        }
                        """),
                write(src, "org/lwjgl/opengl/GLRec.java", """
                        package org.lwjgl.opengl;
                        import java.util.ArrayList;
                        import java.util.List;
                        public final class GLRec {
                            public static final List<String> events = new ArrayList<>();
                            public static boolean record = true;
                            public static final int[] binding6 = new int[64];
                            public static int copyWrite;
                            public static int boundIndirect, boundVao;
                            public static int wait = 0x911A, nextFence, slot;
                            public static boolean noFence;
                            public static long slotBytes, start, end;
                            public static final long[] inFlight = new long[3];
                            public static final java.util.Map<Long,Integer> fences = new java.util.HashMap<>();
                            static void mdi(long offset, int count, int stride) {
                                if (stride != 20 || offset % 20 != 0 || offset < start || offset + count * 20L > end)
                                    throw new AssertionError("MDI outside last upload: " + offset + " in " + start + ".." + end);
                            }
                            public static int nextBufferId = 100;
                            public static boolean failBufferData;
                            public static int failBufferDataTarget = -1;
                            public static boolean failAllocation, failAtlasBind, failFloorReset;
                            public static int error, errorChecks;
                            public static boolean failDirectDraw, failSamplerReset, failCopyBind, failVertexBind;
                            public static int[] lastUploadedInts = new int[0];
                            public static void reset() {
                                events.clear();
                                boundIndirect = boundVao = copyWrite = 0;
                                failBufferData = false;
                                failBufferDataTarget = -1;
                                failAllocation = failAtlasBind = failFloorReset = false;
                                error = errorChecks = 0;
                                failDirectDraw = failSamplerReset = failCopyBind = failVertexBind = false;
                                lastUploadedInts = new int[0];
                            }
                        }
                        """),
                write(src, "org/lwjgl/opengl/GL11.java", """
                        package org.lwjgl.opengl;
                        public final class GL11 {
                            public static int glGetInteger(int key) {
                                if (GLRec.record) GLRec.events.add("get:" + key);
                                return switch (key) {
                                    case 0x8F43 -> GLRec.boundIndirect;
                                    case 0x85B5 -> GLRec.boundVao;
                                    case 0x8F37 -> GLRec.copyWrite;
                                    default -> throw new AssertionError(key);
                                };
                            }
                            public static int glGetError() {
                                GLRec.errorChecks++;
                                if (GLRec.record) GLRec.events.add("getError");
                                int error = GLRec.error;
                                GLRec.error = 0;
                                return error;
                            }
                            public static void glBindTexture(int target, int texture) {
                                if (GLRec.record) GLRec.events.add("bindTex:" + target + ":" + texture);
                            }
                        }
                        """),
                write(src, "org/lwjgl/opengl/GL13.java", """
                        package org.lwjgl.opengl;
                        public final class GL13 {
                            public static void glActiveTexture(int unit) {
                                if (GLRec.record) GLRec.events.add("activeTex:" + unit);
                            }
                        }
                        """),
                write(src, "org/lwjgl/opengl/GL15.java", """
                        package org.lwjgl.opengl;
                        import java.nio.IntBuffer;
                        public final class GL15 {
                            public static int glGenBuffers() {
                                int id = GLRec.nextBufferId++;
                                GLRec.events.add("genBuf:" + id);
                                return id;
                            }
                            public static void glBindBuffer(int target, int buffer) {
                                if (target == 36671) GLRec.boundIndirect = buffer;
                                if (target == 36663) GLRec.copyWrite = buffer;
                                if (target == 36663 && buffer != 0 && GLRec.failCopyBind) throw new IllegalStateException("copy bind");
                                if (GLRec.record) GLRec.events.add("bindBuf:" + target + ":" + buffer);
                            }
                            public static void glBufferData(int target, IntBuffer data, int usage) {
                                if (GLRec.record) GLRec.events.add("bufData:" + target + ":" + data.remaining() + ":" + usage);
                                if (GLRec.failAllocation) { GLRec.error = 0x0505; return; }
                                upload(target, data);
                            }
                            public static void glBufferData(int target, long size, int usage) {
                                if (target != 36671 || usage != 35040 || size <= 0 || size % 60 != 0) throw new AssertionError();
                                if (GLRec.record) GLRec.events.add("store:" + size);
                                if (GLRec.failAllocation) { GLRec.error = 0x0505; return; }
                                GLRec.slotBytes = size / 3;
                                java.util.Arrays.fill(GLRec.inFlight, 0L);
                            }
                            public static void glBufferSubData(int target, long offset, IntBuffer data) {
                                if (GLRec.record) GLRec.events.add("bufSubData:" + target + ":" + data.remaining() + ":" + offset);
                                upload(target, data);
                                if (target == 36671 && GLRec.record) {
                                    int slot = (int) (offset / GLRec.slotBytes);
                                    long end = offset + data.remaining() * 4L;
                                    if (offset % 20 != 0 || data.remaining() % 5 != 0 || offset < GLRec.inFlight[slot]
                                            || end > (slot + 1) * GLRec.slotBytes) throw new AssertionError("overlap at " + offset);
                                    GLRec.slot = slot;
                                    GLRec.start = offset;
                                    GLRec.end = GLRec.inFlight[slot] = end;
                                }
                            }
                            private static void upload(int target, IntBuffer data) {
                                if (GLRec.failBufferData && (GLRec.failBufferDataTarget < 0 || GLRec.failBufferDataTarget == target)) {
                                    throw new IllegalStateException("simulated buffer upload failure");
                                }
                                if (!GLRec.record) return;
                                int rem = data.remaining();
                                int[] copy = new int[rem];
                                int pos = data.position();
                                for (int i = 0; i < rem; i++) copy[i] = data.get(pos + i);
                                GLRec.lastUploadedInts = copy;
                            }
                        }
                        """),
                write(src, "org/lwjgl/opengl/GL30.java", """
                        package org.lwjgl.opengl;
                        public final class GL30 {
                            public static int glGetIntegeri(int key, int index) {
                                if (index != 6) throw new AssertionError();
                                return switch (key) {
                                    case 0x8F4F -> GLRec.binding6[GLRec.boundVao];
                                    case 0x82D8 -> 16;
                                    default -> throw new AssertionError(key);
                                };
                            }
                            public static void glBindVertexArray(int vao) {
                                GLRec.boundVao = vao;
                                if (GLRec.record) GLRec.events.add("bindVao:" + vao);
                            }
                        }
                        """),
                write(src, "org/lwjgl/opengl/GL32.java", """
                        package org.lwjgl.opengl;
                        public final class GL32 {
                            public static long glGetInteger64i(int key, int index) {
                                if (key != 0x82D7 || index != 6) throw new AssertionError();
                                return 4294967328L;
                            }
                            public static long glFenceSync(int condition, int flags) {
                                if (condition != 0x9117 || flags != 0) throw new AssertionError();
                                if (GLRec.noFence) return 0;
                                long fence = ++GLRec.nextFence;
                                if (GLRec.record) GLRec.fences.put(fence,GLRec.slot);
                                return fence;
                            }
                            public static int glClientWaitSync(long fence, int flags, long ns) {
                                if (flags != 0 || ns != 0) throw new AssertionError("blocking wait");
                                if (GLRec.record && (GLRec.wait == 0x911A || GLRec.wait == 0x911C))
                                    GLRec.inFlight[GLRec.fences.get(fence)] = 0;
                                return GLRec.wait;
                            }
                            public static void glDeleteSync(long fence) {
                                if (GLRec.record && GLRec.fences.remove(fence) == null) throw new AssertionError("double delete");
                            }
                        }
                        """),
                write(src, "org/lwjgl/opengl/GL33.java", """
                        package org.lwjgl.opengl;
                        public final class GL33 {
                            public static void glBindSampler(int unit, int sampler) {
                                if (GLRec.record) GLRec.events.add("bindSampler:" + unit + ":" + sampler);
                                if (sampler == 0 && GLRec.failSamplerReset) throw new IllegalStateException("sampler reset");
                            }
                        }
                        """),
                write(src, "org/lwjgl/opengl/GL42.java", """
                        package org.lwjgl.opengl;
                        public final class GL42 {
                            public static void glMemoryBarrier(int barriers) {
                                if (GLRec.record) GLRec.events.add("barrier:" + barriers);
                            }
                            public static void glDrawElementsInstancedBaseVertexBaseInstance(
                                    int mode, int count, int type, long indices,
                                    int instancecount, int basevertex, int baseinstance) {
                                if (GLRec.failDirectDraw) {
                                    throw new IllegalStateException("simulated direct draw failure");
                                }
                                if (GLRec.record) GLRec.events.add("drawElem:" + mode + ":" + count + ":" + type + ":" + indices
                                        + ":" + instancecount + ":" + basevertex + ":" + baseinstance);
                            }
                            public static void glDrawArraysInstancedBaseInstance(
                                    int mode, int first, int count, int instancecount, int baseinstance) {
                                if (GLRec.failDirectDraw) {
                                    throw new IllegalStateException("simulated arrays draw failure");
                                }
                                if (GLRec.record) GLRec.events.add("drawArr:" + mode + ":" + first + ":" + count
                                        + ":" + instancecount + ":" + baseinstance);
                            }
                        }
                        """),
                write(src, "org/lwjgl/opengl/GL43.java", """
                        package org.lwjgl.opengl;
                        public final class GL43 {
                            public static void glBindVertexBuffer(int binding, int buffer, long offset, int stride) {
                                if (binding == 6) GLRec.binding6[GLRec.boundVao] = buffer;
                                if (binding == 6 && buffer != 0 && GLRec.failVertexBind) throw new IllegalStateException("vertex bind");
                                if (GLRec.record) GLRec.events.add("bindVB:" + binding + ":" + buffer + ":" + offset + ":" + stride);
                            }
                            public static void glMultiDrawElementsIndirect(
                                    int mode, int type, long indirect, int drawcount, int stride) {
                                if (GLRec.record) GLRec.mdi(indirect, drawcount, stride);
                                if (GLRec.record) GLRec.events.add("mdiElem:" + mode + ":" + type + ":" + indirect + ":" + drawcount + ":" + stride);
                            }
                            public static void glMultiDrawArraysIndirect(
                                    int mode, long indirect, int drawcount, int stride) {
                                if (GLRec.record) GLRec.mdi(indirect, drawcount, stride);
                                if (GLRec.record) GLRec.events.add("mdiArr:" + mode + ":" + indirect + ":" + drawcount + ":" + stride);
                            }
                        }
                        """),
                write(src, "org/lwjgl/opengl/GLCapabilities.java", """
                        package org.lwjgl.opengl;
                        public class GLCapabilities { public boolean OpenGL43 = true; }
                        """),
                write(src, "org/lwjgl/opengl/GL.java", """
                        package org.lwjgl.opengl;
                        public class GL { public static GLCapabilities getCapabilities() { return new GLCapabilities(); } }
                        """),
                write(src, "org/lwjgl/glfw/GLFW.java", """
                        package org.lwjgl.glfw;
                        public class GLFW { public static long glfwGetCurrentContext() { return 1L; } }
                        """),
                write(src, "zombie/core/textures/Texture.java", """
                        package zombie.core.textures;
                        public class Texture { public static int lastTextureID = 999; }
                        """),
                write(src, "zombie/core/textures/TextureID.java", """
                        package zombie.core.textures;
                        public class TextureID { public final String id; public TextureID(String id) { this.id = id; } }
                        """),
                write(src, "viewpoint/platform/Gl.java", """
                        package viewpoint.platform;
                        public final class Gl { public static int triangles() { return 4; } }
                        """),
                write(src, "viewpoint/platform/DrawCounts.java", """
                        package viewpoint.platform;
                        import java.util.ArrayList;
                        import java.util.List;
                        public final class DrawCounts {
                            public static final List<Integer> draws = new ArrayList<>();
                            public static final List<Integer> passes = new ArrayList<>();
                            public static void draw(int bucket) { if (org.lwjgl.opengl.GLRec.record) draws.add(bucket); }
                            public static void pass(int bucket) { if (org.lwjgl.opengl.GLRec.record) passes.add(bucket); }
                            public static void reset() { draws.clear(); passes.clear(); }
                        }
                        """),
                write(src, "viewpoint/platform/Profile.java", """
                        package viewpoint.platform;
                        public final class Profile { public static int meshDraws, draws; }
                        """),
                write(src, "viewpoint/platform/GlProgram.java", """
                        package viewpoint.platform;
                        import java.util.ArrayList;
                        import java.util.List;
                        public final class GlProgram {
                            public boolean hasSpriteFilter = true;
                            public final List<String> calls = new ArrayList<>();
                            public boolean has(String name) { return "uSpriteFilter".equals(name) && hasSpriteFilter; }
                            public void setInt(String name, int val) { if (org.lwjgl.opengl.GLRec.record) calls.add("setInt:" + name + ":" + val); }
                            public void sampler(String name, int unit) { if (org.lwjgl.opengl.GLRec.record) calls.add("sampler:" + name + ":" + unit); }
                        }
                        """),
                write(src, "viewpoint/render/FrameStream.java", """
                        package viewpoint.render;
                        public final class FrameStream {
                            public static int bufferId = 55;
                            public static int buffer() { return bufferId; }
                        }
                        """),
                write(src, "viewpoint/render/MeshArena.java", """
                        package viewpoint.render;
                        import java.nio.IntBuffer;
                        import java.util.ArrayList;
                        import java.util.List;
                        public final class MeshArena {
                            public static IntBuffer commands;
                            public static int commandBuffer = 77;
                            public static final List<String> events = new ArrayList<>();
                            static void bindForModels(int r, int s) { if (org.lwjgl.opengl.GLRec.record) events.add("bindModels:" + r + ":" + s); }
                            static void unbindForModels(int r, int s) { if (org.lwjgl.opengl.GLRec.record) events.add("unbindModels:" + r + ":" + s); }
                        }
                        """),
                write(src, "viewpoint/render/ModelMeshes.java", """
                        package viewpoint.render;
                        public final class ModelMeshes {
                            public static final class Layout {
                                public int vao;
                                public Layout(int vao) { this.vao = vao; }
                            }
                            public static final class Held {
                                public Layout layout;
                                public Held(Layout layout) { this.layout = layout; }
                            }
                        }
                        """),
                write(src, "viewpoint/render/ModelBatches.java", """
                        package viewpoint.render;
                        import java.nio.IntBuffer;
                        import java.util.ArrayList;
                        import java.util.List;
                        public final class ModelBatches {
                            public interface State {
                                void set(int draw);
                                default void texture(int slot, int draw) {}
                            }
                            public static final class RecordingState implements State {
                                public final List<String> calls = new ArrayList<>();
                                public Runnable onSet;
                                public void set(int draw) { calls.add("set:" + draw); if (onSet != null) onSet.run(); }
                                public void texture(int slot, int draw) { calls.add("tex:" + slot + ":" + draw); }
                            }
                            public IntBuffer instances;
                            public IntBuffer commands;
                            public int[] runs;
                            public int runCount;
                            public ModelMeshes.Held[] held;
                            public int[] slotDraws;
                        }
                        """),
                write(src, "viewpoint/render/PackDraws.java", """
                        package viewpoint.render;
                        import java.util.ArrayList;
                        public final class PackDraws {
                            public static final class Bucket {
                                public int meshPage;
                                public int artPage;
                                public int count;
                                public int[] commands;
                                public Bucket(int meshPage, int artPage, int count, int[] commands) {
                                    this.meshPage = meshPage;
                                    this.artPage = artPage;
                                    this.count = count;
                                    this.commands = commands;
                                }
                            }
                            public static int bucketCount;
                            public static java.nio.IntBuffer upload;
                            public static ArrayList<Bucket> buckets = new ArrayList<>();
                        }
                        """),
                write(src, "viewpoint/render/PackModels.java", """
                        package viewpoint.render;
                        public final class PackModels { public static int table() { return 31; } }
                        """),
                write(src, "viewpoint/render/PackArena.java", """
                        package viewpoint.render;
                        import java.util.ArrayList;
                        import java.util.List;
                        public final class PackArena {
                            public static final List<String> calls = new ArrayList<>();
                            static void bind(int meshPage, int runBuf, long runOffset) {
                                org.lwjgl.opengl.GL30.glBindVertexArray(17);
                                if (org.lwjgl.opengl.GLRec.record) calls.add("bind:" + meshPage + ":" + runBuf + ":" + runOffset);
                            }
                        }
                        """),
                write(src, "viewpoint/render/PackArt.java", """
                        package viewpoint.render;
                        public final class PackArt { static int texture(int page) { return 400 + page; } }
                        """),
                write(src, "viewpoint/render/TextureFilter.java", """
                        package viewpoint.render;
                        import java.util.ArrayList;
                        import java.util.List;
                        import viewpoint.platform.GlProgram;
                        public final class TextureFilter {
                            public static final TextureFilter MODELS = new TextureFilter("MODELS", 7);
                            public static final TextureFilter SPRITES = new TextureFilter("SPRITES", 3);
                            public static final List<String> calls = new ArrayList<>();
                            private final String name;
                            private final int mode;
                            private TextureFilter(String name, int mode) { this.name = name; this.mode = mode; }
                            int get() { if (org.lwjgl.opengl.GLRec.record) calls.add("get:" + name); return mode; }
                            int sampler(int tex) { if (org.lwjgl.opengl.GLRec.record) calls.add("sampler:" + name + ":" + tex); return 900 + tex; }
                            void apply(GlProgram program) { if (org.lwjgl.opengl.GLRec.record) calls.add("apply:" + name); }
                        }
                        """),
                write(src, "viewpoint/render/Meshes.java", """
                        package viewpoint.render;
                        import java.util.ArrayList;
                        import java.util.List;
                        public final class Meshes {
                            public static int offlineAtlas = 888;
                            public static final List<Integer> floorCalls = new ArrayList<>();
                            static void bindFloorArray(int id) {
                                if (org.lwjgl.opengl.GLRec.record) floorCalls.add(id);
                                if (id == 0 && org.lwjgl.opengl.GLRec.failFloorReset) throw new IllegalStateException("floor reset");
                            }
                        }
                        """),
                write(src, "viewpoint/render/AtlasGroups.java", """
                        package viewpoint.render;
                        import java.util.ArrayList;
                        import java.util.List;
                        public final class AtlasGroups {
                            public static final List<String> calls = new ArrayList<>();
                            static void bind(int unit, List<Object> keys, int start, int count, int stride) {
                                if (org.lwjgl.opengl.GLRec.record) calls.add("bind:" + unit + ":" + start + ":" + count + ":" + stride);
                                if (org.lwjgl.opengl.GLRec.failAtlasBind) throw new IllegalStateException("partial atlas bind");
                            }
                            static void release(int unit, int count) {
                                if (org.lwjgl.opengl.GLRec.record) calls.add("release:" + unit + ":" + count);
                            }
                        }
                        """),
                write(src, "viewpoint/render/ShellArena.java", """
                        package viewpoint.render;
                        import java.nio.IntBuffer;
                        import java.util.ArrayList;
                        import java.util.IdentityHashMap;
                        import java.util.List;
                        public final class ShellArena {
                            public static final class IntList {
                                public int[] a;
                                public int n;
                                public IntList(int[] a, int n) { this.a = a; this.n = n; }
                            }
                            public static final class Page {
                                public final int vao;
                                public final IdentityHashMap<Object, Integer> arrays = new IdentityHashMap<>();
                                public Page(int vao) { this.vao = vao; }
                            }
                            public static long recordBytes;
                            public static int instanceBuffer;
                            public static long instancesAt;
                            public static IntBuffer commands;
                            public static Page[] pages;
                            public static IntList spans;
                            public static ArrayList<Object> keys = new ArrayList<>();
                            public static int atlasUnit;
                            public static int atlasesBound;
                            public static final List<Long> recordCalls = new ArrayList<>();
                            static void bindRecords(long bytes) { if (org.lwjgl.opengl.GLRec.record) recordCalls.add(bytes); }
                        }
                        """),
                write(src, "viewpoint/render/DrawLoop.java", """
                        package viewpoint.render;
                        import org.lwjgl.opengl.GLRec;
                        import viewpoint.platform.GlProgram;
                        import viewpoint_arc017.*;
                        public final class DrawLoop {
                            private static final GlProgram program = new GlProgram();
                            private static final ModelBatches.State state = draw -> {};
                            public static long run(Object batch, boolean replace, int loops) {
                                ModelBatches mb = (ModelBatches) batch;
                                var bean = java.lang.management.ManagementFactory.getPlatformMXBean(com.sun.management.ThreadMXBean.class);
                                long start = bean.getCurrentThreadAllocatedBytes();
                                if (start < 0) throw new AssertionError("Thread allocation accounting disabled");
                                for (int i = 0; i < loops; i++) {
                                    GLRec.boundIndirect = MeshArena.commandBuffer;
                                    if (Patch_AlchemistMeshMultiDraw.enter(0, 1) != replace || GLRec.boundIndirect != 77
                                            || Patch_AlchemistMeshMultiDrawSlots.enter(0, 1) != replace || GLRec.boundIndirect != 77)
                                        throw new AssertionError("mesh beginDraws binding");
                                    GLRec.boundIndirect = GLRec.boundVao = 0;
                                    mb.instances.clear().position(3);
                                    mb.commands.clear().position(10);
                                    if (Patch_AlchemistModelBatchesIssue.enter(mb, state) != replace || GLRec.boundIndirect != 0
                                            || GLRec.boundVao != 0 || GLRec.binding6[42] != 0 || GLRec.copyWrite != 0
                                            || (!replace && (mb.instances.position() != 3 || mb.commands.position() != 10)))
                                        throw new AssertionError("model binding 6, scratch or indirect leak");
                                    GLRec.boundIndirect = FrameStream.buffer();
                                    if (Patch_AlchemistPackDrawsMultiDraw.enter(program, 91, 16L, 0L) != replace
                                            || GLRec.boundIndirect != (replace && ArcConfig.alchemistDirectDrawActive() ? 0 : FrameStream.buffer()) || GLRec.boundVao != 0)
                                        throw new AssertionError("pack binding");
                                    GLRec.boundIndirect = 0;
                                    if (Patch_AlchemistShellArenaIssue.enter() != replace || GLRec.boundIndirect != 0
                                            || GLRec.boundVao != 0 || ShellArena.atlasesBound != 0 || ShellArena.commands.position() != 0)
                                        throw new AssertionError("shell state");
                                }
                                return bean.getCurrentThreadAllocatedBytes() - start;
                            }
                        }
                        """)
        );
        var compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) throw new AssertionError("JDK compiler unavailable");
        String[] args = new String[files.size() + 4];
        args[0] = "--release";
        args[1] = "21";
        args[2] = "-d";
        args[3] = out.toString();
        for (int i = 0; i < files.size(); i++) args[i + 4] = files.get(i).toString();
        if (compiler.run(null, null, null, args) != 0) throw new AssertionError("Failed to compile doubles");
        return out;
    }

    private static Field field(Class<?> type, String name) throws Exception {
        Field f = type.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    private static void checkAscii(String s, String label) {
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) > 0x7F) {
                throw new AssertionError(label + " contains non-ASCII char at " + i);
            }
        }
    }

    private static void verifyModeAndOffsets() {
        for (String raw : new String[]{null, "", "direct", "DIRECT", "bogus"})
            check(ArcConfig.parseIndirectMode(raw).equals("direct"), "direct fallback: " + raw);
        for (String mode : List.of("dedicated_bo", "stock")) {
            check(ArcConfig.parseIndirectMode(mode).equals(mode), mode);
            check(ArcConfig.parseIndirectMode(" " + mode.toUpperCase(java.util.Locale.ROOT) + " ").equals(mode), mode);
        }

        check(AlchemistIndirect.indexByteOffset(0) == 0L, "offset 0");
        check(AlchemistIndirect.indexByteOffset(1) == 4L, "offset 1");
        check(AlchemistIndirect.indexByteOffset(0x3FFFFFFF) == 0xFFFFFFFCL, "offset 0x3FFFFFFF");
        check(AlchemistIndirect.indexByteOffset(0x40000000) == 0x1_0000_0000L, "offset 0x40000000");
        check(AlchemistIndirect.indexByteOffset(0x40000001) == 0x1_0000_0004L, "offset 0x40000001");
        check(AlchemistIndirect.indexByteOffset(0x80000000) == 0x2_0000_0000L, "offset 0x80000000");
        check(AlchemistIndirect.indexByteOffset(-1) == 0x3_FFFF_FFFCL, "offset -1");
        System.out.println("PASS: mode parsing and unsigned indexByteOffset overflow safety verified");
    }

    private static void enableGpu(ClassLoader loader, String renderer) throws Exception {
        Class<?> status = loader.loadClass("viewpoint_arc017.ArcCompatibility$Status");
        Class<?> runtime = loader.loadClass("viewpoint_arc017.ArcCompatibility$Runtime");
        field(runtime, "current").set(null, field(status, "CANDIDATE_42_23_0172").get(null));
        Class<?> gpu = loader.loadClass("viewpoint_arc017.ArcGpu");
        Method identify = gpu.getDeclaredMethod("identify", String.class, String.class);
        identify.setAccessible(true);
        field(gpu, "adapter").set(null, identify.invoke(null, "Intel", renderer));
        field(gpu, "probed").setBoolean(null, true);
        Class<?> config = loader.loadClass("viewpoint_arc017.ArcConfig");
        field(config, "enabled").setBoolean(null, true);
        field(config, "intelOnly").setBoolean(null, true);
    }

    private static void resetRec(ClassLoader loader) throws Exception {
        loader.loadClass("org.lwjgl.opengl.GLRec").getMethod("reset").invoke(null);
        loader.loadClass("viewpoint.platform.DrawCounts").getMethod("reset").invoke(null);
        field(loader.loadClass("viewpoint.platform.Profile"), "meshDraws").setInt(null, 0);
        ((List<?>) field(loader.loadClass("viewpoint.render.MeshArena"), "events").get(null)).clear();
        ((List<?>) field(loader.loadClass("viewpoint.render.PackArena"), "calls").get(null)).clear();
        ((List<?>) field(loader.loadClass("viewpoint.render.TextureFilter"), "calls").get(null)).clear();
        ((List<?>) field(loader.loadClass("viewpoint.render.Meshes"), "floorCalls").get(null)).clear();
        ((List<?>) field(loader.loadClass("viewpoint.render.AtlasGroups"), "calls").get(null)).clear();
        ((List<?>) field(loader.loadClass("viewpoint.render.ShellArena"), "recordCalls").get(null)).clear();
        field(loader.loadClass("viewpoint.render.ShellArena"), "atlasesBound").setInt(null, 0);
        field(loader.loadClass("zombie.core.textures.Texture"), "lastTextureID").setInt(null, 999);
    }

    private static IntBuffer directBuf(int... vals) {
        IntBuffer b = java.nio.ByteBuffer.allocateDirect(Math.max(1, vals.length) * 4)
                .order(java.nio.ByteOrder.nativeOrder()).asIntBuffer();
        b.put(vals);
        b.flip();
        return b;
    }

    private static IntBuffer directWriteBuf(int capacity, int... vals) {
        IntBuffer b = java.nio.ByteBuffer.allocateDirect(capacity * 4)
                .order(java.nio.ByteOrder.nativeOrder()).asIntBuffer();
        b.put(vals);
        return b;
    }

    @SuppressWarnings("unchecked")
    private static List<String> events(ClassLoader loader) throws Exception {
        return (List<String>) field(loader.loadClass("org.lwjgl.opengl.GLRec"), "events").get(null);
    }

    @SuppressWarnings("unchecked")
    private static List<Integer> drawCounts(ClassLoader loader) throws Exception {
        return (List<Integer>) field(loader.loadClass("viewpoint.platform.DrawCounts"), "draws").get(null);
    }

    @SuppressWarnings("unchecked")
    private static List<Integer> passCounts(ClassLoader loader) throws Exception {
        return (List<Integer>) field(loader.loadClass("viewpoint.platform.DrawCounts"), "passes").get(null);
    }

    private static int meshDraws(ClassLoader loader) throws Exception {
        return field(loader.loadClass("viewpoint.platform.Profile"), "meshDraws").getInt(null);
    }

    private static int boundIndirect(ClassLoader loader) throws Exception {
        return field(loader.loadClass("org.lwjgl.opengl.GLRec"), "boundIndirect").getInt(null);
    }

    private static int boundVao(ClassLoader loader) throws Exception {
        return field(loader.loadClass("org.lwjgl.opengl.GLRec"), "boundVao").getInt(null);
    }

    private static Object newModelBatchFixture(ClassLoader loader) throws Exception {
        Class<?> mbCls = loader.loadClass("viewpoint.render.ModelBatches");
        Class<?> layoutCls = loader.loadClass("viewpoint.render.ModelMeshes$Layout");
        Class<?> heldCls = loader.loadClass("viewpoint.render.ModelMeshes$Held");
        Object mb = mbCls.getDeclaredConstructor().newInstance();
        Object layout = layoutCls.getDeclaredConstructor(int.class).newInstance(42);
        Object held = heldCls.getDeclaredConstructor(layoutCls).newInstance(layout);
        Object heldArr = java.lang.reflect.Array.newInstance(heldCls, 2);
        java.lang.reflect.Array.set(heldArr, 1, held);
        field(mbCls, "instances").set(mb, directWriteBuf(8, 10, 20, 30));
        // Cmd 0: valid with high unsigned firstIndex 0x40000001. Cmd 1: zero instanceCount (skipped in direct).
        field(mbCls, "commands").set(mb, directWriteBuf(16,
                36, 2, 0x40000001, 5, 1,
                12, 0, 0, 0, 0));
        field(mbCls, "runs").set(mb, new int[]{0, 2, 1, 0, 2});
        field(mbCls, "runCount").setInt(mb, 1);
        field(mbCls, "held").set(mb, heldArr);
        field(mbCls, "slotDraws").set(mb, new int[]{7, 9});
        return mb;
    }

    @SuppressWarnings("unchecked")
    private static void setupPackFixture(ClassLoader loader) throws Exception {
        Class<?> pdCls = loader.loadClass("viewpoint.render.PackDraws");
        Class<?> bCls = loader.loadClass("viewpoint.render.PackDraws$Bucket");
        Object b = bCls.getDeclaredConstructor(int.class, int.class, int.class, int[].class).newInstance(
                2, 5, 2, new int[]{
                        18, 3, 0x40000001, 11, 2,
                        0, 1, 4, 0, 0
                });
        ArrayList<Object> list = (ArrayList<Object>) field(pdCls, "buckets").get(null);
        list.clear();
        list.add(b);
        field(pdCls, "bucketCount").setInt(null, 1);
        field(pdCls, "upload").set(null, directBuf(18, 3, 0x40000001, 11, 2, 0, 1, 4, 0, 0));
    }

    @SuppressWarnings("unchecked")
    private static void setupShellFixture(ClassLoader loader) throws Exception {
        Class<?> saCls = loader.loadClass("viewpoint.render.ShellArena");
        Class<?> pageCls = loader.loadClass("viewpoint.render.ShellArena$Page");
        Class<?> listCls = loader.loadClass("viewpoint.render.ShellArena$IntList");
        Class<?> texIdCls = loader.loadClass("zombie.core.textures.TextureID");
        Object page = pageCls.getDeclaredConstructor(int.class).newInstance(61);
        Object texKey = texIdCls.getDeclaredConstructor(String.class).newInstance("atlas0");
        Object floorKey = "floor0";
        IdentityHashMap<Object, Integer> arrays =
                (IdentityHashMap<Object, Integer>) field(pageCls, "arrays").get(page);
        arrays.put(floorKey, 333);
        Object pages = java.lang.reflect.Array.newInstance(pageCls, 1);
        java.lang.reflect.Array.set(pages, 0, page);
        ArrayList<Object> keys = (ArrayList<Object>) field(saCls, "keys").get(null);
        keys.clear();
        keys.add(texKey);
        keys.add(texIdCls.getDeclaredConstructor(String.class).newInstance("atlas1"));
        keys.add(floorKey);
        // Span 0: page=0, keyStart=0, keyCount=2 (TextureID), firstCmd=0, cmdCnt=2.
        // Span 1: page=0, keyStart=2, keyCount=1 (floor array), firstCmd=2, cmdCnt=1.
        Object spans = listCls.getDeclaredConstructor(int[].class, int.class).newInstance(
                new int[]{0, 0, 2, 0, 2, 0, 2, 1, 2, 1}, 10);
        field(saCls, "pages").set(null, pages);
        field(saCls, "spans").set(null, spans);
        field(saCls, "recordBytes").setLong(null, 256L);
        field(saCls, "instanceBuffer").setInt(null, 88);
        field(saCls, "instancesAt").setLong(null, 64L);
        field(saCls, "atlasUnit").setInt(null, 12);
        field(saCls, "commands").set(null, directBuf(
                24, 1, 0x40000001, 4, 0,
                12, 0, 0, 0, 0,
                6, 2, 2, 1, 3));
    }

    private static void verifyNoOp(URL[] urls, String renderer, String modeProp, String forceProp, String label)
            throws Exception {
        if (modeProp == null) System.clearProperty("arcframe.alchemistIndirect");
        else System.setProperty("arcframe.alchemistIndirect", modeProp);
        System.setProperty("arcframe.forceAlchemist", forceProp);
        try (var loader = new ChildFirstLoader(urls)) {
            enableGpu(loader, renderer);
            resetRec(loader);
            Class<?> glProg = loader.loadClass("viewpoint.platform.GlProgram");
            Object prog = glProg.getDeclaredConstructor().newInstance();
            Object mb = newModelBatchFixture(loader);
            Object state = loader.loadClass("viewpoint.render.ModelBatches$RecordingState")
                    .getDeclaredConstructor().newInstance();
            Method m1 = loader.loadClass("viewpoint_arc017.Patch_AlchemistMeshMultiDraw")
                    .getMethod("enter", int.class, int.class);
            Method m2 = loader.loadClass("viewpoint_arc017.Patch_AlchemistMeshMultiDrawSlots")
                    .getMethod("enter", int.class, int.class);
            Method m3 = loader.loadClass("viewpoint_arc017.Patch_AlchemistModelBatchesIssue")
                    .getMethod("enter", Object.class, Object.class);
            Method m4 = loader.loadClass("viewpoint_arc017.Patch_AlchemistPackDrawsMultiDraw")
                    .getMethod("enter", glProg, int.class, long.class, long.class);
            Method m5 = loader.loadClass("viewpoint_arc017.Patch_AlchemistShellArenaIssue")
                    .getMethod("enter");
            check(!(boolean) m1.invoke(null, 0, 1), label + " meshMultiDraw");
            check(!(boolean) m2.invoke(null, 0, 1), label + " meshMultiDrawSlots");
            check(!(boolean) m3.invoke(null, mb, state), label + " modelBatchesIssue");
            check(!(boolean) m4.invoke(null, prog, 1, 0L, 0L), label + " packDrawsMultiDraw");
            check(!(boolean) m5.invoke(null), label + " shellArenaIssue");
            check(events(loader).isEmpty(), label + " emitted GL calls: " + events(loader));
            Class<?> ai = loader.loadClass("viewpoint_arc017.AlchemistIndirect");
            for (int i = 0; i < 5; i++) {
                check((long) ai.getMethod("siteCalls", int.class).invoke(null, i) == 0L, label + " calls site " + i);
            }
            System.out.println("PASS: " + label + " complete no-op on all 5 hooks");
        }
    }

    @SuppressWarnings("unchecked")
    private static void verifyDirectMode(URL[] urls, String renderer, String forceProp, String label) throws Exception {
        System.setProperty("arcframe.alchemistIndirect", "direct");
        System.setProperty("arcframe.forceAlchemist", forceProp);
        try (var loader = new ChildFirstLoader(urls)) {
            enableGpu(loader, renderer);
            Class<?> ai = loader.loadClass("viewpoint_arc017.AlchemistIndirect");

            // 1. MeshArena#multiDraw
            resetRec(loader);
            field(loader.loadClass("org.lwjgl.opengl.GLRec"), "boundIndirect").setInt(null, 77);
            field(loader.loadClass("viewpoint.render.MeshArena"), "commands").set(null, directBuf(
                    9, 9, 9, 9, 9,
                    6, 2, 0x40000001, 3, 4,
                    0, 2, 0, 0, 0,
                    6, 0, 0, 0, 0));
            boolean r1 = (boolean) loader.loadClass("viewpoint_arc017.Patch_AlchemistMeshMultiDraw")
                    .getMethod("enter", int.class, int.class).invoke(null, 1, 3);
            check(r1, "meshMultiDraw returned false");
            check(boundIndirect(loader) == 77, "meshMultiDraw lost beginDraws binding");
            check(events(loader).contains("drawElem:4:6:5125:4294967300:2:3:4"),
                    "meshMultiDraw missing unsigned draw: " + events(loader));
            check(events(loader).stream().filter(e -> e.startsWith("drawElem:")).count() == 1L,
                    "meshMultiDraw did not skip zero-count cmds: " + events(loader));
            check(drawCounts(loader).equals(List.of(0)) && meshDraws(loader) == 3,
                    "meshMultiDraw side effects mismatch");

            // 2. MeshArena#multiDrawSlots (20B stride = 5 ints/cmd; padding int[4] ignored)
            // Same beginDraws/endDraws scope; a stock fallback must still see the stream.
            field(loader.loadClass("viewpoint.render.MeshArena"), "commands").set(null, directBuf(
                    99, 99, 99, 99, 999,
                    18, 2, 10, 7, 12345,
                    0, 1, 5, 1, 54321));
            boolean r2 = (boolean) loader.loadClass("viewpoint_arc017.Patch_AlchemistMeshMultiDrawSlots")
                    .getMethod("enter", int.class, int.class).invoke(null, 1, 2);
            check(r2, "meshMultiDrawSlots returned false");
            check(boundIndirect(loader) == 77, "meshMultiDrawSlots lost beginDraws binding");
            check(events(loader).contains("drawArr:4:10:18:2:7"),
                    "meshMultiDrawSlots wrong args: " + events(loader));
            check(events(loader).stream().filter(e -> e.startsWith("drawArr:")).count() == 1L,
                    "meshMultiDrawSlots did not skip zero-count cmd: " + events(loader));
            check(drawCounts(loader).equals(List.of(0, 0)) && meshDraws(loader) == 5,
                    "meshMultiDrawSlots side effects mismatch");

            // 3. ModelBatches#issue
            resetRec(loader);
            Object mb = newModelBatchFixture(loader);
            Object state = loader.loadClass("viewpoint.render.ModelBatches$RecordingState")
                    .getDeclaredConstructor().newInstance();
            boolean r3 = (boolean) loader.loadClass("viewpoint_arc017.Patch_AlchemistModelBatchesIssue")
                    .getMethod("enter", Object.class, Object.class).invoke(null, mb, state);
            check(r3, "modelBatchesIssue returned false");
            List<String> ev3 = events(loader);
            check(ev3.contains("bufData:" + GL_COPY_WRITE_BUFFER + ":3:" + GL_STREAM_DRAW)
                    && ev3.stream().noneMatch(e -> e.startsWith("bindBuf:34962:")),
                    "modelBatchesIssue missing private VBO upload: " + ev3);
            check(ev3.stream().anyMatch(e -> e.startsWith("bindVB:6:100:0:4")),
                    "modelBatchesIssue missing bindVB 6: " + ev3);
            check(ev3.contains("bindVao:42") && boundVao(loader) == 0 && boundIndirect(loader) == 0,
                    "modelBatchesIssue VAO/indirect bind mismatch: " + ev3);
            check(ev3.contains("drawElem:4:36:5125:4294967300:2:5:1"),
                    "modelBatchesIssue draw mismatch: " + ev3);
            check(ev3.stream().filter(e -> e.startsWith("drawElem:")).count() == 1L,
                    "modelBatchesIssue did not skip zero-instance cmd: " + ev3);
            List<String> stCalls = (List<String>) field(state.getClass(), "calls").get(state);
            check(stCalls.equals(List.of("set:1", "tex:0:7", "tex:1:9")),
                    "modelBatchesIssue state calls mismatch: " + stCalls);
            check(drawCounts(loader).equals(List.of(3)), "modelBatchesIssue DrawCounts mismatch");

            // 4. PackDraws#multiDraw
            resetRec(loader);
            setupPackFixture(loader);
            Class<?> glProgCls = loader.loadClass("viewpoint.platform.GlProgram");
            Object prog = glProgCls.getDeclaredConstructor().newInstance();
            boolean r4 = (boolean) loader.loadClass("viewpoint_arc017.Patch_AlchemistPackDrawsMultiDraw")
                    .getMethod("enter", glProgCls, int.class, long.class, long.class)
                    .invoke(null, prog, 91, 16L, 0L);
            check(r4, "packDrawsMultiDraw returned false");
            List<String> pCalls = (List<String>) field(glProgCls, "calls").get(prog);
            check(pCalls.equals(List.of(
                    "setInt:uModels:1", "setInt:uSpriteFilter:7",
                    "sampler:uPackTable:88", "sampler:uMeshRecords:89", "sampler:uPlantSlots:48",
                    "setInt:uModels:0")), "packDraws program calls mismatch: " + pCalls);
            check(events(loader).contains("drawElem:4:18:5125:4294967300:3:11:2"),
                    "packDraws draw mismatch: " + events(loader));
            check(events(loader).contains("bindTex:3553:888") && boundVao(loader) == 0 && boundIndirect(loader) == 0,
                    "packDraws exit unbinds mismatch: " + events(loader));
            check(field(loader.loadClass("zombie.core.textures.Texture"), "lastTextureID").getInt(null) == -1,
                    "packDraws did not reset lastTextureID");
            check(drawCounts(loader).equals(List.of(4)) && meshDraws(loader) == 2,
                    "packDraws side effects mismatch");
            check(((List<String>) field(loader.loadClass("viewpoint.render.MeshArena"), "events").get(null))
                    .equals(List.of("bindModels:89:48", "unbindModels:89:48")), "packDraws bind/unbind mismatch");
            check(((List<String>) field(loader.loadClass("viewpoint.render.PackArena"), "calls").get(null))
                    .equals(List.of("bind:2:91:16")), "packDraws PackArena.bind mismatch");
            check(((List<String>) field(loader.loadClass("viewpoint.render.TextureFilter"), "calls").get(null))
                    .equals(List.of("get:MODELS", "sampler:MODELS:405", "apply:SPRITES")),
                    "packDraws TextureFilter calls mismatch");

            // 5. ShellArena#issue (twice to confirm commands position/limit preserved for drawAgain)
            resetRec(loader);
            setupShellFixture(loader);
            Method shellEnter = loader.loadClass("viewpoint_arc017.Patch_AlchemistShellArenaIssue").getMethod("enter");
            check((boolean) shellEnter.invoke(null), "shellArenaIssue #1 returned false");
            IntBuffer shellCmds = (IntBuffer) field(loader.loadClass("viewpoint.render.ShellArena"), "commands").get(null);
            check(shellCmds.position() == 0 && shellCmds.limit() == 15, "shellArenaIssue mutated commands buf");
            check(passCounts(loader).equals(List.of(1)) && drawCounts(loader).equals(List.of(1, 1)),
                    "shellArenaIssue DrawCounts mismatch");
            check(((List<Long>) field(loader.loadClass("viewpoint.render.ShellArena"), "recordCalls").get(null))
                    .equals(List.of(256L, 0L)), "shellArenaIssue bindRecords mismatch");
            check(((List<String>) field(loader.loadClass("viewpoint.render.AtlasGroups"), "calls").get(null))
                    .equals(List.of("bind:12:0:2:1", "release:12:2")), "shellArenaIssue AtlasGroups mismatch");
            check(((List<Integer>) field(loader.loadClass("viewpoint.render.Meshes"), "floorCalls").get(null))
                    .equals(List.of(333, 0)), "shellArenaIssue floor array mismatch");
            check(events(loader).contains("bindVB:6:88:64:4")
                    && events(loader).contains("drawElem:4:24:5125:4294967300:1:4:0")
                    && events(loader).contains("drawElem:4:6:5125:8:2:1:3")
                    && boundVao(loader) == 0 && boundIndirect(loader) == 0,
                    "shellArenaIssue draw/unbind mismatch: " + events(loader));
            check((boolean) shellEnter.invoke(null), "shellArenaIssue #2 (drawAgain) returned false");

            String summary = (String) ai.getMethod("statusSummary").invoke(null);
            checkAscii(summary, "statusSummary");
            check(summary.contains("alchemistIndirect=direct") && summary.contains("active=true")
                    && summary.contains("calls[mesh=1,slots=1,models=1,packs=1,shells=2]")
                    && summary.contains("draws[mesh=1,slots=1,models=1,packs=1,shells=4]")
                    && summary.contains("direct[submissions=8,commands=8,uploads=1,bytes=12]")
                    && summary.contains("disabled=none"), "unexpected statusSummary: " + summary);
            System.out.println("PASS: " + label + " direct mode all 5 sites: " + summary);
        }
    }

    private static void verifyDedicatedBoMode(URL[] urls) throws Exception {
        System.setProperty("arcframe.alchemistIndirect", "dedicated_bo");
        System.setProperty("arcframe.forceAlchemist", "false");
        try (var loader = new ChildFirstLoader(urls)) {
            enableGpu(loader, "Intel(R) Arc(TM) A750 Graphics");
            Class<?> rec = loader.loadClass("org.lwjgl.opengl.GLRec");

            // 1. Restore the actual incoming binding, even if MeshArena.commandBuffer differs.
            resetRec(loader);
            field(rec, "boundIndirect").setInt(null, 75);
            field(loader.loadClass("viewpoint.render.MeshArena"), "commands").set(null, directBuf(
                    1, 1, 1, 1, 1,
                    6, 2, 0, 3, 4,
                    9, 1, 2, 5, 6));
            check((boolean) loader.loadClass("viewpoint_arc017.Patch_AlchemistMeshMultiDraw")
                    .getMethod("enter", int.class, int.class).invoke(null, 1, 2), "ded meshMultiDraw");
            check(Arrays.equals((int[]) field(rec, "lastUploadedInts").get(null),
                    new int[]{6, 2, 0, 3, 4, 9, 1, 2, 5, 6}), "ded meshMultiDraw slice mismatch");
            check(events(loader).contains("barrier:" + GL_COMMAND_BARRIER_BIT)
                    && events(loader).contains("mdiElem:4:5125:0:2:20")
                    && boundIndirect(loader) == 75, "ded meshMultiDraw GL mismatch: " + events(loader));

            // 2. MeshArena#multiDrawSlots
            // Keep the command binding from the previous call.
            events(loader).clear();
            field(loader.loadClass("viewpoint.render.MeshArena"), "commands").set(null, directBuf(
                    12, 1, 0, 0, 0,
                    18, 2, 10, 7, 0));
            check((boolean) loader.loadClass("viewpoint_arc017.Patch_AlchemistMeshMultiDrawSlots")
                    .getMethod("enter", int.class, int.class).invoke(null, 1, 1), "ded meshMultiDrawSlots");
            check(events(loader).contains("barrier:" + GL_COMMAND_BARRIER_BIT)
                    && events(loader).contains("mdiArr:4:40:1:20")
                    && ((int[]) field(rec, "lastUploadedInts").get(null))[3] == 7
                    && boundIndirect(loader) == 75, "ded meshMultiDrawSlots GL mismatch: " + events(loader));
            check(events(loader).contains("bufSubData:" + GL_DRAW_INDIRECT_BUFFER + ":5:40") && !events(loader).contains("getError"),
                    "indirect BO reuse: " + events(loader));

            // The new frame's command buffer can differ from both the old slot and the current stream after growth.
            Class<?> arena = loader.loadClass("viewpoint.render.MeshArena");
            field(arena, "commandBuffer").setInt(null, 78);
            field(rec, "boundIndirect").setInt(null, 78);
            IntBuffer heap = IntBuffer.wrap(new int[]{1,2,3,4,5, 6,7,8,9,10, 11}).position(1);
            field(arena, "commands").set(null, heap);
            Method draw = loader.loadClass("viewpoint_arc017.Patch_AlchemistMeshMultiDraw").getMethod("enter", int.class, int.class);
            check((boolean) draw.invoke(null, 1, 1) && boundIndirect(loader) == 78, "next command slot");
            Field scratch = field(loader.loadClass("viewpoint_arc017.AlchemistIndirect"), "stagingInts");
            IntBuffer staging = (IntBuffer) scratch.get(null);
            check(staging.isDirect() && (boolean) draw.invoke(null, 0, 1) && scratch.get(null) == staging
                    && heap.position() == 1 && heap.limit() == 11, "heap staging reuse");
            IntBuffer slice = directBuf(1,2,3,4,5, 6,7,8,9,10, 11).position(9);
            field(arena, "commands").set(null, slice);
            field(rec, "failBufferData").setBoolean(null, true);
            check(!(boolean) draw.invoke(null, 0, 1) && boundIndirect(loader) == 78
                    && slice.position() == 9 && slice.limit() == 11, "dedicated upload failure restoration");
            check(!(boolean) loader.loadClass("viewpoint_arc017.Patch_AlchemistMeshMultiDrawSlots")
                    .getMethod("enter", int.class, int.class).invoke(null, 0, 1) && boundIndirect(loader) == 78
                    && slice.position() == 9 && slice.limit() == 11, "slots upload failure restoration");

            // 3. ModelBatches#issue
            resetRec(loader);
            field(rec, "boundIndirect").setInt(null, 73);
            field(rec, "copyWrite").setInt(null, 24);
            field(rec, "boundVao").setInt(null, 22);
            ((int[]) field(rec, "binding6").get(null))[42] = 21;
            Object mb = newModelBatchFixture(loader);
            Object state = loader.loadClass("viewpoint.render.ModelBatches$RecordingState")
                    .getDeclaredConstructor().newInstance();
            check((boolean) loader.loadClass("viewpoint_arc017.Patch_AlchemistModelBatchesIssue")
                    .getMethod("enter", Object.class, Object.class).invoke(null, mb, state), "ded modelBatchesIssue");
            check(events(loader).contains("barrier:" + GL_COMMAND_BARRIER_BIT)
                    && events(loader).contains("mdiElem:4:5125:100:2:20")
                    && ((int[]) field(rec, "lastUploadedInts").get(null))[4] == 1
                    && events(loader).contains("bindVB:6:21:4294967328:16") && field(rec,"copyWrite").getInt(null) == 24
                    && boundIndirect(loader) == 73 && boundVao(loader) == 22,
                    "ded modelBatchesIssue GL mismatch: " + events(loader));

            // 4. PackDraws#multiDraw
            resetRec(loader);
            field(rec, "boundIndirect").setInt(null, 91);
            field(rec, "boundVao").setInt(null, 23);
            setupPackFixture(loader);
            Class<?> packs = loader.loadClass("viewpoint.render.PackDraws");
            var buckets = (ArrayList<?>) field(packs, "buckets").get(null);
            field(packs, "bucketCount").setInt(null, 2);
            field(packs, "buckets").set(null, new ArrayList<>(List.of(buckets.getFirst(), buckets.getFirst())));
            field(packs, "upload").set(null, directBuf(18,3,0x40000001,11,2, 0,1,4,0,0, 18,3,0x40000001,11,2, 0,1,4,0,0));
            Class<?> glProgCls = loader.loadClass("viewpoint.platform.GlProgram");
            Object prog = glProgCls.getDeclaredConstructor().newInstance();
            check((boolean) loader.loadClass("viewpoint_arc017.Patch_AlchemistPackDrawsMultiDraw")
                    .getMethod("enter", glProgCls, int.class, long.class, long.class)
                    .invoke(null, prog, 91, 16L, 8192L), "ded packDrawsMultiDraw");
            check(events(loader).contains("barrier:" + GL_COMMAND_BARRIER_BIT)
                    && events(loader).contains("mdiElem:4:5125:140:2:20")
                    && events(loader).contains("mdiElem:4:5125:180:2:20")
                    && ((int[]) field(rec, "lastUploadedInts").get(null))[14] == 2
                    && events(loader).stream().filter(e -> e.startsWith("bufSubData:")).count() == 1
                    && boundIndirect(loader) == 91 && boundVao(loader) == 23, "ded packDrawsMultiDraw GL mismatch: " + events(loader));

            // 5. ShellArena#issue
            resetRec(loader);
            field(rec, "boundIndirect").setInt(null, 92);
            field(rec, "boundVao").setInt(null, 25);
            ((int[]) field(rec, "binding6").get(null))[61] = 29;
            setupShellFixture(loader);
            check((boolean) loader.loadClass("viewpoint_arc017.Patch_AlchemistShellArenaIssue")
                    .getMethod("enter").invoke(null), "ded shellArenaIssue");
            IntBuffer sc = (IntBuffer) field(loader.loadClass("viewpoint.render.ShellArena"), "commands").get(null);
            check(sc.position() == 0 && sc.limit() == 15, "ded shellArenaIssue mutated commands buf");
            check(events(loader).contains("barrier:" + GL_COMMAND_BARRIER_BIT)
                    && events(loader).contains("mdiElem:4:5125:220:2:20")
                    && events(loader).contains("mdiElem:4:5125:260:1:20")
                    && sc.equals(IntBuffer.wrap((int[]) field(rec, "lastUploadedInts").get(null)))
                    && events(loader).contains("bindVB:6:29:4294967328:16")
                    && boundIndirect(loader) == 92 && boundVao(loader) == 25, "ded shellArenaIssue GL mismatch: " + events(loader));
            String summary = loader.loadClass("viewpoint_arc017.AlchemistIndirect").getMethod("statusSummary").invoke(null).toString();
            check(summary.contains("dedicated_bo[submissions=9,commands=14,uploads=8,bytes=292,ringBytes=")
                    && summary.contains(",offsetMax=260,wraps=0,orphans=0,fenceWaits=0,waitMs=0.0"), summary);
            System.out.println("PASS: dedicated_bo mode all 5 sites verified");
        }
    }

    private static void verifyRing(URL[] urls) throws Exception {
        System.setProperty("arcframe.alchemistIndirect", "dedicated_bo");
        try (var loader = new ChildFirstLoader(urls)) {
            enableGpu(loader, "Intel(R) Arc(TM) A580 Graphics");
            Class<?> rec = loader.loadClass("org.lwjgl.opengl.GLRec");
            var ai = loader.loadClass("viewpoint_arc017.AlchemistIndirect");
            var mesh = field(loader.loadClass("viewpoint.render.MeshArena"), "commands");
            var draw = ai.getMethod("meshMultiDraw", int.class, int.class);
            var frames = field(loader.loadClass("viewpoint_arc017.ArcDiagnostics"), "frameCount");
            mesh.set(null, directBuf(6,1,1,2,3));
            for (int i=0;i<4;i++) {
                frames.setLong(null, i);
                for (int j=0;j<20;j++) {
                    check((boolean) draw.invoke(null,0,1), "ring draw");
                    long slot = field(rec,"slotBytes").getLong(null);
                    check(slot > 0 && field(rec,"start").getLong(null) == (i%3)*slot + 20L*j, "wrong slot or stride");
                }
            }
            var status = ai.getMethod("statusSummary");
            String result = status.invoke(null).toString();
            check(result.contains("wraps=1,orphans=0,fenceWaits=1,waitMs="),result);
            int capacity = (int) (field(rec,"slotBytes").getLong(null) / 20);
            mesh.set(null, IntBuffer.allocate(5*(capacity+1)));
            for (int wait : new int[]{0x911B,0x911D}) {
                field(rec,"wait").setInt(null,wait);
                int stores = 0;
                do {
                    events(loader).clear();
                    check((boolean) draw.invoke(null,0,capacity), "full slot");
                    stores++;
                } while (stores < 3 && !events(loader).contains("store:" + 60L*capacity));
                check(events(loader).contains("store:" + 60L*capacity) && ((java.util.Map<?,?>)field(rec,"fences").get(null)).isEmpty(),
                        "busy/failed fence must orphan storage: " + events(loader));
            }
            field(rec,"noFence").setBoolean(null,true);
            check((boolean) draw.invoke(null,0,1) && status.invoke(null).toString().contains("orphans=3,"), "failed fence creation");
            check((boolean) draw.invoke(null,0,capacity+1) && field(rec,"slotBytes").getLong(null) >= (capacity+1)*20L,
                    "oversized upload did not grow");
            System.out.println("PASS: A580 frame and capacity rotation, no in-flight overlap, nonblocking signaled/timeout/failed/missing fences, orphan + grow");
        }
    }

    private static void verifyPackCleanup(URL[] urls, boolean firstDraw, boolean dedicated) throws Exception {
        System.setProperty("arcframe.alchemistIndirect", dedicated ? "dedicated_bo" : "direct");
        System.setProperty("arcframe.forceAlchemist", "false");
        try (var loader = new ChildFirstLoader(urls)) {
            enableGpu(loader, "Intel(R) Arc(TM) A750 Graphics");
            setupPackFixture(loader);
            Class<?> rec = loader.loadClass("org.lwjgl.opengl.GLRec");
            field(rec, "boundIndirect").setInt(null, 55); // PackDraws.issue binds FrameStream.buffer() before multiDraw.
            int vao = dedicated ? 25 : 0;
            field(rec, "boundVao").setInt(null, vao);
            String failure = firstDraw ? "failDirectDraw" : "failSamplerReset";
            field(rec, failure).setBoolean(null, true);
            Class<?> program = loader.loadClass("viewpoint.platform.GlProgram");
            Object prog = program.getConstructor().newInstance();
            boolean issued = (boolean) loader.loadClass("viewpoint_arc017.Patch_AlchemistPackDrawsMultiDraw")
                    .getMethod("enter", program, int.class, long.class, long.class).invoke(null, prog, 91, 16L, 0L);
            check(issued != firstDraw && drawCounts(loader).size() == (firstDraw ? 0 : 1)
                    && boundIndirect(loader) == (dedicated || firstDraw ? 55 : 0), failure + " replay or indirect binding");
            var uniforms = (List<?>) field(program, "calls").get(prog);
            var mesh = (List<?>) field(loader.loadClass("viewpoint.render.MeshArena"), "events").get(null);
            var filters = (List<?>) field(loader.loadClass("viewpoint.render.TextureFilter"), "calls").get(null);
            check(boundVao(loader) == vao && events(loader).containsAll(List.of("bindSampler:0:0", "bindTex:3553:888", "bindTex:35882:0"))
                    && mesh.contains("unbindModels:89:48") && uniforms.contains("setInt:uModels:0") && filters.contains("apply:SPRITES"),
                    failure + " pack cleanup: " + events(loader) + " mesh=" + mesh + " uniforms=" + uniforms + " filters=" + filters);
        }
    }

    private static void verifyShellCleanup(URL[] urls, boolean partialBind) throws Exception {
        System.setProperty("arcframe.alchemistIndirect", "dedicated_bo");
        System.setProperty("arcframe.forceAlchemist", "false");
        try (var loader = new ChildFirstLoader(urls)) {
            enableGpu(loader, "Intel(R) Arc(TM) A750 Graphics");
            setupShellFixture(loader);
            String failure = partialBind ? "failAtlasBind" : "failFloorReset";
            var rec = loader.loadClass("org.lwjgl.opengl.GLRec");
            field(rec, "boundVao").setInt(null, 24);
            field(rec, "boundIndirect").setInt(null, 92);
            ((int[]) field(rec, "binding6").get(null))[61] = 27;
            field(rec, failure).setBoolean(null, true);
            boolean issued = (boolean) loader.loadClass("viewpoint_arc017.Patch_AlchemistShellArenaIssue")
                    .getMethod("enter").invoke(null);
            Class<?> shell = loader.loadClass("viewpoint.render.ShellArena");
            Object atlases = field(loader.loadClass("viewpoint.render.AtlasGroups"), "calls").get(null);
            Object records = field(shell, "recordCalls").get(null);
            check(issued != partialBind && drawCounts(loader).size() == (partialBind ? 0 : 2), failure + " replay");
            if (!partialBind) check(field(loader.loadClass("viewpoint.render.Meshes"), "floorCalls").get(null)
                    .equals(List.of(333, 0)), "missing floor reset");
            check(atlases.equals(List.of("bind:12:0:2:1", "release:12:2")) && field(shell, "atlasesBound").getInt(null) == 0
                    && records.equals(List.of(256L, 0L)) && boundVao(loader) == 24 && boundIndirect(loader) == 92
                    && ((int[]) field(rec, "binding6").get(null))[61] == 27,
                    failure + " cleanup: " + atlases + " records=" + records + " GL=" + events(loader));
        }
    }

    private static void verifyAllocationError(URL[] urls, boolean growth) throws Exception {
        System.setProperty("arcframe.alchemistIndirect", "dedicated_bo");
        System.setProperty("arcframe.forceAlchemist", "false");
        try (var loader = new ChildFirstLoader(urls)) {
            enableGpu(loader, "Intel(R) Arc(TM) A750 Graphics");
            Class<?> rec = loader.loadClass("org.lwjgl.opengl.GLRec");
            field(rec, "boundIndirect").setInt(null, 77);
            field(loader.loadClass("viewpoint.render.MeshArena"), "commands").set(null, directBuf(6,1,0,0,0, 9,1,2,0,0));
            Method draw = loader.loadClass("viewpoint_arc017.Patch_AlchemistMeshMultiDraw").getMethod("enter", int.class, int.class);
            if (growth) {
                field(rec, "error").setInt(null, 0x502); // A previous pass left GL_INVALID_OPERATION pending.
                check((boolean) draw.invoke(null, 0, 1) && boundIndirect(loader) == 77 && events(loader).contains("mdiElem:4:5125:0:1:20"),
                        "stale GL error disabled a successful allocation: " + events(loader));
            }
            List<String> gl = events(loader);
            gl.clear();
            int count = growth ? (int) (field(rec,"slotBytes").getLong(null)/20) + 1 : 2;
            field(loader.loadClass("viewpoint.render.MeshArena"), "commands").set(null, IntBuffer.allocate(count*5));
            field(rec, "failAllocation").setBoolean(null, true);
            check(!(boolean) draw.invoke(null, 0, count) && boundIndirect(loader) == 77 && gl.stream().anyMatch(e -> e.startsWith("store:")) && gl.contains("getError")
                    && field(rec, "error").getInt(null) == 0 && gl.stream().noneMatch(e -> e.startsWith("mdi")),
                    "silent GL_OUT_OF_MEMORY growth=" + growth + ": " + gl);
            // Even a smaller upload must re-establish storage after GL_OUT_OF_MEMORY.
            gl.clear();
            field(rec, "failAllocation").setBoolean(null, false);
            check((boolean) loader.loadClass("viewpoint_arc017.Patch_AlchemistMeshMultiDrawSlots")
                    .getMethod("enter", int.class, int.class).invoke(null, 0, 1)
                    && gl.stream().anyMatch(e -> e.startsWith("store:")) && gl.contains("getError"), "allocation retry: " + gl);
            Object batch = newModelBatchFixture(loader);
            Object state = loader.loadClass("viewpoint.render.ModelBatches$RecordingState").getConstructor().newInstance();
            gl.clear();
            field(rec, "failAllocation").setBoolean(null, true);
            check(!(boolean) loader.loadClass("viewpoint_arc017.Patch_AlchemistModelBatchesIssue")
                    .getMethod("enter", Object.class, Object.class).invoke(null, batch, state)
                    && field(rec,"copyWrite").getInt(null) == 0 && boundIndirect(loader) == 77 && boundVao(loader) == 0
                    && gl.stream().noneMatch(e -> e.startsWith("mdi")) && ((IntBuffer) field(batch.getClass(), "instances").get(batch)).position() == 3,
                    "model allocation failure: " + gl);
        }
    }

    private static void verifyFailSafeIsolation(URL[] urls) throws Exception {
        System.setProperty("arcframe.forceAlchemist", "false");
        for (String mode : List.of("dedicated_bo", "direct")) for (String failure : List.of("failCopyBind", "failVertexBind"))
                try (var loader = new ChildFirstLoader(urls)) {
            System.setProperty("arcframe.alchemistIndirect", mode);
            enableGpu(loader, "Intel(R) Arc(TM) A750 Graphics");
            var rec = loader.loadClass("org.lwjgl.opengl.GLRec");
            int prior = mode.equals("direct") ? 0 : 17;
            for (String key : List.of("boundVao", "boundIndirect", "copyWrite")) field(rec, key).setInt(null, prior);
            ((int[]) field(rec, "binding6").get(null))[42] = prior;
            field(rec, failure).setBoolean(null, true);
            Object batch = newModelBatchFixture(loader);
            Object state = loader.loadClass("viewpoint.render.ModelBatches$RecordingState").getConstructor().newInstance();
            boolean issued = (boolean) loader.loadClass("viewpoint_arc017.Patch_AlchemistModelBatchesIssue")
                    .getMethod("enter", Object.class, Object.class).invoke(null, batch, state);
            check(!issued && boundVao(loader) == prior && boundIndirect(loader) == prior && field(rec, "copyWrite").getInt(null) == prior
                    && ((int[]) field(rec, "binding6").get(null))[42] == prior, mode + " " + failure + ": " + events(loader));
        }
        System.setProperty("arcframe.alchemistIndirect", "direct");
        try (var loader = new ChildFirstLoader(urls)) {
            enableGpu(loader, "Intel(R) Arc(TM) A750 Graphics");
            Class<?> rec = loader.loadClass("org.lwjgl.opengl.GLRec");
            Class<?> ai = loader.loadClass("viewpoint_arc017.AlchemistIndirect");

            // A direct draw must leave beginDraws' binding intact, even on failure.
            resetRec(loader);
            field(rec, "boundIndirect").setInt(null, 77);
            field(loader.loadClass("viewpoint.render.MeshArena"), "commands").set(null, directBuf(
                    6, 2, 0, 0, 0));
            field(rec, "failDirectDraw").setBoolean(null, true);
            boolean rFail = (boolean) loader.loadClass("viewpoint_arc017.Patch_AlchemistMeshMultiDraw")
                    .getMethod("enter", int.class, int.class).invoke(null, 0, 1);
            check(!rFail, "meshMultiDraw must return false when first draw throws");
            check((boolean) ai.getMethod("isSiteDisabled", int.class).invoke(null, 0), "site 0 not disabled");
            check(!(boolean) ai.getMethod("isSiteDisabled", int.class).invoke(null, 1), "site 1 wrongly disabled");
            check(boundIndirect(loader) == 77, "meshMultiDraw did not restore commandBuffer on failure");

            // Sibling meshMultiDrawSlots still works with a stock fallback at site 0.
            field(rec, "failDirectDraw").setBoolean(null, false);
            check((boolean) loader.loadClass("viewpoint_arc017.Patch_AlchemistMeshMultiDrawSlots")
                    .getMethod("enter", int.class, int.class).invoke(null, 0, 1), "site 1 failed after site 0 disable");
            check(boundIndirect(loader) == 77, "site 1 did not restore commandBuffer with disabled sibling");
            // Subsequent site 0 call returns false immediately.
            check(!(boolean) loader.loadClass("viewpoint_arc017.Patch_AlchemistMeshMultiDraw")
                    .getMethod("enter", int.class, int.class).invoke(null, 0, 1), "disabled site 0 ran again");

            // Force buffer upload exception before draw in modelBatchesIssue -> restores positions/limits, disables only site 2.
            resetRec(loader);
            Object mb = newModelBatchFixture(loader);
            IntBuffer inst = (IntBuffer) field(mb.getClass(), "instances").get(mb);
            IntBuffer cmds = (IntBuffer) field(mb.getClass(), "commands").get(mb);
            int iPos = inst.position(), iLim = inst.limit();
            int cPos = cmds.position(), cLim = cmds.limit();
            Object state = loader.loadClass("viewpoint.render.ModelBatches$RecordingState")
                    .getDeclaredConstructor().newInstance();
            field(rec, "failBufferData").setBoolean(null, true);
            field(rec, "failBufferDataTarget").setInt(null, GL_COPY_WRITE_BUFFER);
            boolean rMbFail = (boolean) loader.loadClass("viewpoint_arc017.Patch_AlchemistModelBatchesIssue")
                    .getMethod("enter", Object.class, Object.class).invoke(null, mb, state);
            check(!rMbFail, "modelBatchesIssue must return false on pre-draw failure");
            check(inst.position() == iPos && inst.limit() == iLim, "instances buffer pos/limit not restored");
            check(cmds.position() == cPos && cmds.limit() == cLim, "commands buffer pos/limit not restored");
            check((boolean) ai.getMethod("isSiteDisabled", int.class).invoke(null, 2), "site 2 not disabled");
            check(!(boolean) ai.getMethod("isSiteDisabled", int.class).invoke(null, 3), "site 3 wrongly disabled");
            check(!(boolean) ai.getMethod("isSiteDisabled", int.class).invoke(null, 4), "site 4 wrongly disabled");
            check(ai.getMethod("statusSummary").invoke(null).toString().contains("disabled=meshMultiDraw,modelBatchesIssue"),
                    "disabled site names");
            System.out.println("PASS: fail-safe per-site disable and buffer restoration verified");
        }
    }

    private static void verifyLiveModes(URL[] urls) throws Exception {
        System.clearProperty("arcframe.alchemistIndirect");
        System.clearProperty("arcframe.forceAlchemist");
        try (var loader = new ChildFirstLoader(urls)) {
            enableGpu(loader, "Intel(R) Arc(TM) A750 Graphics");
            var ai = loader.loadClass("viewpoint_arc017.AlchemistIndirect");
            var summary = ai.getMethod("statusSummary");
            var rec = loader.loadClass("org.lwjgl.opengl.GLRec");
            var run = loader.loadClass("viewpoint.render.DrawLoop").getMethod("run", Object.class, boolean.class, int.class);
            Object mb = newModelBatchFixture(loader);
            setupPackFixture(loader);
            setupShellFixture(loader);
            field(loader.loadClass("viewpoint.render.MeshArena"), "commands").set(null, directBuf(6, 2, 0, 3, 4));
            run.invoke(null, mb, true, 1);
            check(summary.invoke(null).toString().contains("source=default"), "missing default source");
            check(events(loader).contains("getError"), "unchecked initial model VBO allocation");
            Method set = loader.loadClass("viewpoint_arc017.ArcBridge").getMethod("setAlchemistIndirectMode", String.class);
            for (String mode : List.of("dedicated_bo", "stock", "direct", "stock", "dedicated_bo", "direct")) {
                events(loader).clear();
                set.invoke(null, mode);
                check(events(loader).isEmpty(), "settings touched GL");
                boolean replace = !mode.equals("stock");
                run.invoke(null, mb, replace, 1);
                String status = summary.invoke(null).toString();
                check(status.contains("alchemistIndirect=" + mode) && status.contains("source=ui") && status.contains("disabled=none"), status);
                String prefix = mode.equals("direct") ? "draw" : "mdi";
                check(replace ? events(loader).stream().filter(e -> e.startsWith(prefix)).count() == 6 : events(loader).isEmpty(),
                        mode + ": " + events(loader));
            }
            check(field(rec, "nextBufferId").getInt(null) == 102, "private BOs not reused");
            check(events(loader).contains("bufSubData:" + GL_COPY_WRITE_BUFFER + ":3:0") && !events(loader).contains("getError"),
                    "model VBO reuse: " + events(loader));
            String totals = summary.invoke(null).toString();
            check(totals.contains("direct[submissions=18,commands=18,uploads=3,bytes=36]")
                    && totals.contains("dedicated_bo[submissions=12,commands=18,uploads=12,bytes=384,ringBytes="), totals);
            field(rec, "failDirectDraw").setBoolean(null, true);
            var draw = ai.getMethod("meshMultiDraw", int.class, int.class);
            check(!(boolean) draw.invoke(null, 0, 1), "failure replay");
            set.invoke(null, "direct");
            check(summary.invoke(null).toString().contains("disabled=meshMultiDraw"), "poll cleared disabled site");
            set.invoke(null, "stock");
            check(summary.invoke(null).toString().contains("disabled=none"), "mode change retained failure");
            set.invoke(null, "direct");
            // Switch away and back from another thread while the failing draw owns the private VBO.
            Object state = loader.loadClass("viewpoint.render.ModelBatches$RecordingState").getConstructor().newInstance();
            field(state.getClass(), "onSet").set(state, (Runnable) () -> java.util.concurrent.CompletableFuture.runAsync(() -> {
                try { set.invoke(null, "dedicated_bo"); set.invoke(null, "direct"); }
                catch (ReflectiveOperationException e) { throw new AssertionError(e); }
            }).join());
            check(!(boolean) ai.getMethod("modelBatchesIssue", Object.class, Object.class).invoke(null, newModelBatchFixture(loader), state)
                    && ((int[]) field(rec, "binding6").get(null))[42] == 0 && boundVao(loader) == 0 && boundIndirect(loader) == 0
                    && summary.invoke(null).toString().contains("disabled=none"), "late model failure leaked across switches");
            field(rec, "failDirectDraw").setBoolean(null, false);
            field(rec, "record").setBoolean(null, false);
            int checks = field(rec, "errorChecks").getInt(null);
            for (String gpu : List.of("A750", "B580", "B570")) {
                enableGpu(loader, "Intel(R) Arc(TM) " + gpu + " Graphics");
                for (String mode : List.of("dedicated_bo", "stock", "direct")) {
                    set.invoke(null, mode);
                    boolean replace = gpu.equals("A750") && !mode.equals("stock");
                    run.invoke(null, mb, replace, 100_000);
                    long bytes = (long) run.invoke(null, mb, replace, 200_000);
                    check(bytes == 0, gpu + " " + mode + " allocated " + bytes + " B");
                }
            }
            check(field(rec, "errorChecks").getInt(null) == checks, "steady-state glGetError");
            System.out.println("PASS: live transitions both directions, isolated failures, A750/B580/B570 0 B per 1M warmed hooks per mode");
        }
    }

    private static void verifyPrecedence(URL[] urls, Path tmp) throws Exception {
        Path file = tmp.resolve("Zomboid/viewpoint-live.properties");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "addon.intel_arc_fix.alchemistIndirectMode=dedicated_bo\n");
        for (String jvm : List.of("", "stock", "direct", "dedicated_bo")) {
            if (jvm.isEmpty()) System.clearProperty("arcframe.alchemistIndirect");
            else System.setProperty("arcframe.alchemistIndirect", jvm);
            try (var loader = new ChildFirstLoader(urls)) {
                enableGpu(loader, "Intel(R) Arc(TM) A750 Graphics");
                var summary = loader.loadClass("viewpoint_arc017.AlchemistIndirect").getMethod("statusSummary");
                String before = summary.invoke(null).toString();
                check(before.contains("alchemistIndirect=" + (jvm.isEmpty() ? "dedicated_bo" : jvm))
                        && before.contains("source=" + (jvm.isEmpty() ? "ui" : "jvm")), before);
                var set = loader.loadClass("viewpoint_arc017.ArcBridge").getMethod("setAlchemistIndirectMode", String.class);
                set.invoke(null, "stock");
                set.invoke(null, "direct");
                String after = summary.invoke(null).toString();
                check(jvm.isEmpty() ? after.contains("alchemistIndirect=direct") : after.equals(before), after);
            }
        }
        System.out.println("PASS: saved Alchemist mode, JVM override of boot and live UI");
    }

    public static void main(String[] args) throws Exception {
        verifyModeAndOffsets();
        Properties saved = (Properties) System.getProperties().clone();
        Path tmp = Files.createTempDirectory("arcframe-alchemist-smoke-");
        try {
            Path doubles = compileDoubles(tmp);
            // Reuse only the external dependencies of the real woven ModelBatches in the capture JVM.
            if (args.length == 1) for (String file : List.of("org/lwjgl/BufferUtils.class",
                    "zombie/core/textures/Texture.class", "viewpoint/platform/Profile.class")) {
                Path target = Path.of(args[0], file);
                Files.createDirectories(target.getParent());
                Files.copy(doubles.resolve(file), target);
            }
            URL hookLocation = AlchemistIndirect.class.getProtectionDomain().getCodeSource().getLocation();
            URL[] urls = {doubles.toUri().toURL(), hookLocation};
            System.setProperty("user.home", tmp.toString());
            System.setProperty("arcframe.allowNonWindowsGl", "true");
            verifyNoOp(urls, "Intel(R) Arc(TM) B580 Graphics", null, "false", "B580 default");
            verifyNoOp(urls, "Intel(R) Arc(TM) B570 Graphics", null, "false", "B570 default");
            verifyNoOp(urls, "Intel(R) Arc(TM) B570 Graphics", "dedicated_bo", "false", "B570");
            verifyNoOp(urls, "Intel(R) Arc(TM) A750 Graphics", "stock", "false", "A750 stock");
            verifyDirectMode(urls, "Intel(R) Arc(TM) A750 Graphics", "false", "A750");
            verifyDirectMode(urls, "Intel(R) Arc(TM) B580 Graphics", "true", "B580 forceAlchemist");
            verifyDedicatedBoMode(urls);
            verifyRing(urls);
            verifyShellCleanup(urls, true);
            verifyShellCleanup(urls, false);
            verifyPackCleanup(urls, true, false);
            verifyPackCleanup(urls, false, false);
            verifyPackCleanup(urls, false, true);
            verifyAllocationError(urls, false);
            verifyAllocationError(urls, true);
            System.out.println("PASS: partial atlas bind, floor cleanup exception, model and command allocation/growth OOM, storage retry");
            verifyFailSafeIsolation(urls);
            verifyLiveModes(urls);
            verifyPrecedence(urls, tmp);
        } finally {
            System.setProperties(saved);
            try (var walk = Files.walk(tmp)) {
                walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                    try { Files.deleteIfExists(path); } catch (IOException ignored) {}
                });
            }
        }
        System.out.println("PASS: AlchemistIndirectSmoke complete");
    }
}
