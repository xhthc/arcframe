package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;

@Patch(className = "viewpoint.render.FrameStream", methodName = "write")
public final class Patch_FrameStreamWrite {
    @Patch.OnExit
    public static void exit() {
        FrameStreamSync.afterUpload(ArcDiagnostics.P_FRAMESTREAM_WRITE);
    }
}
