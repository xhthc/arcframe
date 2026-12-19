package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;

@Patch(className = "viewpoint.render.WorldRenderer", methodName = "begin", isAdvice = true)
public final class Patch_WorldRendererBegin {
    @Patch.OnEnter
    public static void enter(@Patch.Argument(0) Object scene, @Patch.Local("arcRequest") long token) {
        if (Capture.captureArmed) token = Capture.begin(scene);
        ArcDiagnostics.phase("world:begin/draw");
    }

    @Patch.OnExit(onThrowable = Throwable.class)
    public static void exit(@Patch.Local("arcRequest") long token, @Patch.Return boolean ok, @Patch.Thrown Throwable thrown) {
        if (ok && thrown == null) ArcDiagnostics.hit(ArcDiagnostics.P_WORLD_BEGIN);
        if (Capture.captureArmed) Capture.began(token, ok, thrown);
    }
}
