package viewpoint_arc017;

import java.io.File;
import java.io.FileInputStream;
import java.util.Locale;
import java.util.Properties;
import zombie.ZomboidFileSystem;

public final class ArcConfig {
    static final boolean WINDOWS = System.getProperty("os.name", "").startsWith("Windows");
    static final boolean GL_PLATFORM = WINDOWS || Boolean.getBoolean("arcframe.allowNonWindowsGl");
    public static final boolean FORCE_ALCHEMIST = Boolean.getBoolean("arcframe.forceAlchemist");
    private static final String INDIRECT_OVERRIDE = System.getProperty("arcframe.alchemistIndirect");
    private static final String PUT_OVERRIDE = System.getProperty("arcframe.putBarrier", "");
    static final int GRP_FRAMESTREAM = 0;
    static final int GRP_SHADOWS = 1;
    static final int GRP_LAMPS = 2;
    static final int GRP_SKY = 3;
    static final int GRP_WORLD = 4;
    static final int GRP_POST = 5;
    static final int GRP_COMPUTE = 6;
    private static volatile int failedGroups;

    public static volatile boolean enabled = true;
    public static volatile boolean intelOnly = true;
    public static volatile boolean suppressWarning = false;
    public static volatile boolean corpseNpeFix = true;

    public static volatile boolean frameStreamSync = true;
    public static volatile boolean frameStreamPutBarrier = true;
    static boolean alchemistPingPong = true;
    static volatile Indirect indirect = new Indirect(parseIndirectMode(INDIRECT_OVERRIDE), INDIRECT_OVERRIDE == null ? "default" : "jvm");
    static boolean alchemistGlassWaterGuard = true;
    record VehicleShader(String mode, String source) {}
    static volatile VehicleShader vehicleShader = new VehicleShader("full", "default");
    static final String vehicleAtBoot;
    static boolean skipLayersAtBoot;
    static volatile boolean skipLayersRequested;
    public static volatile int ringSizeMiB = 256;
    public static volatile boolean shadowBarriers = true;
    public static volatile boolean carLampBarriers = true;
    public static volatile boolean skyCloudBarriers = true;
    public static volatile boolean worldBarriers = true;
    public static volatile boolean postBarriers = true;
    public static volatile boolean computeBarriers = true;
    public static volatile boolean disableFrameBetween = true;
    private static boolean safeAtBoot;
    private static volatile boolean frameBetweenBlocked;

    public static volatile boolean epipolarFix = true;
    public static volatile boolean tessellationFix = true;
    public static volatile boolean modelSkinFix = true;

    public static volatile boolean debugLog = false;
    static boolean showStatusToast;
    public static volatile String debugScope = "all";
    public static volatile int debugIntervalSec = 15;

    static {
        loadEarlyFromViewpointLive();
        loadVehicleShader(System.getProperty("arcframe.alchemistVehicleShader"), "jvm");
        vehicleAtBoot = vehicleShader.mode;
        skipLayersRequested = skipLayersAtBoot;
        alchemistPingPong = bool(System.getProperties(), "arcframe.alchemistPingPong", alchemistPingPong);
        alchemistGlassWaterGuard = bool(System.getProperties(), "arcframe.alchemistGlassWater", alchemistGlassWaterGuard);
        setPutBarrier(frameStreamPutBarrier);
        refreshFrameBetweenBlocked();
    }

    private ArcConfig() {}

    // Viewpoint owns these live options. Keep them off until the add-on is enabled.
    public static void setDisplay(boolean toast, boolean telemetry) {
        showStatusToast = toast;
        GpuTelemetry.setEnabled(telemetry);
    }

    public static boolean arcSafe() {
        return safeAtBoot && isEnabled();
    }

    public static boolean frameBetweenBlocked() {
        return frameBetweenBlocked;
    }

    // Settings and GL probe publication can race. Never request a context from a settings thread.
    static synchronized void refreshFrameBetweenBlocked() {
        frameBetweenBlocked = arcSafe() || (disableFrameBetween && glActiveSnapshot());
    }

