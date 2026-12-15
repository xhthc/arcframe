package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;

@Patch(className = "viewpoint.iris.Tessellation", methodName = "control")
public final class Patch_TessellationControl {
    @Patch.OnExit
    public static void exit(@Patch.Return(readOnly = false) String returned) {
        returned = ShaderFix.patchTessellation(returned, ArcDiagnostics.P_TESS_CTRL);
    }
}
