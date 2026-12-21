package arcfixaddon;

import viewpoint.api.Addon;
import viewpoint.api.AddonContext;
import viewpoint.api.SettingsPage;
import viewpoint_arc017.ArcBridge;
import viewpoint_arc017.ArcConfig;

public final class ArcFixAddon implements Addon {
    // Viewpoint polls these suppliers on the main thread, including after a multiplayer Lua reset.
    private static SettingsPage tab(SettingsPage page, String title, String section) {
        return page.tab(title).section(section)
            .value("Patch status", ArcBridge::statusLine)
            .value("Other patches", () -> ArcBridge.gpuValue("conflicts"));
    }

    @Override
    public void enable(AddonContext context) {
        try {
            var settings = context.settings();
            SettingsPage page = settings.page();
            tab(page, "General", "Activation")
                .setting("enabled")
                .setting("showStatusToast")
                .setting("intelOnly")
                .setting("suppressWarning")
                .setting("corpseNpeFix")
                .setting("arcSafe");

            tab(page, "Barriers & Sync", "Ring Buffer")
                .setting("frameStreamSync")
                .setting("frameStreamPutBarrier")
                .setting("ringSizeMiB")
                .setting("alchemistPingPong")
                .value("Buffer ownership", ArcBridge::bufferOwnership)
                .setting("alchemistIndirectMode")
                .setting("disableFrameBetween")
                .section("Shadows & Lamps")
                .setting("shadowBarriers")
                .setting("carLampBarriers")
                .setting("skyCloudBarriers")
                .section("World, Post & Compute")
                .setting("worldBarriers")
                .setting("postBarriers")
                .setting("computeBarriers");

            tab(page, "Shaders", "GLSL Fixes (applied on shader load / pack switch)")
                .setting("epipolarFix")
                .setting("tessellationFix")
                .setting("modelSkinFix")
                .setting("alchemistGlassWaterGuard")
                .setting("alchemistVehicleShader")
                .value("Vehicle source", ArcBridge::vehicleSource)
                .section("Experimental")
                .setting("skipInvisibleLayers")
                .value("Clothing source", ArcBridge::clothingSource);

            tab(page, "Diagnostics", "Debug Telemetry & Bug Reports")
                .value("Build SHA", () -> ArcBridge.gpuValue("buildSha"))
                .setting("debugLog")
                .setting("debugScope")
                .setting("debugIntervalSec");
            // HostPage publishes every unused schema key under Other settings.
            try {
                page.button("Capture & export report", ArcBridge::dumpNow);
            } catch (NoSuchMethodError legacy) {
                page.setting("dumpReport");
                settings.onChange("dumpReport", () -> {
                    if (settings.toggle("dumpReport")) ArcBridge.dumpNow();
                });
            }
            page.value("Report", ArcBridge::reportResult);

            tab(page, "GPU", "OpenGL adapter")
                .value("Renderer", () -> ArcBridge.gpuValue("renderer"))
                .value("Intel Arc series", () -> ArcBridge.gpuValue("family"))
                .value("GL / driver", () -> ArcBridge.gpuValue("driver"))
                .setting("fullGpuTelemetry")
                .section("Dedicated VRAM")
                .value("Used / total", () -> ArcBridge.gpuValue("vram"))
                .value("This game", () -> ArcBridge.gpuValue("gameVram"))
                .section("GPU load (busiest engine)")
                .value("All processes", () -> ArcBridge.gpuValue("load"))
                .value("This game", () -> ArcBridge.gpuValue("gameLoad"))
                .section("Sampling")
                .value("Source", () -> ArcBridge.gpuValue("source"))
                .value("Sampled peaks", () -> ArcBridge.gpuValue("peaks"));

            ArcBridge.labelIndirectModes();
            ArcBridge.labelVehicleShader();
            Runnable syncMode = () -> ArcBridge.setAlchemistIndirectMode(settings.choice("alchemistIndirectMode"));
            settings.onChange("alchemistIndirectMode", syncMode);
            syncMode.run();
            settings.onChange("alchemistVehicleShader", () -> ArcBridge.setAlchemistVehicleShader(settings.choice("alchemistVehicleShader")));
            Runnable syncSkip = () -> ArcBridge.requestLayerSkip(settings.toggle("skipInvisibleLayers"));
            settings.onChange("skipInvisibleLayers", syncSkip);
            syncSkip.run();
            Runnable sync = () -> ArcConfig.setDisplay(settings.toggle("showStatusToast"), settings.toggle("fullGpuTelemetry"));
            settings.onChange("showStatusToast", sync);
            settings.onChange("fullGpuTelemetry", sync);
            sync.run();
            ArcBridge.setReportListener(true);
        } catch (Throwable t) {
            System.out.println("[ArcFrame] Addon settings page layout failed");
            throw t;
        }
    }

    @Override
    public void disable() {
        ArcBridge.setReportListener(false);
        ArcConfig.setDisplay(false, false);
    }
}