    static boolean glActiveSnapshot() {
        var gpu = ArcGpu.detected();
        return GL_PLATFORM && (!intelOnly || (gpu != null && gpu.family().isArc())) && isEnabled();
    }

    public static boolean isEnabled() {
        return enabled && ArcCompatibility.supported();
    }

    public static boolean glActive() {
        return GL_PLATFORM && isEnabled() && (!intelOnly || ArcGpu.isIntelArc());
    }

    public static boolean alchemistSupported() {
        return GL_PLATFORM && enabled && ArcCompatibility.status() == ArcCompatibility.Status.CANDIDATE_42_23_0172;
    }

    public static boolean alchemistActive() {
        return alchemistSupported() && (ArcGpu.isAlchemist() || FORCE_ALCHEMIST) && glActiveSnapshot();
    }

    public static boolean alchemistPingPongActive() {
        return alchemistActive() && alchemistPingPong;
    }

    public static boolean alchemistGlassWaterActive() {
        return alchemistActive() && alchemistGlassWaterGuard;
    }

    private static void loadVehicleShader(String raw, String source) {
        if (raw == null) return;
        String mode = raw.trim().toLowerCase(Locale.ROOT);
        if (mode.equals("full") || mode.equals("early_z") || mode.equals("off")) vehicleShader = new VehicleShader(mode, source);
    }

    static synchronized void setVehicleShader(String mode, VehicleShader beforePoll) {
        if (vehicleShader.source.equals("jvm") || vehicleShader.mode.equals(mode)) return;
        if (beforePoll == null || beforePoll == vehicleShader) loadVehicleShader(mode, "ui");
    }

