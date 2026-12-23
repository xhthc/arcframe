package viewpoint_arc017;

import java.util.Properties;
import java.util.StringJoiner;

/** Enum names are the persisted 1.1.4 keys. PanelSmoke checks the host schema against every entry. */
enum ArcSetting {
    enabled("Activation", "true", false),
    showStatusToast("Activation", "true", false),
    intelOnly("Activation", "true", false),
    corpseNpeFix("Activation", "true", false),
    arcSafe("Activation", "false", true),
    disableFrameBetween("Activation", "true", false),
    frameStreamSync("FrameStream", "true", false),
    frameStreamPutBarrier("FrameStream", "true", false),
    ringSizeMiB("FrameStream", "256", true),
    shadowBarriers("Barriers", "true", false),
    carLampBarriers("Barriers", "true", false),
    skyCloudBarriers("Barriers", "true", false),
    worldBarriers("Barriers", "true", false),
    postBarriers("Barriers", "true", false),
    computeBarriers("Barriers", "true", false),
    skipInvisibleLayers("Clothing", "false", true),
    alchemistPingPong("Alchemist", "true", true),
    alchemistIndirectMode("Alchemist", "direct", false),
    alchemistGlassWaterGuard("Alchemist", "true", true),
    alchemistVehicleShader("Alchemist", "full", true),
    suppressWarning("Battlemage", "false", false),
    epipolarFix("Shaders", "true", true),
    tessellationFix("Shaders", "true", true),
    modelSkinFix("Shaders", "true", true),
    debugLog("Diagnostics", "false", false),
    debugScope("Diagnostics", "all", false),
    debugIntervalSec("Diagnostics", "15", false),
    fullGpuTelemetry("Diagnostics", "false", false);

    enum Scope { ALL, ALCHEMIST, BATTLEMAGE }
    static final String BO_WARNING = "Experimental. A580 (32.0.101.9261) reported ~6x worse p95 at offset 0. A/B test 1.1.6 ring uploads vs Direct. Return to Direct if slower, flickering or missing vehicles.";
    static final String FG_WARNING = "WARNING: On 8 GB cards, Frame Generation can use ~1.5-2.0 GiB extra VRAM. To save memory, disable FG or enable Arc Safe and restart.";
    final String section, fallback;
    final Scope gpuScope;
    final boolean requiresRestart, experimental;

    ArcSetting(String section, String fallback, boolean requiresRestart) {
        this.section = section;
        this.fallback = fallback;
        this.requiresRestart = requiresRestart;
        gpuScope = switch (section) {
            case "Alchemist" -> Scope.ALCHEMIST;
            case "Battlemage" -> Scope.BATTLEMAGE;
            default -> Scope.ALL;
        };
        experimental = gpuScope == Scope.ALCHEMIST || section.equals("Clothing");
    }

    String defaultFor(ArcGpu.Adapter gpu) {
        boolean applies = switch (gpuScope) {
            case ALL -> true;
            case ALCHEMIST -> gpu != null && gpu.alchemistFixes();
            case BATTLEMAGE -> gpu != null && gpu.family() == ArcGpu.Family.B;
        };
        return applies ? fallback : "inactive";
    }

    String saved(Properties p) { return p.getProperty("addon.intel_arc_fix." + name()); }

    boolean toggle(Properties p) { return ArcConfig.toggle(saved(p), Boolean.parseBoolean(fallback)); }

    String tooltip() {
        String text = switch (this) {
            case alchemistVehicleShader -> "Full changes body and glass. Early-Z changes glass depth testing only. Applies on shader load. JVM overrides take priority. ";
            case arcSafe -> "Blocks Frame Generation. " + FG_WARNING + " ";
            case alchemistIndirectMode -> "Dedicated BO: " + BO_WARNING + " Stock uses Viewpoint. JVM overrides take priority. ";
            case ringSizeMiB -> "Applies on the next ring allocation. ";
            case epipolarFix, tessellationFix, modelSkinFix -> "Applies when shaders load. ";
            default -> "";
        };
        return text + (experimental && this != alchemistIndirectMode ? "Experimental. " : "") + (requiresRestart ? "Restart required. " : "Live. ") + "Default: " + fallback;
    }

    static String profile(ArcGpu.Adapter gpu, boolean active) {
        if (gpu == null) return "Waiting for GPU detection";
        if (gpu.family() != ArcGpu.Family.A && gpu.family() != ArcGpu.Family.B) return gpu.label() + " | Shared settings";
        String family = gpu.family() == ArcGpu.Family.A ? "Alchemist / A-Series" : "Battlemage / B-Series";
        String profile = ArcConfig.FORCE_ALCHEMIST ? "Alchemist (forced)" : gpu.alchemistFixes() ? "Alchemist"
                : gpu.family() == ArcGpu.Family.B ? "Battlemage" : "Shared";
        return "Intel Arc " + gpu.model() + " (" + family + ") | Profile: " + profile + (active ? "" : " (inactive)");
    }

    static String report(ArcGpu.Adapter gpu, boolean active) {
        var defaults = new StringJoiner(", ");
        var restart = new StringJoiner(", ");
        var experiments = new StringJoiner(", ");
        for (var key : values()) {
            defaults.add(key.name() + "=" + key.defaultFor(gpu));
            if (key.requiresRestart) restart.add(key.name());
            if (key.experimental) experiments.add(key.name());
        }
        return "Detected GPU: " + profile(gpu, active) + "\nProfile defaults: " + defaults
                + "\nRestart required: " + restart + "\nExperimental: " + experiments;
    }
}
