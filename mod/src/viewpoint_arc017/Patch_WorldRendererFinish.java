package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;

@Patch(className = "viewpoint.render.WorldRenderer", methodName = "finish")
public final class Patch_WorldRendererFinish {
    @Patch.OnEnter
    public static void enter(@Patch.Argument(0) Object scene, @Patch.Local("arcRequest") long token) {
        if (Capture.captureArmed) token = Capture.finishing(scene);
        ArcDiagnostics.phase("world:finish/post (includes any native upscaling)");
    }

    @Patch.OnExit(onThrowable = Throwable.class)
    public static void exit(@Patch.Local("arcRequest") long token, @Patch.Thrown Throwable thrown) {
        long beforeSync = Capture.captureArmed ? System.nanoTime() : 0;
        if (thrown != null) {
            if (beforeSync != 0) Capture.finishFailed(token);
            return;
        }
        FrameStreamSync.frameEnded();
        if (Capture.captureArmed) Capture.finished(token, beforeSync);
        ArcDiagnostics.phase("world:frame-finished");
    }
}
