package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;

@Patch(className = "viewpoint.render.FrameStream", methodName = "reserve")
public final class Patch_FrameStreamReserve {
    @Patch.OnEnter
    public static void enter(@Patch.Argument(0) long bytes, @Patch.Argument(1) int align) {
        FrameStreamSync.beforeReserve(bytes, align);
    }
}
