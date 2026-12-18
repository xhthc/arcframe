package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;

// ZombieBuddy may append the approved Viewpoint JAR after calling ArcFrame's main.
@Patch(className = "viewpoint.Main", methodName = "main", strictMatch = true)
public final class Patch_ViewpointStartup {
    // ZombieBuddy 2.3.4 matches annotated arrays by component type. Keep the typed entry for direct callers.
    public static void enter(String[] args) { enter((Object) args); }

    @Patch.OnEnter
    public static void enter(@Patch.Argument(0) Object args) {
        Main.onViewpointStartup();
    }
}
