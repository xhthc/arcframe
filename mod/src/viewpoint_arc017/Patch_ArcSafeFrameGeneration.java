package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;

@Patch(className = "viewpoint.render.FrameGenPass", methodName = "runs", isAdvice = true, strictMatch = true)
public final class Patch_ArcSafeFrameGeneration {
    @Patch.OnEnter(skipOn = true)
    public static boolean enter() {
        // False is the skipped boolean method's default return. No native FG is opened.
        return ArcConfig.arcSafe();
    }
}
