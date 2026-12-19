package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;

@Patch(className = "viewpoint.render.FrameStream", methodName = "frameStarted", strictMatch = true)
public final class Patch_FrameStreamFrameStarted {
    @Patch.OnExit
    public static void exit() throws Throwable {
        // Stock frameStarted has already zeroed frameBytes, including on non-rotating frames.
        var pool = FrameStreamSync.pool();
        if (pool != null) pool.frameStarted();
    }
}
