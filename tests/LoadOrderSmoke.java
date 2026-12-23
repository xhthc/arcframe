package viewpoint_arc017;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.concurrent.ExecutorService;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

// Only resolve viewpoint.Main without initialization. Never invoke the game's or Viewpoint's entry point.
public final class LoadOrderSmoke extends URLClassLoader {
    private LoadOrderSmoke() {
        super(new URL[]{Main.class.getProtectionDomain().getCodeSource().getLocation()}, getPlatformClassLoader());
    }

    private String status() throws Exception {
        return (String) loadClass("viewpoint_arc017.ArcBridge").getMethod("compatibilityStatus").invoke(null);
    }

    public static void main(String[] args) throws Exception {
        System.setProperty("arcframe.allowNonWindowsGl", "true");
        URL fixtures = Path.of(args[0]).toUri().toURL();
        Path verified = Path.of(args[1]);
        exercise(fixtures, verified, null);
        Path home = Path.of(System.getProperty("user.home"));
        byte[] entry;
        try (var zip = new ZipFile(verified.toFile())) {
            entry = zip.getInputStream(zip.getEntry("viewpoint/Main.class")).readAllBytes();
        }
        Path classes = Files.createDirectories(home.resolve("unpacked/viewpoint"));
        Files.write(classes.resolve("Main.class"), entry);
        exercise(fixtures, classes.getParent(), null);
        String header = "version= 0.1.7.2 \n#";
        String limit = header + "x".repeat(4096 - header.length());
        for (String metadata : new String[]{limit, limit + "x", null, "version=bad\\uFFFF", "version=\\uXYZ0", "version=corrupt",
                "version=" + "x".repeat(33), "version=0.1\\nprivate", "version=C:/Users/TestUser", "version=0.1\u00ff"}) {
            Path file = Files.createTempFile(home, "unverified-", ".jar");
            try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
                zip.putNextEntry(new ZipEntry("viewpoint/Main.class"));
                zip.write(entry);
                if (metadata != null) {
                    var properties = new ZipEntry("viewpoint/build.properties");
                    byte[] data = metadata.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
                    var crc = new java.util.zip.CRC32();
                    crc.update(data);
                    properties.setMethod(ZipEntry.STORED);
                    properties.setSize(data.length);
                    properties.setCrc(crc.getValue());
                    zip.putNextEntry(properties);
                    zip.write(data);
                }
            }
            if ("version=corrupt".equals(metadata)) {
                byte[] bytes = Files.readAllBytes(file);
                int at = new String(bytes, java.nio.charset.StandardCharsets.ISO_8859_1).indexOf(metadata);
                bytes[at + 8] ^= 1; // Still a valid version string, but the ZIP CRC no longer matches.
                Files.write(file, bytes);
            }
            exercise(fixtures, file, limit.equals(metadata) ? "0.1.7.2" : "unavailable");
        }
        System.out.println("PASS: both load orders, missing/unavailable, bounded metadata, one mismatch log, skipped TXT and clipboard");
    }

    private static void exercise(URL fixtures, Path path, String version) throws Exception {
        URL jar = path.toUri().toURL();
        String actual = Files.isDirectory(path) ? ArcBuildInfo.UNKNOWN : HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)));
        var expected = ArcCompatibility.check(42, 23, 0, actual);
        if ((version != null) != (expected == ArcCompatibility.Status.VIEWPOINT_UNSUPPORTED)) throw new AssertionError(expected);
        for (boolean late : new boolean[]{true, false}) {
            var log = new java.io.ByteArrayOutputStream();
            var saved = System.out;
            try (var loader = new LoadOrderSmoke(); var stream = new java.io.PrintStream(log)) {
                System.setOut(stream);
                loader.addURL(fixtures);
                if (!late) loader.addURL(jar);
                var main = loader.loadClass("viewpoint_arc017.Main");
                main.getMethod("main", String[].class).invoke(null, (Object) new String[0]);
                if (late) {
                    if (!loader.status().contains("not on classpath")) throw new AssertionError(loader.status());
                    if (log.toString().contains("[VIEWPOINT_UNSUPPORTED]")) throw new AssertionError("premature fingerprint");
                    var guard = loader.loadClass("viewpoint_arc017.ArcConfig").getMethod("frameBetweenBlocked");
                    loader.loadClass("viewpoint_arc017.ArcBridge").getMethod("setGeneral", boolean.class, boolean.class,
                            boolean.class, boolean.class).invoke(null, true, false, false, true);
                    if ((boolean) guard.invoke(null)) throw new AssertionError("blocked before compatibility check");
                    loader.addURL(jar);
                    var entry = loader.loadClass("viewpoint_arc017.Patch_ViewpointStartup");
                    entry.getMethod("enter", String[].class).invoke(null, (Object) new String[0]);
                    if ((boolean) guard.invoke(null) != expected.supported) throw new AssertionError("stale guard after compatibility retry");
                }
                var info = loader.loadClass("viewpoint_arc017.ArcBuildInfo").getDeclaredField("viewpointSha");
                info.setAccessible(true);
                String sha = (String) info.get(null);
                if (!actual.equals(sha) || !loader.status().endsWith(expected.detail)) {
                    throw new AssertionError("late=" + late + ": " + loader.status() + ", SHA=" + sha);
                }
                var io = loader.loadClass("viewpoint_arc017.ArcDiagnostics").getDeclaredField("IO");
                io.setAccessible(true);
                if (version != null) {
                    main.getMethod("main", String[].class).invoke(null, (Object) new String[0]);
                    main.getMethod("onViewpointStartup").invoke(null);
                    String line = "Viewpoint " + version + " | SHA-256 " + actual + " | PZ 42.23.0 | ArcFrame 1.1.6";
                    String prefix = "[ArcFrame][VIEWPOINT_UNSUPPORTED] ";
                    if (!log.toString().lines().filter(s -> s.contains("[VIEWPOINT_UNSUPPORTED]")).toList().equals(java.util.List.of(prefix + line))
                            || ((java.util.concurrent.ScheduledThreadPoolExecutor) io.get(null)).getTaskCount() != 0)
                        throw new AssertionError(log);
                    ReportSmoke.verifyFingerprint(loader, line, (ExecutorService) io.get(null));
                } else if (log.toString().contains("[VIEWPOINT_UNSUPPORTED]")) throw new AssertionError(log);
                ((ExecutorService) io.get(null)).close();
            } finally {
                System.setOut(saved);
            }
        }
    }
}
