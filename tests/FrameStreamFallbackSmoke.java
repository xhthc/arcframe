package viewpoint_arc017;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import javax.tools.ToolProvider;

/** Self-contained recording doubles for FrameStreamSync wait fallback and layout failure isolation. */
public final class FrameStreamFallbackSmoke {
    private static final int GL_ALREADY_SIGNALED = 0x911A;
    private static final int GL_TIMEOUT_EXPIRED = 0x911B;
    private static final int GL_CONDITION_SATISFIED = 0x911C;

    private static final class ChildFirstLoader extends URLClassLoader {
        ChildFirstLoader(URL[] urls) {
            super(urls, ClassLoader.getPlatformClassLoader());
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (name.startsWith("java.") || name.startsWith("javax.") || name.startsWith("jdk.") || name.startsWith("sun.")) {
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

    private static Path compileDoubles(Path dir) throws IOException {
        Path src = Files.createDirectory(dir.resolve("src"));
        Path out = Files.createDirectory(dir.resolve("classes"));
        List<Path> files = List.of(
                write(src, "org/lwjgl/opengl/GL11.java", """
                        package org.lwjgl.opengl;
                        public final class GL11 {
                            public static int finishCalls;
                            public static int binds;
                            public static boolean finishThrows;
                            public static void glBindTexture(int target, int texture) { binds++; }
                            public static void glFinish() {
                                finishCalls++;
                                if (finishThrows) throw new IllegalStateException("simulated glFinish failure");
                            }
                        }
                        """),
                write(src, "org/lwjgl/opengl/GL13.java", """
                        package org.lwjgl.opengl;
                        public final class GL13 {
                            public static void glActiveTexture(int unit) { throw new UnsatisfiedLinkError("glActiveTexture"); }
                        }
                        """),
                write(src, "org/lwjgl/opengl/GL32.java", """
                        package org.lwjgl.opengl;
                        public final class GL32 {
                            public static final int GL_SYNC_GPU_COMMANDS_COMPLETE = 0x9117;
                            public static final int GL_SYNC_FLUSH_COMMANDS_BIT = 0x1;
                            public static final int GL_ALREADY_SIGNALED = 0x911A;
                            public static final int GL_TIMEOUT_EXPIRED = 0x911B;
                            public static final int GL_CONDITION_SATISFIED = 0x911C;
                            public static final int GL_WAIT_FAILED = 0x911D;
                            public static int waitCalls;
                            public static int waitResult = GL_ALREADY_SIGNALED;
                            public static boolean waitThrows;
                            public static final java.util.List<String> calls = new java.util.ArrayList<>();
                            public static long[] ring;
                            public static String failure = "";
                            private static long next = 42;
                            public static long glFenceSync(int condition, int flags) {
                                if (ring != null && ring[0] != 0L) calls.add("stale handle " + ring[0]);
                                calls.add("fence");
                                if (failure.equals("throw")) throw new IllegalStateException("glFenceSync");
                                return failure.equals("zero") ? 0 : next++;
                            }
                            public static void glDeleteSync(long sync) {
                                calls.add("delete " + sync);
                                if (failure.equals("delete") && sync == 42) throw new IllegalStateException("glDeleteSync");
                            }
                            public static int glClientWaitSync(long sync, int flags, long timeout) {
                                waitCalls++;
                                if (waitThrows) throw new IllegalStateException("simulated glClientWaitSync failure");
                                return waitResult;
                            }
                        }
                        """),
                write(src, "org/lwjgl/opengl/GL42.java", """
                        package org.lwjgl.opengl;
                        public final class GL42 {
                            public static final int GL_VERTEX_ATTRIB_ARRAY_BARRIER_BIT = 0x1;
                            public static final int GL_UNIFORM_BARRIER_BIT = 0x4;
                            public static final int GL_TEXTURE_FETCH_BARRIER_BIT = 0x8;
                            public static final int GL_COMMAND_BARRIER_BIT = 0x40;
                            public static final int GL_BUFFER_UPDATE_BARRIER_BIT = 0x200;
                            public static final java.util.List<Integer> calls = new java.util.ArrayList<>();
                            public static boolean fail;
                            public static void glMemoryBarrier(int barriers) {
                                calls.add(barriers);
                                if (fail) throw new IllegalStateException("glMemoryBarrier");
                            }
                        }
                        """),
                write(src, "org/lwjgl/opengl/GL43.java", """
                        package org.lwjgl.opengl;
                        public final class GL43 {
                            public static final int GL_SHADER_STORAGE_BARRIER_BIT = 0x2000;
                        }
                        """),
                write(src, "zombie/core/opengl/RenderThread.java", """
                        package zombie.core.opengl;
                        public class RenderThread { public static Thread renderThread = Thread.currentThread(); }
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
                        public class GLFW {
                            public static int queries;
                            public static long context = 1L;
                            public static long glfwGetCurrentContext() { queries++; return context; }
                        }
                        """),
                write(src, "viewpoint/render/FrameStream.java", """
                        package viewpoint.render;
                        public final class FrameStream {
                            public static int buffer = 7;
                            public static long size = 1024L;
                            public static long head = 1000L;
                            public static long frameBytes = 128L;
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
        if (compiler.run(null, null, null, args) != 0) throw new AssertionError("Failed to compile GL doubles");
        return out;
    }

    private static Path write(Path root, String relative, String content) throws IOException {
        Path file = root.resolve(relative);
        Files.createDirectories(file.getParent());
        return Files.writeString(file, content);
    }

    private static Field field(Class<?> type, String name) throws Exception {
        Field f = type.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void checkWaitInvariants(long expectedCompleted, Field waitsStarted, Field wrapCount, Field waitStartedNs)
            throws Exception {
        long started = waitsStarted.getLong(null);
        long completed = wrapCount.getLong(null);
        long pendingNs = waitStartedNs.getLong(null);
        check(pendingNs == 0L, "waitStartedNs must be cleared in finally, got " + pendingNs);
        check(started == expectedCompleted, "expected waitsStarted=" + expectedCompleted + ", got " + started);
        check(completed == expectedCompleted, "expected wrapCount(waitsCompleted)=" + expectedCompleted + ", got " + completed);
        check(started == completed, "waitsStarted=" + started + " != wrapCount=" + completed);
    }

    private static Class<?> enableB580(ClassLoader loader) throws Exception {
        Class<?> status = loader.loadClass("viewpoint_arc017.ArcCompatibility$Status");
        Class<?> runtime = loader.loadClass("viewpoint_arc017.ArcCompatibility$Runtime");
        field(runtime, "current").set(null, field(status, "CANDIDATE_42_23_0172").get(null));
        Class<?> gpu = loader.loadClass("viewpoint_arc017.ArcGpu");
        Method identify = gpu.getDeclaredMethod("identify", String.class, String.class);
        identify.setAccessible(true);
        field(gpu, "adapter").set(null, identify.invoke(null, "Intel", "Intel(R) Arc(TM) B580 Graphics"));
        field(gpu, "probed").setBoolean(null, true);
        Class<?> config = loader.loadClass("viewpoint_arc017.ArcConfig");
        field(config, "enabled").setBoolean(null, true);
        field(config, "intelOnly").setBoolean(null, true);
        field(config, "frameStreamSync").setBoolean(null, true);
        return config;
    }

    private static void fences(URL[] urls, String mode) throws Exception {
        try (var loader = new ChildFirstLoader(urls)) {
            Class<?> config = enableB580(loader);
            Class<?> sync = loader.loadClass("viewpoint_arc017.FrameStreamSync");
            Class<?> gl = loader.loadClass("org.lwjgl.opengl.GL32");
            var calls = (List<?>) field(gl, "calls").get(null);
            var glfw = loader.loadClass("org.lwjgl.glfw.GLFW");
            var queries = field(glfw, "queries");
            var end = sync.getMethod("frameEnded");
            var active = config.getMethod("groupActive", int.class);
            long[] ring = (long[]) field(sync, "fences").get(null);
            try {
                for (int i = 0; i < 3; i++) end.invoke(null);
                check(calls.equals(List.of("fence", "fence", "fence")) && queries.getInt(null) == 0, "extra GL calls on B580");
                calls.clear();
                if (mode.equals("off")) {
                    field(config, "frameStreamSync").setBoolean(null, false);
                    var owner = field(loader.loadClass("zombie.core.opengl.RenderThread"), "renderThread");
                    owner.set(null, new Thread());
                    end.invoke(null);
                    check(calls.isEmpty() && ring[0] == 42L, "retired off render thread");
                    owner.set(null, Thread.currentThread());
                    field(glfw, "context").setLong(null, 0L);
                    end.invoke(null);
                    check(calls.isEmpty() && ring[0] == 42L, "retired without current context");
                    field(glfw, "context").setLong(null, 1L);
                } else {
                    field(gl, "ring").set(null, ring);
                    field(gl, "failure").set(null, mode);
                }
                end.invoke(null);
                check(ring[0] == 0L && !(boolean) active.invoke(null, ArcConfig.GRP_FRAMESTREAM), mode + ": stale fence or active group");
                int beforeIdle = queries.getInt(null);
                end.invoke(null);
                check(queries.getInt(null) == beforeIdle, "context queried on idle frame");
                var expected = mode.equals("off") || mode.equals("delete") ? List.of("delete 42", "delete 43", "delete 44")
                        : List.of("delete 42", "fence", "delete 43", "delete 44");
                check(calls.equals(expected) && Arrays.equals(ring, new long[3]), mode + ": " + calls);
                check((boolean) active.invoke(null, ArcConfig.GRP_WORLD), "unrelated group disabled");
                field(config, "frameStreamSync").setBoolean(null, true);
                check((boolean) active.invoke(null, ArcConfig.GRP_FRAMESTREAM) == mode.equals("off"), "unexpected recovery: " + mode);
            } finally {
                ((ExecutorService) field(loader.loadClass("viewpoint_arc017.ArcDiagnostics"), "IO").get(null)).close();
            }
        }
    }

    private static void barriers(URL[] urls) throws Exception {
        try (var loader = new ChildFirstLoader(urls)) {
            Class<?> config = enableB580(loader);
            Class<?> barriers = loader.loadClass("viewpoint_arc017.ArcBarriers");
            Class<?> sync = loader.loadClass("viewpoint_arc017.FrameStreamSync");
            Class<?> gl = loader.loadClass("org.lwjgl.opengl.GL42");
            var calls = (List<?>) field(gl, "calls").get(null);
            var barrier = barriers.getMethod("barrier", int.class, int.class, int.class);
            var unbind = barriers.getMethod("unbindReflections");
            var put = sync.getMethod("afterPut", int.class);
            var upload = sync.getMethod("afterUpload", int.class);
            put.invoke(null, ArcDiagnostics.P_FRAMESTREAM_PUT);
            upload.invoke(null, ArcDiagnostics.P_FRAMESTREAM_WRITE);
            check(calls.equals(List.of(0x2049, 0x224d)), "B580 barrier sequence: " + calls);
            calls.clear();
            var sky = loader.loadClass("viewpoint_arc017.Patch_AirLutsSkyLight");
            sky.getMethod("enter").invoke(null);
            check(Arrays.stream(sky.getDeclaredMethods()).noneMatch(m -> m.getName().equals("exit")), "duplicate skyLight exit");
            loader.loadClass("viewpoint_arc017.Patch_AirLutsDraw").getMethod("exit").invoke(null);
            check(loader.getResource("viewpoint_arc017/Patch_LivePoseReceive.class") == null, "duplicate live receive exit");
            loader.loadClass("viewpoint_arc017.Patch_BakedPoseReceive").getMethod("exit").invoke(null);
            check(calls.equals(List.of(0x068c, 0x068c, 0x2200)), "sky and pose barriers: " + calls);
            calls.clear();
            var putBarrier = field(config, "frameStreamPutBarrier");
            check(putBarrier.getBoolean(null), "put barrier default");
            putBarrier.setBoolean(null, false);
            put.invoke(null, ArcDiagnostics.P_FRAMESTREAM_PUT);
            upload.invoke(null, ArcDiagnostics.P_FRAMESTREAM_WRITE);
            check(calls.equals(List.of(0x224d)), "put toggle changed upload: " + calls);
            check((long) sync.getMethod("minimumCapacity", long.class).invoke(null, 1L) == 256L << 20, "put toggle changed ring");
            putBarrier.setBoolean(null, true);
            calls.clear();
            field(gl, "fail").setBoolean(null, true);
            barrier.invoke(null, ArcConfig.GRP_WORLD, ArcDiagnostics.P_FLOOR_BAKER, 1);
            put.invoke(null, ArcDiagnostics.P_FRAMESTREAM_PUT);
            unbind.invoke(null);
            field(gl, "fail").setBoolean(null, false);
            field(config, "worldBarriers").setBoolean(null, true);
            barrier.invoke(null, ArcConfig.GRP_WORLD, ArcDiagnostics.P_WALL_BAKER, 2);
            upload.invoke(null, ArcDiagnostics.P_FRAMESTREAM_WRITE);
            unbind.invoke(null);
            barrier.invoke(null, ArcConfig.GRP_POST, ArcDiagnostics.P_UPSCALE_RUN, 4);
            barrier.invoke(null, ArcConfig.GRP_SKY, ArcDiagnostics.P_CLOUD_TRACE, 8);
            check(calls.equals(List.of(1, 0x2049, 8)), "barrier isolation: " + calls);
            check(field(loader.loadClass("org.lwjgl.opengl.GL11"), "binds").getInt(null) == 1, "unbind retried");
        }
    }

    private static void platform(URL[] urls) throws Exception {
        var saved = System.getProperties();
        System.setProperties((java.util.Properties) saved.clone());
        try {
            for (String os : List.of("Windows 11", "Linux", "Mac OS X")) {
                System.setProperty("os.name", os);
                for (boolean override : new boolean[]{false, true}) {
                    System.setProperty("arcframe.allowNonWindowsGl", Boolean.toString(override));
                    System.setProperty("arcframe.putBarrier", "false");
                    try (var loader = new ChildFirstLoader(urls)) {
                        Class<?> config = enableB580(loader);
                        boolean active = os.startsWith("Windows") || override;
                        check((boolean) config.getMethod("glActive").invoke(null) == active, os + " GL gate");
                        field(config, "intelOnly").setBoolean(null, false);
                        check((boolean) config.getMethod("glActive").invoke(null) == active, os + " intelOnly=false");
                        var inactive = loader.loadClass("viewpoint_arc017.Capture").getDeclaredMethod("inactive");
                        inactive.setAccessible(true);
                        check((inactive.invoke(null) == null) == active, os + " manual GL probes");
                        var setPut = config.getDeclaredMethod("setPutBarrier", boolean.class);
                        setPut.setAccessible(true);
                        check(!field(config, "frameStreamPutBarrier").getBoolean(null), "boot put override");
                        setPut.invoke(null, true);
                        check(!field(config, "frameStreamPutBarrier").getBoolean(null), "-Darcframe.putBarrier=false");
                        if (!os.startsWith("Windows")) {
                            var icd = loader.loadClass("viewpoint_arc017.ArcGpu").getDeclaredMethod("icd");
                            icd.setAccessible(true);
                            check(icd.invoke(null).equals("n/a"), "non-Windows ICD");
                        }
                        var status = loader.loadClass("viewpoint_arc017.ArcBridge").getDeclaredMethod("reportStatus",
                                boolean.class, String.class, boolean.class);
                        status.setAccessible(true);
                        if (!active && os.equals("Linux"))
                            check(status.invoke(null, true, "", true).equals("BYPASSED (GL) - Linux/Mesa"), "Mesa status");
                    }
                }
            }
        } finally {
            System.setProperties(saved);
        }
    }

    public static void main(String[] args) throws Exception {
        int saved = ArcConfig.failedGroups();
        try {
            ArcConfig.disableGroup(ArcConfig.GRP_WORLD, new IllegalStateException("test"));
            check(ArcConfig.failedGroups() == (1 << ArcConfig.GRP_WORLD) && ArcConfig.groupFailed(ArcConfig.GRP_WORLD)
                    && !ArcConfig.groupFailed(ArcConfig.GRP_SKY), "failed group mask");
        } finally {
            field(ArcConfig.class, "failedGroups").setInt(null, saved);
        }
        Path tmp = Files.createTempDirectory("arcframe-fs-fallback-");
        try {
            Path doubles = compileDoubles(tmp);
            URL hookLocation = FrameStreamSync.class.getProtectionDomain().getCodeSource().getLocation();
            URL[] urls = {doubles.toUri().toURL(), hookLocation};
            platform(urls);
            System.setProperty("arcframe.allowNonWindowsGl", "true");
            try (var loader = new ChildFirstLoader(urls)) {
                Class<?> gl11 = loader.loadClass("org.lwjgl.opengl.GL11");
                Class<?> gl32 = loader.loadClass("org.lwjgl.opengl.GL32");
                Class<?> arcConfig = enableB580(loader);
                Class<?> arcDiag = loader.loadClass("viewpoint_arc017.ArcDiagnostics");
                Class<?> sync = loader.loadClass("viewpoint_arc017.FrameStreamSync");

                try {
                    long[] fences = (long[]) field(sync, "fences").get(null);
                    long[] fenceBytes = (long[]) field(sync, "fenceBytes").get(null);
                    fences[0] = 42L;
                    fenceBytes[0] = 1024L;
                    field(sync, "fenceCursor").setInt(null, 1);

                    Method beforeReserve = sync.getMethod("beforeReserve", long.class, int.class);
                    Method layoutFailed = sync.getDeclaredMethod("layoutFailed");
                    Method layoutOk = sync.getMethod("layoutOk");
                    Method waitFailed = sync.getDeclaredMethod("waitFailed");
                    layoutFailed.setAccessible(true);
                    waitFailed.setAccessible(true);

                    Field waitCalls = gl32.getField("waitCalls");
                    Field waitResult = gl32.getField("waitResult");
                    Field waitThrows = gl32.getField("waitThrows");
                    Field finishCalls = gl11.getField("finishCalls");
                    Field finishThrows = gl11.getField("finishThrows");
                    Field waitsStarted = field(arcDiag, "waitsStarted");
                    Field wrapCount = field(arcDiag, "wrapCount");
                    Field waitStartedNs = field(arcDiag, "waitStartedNs");
                    Field waitsException = field(arcDiag, "waitsException");
                    Field finishAttempts = field(arcDiag, "finishAttempts");
                    Field finishReturns = field(arcDiag, "finishReturns");

                    // 1. Normal ready fence on B580: zero glFinish calls, layoutFailed=false, waitFailed=false.
                    waitCalls.setInt(null, 0);
                    finishCalls.setInt(null, 0);
                    waitThrows.setBoolean(null, false);
                    finishThrows.setBoolean(null, false);
                    waitResult.setInt(null, GL_ALREADY_SIGNALED);
                    beforeReserve.invoke(null, 64L, 4);
                    check(waitCalls.getInt(null) == 1, "expected 1 client wait on wrap");
                    check(finishCalls.getInt(null) == 0, "unexpected glFinish on ready fence");
                    check(!(boolean) layoutFailed.invoke(null), "layoutFailed must stay false on ready wait");
                    check(!(boolean) waitFailed.invoke(null), "waitFailed must stay false on ready wait");
                    checkWaitInvariants(1L, waitsStarted, wrapCount, waitStartedNs);

                    // 2. Normal timeout fallback: exactly 1 glFinish, layoutFailed=false, waitFailed=false.
                    field(arcConfig, "frameStreamPutBarrier").setBoolean(null, false);
                    waitCalls.setInt(null, 0);
                    finishCalls.setInt(null, 0);
                    waitResult.setInt(null, GL_TIMEOUT_EXPIRED);
                    beforeReserve.invoke(null, 64L, 4);
                    check(waitCalls.getInt(null) == 1, "expected 1 client wait on timeout");
                    check(finishCalls.getInt(null) == 1, "expected 1 glFinish on timeout");
                    check(finishAttempts.getLong(null) == 1L && finishReturns.getLong(null) == 1L, "finish counters mismatch");
                    check(!(boolean) layoutFailed.invoke(null), "layoutFailed must stay false on timeout fallback");
                    check(!(boolean) waitFailed.invoke(null), "waitFailed must stay false on timeout fallback");
                    checkWaitInvariants(2L, waitsStarted, wrapCount, waitStartedNs);

                    // 3a. glClientWaitSync throws and fallback glFinish succeeds: exactly 1 glFinish, layoutFailed=false.
                    waitCalls.setInt(null, 0);
                    finishCalls.setInt(null, 0);
                    waitThrows.setBoolean(null, true);
                    finishThrows.setBoolean(null, false);
                    beforeReserve.invoke(null, 64L, 4);
                    check(waitCalls.getInt(null) == 1, "expected 1 failing wait call");
                    check(finishCalls.getInt(null) == 1, "expected exactly 1 fallback glFinish after wait exception");
                    check(finishAttempts.getLong(null) == 2L && finishReturns.getLong(null) == 2L, "fallback finish counters mismatch");
                    check(waitsException.getLong(null) == 1L, "expected waitsException=1");
                    check(!(boolean) layoutFailed.invoke(null), "wait exception must not set layoutFailed");
                    check((boolean) layoutOk.invoke(null), "layoutOk must stay true after wait exception");
                    check((boolean) waitFailed.invoke(null), "waitFailed must record wait exception");
                    checkWaitInvariants(3L, waitsStarted, wrapCount, waitStartedNs);

                    // 3b. glClientWaitSync throws and fallback glFinish also throws: at most 1 glFinish, layoutFailed=false.
                    waitCalls.setInt(null, 0);
                    finishCalls.setInt(null, 0);
                    waitThrows.setBoolean(null, true);
                    finishThrows.setBoolean(null, true);
                    beforeReserve.invoke(null, 64L, 4);
                    check(waitCalls.getInt(null) == 1, "expected 1 failing wait call");
                    check(finishCalls.getInt(null) == 1, "expected at most 1 glFinish when both wait and finish throw");
                    check(finishAttempts.getLong(null) == 3L && finishReturns.getLong(null) == 2L, "failed fallback finish counters mismatch");
                    check(waitsException.getLong(null) == 3L, "expected waitsException=3");
                    check(!(boolean) layoutFailed.invoke(null), "wait+finish exceptions must not set layoutFailed");
                    check((boolean) layoutOk.invoke(null), "layoutOk must stay true after wait+finish exceptions");
                    check((boolean) waitFailed.invoke(null), "waitFailed must stay true after wait+finish exceptions");
                    checkWaitInvariants(4L, waitsStarted, wrapCount, waitStartedNs);

                    // 4. Timeout followed by glFinish throwing: NO second glFinish in catch, layoutFailed stays false.
                    waitCalls.setInt(null, 0);
                    finishCalls.setInt(null, 0);
                    waitThrows.setBoolean(null, false);
                    waitResult.setInt(null, GL_TIMEOUT_EXPIRED);
                    finishThrows.setBoolean(null, true);
                    beforeReserve.invoke(null, 64L, 4);
                    check(waitCalls.getInt(null) == 1, "expected 1 client wait before glFinish failure");
                    check(finishCalls.getInt(null) == 1, "catch block must not invoke a second glFinish");
                    check(finishAttempts.getLong(null) == 4L && finishReturns.getLong(null) == 2L, "finish attempt/return mismatch");
                    check(waitsException.getLong(null) == 4L, "expected waitsException=4");
                    check(!(boolean) layoutFailed.invoke(null), "glFinish exception must not set layoutFailed");
                    check((boolean) layoutOk.invoke(null), "layoutOk must stay true after glFinish exception");
                    check((boolean) waitFailed.invoke(null), "waitFailed must stay true after glFinish exception");
                    checkWaitInvariants(5L, waitsStarted, wrapCount, waitStartedNs);

                    // 5. Subsequent wrap still runs normally (FrameStreamSync was not disabled).
                    waitCalls.setInt(null, 0);
                    finishCalls.setInt(null, 0);
                    finishThrows.setBoolean(null, false);
                    waitResult.setInt(null, GL_CONDITION_SATISFIED);
                    beforeReserve.invoke(null, 64L, 4);
                    check(waitCalls.getInt(null) == 1 && finishCalls.getInt(null) == 0, "subsequent wrap should recover");
                    check(!(boolean) layoutFailed.invoke(null), "layoutFailed must remain false after recovery");
                    checkWaitInvariants(6L, waitsStarted, wrapCount, waitStartedNs);

                    // 6. Fall back to the original fields when the fast getters are unavailable.
                    for (String name : List.of("bufferGetter", "sizeGetter", "headGetter", "frameBytesGetter")) {
                        Field getter = field(sync, name);
                        check(getter.get(null) instanceof java.lang.invoke.MethodHandle, "missing " + name);
                        getter.set(null, null);
                    }
                    beforeReserve.invoke(null, 64L, 4);
                    check(waitCalls.getInt(null) == 2, "fallback missed wrap");
                    checkWaitInvariants(7L, waitsStarted, wrapCount, waitStartedNs);

                    // 7. Genuine reflection/layout error still sets layoutFailed=true.
                    Object buffer = field(sync, "bufferField").get(null);
                    field(sync, "bufferField").set(null, arcConfig.getDeclaredField("debugScope"));
                    beforeReserve.invoke(null, 64L, 4);
                    check((boolean) layoutFailed.invoke(null), "reflection error must still set layoutFailed");
                    check(!(boolean) layoutOk.invoke(null), "layoutOk must become false after reflection error");
                    field(sync, "bufferField").set(null, buffer);
                    beforeReserve.invoke(null, 64L, 4);
                    check(waitCalls.getInt(null) == 2, "cached field bypassed layout failure");
                    checkWaitInvariants(7L, waitsStarted, wrapCount, waitStartedNs);
                } finally {
                    ((ExecutorService) field(arcDiag, "IO").get(null)).close();
                }
            }
            for (String mode : List.of("throw", "zero", "delete", "off")) fences(urls, mode);
            barriers(urls);
            System.out.println("PASS: failed layout stops retries, fence retirement and GL hook group isolation");
        } finally {
            try (var walk = Files.walk(tmp)) {
                walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                    try { Files.deleteIfExists(path); } catch (IOException ignored) {}
                });
            }
        }
        System.out.println("PASS: waitForWrapFence has no duplicate glFinish in catch and isolates wait exceptions from layoutFailed");
    }
}