    static String parseIndirectMode(String raw) {
        return switch (raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT)) {
            case "dedicated_bo" -> "dedicated_bo";
            case "stock" -> "stock";
            default -> "direct";
        };
    }

    // A draw keeps one selection until it returns. Only the GL thread writes its failure mask.
    static final class Indirect {
        final String mode, source;
        volatile int disabledSites;

        Indirect(String mode, String source) {
            this.mode = mode;
            this.source = source;
        }
    }

    static synchronized void setIndirectMode(String mode, Indirect beforePoll) {
        if (INDIRECT_OVERRIDE != null || indirect.mode.equals(mode)) return;
        // A listener can publish a newer selection while the render thread reads the other options.
        if (beforePoll != null && beforePoll != indirect) return;
        if ("direct".equals(mode) || "dedicated_bo".equals(mode) || "stock".equals(mode))
            indirect = new Indirect(mode, "ui");
    }

    public static String alchemistIndirectMode() { return indirect.mode; }

    public static boolean alchemistDirectDrawActive() {
        return indirect.mode.equals("direct") && alchemistActive();
    }

    public static boolean alchemistDedicatedIndirectActive() {
        return indirect.mode.equals("dedicated_bo") && alchemistActive();
    }

    static void setPutBarrier(boolean enabled) {
        if ("false".equalsIgnoreCase(PUT_OVERRIDE)) enabled = false;
        else if ("true".equalsIgnoreCase(PUT_OVERRIDE)) enabled = true;
        if (frameStreamPutBarrier == enabled) return;
        frameStreamPutBarrier = enabled;
        System.out.println("[ArcFrame] frameStreamPutBarrier=" + enabled + " (FrameStream.put 0x2049)");
    }

    static int failedGroups() {
        return failedGroups;
    }

    static boolean groupFailed(int group) {
        return (failedGroups & (1 << group)) != 0;
    }

    // Live settings are polled repeatedly; a GL failure lasts for the session.
    static synchronized void disableGroup(int group, Throwable failure) {
        if (groupFailed(group)) return;
        failedGroups |= 1 << group;
        System.out.println("[ArcFrame] Disabled GL hook group " + group + " for this session: " + failure);
    }

    public static boolean groupActive(int group) {
        if (groupFailed(group) || !glActive()) {
            return false;
        }
        return switch (group) {
            case GRP_FRAMESTREAM -> frameStreamSync;
            case GRP_SHADOWS -> shadowBarriers;
            case GRP_LAMPS -> carLampBarriers;
            case GRP_SKY -> skyCloudBarriers;
            case GRP_WORLD -> worldBarriers;
            case GRP_POST -> postBarriers;
            case GRP_COMPUTE -> computeBarriers;
            default -> true;
        };
    }

    static File cacheDir() {
        try {
            String dir = ZomboidFileSystem.instance.getCacheDir();
            if (dir != null && !dir.isBlank()) return new File(dir);
        } catch (RuntimeException | LinkageError unavailable) {
            // Offline or before the game filesystem is ready.
        }
        return new File(System.getProperty("user.home"), "Zomboid");
    }

    /**
     * Reads saved addon.intel_arc_fix.* keys from viewpoint-live.properties on JVM boot
     * so early shader/startup patches respect user preferences before Lua initializes.
     */
    private static void loadEarlyFromViewpointLive() {
        try {
            File f = new File(cacheDir(), "viewpoint-live.properties");
            if (!f.isFile()) {
                return;
            }
            Properties p = new Properties();
            try (FileInputStream in = new FileInputStream(f)) {
                p.load(in);
            }
            String pref = "addon.intel_arc_fix.";
            enabled = bool(p, pref + "enabled", true);
            intelOnly = bool(p, pref + "intelOnly", true);
            suppressWarning = bool(p, pref + "suppressWarning", false);
            corpseNpeFix = bool(p, pref + "corpseNpeFix", true);
            frameStreamSync = bool(p, pref + "frameStreamSync", true);
            frameStreamPutBarrier = !"false".equalsIgnoreCase(p.getProperty(pref + "frameStreamPutBarrier", "").trim());
            alchemistPingPong = bool(p, pref + "alchemistPingPong", true);
            String savedMode = p.getProperty(pref + "alchemistIndirectMode");
            if (INDIRECT_OVERRIDE == null && savedMode != null) indirect = new Indirect(parseIndirectMode(savedMode), "ui");
            alchemistGlassWaterGuard = bool(p, pref + "alchemistGlassWaterGuard", true);
            loadVehicleShader(p.getProperty(pref + "alchemistVehicleShader"), "ui");
            skipLayersAtBoot = bool(p, pref + "skipInvisibleLayers", false);
            ringSizeMiB = clampInt(p, pref + "ringSizeMiB", 256, 64, 512);
            shadowBarriers = bool(p, pref + "shadowBarriers", true);
            carLampBarriers = bool(p, pref + "carLampBarriers", true);
            skyCloudBarriers = bool(p, pref + "skyCloudBarriers", true);
            worldBarriers = bool(p, pref + "worldBarriers", true);
            postBarriers = bool(p, pref + "postBarriers", true);
            computeBarriers = bool(p, pref + "computeBarriers", true);
            disableFrameBetween = bool(p, pref + "disableFrameBetween", true);
            safeAtBoot = bool(p, pref + "arcSafe", false);
            epipolarFix = bool(p, pref + "epipolarFix", true);
            tessellationFix = bool(p, pref + "tessellationFix", true);
            modelSkinFix = bool(p, pref + "modelSkinFix", true);
            debugLog = bool(p, pref + "debugLog", false);
            String scope = p.getProperty(pref + "debugScope");
            if (scope != null && !scope.isBlank()) {
                debugScope = scope.trim();
            }
            debugIntervalSec = clampInt(p, pref + "debugIntervalSec", 15, 5, 60);
        } catch (Throwable ignored) {
            // Fall back to safe defaults
        }
    }

    private static boolean bool(Properties p, String k, boolean def) {
        String v = p.getProperty(k);
        return v == null ? def : Boolean.parseBoolean(v.trim());
    }

    private static int clampInt(Properties p, String k, int def, int min, int max) {
        String v = p.getProperty(k);
        if (v == null) {
            return def;
        }
        try {
            int n = (int) Math.round(Double.parseDouble(v.trim()));
            return Math.max(min, Math.min(max, n));
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
