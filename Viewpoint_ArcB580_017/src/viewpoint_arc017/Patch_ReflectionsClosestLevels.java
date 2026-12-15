package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;

@Patch(className = "viewpoint.render.Reflections", methodName = "closestLevels")
public final class Patch_ReflectionsClosestLevels {
    @Patch.OnExit
    public static void exit() {
        ArcBarriers.unbindReflections();
    }
}
