package viewpoint_arc017;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import javax.tools.ToolProvider;

public final class CompatibilitySmoke {
    private static final String VIEWPOINT_0171 =
            "912c196630a3d881f75aa393a211ee0b70637f5336aaa4cb023ca1338cddf3fa";
    private static final String VIEWPOINT_0172 =
            "5094c574ec906308dfdad8fbba67c63ba7dbbb2364f1647093fa43772082c485";

    private CompatibilitySmoke() {}

    public static void main(String[] args) throws Exception {
        expect(ArcCompatibility.Status.BASELINE_42_22, 42, 22, 0, null);
        expect(ArcCompatibility.Status.BASELINE_42_22, 42, 22, 2, null);
        expect(ArcCompatibility.Status.CANDIDATE_42_23, 42, 23, 0, VIEWPOINT_0171);
        String december20 = "2acbefd11a7676c28efa661d440967c75ae992156b6ea52b2b35b38597f7f4bc";
        expect(ArcCompatibility.Status.CANDIDATE_42_23_0172, 42, 23, 0, december20);
        expect(ArcCompatibility.Status.VIEWPOINT_UNSUPPORTED, 42, 23, 0, december20.substring(0, 63) + "d");
        expect(ArcCompatibility.Status.VIEWPOINT_UNSUPPORTED, 42, 23, 0, december20 + " ");
        expect(ArcCompatibility.Status.GAME_UNSUPPORTED, 42, 23, 1, december20);
        var current = ArcCompatibility.check(42, 23, 0, VIEWPOINT_0172);
        if (!current.supported || !current.detail.contains("0.1.7.2")) {
            throw new AssertionError("42.23.0 + Viewpoint 0.1.7.2: " + current.detail);
        }
        expect(ArcCompatibility.Status.VIEWPOINT_UNSUPPORTED, 42, 23, 0, VIEWPOINT_0172.substring(0, 63) + "6");
        expect(ArcCompatibility.Status.GAME_UNSUPPORTED, 42, 23, 1, VIEWPOINT_0172);
        expect(ArcCompatibility.Status.VIEWPOINT_UNSUPPORTED, 42, 23, 0, null);
        expect(ArcCompatibility.Status.VIEWPOINT_UNSUPPORTED, 42, 23, 0, "different");
        expect(ArcCompatibility.Status.GAME_UNSUPPORTED, 42, 23, 1, VIEWPOINT_0171);
        expect(ArcCompatibility.Status.GAME_UNSUPPORTED, 42, 24, 0, VIEWPOINT_0171);
        expect(ArcCompatibility.Status.GAME_UNSUPPORTED, 42, 21, 0, VIEWPOINT_0171);
        expect(ArcCompatibility.Status.GAME_UNSUPPORTED, 43, 0, 0, VIEWPOINT_0171);
        System.out.println("PASS: baseline 42.22, pinned 42.23.0, fail-closed unknown builds");
        cacheDir();
        tessellation();
    }

