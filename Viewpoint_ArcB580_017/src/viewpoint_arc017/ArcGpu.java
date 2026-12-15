package viewpoint_arc017;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

public final class ArcGpu {
    private static volatile boolean probed;
    private static volatile boolean intelArc;
    private static volatile String vendor = "unknown";
    private static volatile String renderer = "unknown";
    private static volatile String glVersion = "unknown";
    private static volatile int maxFragUnits = -1;
    private static volatile int maxCombinedUnits = -1;

    private ArcGpu() {}

    public static boolean isIntelArc() {
        if (!probed) {
            probeOnGlThread();
        }
        return intelArc;
    }

    public static void ensureProbed() {
        if (!probed) {
            probeOnGlThread();
        }
    }

    public static boolean hasCurrentGlContext() {
        try {
            return GL.getCapabilities() != null && GLFW.glfwGetCurrentContext() != 0L;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void probeOnGlThread() {
        if (probed || !hasCurrentGlContext()) {
            return;
        }
        try {
            String v = GL11.glGetString(GL11.GL_VENDOR);
            String r = GL11.glGetString(GL11.GL_RENDERER);
            String ver = GL11.glGetString(GL11.GL_VERSION);
            if (v == null && r == null) {
                return;
            }
            vendor = v != null ? v : "unknown";
            renderer = r != null ? r : "unknown";
            glVersion = ver != null ? ver : "unknown";
            maxFragUnits = GL11.glGetInteger(GL20.GL_MAX_TEXTURE_IMAGE_UNITS);
            maxCombinedUnits = GL11.glGetInteger(GL20.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS);
            String vl = vendor.toLowerCase();
            String rl = renderer.toLowerCase();
            intelArc = vl.contains("intel") && (rl.contains("arc") || rl.contains("battlemage") || rl.contains("alchemist"));
            probed = true;
            System.out.println("[Viewpoint ArcB580] GPU detected: " + renderer + " | vendor=" + vendor
                    + " | GL=" + glVersion + " | texUnits=" + maxFragUnits + "/" + maxCombinedUnits
                    + " | IntelArc=" + intelArc
                    + (intelArc ? " (Arc fixes ACTIVE)" : (ArcConfig.intelOnly ? " (non-Arc: GL barriers auto-bypassed)" : " (forced active)")));
        } catch (Throwable ignored) {
            // GL context not current yet
        }
    }

    public static String vendor() { return vendor; }
    public static String renderer() { return renderer; }
    public static String glVersion() { return glVersion; }
    public static int maxFragUnits() { return maxFragUnits; }
    public static int maxCombinedUnits() { return maxCombinedUnits; }
    public static boolean isProbed() { return probed; }
}
