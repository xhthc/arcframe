package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;

@Patch(className = "viewpoint.platform.Shaders", methodName = "read", isAdvice = true, warmUp = true)
public final class Patch_ShaderRead {
    @Patch.OnExit
    public static void exit(@Patch.Argument(0) String path, @Patch.Return(readOnly = false) String source) {
        source = ShaderFix.patchShader(path, source);
    }
}