    private static void cacheDir() throws Exception {
        String home = System.getProperty("user.home");
        Path tmp = Files.createTempDirectory("arcframe-cache-");
        try {
            System.setProperty("user.home", tmp.toString());
            Path custom = Files.createDirectory(tmp.resolve("custom cache"));
            Path fallback = Files.createDirectory(tmp.resolve("Zomboid"));
            String file = "viewpoint-live.properties", key = "addon.intel_arc_fix.ringSizeMiB=";
            Files.writeString(fallback.resolve(file), key + "128\naddon.intel_arc_fix.alchemistPingPong=false"
                    + "\naddon.intel_arc_fix.alchemistGlassWaterGuard=false");
            Files.writeString(custom.resolve(file), key + "384\naddon.intel_arc_fix.frameStreamPutBarrier=false");
            if (ArcConfig.ringSizeMiB != 128) throw new AssertionError("missing game class fallback");
            if (ArcConfig.alchemistPingPong || ArcConfig.alchemistGlassWaterGuard) throw new AssertionError("saved Alchemist settings");

            Path source = Files.writeString(tmp.resolve("ZomboidFileSystem.java"), """
                    package zombie;
                    public class ZomboidFileSystem {
                        public static final ZomboidFileSystem instance = new ZomboidFileSystem();
                        public static String dir;
                        public String getCacheDir() {
                            if (dir == null) throw new IllegalStateException("early init");
                            return dir;
                        }
                    }
                    """);
            if (ToolProvider.getSystemJavaCompiler().run(null, null, null, "-d", tmp.toString(), source.toString()) != 0)
                throw new AssertionError("cache directory double");
            URL[] urls = {tmp.toUri().toURL(), ArcConfig.class.getProtectionDomain().getCodeSource().getLocation()};
            for (boolean ready : new boolean[]{true, false}) {
                try (var loader = new URLClassLoader(urls, ClassLoader.getPlatformClassLoader())) {
                    if (ready) loader.loadClass("zombie.ZomboidFileSystem").getField("dir").set(null, custom.toString());
                    int ring = loader.loadClass("viewpoint_arc017.ArcConfig").getField("ringSizeMiB").getInt(null);
                    if (ring != (ready ? 384 : 128)) throw new AssertionError("cache ready=" + ready + ", ring=" + ring);
                    boolean put = loader.loadClass("viewpoint_arc017.ArcConfig").getField("frameStreamPutBarrier").getBoolean(null);
                    if (put == ready) throw new AssertionError("saved put barrier, cache ready=" + ready);
                    var bridge = loader.loadClass("viewpoint_arc017.ArcBridge");
                    bridge.getMethod("dumpNow").invoke(null);
                    var io = loader.loadClass("viewpoint_arc017.ArcDiagnostics").getDeclaredField("IO");
                    io.setAccessible(true);
                    ((java.util.concurrent.ExecutorService) io.get(null)).submit(() -> {}).get(5, java.util.concurrent.TimeUnit.SECONDS);
                    String status = (String) bridge.getMethod("reportResult").invoke(null);
                    try (var files = Files.newDirectoryStream(ready ? custom : fallback, "viewpoint-arc-report-*.txt")) {
                        Path report = files.iterator().next();
                        if (!status.contains(report.toString()) || Files.readString(report).contains(tmp.toString()))
                            throw new AssertionError("cache status or TXT privacy: " + status);
                    }
                }
            }
        } finally {
            System.setProperty("user.home", home);
            try (var paths = Files.walk(tmp)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
        System.out.println("PASS: custom cache directory, early init and missing game fallback");
    }

    private static void tessellation() throws Exception {
        var current = Class.forName("viewpoint_arc017.ArcCompatibility$Runtime").getDeclaredField("current");
        current.setAccessible(true);
        current.set(null, ArcCompatibility.Status.CANDIDATE_42_23_0172);
        int id = ArcDiagnostics.P_TESS_EVAL;
        String extension = "#extension GL_ARB_tessellation_shader : require\r\n";
        String body = "#extension GL_ARB_shader_storage_buffer_object : enable\r\nvoid main() {}\r\n";
        for (String profile : new String[]{"", " core", " compatibility"}) {
            String upgraded = "\r\n\t#version 400" + profile + "\r\n" + body;
            String out = ShaderFix.patchTessellation("\r\n\t#version 330" + profile + "\r\n" + extension + body, id);
            if (!upgraded.equals(out) || !"APPLIED".equals(ShaderFix.snapshot()[7])) throw new AssertionError(out);
            if (!out.equals(ShaderFix.patchTessellation(out, id)) || !"ALREADY PRESENT".equals(ShaderFix.snapshot()[7]))
                throw new AssertionError("non-idempotent upgrade: #version 330" + profile);
        }
        String cleaned = ShaderFix.patchTessellation("#version 400\r\n" + extension + body, id);
        if (!("#version 400\r\n" + body).equals(cleaned) || !"ALREADY PRESENT".equals(ShaderFix.snapshot()[7]))
            throw new AssertionError(cleaned);
        for (String invalid : new String[]{"#version 330 core_extra", "#version 400 core_extra", "// #version 330 core"}) {
            String original = invalid + "\r\n" + extension + body;
            if (!original.equals(ShaderFix.patchTessellation(original, id)) || !"PATTERN MISMATCH".equals(ShaderFix.snapshot()[7])
                    || ArcDiagnostics.count(id) != 3L) throw new AssertionError("false upgrade: " + invalid);
        }
        System.out.println("PASS: tessellation profiles, leading whitespace, idempotency and guarded extension removal");
    }

    private static void expect(ArcCompatibility.Status expected, int major, int minor, int patch, String sha) {
        var actual = ArcCompatibility.check(major, minor, patch, sha);
        if (actual != expected) {
            throw new AssertionError(major + "." + minor + "." + patch + ": expected " + expected + ", got " + actual);
        }
    }
}
