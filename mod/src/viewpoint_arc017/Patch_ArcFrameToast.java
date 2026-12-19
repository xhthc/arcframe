package viewpoint_arc017;

import java.util.function.Supplier;
import me.zed_0xff.zombie_buddy.Patch;
import zombie.characters.IsoPlayer;
import zombie.core.Core;
import zombie.ui.TextManager;
import zombie.ui.UIFont;
import zombie.ui.UIManager;

// UIManager survives the Lua event reset on server join. Only touch the UI on its own thread.
@Patch(className = "zombie.ui.UIManager", methodName = "render", strictMatch = true)
public final class Patch_ArcFrameToast {
    private static boolean wasIn3D, pending;
    private static long enteredAt, nextRead, until;
    private static String text;
    private static double red, green, blue;

    @Patch.OnExit
    public static void exit() {
        Patch_ArcFrameToast.draw();
    }

    public static void draw() {
        if (!ArcCompatibility.supported()) return;
        boolean in3D = viewpoint.core.View.enabled && IsoPlayer.getInstance() != null;
        if (in3D == wasIn3D && !pending && text == null) return;
        if (in3D && (UIManager.suspend || !UIManager.visibleAllUi || (UIManager.useUiFbo && !Core.getInstance().uiRenderThisFrame))) return;
        long now = System.nanoTime() / 1_000_000L;
        if (update(now, in3D, ArcConfig.showStatusToast, ArcBridge::statusLine) == null) return;
        TextManager tm = TextManager.instance;
        int x = Core.getInstance().getScreenWidth() / 2;
        int y = tm.getFontHeight(UIFont.Medium) * 3;
        double alpha = Math.min(1, (until - now) / 250.0);
        tm.DrawStringCentre(UIFont.Medium, x - 1, y - 1, text, 0, 0, 0, alpha);
        tm.DrawStringCentre(UIFont.Medium, x + 1, y + 1, text, 0, 0, 0, alpha);
        tm.DrawStringCentre(UIFont.Medium, x, y, text, red, green, blue, alpha);
    }

    static String update(long now, boolean in3D, boolean show, Supplier<String> status) {
        if (wasIn3D && !in3D) {
            ArcBridge.resetHookBaseline(); // Reset baseline even if View.enabled stays true when player == null.
            GpuTelemetry.conflictNames(false);
        }
        boolean entered = in3D && !wasIn3D;
        wasIn3D = in3D;
        if (!in3D || !show) {
            pending = false;
            text = null;
            return null;
        }
        if (entered) {
            pending = true;
            enteredAt = nextRead = now;
        }
        if (text != null && now >= until) text = null;
        if ((pending || text != null) && now >= nextRead) {
            nextRead = now + 500;
            String line = status.get();
            if (pending) {
                if (line.startsWith("WAITING 3D") && now - enteredAt < 1500) return null;
                pending = false;
                until = now + 4000;
            }
            text = "ArcFrame  |  " + line;
            boolean ok = line.startsWith("ACTIVE \u00b7 OK"), inactive = line.startsWith("INACTIVE ");
            red = ok ? 0.38 : 1;
            green = ok ? 0.96 : inactive ? 0.39 : 0.81;
            blue = ok ? 0.55 : inactive ? 0.39 : 0.25;
        }
        return text;
    }
}
