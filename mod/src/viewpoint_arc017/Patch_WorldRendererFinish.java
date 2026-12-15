package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;

@Patch(className = "viewpoint.render.WorldRenderer", methodName = "finish")
public final class Patch_WorldRendererFinish {
    @Patch.OnEnter
    public static void enter() {
        ArcDiagnostics.phase("world:finish/post (includes any native upscaling)");
    }

    @Patch.OnExit
    public static void exit() {
        FrameStreamSync.frameEnded();
        ArcDiagnostics.phase("world:frame-finished");
    }
}
