package viewpoint_arc017;

import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.CodeSource;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ArcBuildInfo {
    private static final Pattern WINDOWS_BUILD = Pattern.compile("\\b[0-9]+\\.[0-9]+\\.[0-9]+\\.[0-9]+\\b");
    static final String UNKNOWN = "unavailable";
    static final String MISSING = "viewpoint.Main not on classpath";
    static volatile String patchSha = UNKNOWN;
    static volatile String viewpointSha = UNKNOWN;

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

    private static String shaOf(Class<?> type) {
        try {
            CodeSource code = type.getProtectionDomain().getCodeSource();
            if (code == null || code.getLocation() == null) return UNKNOWN;
            URI uri = code.getLocation().toURI();
            if (!"file".equals(uri.getScheme())) return UNKNOWN;
            Path path = Path.of(uri);
            if (!Files.isRegularFile(path)) return UNKNOWN;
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
