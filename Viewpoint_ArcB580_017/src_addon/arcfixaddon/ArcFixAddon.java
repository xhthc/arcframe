package arcfixaddon;

import viewpoint.api.Addon;
import viewpoint.api.AddonContext;
import viewpoint.api.SettingsPage;

public final class ArcFixAddon implements Addon {
    @Override
    public void enable(AddonContext context) {
        try {
            SettingsPage page = context.settings().page();
            page.tab("General")
                .section("Activation")
                .setting("enabled")
                .setting("intelOnly")
                .setting("suppressWarning")
                .setting("corpseNpeFix")
                .setting("arcSafe");

            page.tab("Barriers & Sync")
                .section("Ring Buffer")
                .setting("frameStreamSync")
                .setting("ringSizeMiB")
                .setting("disableFrameBetween")
                .section("Shadows & Lamps")
                .setting("shadowBarriers")
                .setting("carLampBarriers")
                .setting("skyCloudBarriers")
                .section("World, Post & Compute")
                .setting("worldBarriers")
                .setting("postBarriers")
                .setting("computeBarriers");

            page.tab("Shaders")
                .section("GLSL Fixes (applied on shader load / pack switch)")
                .setting("epipolarFix")
                .setting("tessellationFix")
                .setting("modelSkinFix");

            page.tab("Diagnostics")
                .section("Debug Telemetry & Bug Reports")
                .setting("debugLog")
                .setting("debugScope")
                .setting("debugIntervalSec")
                .setting("dumpReport");
        } catch (Throwable t) {
            System.out.println("[Viewpoint ArcB580] Addon settings page layout failed: " + t);
        }
    }
}
