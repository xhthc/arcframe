package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;

@Patch(className = "viewpoint.render.WorldRenderer", methodName = "begin", isAdvice = true)
public final class Patch_WorldRendererBegin {
    @Patch.OnEnter
    public static void enter() {
        ArcDiagnostics.phase("world:begin/draw");
    }
}
