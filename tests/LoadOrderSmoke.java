package viewpoint_arc017;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.concurrent.ExecutorService;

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
        URL fixtures = Path.of(args[0]).toUri().toURL(), jar = Path.of(args[1]).toUri().toURL();
        String actual = Files.isDirectory(Path.of(args[1])) ? ArcBuildInfo.UNKNOWN : HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(Path.of(args[1]))));
        var expected = ArcCompatibility.check(42, 23, 0, actual);
        for (boolean late : new boolean[]{true, false}) {
            try (var loader = new LoadOrderSmoke()) {
                loader.addURL(fixtures);
                if (!late) loader.addURL(jar);
                var main = loader.loadClass("viewpoint_arc017.Main");
                main.getMethod("main", String[].class).invoke(null, (Object) new String[0]);
                if (late) {
                    if (!loader.status().contains("not on classpath")) throw new AssertionError(loader.status());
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
                ((ExecutorService) io.get(null)).close();
            }
        }
        System.out.println("PASS: Viewpoint first and ArcFrame first, same SHA gate");
    }
}
