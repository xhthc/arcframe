package viewpoint_arc017;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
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
                            public static boolean finishThrows;
                            public static void glFinish() {
                                finishCalls++;
                                if (finishThrows) throw new IllegalStateException("simulated glFinish failure");
                            }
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
                            public static long glFenceSync(int condition, int flags) { return 42L; }
                            public static void glDeleteSync(long sync) {}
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
                            public static void glMemoryBarrier(int barriers) {}
                        }
                        """),
                write(src, "org/lwjgl/opengl/GL43.java", """
                        package org.lwjgl.opengl;
                        public final class GL43 {
                            public static final int GL_SHADER_STORAGE_BARRIER_BIT = 0x2000;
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

    public static void main(String[] args) throws Exception {
        Path tmp = Files.createTempDirectory("arcframe-fs-fallback-");
        try {
            Path doubles = compileDoubles(tmp);
            URL hookLocation = FrameStreamSync.class.getProtectionDomain().getCodeSource().getLocation();
            try (var loader = new ChildFirstLoader(new URL[]{doubles.toUri().toURL(), hookLocation})) {
                Class<?> gl11 = loader.loadClass("org.lwjgl.opengl.GL11");
                Class<?> gl32 = loader.loadClass("org.lwjgl.opengl.GL32");
                Class<?> compatStatus = loader.loadClass("viewpoint_arc017.ArcCompatibility$Status");
                Class<?> compatRuntime = loader.loadClass("viewpoint_arc017.ArcCompatibility$Runtime");
                Class<?> arcGpu = loader.loadClass("viewpoint_arc017.ArcGpu");
                Class<?> arcConfig = loader.loadClass("viewpoint_arc017.ArcConfig");
                Class<?> arcDiag = loader.loadClass("viewpoint_arc017.ArcDiagnostics");
                Class<?> sync = loader.loadClass("viewpoint_arc017.FrameStreamSync");

                try {
                    Object supported = field(compatStatus, "CANDIDATE_42_23_0172").get(null);
                    field(compatRuntime, "current").set(null, supported);
                    Method identify = arcGpu.getDeclaredMethod("identify", String.class, String.class);
                    identify.setAccessible(true);
                    Object b580 = identify.invoke(null, "Intel", "Intel(R) Arc(TM) B580 Graphics");
                    field(arcGpu, "adapter").set(null, b580);
                    field(arcGpu, "probed").setBoolean(null, true);
                    field(arcConfig, "enabled").setBoolean(null, true);
                    field(arcConfig, "intelOnly").setBoolean(null, true);
                    field(arcConfig, "frameStreamSync").setBoolean(null, true);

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

                    // 6. Genuine reflection/layout error still sets layoutFailed=true.
                    field(sync, "bufferField").set(null, arcConfig.getDeclaredField("debugScope"));
                    beforeReserve.invoke(null, 64L, 4);
                    check((boolean) layoutFailed.invoke(null), "reflection error must still set layoutFailed");
                    check(!(boolean) layoutOk.invoke(null), "layoutOk must become false after reflection error");
                    checkWaitInvariants(6L, waitsStarted, wrapCount, waitStartedNs);
                } finally {
                    ((ExecutorService) field(arcDiag, "IO").get(null)).close();
                }
            }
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
