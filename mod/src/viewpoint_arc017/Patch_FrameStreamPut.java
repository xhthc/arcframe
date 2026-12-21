package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;

@Patch(className = "viewpoint.render.FrameStream", methodName = "put")
public final class Patch_FrameStreamPut {
    @Patch.OnEnter(skipOn = true)
    public static boolean enter(@Patch.Argument(0) Object data, @Patch.Argument(1) int align) {
        return FrameStreamSync.skipPut(data, align);
    }

    @Patch.OnExit
    public static void exit() {
        FrameStreamSync.afterPut(ArcDiagnostics.P_FRAMESTREAM_PUT);
    }
}
