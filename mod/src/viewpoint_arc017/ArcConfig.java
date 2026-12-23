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

    public static volatile boolean enabled, intelOnly, suppressWarning, corpseNpeFix;
    public static volatile boolean frameStreamSync, frameStreamPutBarrier;
    static final boolean alchemistPingPong, alchemistGlassWaterGuard;
    static volatile Indirect indirect = new Indirect(parseIndirectMode(INDIRECT_OVERRIDE), INDIRECT_OVERRIDE == null ? "default" : "jvm");
    record VehicleShader(String mode, String source) {}
    static volatile VehicleShader vehicleShader = new VehicleShader(ArcSetting.alchemistVehicleShader.fallback, "default");
    static final String vehicleAtBoot;
    static final boolean skipLayersAtBoot;
    static volatile boolean skipLayersRequested;
    public static volatile int ringSizeMiB;
    public static volatile boolean shadowBarriers, carLampBarriers, skyCloudBarriers;
    public static volatile boolean worldBarriers, postBarriers, computeBarriers, disableFrameBetween;
    private static boolean safeAtBoot;
    private static volatile boolean frameBetweenBlocked;

    public static volatile boolean epipolarFix, tessellationFix, modelSkinFix;
    public static volatile boolean debugLog;
    static volatile boolean showStatusToast;
    public static volatile String debugScope;
    public static volatile int debugIntervalSec;

    static {
        Properties p = loadEarlyFromViewpointLive();
        enabled = ArcSetting.enabled.toggle(p);
        intelOnly = ArcSetting.intelOnly.toggle(p);
        suppressWarning = ArcSetting.suppressWarning.toggle(p);
        corpseNpeFix = ArcSetting.corpseNpeFix.toggle(p);
        frameStreamSync = ArcSetting.frameStreamSync.toggle(p);
        frameStreamPutBarrier = ArcSetting.frameStreamPutBarrier.toggle(p);
        String savedMode = ArcSetting.alchemistIndirectMode.saved(p);
        if (INDIRECT_OVERRIDE == null && savedMode != null) indirect = new Indirect(parseIndirectMode(savedMode), "ui");
        loadVehicleShader(ArcSetting.alchemistVehicleShader.saved(p), "ui");
        loadVehicleShader(System.getProperty("arcframe.alchemistVehicleShader"), "jvm");
        vehicleAtBoot = vehicleShader.mode;
        skipLayersAtBoot = ArcSetting.skipInvisibleLayers.toggle(p);
        skipLayersRequested = skipLayersAtBoot;
        alchemistPingPong = toggle(System.getProperty("arcframe.alchemistPingPong"), ArcSetting.alchemistPingPong.toggle(p));
        alchemistGlassWaterGuard = toggle(System.getProperty("arcframe.alchemistGlassWater"), ArcSetting.alchemistGlassWaterGuard.toggle(p));
        ringSizeMiB = clampInt(p, ArcSetting.ringSizeMiB, 64, 512);
        shadowBarriers = ArcSetting.shadowBarriers.toggle(p);
        carLampBarriers = ArcSetting.carLampBarriers.toggle(p);
        skyCloudBarriers = ArcSetting.skyCloudBarriers.toggle(p);
        worldBarriers = ArcSetting.worldBarriers.toggle(p);
        postBarriers = ArcSetting.postBarriers.toggle(p);
        computeBarriers = ArcSetting.computeBarriers.toggle(p);
        disableFrameBetween = ArcSetting.disableFrameBetween.toggle(p);
        safeAtBoot = ArcSetting.arcSafe.toggle(p);
        epipolarFix = ArcSetting.epipolarFix.toggle(p);
        tessellationFix = ArcSetting.tessellationFix.toggle(p);
        modelSkinFix = ArcSetting.modelSkinFix.toggle(p);
        debugLog = ArcSetting.debugLog.toggle(p);
        debugScope = scope(ArcSetting.debugScope.saved(p));
        debugIntervalSec = clampInt(p, ArcSetting.debugIntervalSec, 5, 60);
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
            default -> ArcSetting.alchemistIndirectMode.fallback;
        };
    }

    // A draw keeps one selection until it returns. Only the GL thread writes its failure mask.
    static final class Indirect {
        final String mode, source;
        final FrameIntervals intervals = new FrameIntervals();
        volatile int disabledSites;

        Indirect(String mode, String source) {
            this.mode = mode;
            this.source = source;
        }

        String label() {
            if (!alchemistActive()) return "Stock";
            return switch (mode) { case "direct" -> "Direct"; case "dedicated_bo" -> "Dedicated BO"; default -> "Stock"; };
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
    private static Properties loadEarlyFromViewpointLive() {
        Properties p = new Properties();
        try {
            File f = new File(cacheDir(), "viewpoint-live.properties");
            if (!f.isFile()) return p;
            try (FileInputStream in = new FileInputStream(f)) {
                p.load(in);
            }
        } catch (Exception | LinkageError unavailable) {
            p.clear();
        }
        return p;
    }

    static boolean toggle(String raw, boolean fallback) {
        if (raw == null) return fallback;
        String s = raw.trim();
        if ("true".equalsIgnoreCase(s)) return true;
        if ("false".equalsIgnoreCase(s)) return false;
        return fallback;
    }

    static String scope(String raw) {
        String scope = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        return switch (scope) {
            case "framestream", "shadows", "lamps", "sky", "world", "post", "compute", "shaders", "corpse" -> scope;
            default -> ArcSetting.debugScope.fallback;
        };
    }

    static int bounded(double value, int fallback, int min, int max) {
        return Double.isFinite(value) ? Math.clamp(Math.round(value), min, max) : fallback;
    }

    private static int clampInt(Properties p, ArcSetting key, int min, int max) {
        int def = Integer.parseInt(key.fallback);
        String v = key.saved(p);
        if (v == null) {
            return def;
        }
        try {
            return bounded(Double.parseDouble(v.trim()), def, min, max);
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
