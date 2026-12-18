package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;

// ZombieBuddy may append the approved Viewpoint JAR after calling ArcFrame's main.
@Patch(className = "viewpoint.Main", methodName = "main", strictMatch = true)
public final class Patch_ViewpointStartup {
    @Patch.OnEnter
    public static void enter(@Patch.Argument(0) String[] args) {
        Main.onViewpointStartup();
    }
}
