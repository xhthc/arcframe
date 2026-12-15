package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;

@Patch(className = "wt.rollinghills.Main", methodName = "selectRenderer")
public final class Patch_RollingHillsDeadwood {
    @Patch.OnExit
    public static void exit(@Patch.Argument(0) Object renderer) {
        ArcBridge.enableRollingHillsForDeadwood(renderer);
    }
}
