package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;

@Patch(className = "viewpoint.render.FrameStream", methodName = "grow")
public final class Patch_FrameStreamGrow {
    @Patch.OnEnter
    public static void enter(@Patch.Argument(value = 0, readOnly = false) long need) {
        need = FrameStreamSync.minimumCapacity(need);
    }

    @Patch.OnExit
    public static void exit() {
        FrameStreamSync.afterUpload(ArcDiagnostics.P_FRAMESTREAM_GROW);
    }
}
