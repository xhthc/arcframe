package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;

@Patch(className = "viewpoint.render.FrameStream", methodName = "grow")
public final class Patch_FrameStreamGrow {
    @Patch.OnEnter(skipOn = true)
    public static boolean enter(@Patch.Argument(value = 0, readOnly = false) long need,
                                @Patch.Local("arcUnchanged") boolean unchanged) {
        if (FrameStreamSync.pool() != null) {
            // Ping-pong storage was checked before reserve could wrap or put could write.
            unchanged = true;
            return true;
        }
        need = FrameStreamSync.minimumCapacity(need);
        return false;
    }

    @Patch.OnExit
    public static void exit(@Patch.Local("arcUnchanged") boolean unchanged) {
        if (!unchanged) FrameStreamSync.afterUpload(ArcDiagnostics.P_FRAMESTREAM_GROW);
    }
}
