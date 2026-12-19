package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;
import net.bytebuddy.asm.Advice;

@Patch(className = "viewpoint.FrameBetween", methodName = "frame", isAdvice = true, strictMatch = true)
public final class Patch_FrameBetweenFrame {
    @Patch.OnEnter
    public static void enter(@Advice.Argument(value = 0, readOnly = false) boolean drawBetween) {
        ArcDiagnostics.hit(ArcDiagnostics.P_FRAME_BETWEEN_FRAME);
        if (drawBetween && ArcConfig.frameBetweenBlocked()) {
            drawBetween = false;
        }
    }
}
