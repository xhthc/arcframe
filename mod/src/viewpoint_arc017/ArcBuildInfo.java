package viewpoint_arc017;

import java.io.InputStream;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.CodeSource;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Properties;
import java.util.zip.ZipFile;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ArcBuildInfo {
    private static final Pattern WINDOWS_BUILD = Pattern.compile("\\b[0-9]+\\.[0-9]+\\.[0-9]+\\.[0-9]+\\b");
    static final String UNKNOWN = "unavailable";
    static final String MISSING = "viewpoint.Main not on classpath";
    static volatile String patchSha = UNKNOWN;
    static volatile String viewpointSha = UNKNOWN;
    static volatile String fingerprint;

    private ArcBuildInfo() {}

    // Called on the diagnostics worker, not on the render thread.
    static void collect() {
        patchSha = shaOf(Main.class);
        if (ArcCompatibility.status() == ArcCompatibility.Status.BASELINE_42_22) viewpointHash();
    }

    static String viewpointHash() {
        try {
            viewpointSha = shaOf(Class.forName("viewpoint.Main", false, Main.class.getClassLoader()));
        } catch (ClassNotFoundException missing) {
            viewpointSha = MISSING;
        } catch (RuntimeException | LinkageError unavailable) {
            viewpointSha = UNKNOWN;
        }
        return viewpointSha;
    }

    private static Path jarPath(Class<?> type) throws java.net.URISyntaxException {
        CodeSource code = type.getProtectionDomain().getCodeSource();
        if (code == null || code.getLocation() == null) return null;
        URI uri = code.getLocation().toURI();
        return "file".equals(uri.getScheme()) ? Path.of(uri) : null;
    }

    private static String viewpointVersion() {
        try (var zip = new ZipFile(jarPath(Class.forName("viewpoint.Main", false, Main.class.getClassLoader())).toFile())) {
            var entry = zip.getEntry("viewpoint/build.properties");
            if (entry == null || entry.getSize() > 4096) return UNKNOWN;
            try (var in = zip.getInputStream(entry)) {
                byte[] bytes = in.readNBytes(4096);
                var crc = new java.util.zip.CRC32();
                crc.update(bytes);
                if (in.read() != -1 || bytes.length != entry.getSize() || crc.getValue() != entry.getCrc()) return UNKNOWN;
                var text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes));
                var props = new Properties();
                props.load(new java.io.StringReader(text.toString()));
                String version = props.getProperty("version", "").strip();
                return version.matches("[0-9A-Za-z][0-9A-Za-z._+-]{0,31}") ? version : UNKNOWN;
            }
        } catch (Exception | LinkageError unavailable) {
            return UNKNOWN;
        }
    }

    static void prepareFingerprint(int major, int minor, int patch, String sha) {
        fingerprint = "Viewpoint " + viewpointVersion() + " | SHA-256 " + sha
                + " | PZ " + major + "." + minor + "." + patch + " | ArcFrame " + ArcDiagnostics.VERSION;
    }

    private static String shaOf(Class<?> type) {
        try {
            Path path = jarPath(type);
            if (path == null || !Files.isRegularFile(path)) return UNKNOWN;
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream in = Files.newInputStream(path)) {
                byte[] buffer = new byte[32768];
                for (int n; (n = in.read(buffer)) != -1;) digest.update(buffer, 0, n);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (Exception | LinkageError ignored) {
            return UNKNOWN;
        }
    }

    static String driverBuild(String glVersion) {
        Matcher match = WINDOWS_BUILD.matcher(glVersion != null ? glVersion : "");
        return match.find() ? match.group() : UNKNOWN + " (not advertised by OpenGL)";
    }
}
