package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;

@Patch(className = "viewpoint.SceneDrawer", methodName = "drawFrame", strictMatch = true)
public final class Patch_SceneDrawerFrame {
    @Patch.OnEnter
    public static void enter(@Patch.Local("arcDrawing") boolean guarded) {
        guarded = FrameStreamSync.guardDrawing();
    }

    @Patch.OnExit(onThrowable = Throwable.class)
    public static void exit(@Patch.Local("arcDrawing") boolean guarded, @Patch.Thrown(readOnly = false) Throwable thrown) {
        if (guarded && FrameStreamSync.endDrawing(thrown)) thrown = null;
    }
}
