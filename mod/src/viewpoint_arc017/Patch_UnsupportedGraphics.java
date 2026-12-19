package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;
import net.bytebuddy.asm.Advice;
import java.util.Locale;

@Patch(className = "viewpoint.platform.UnsupportedGraphics", methodName = "warning", warmUp = true)
public final class Patch_UnsupportedGraphics {
    @Patch.OnExit
    public static void exit(@Advice.Return(readOnly = false) String returned) {
        if (!ArcConfig.suppressWarning || returned == null || !ArcGpu.isBattlemage() || !ArcConfig.glActive()) {
            return;
        }
        String low = returned.toLowerCase(Locale.ROOT);
        if (low.contains("intel arc") || low.contains("arc graphics")) {
            ArcDiagnostics.hit(ArcDiagnostics.P_UNSUPPORTED_GPU);
            returned = null;
        }
    }
}
