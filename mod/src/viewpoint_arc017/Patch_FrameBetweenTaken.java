package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;
import zombie.core.sprite.SpriteRenderState;

@Patch(className = "viewpoint.FrameBetween", methodName = "taken", isAdvice = true, strictMatch = true)
public final class Patch_FrameBetweenTaken {
    @Patch.OnEnter(skipOn = true)
    public static boolean enter(@Patch.Argument(0) SpriteRenderState state) {
        ArcDiagnostics.hit(ArcDiagnostics.P_FRAME_BETWEEN_TAKEN);
        // Non-null states must still run the original frame bookkeeping.
        return state == null && ArcConfig.frameBetweenBlocked();
    }
}
