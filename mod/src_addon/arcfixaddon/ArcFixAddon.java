package arcfixaddon;

import viewpoint.api.Addon;
import viewpoint.api.AddonContext;
import viewpoint.api.SettingsPage;
import viewpoint_arc017.ArcBridge;
import viewpoint_arc017.ArcConfig;

public final class ArcFixAddon implements Addon {
    // Viewpoint polls these suppliers on the main thread, including after a multiplayer Lua reset.
    private static SettingsPage status(SettingsPage page) {
        return page
            .value("Patch status", ArcBridge::statusLine)
            .value("Other patches", () -> ArcBridge.gpuValue("conflicts"));
    }

    private static void settings(SettingsPage page, String section) {
        for (int i = 0; ; i++) {
            String key = ArcBridge.settingKey(section, i);
            if (key == null) return;
            page.setting(key);
        }
    }

    @Override
    public void enable(AddonContext context) {
        try {
            var settings = context.settings();
            SettingsPage page = settings.page();
            page.tab("General").section("All Arc").value("Detected GPU", () -> ArcBridge.gpuValue("detected"));
            settings(status(page), "Activation");
            page.value("Arc Safe / FG", () -> ArcBridge.gpuValue("fg"));
            settings(page.section("FrameStream"), "FrameStream");
            settings(page.section("GL barriers"), "Barriers");
            settings(page.section("Clothing"), "Clothing");

            status(page.tab("Alchemist (A-Series)").section("A580 / A750 / A770"))
                .value("Profile", () -> ArcBridge.gpuValue("alchemist"));
            settings(page, "Alchemist");
            page.value("Dedicated BO", () -> ArcBridge.gpuValue("dedicated"));

            status(page.tab("Battlemage (B-Series)").section("B580 / B570"))
                .value("Profile", () -> ArcBridge.gpuValue("battlemage"));
            settings(page, "Battlemage");

            status(page.tab("Shaders").section("Shader source verification"))
                .value("Selected pack", ArcBridge::shaderPack)
                .value("Model", () -> ArcBridge.shaderWarning("model"))
                .value("glass_water.comp", () -> ArcBridge.shaderWarning("glass_water"))
                .value("Vehicle source", ArcBridge::vehicleSource)
                .value("Clothing source", ArcBridge::clothingSource);
            settings(page.section("Shared fixes (on shader load)"), "Shaders");

            status(page.tab("Diagnostics").section("Build and reports"))
                .value("Build SHA", () -> ArcBridge.gpuValue("buildSha"));
            if (ArcBridge.viewpointFingerprint() != null) {
                page.value("Viewpoint build", () -> {
                    String line = ArcBridge.viewpointFingerprint();
                    return line == null ? "Check complete; see Patch status" : line;
                });
                try {
                    page.button("Copy fingerprint", ArcBridge::copyViewpointFingerprint);
                    page.value("Copy status", () -> ArcBridge.gpuValue("copyStatus"));
                } catch (NoSuchMethodError legacy) { /* The full line remains in the log and TXT. */ }
            }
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

            settings(page.section("Logging and telemetry"), "Diagnostics");
            page.section("OpenGL adapter")
                .value("Buffer ownership", ArcBridge::bufferOwnership)
                .value("Renderer", () -> ArcBridge.gpuValue("renderer"))
                .value("Intel Arc series", () -> ArcBridge.gpuValue("family"))
                .value("GL / driver", () -> ArcBridge.gpuValue("driver"))
                .section("Dedicated VRAM")
                .value("Used / total", () -> ArcBridge.gpuValue("vram"))
                .value("This game", () -> ArcBridge.gpuValue("gameVram"))
                .section("GPU load (busiest engine)")
                .value("All processes", () -> ArcBridge.gpuValue("load"))
                .value("This game", () -> ArcBridge.gpuValue("gameLoad"))
                .section("Sampling")
                .value("Source", () -> ArcBridge.gpuValue("source"))
                .value("Sampled peaks", () -> ArcBridge.gpuValue("peaks"));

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
