package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;

@Patch(className = "viewpoint.platform.Shaders", methodName = "read", warmUp = true, strictMatch = true)
public final class Patch_ShadersReadPack {
    @Patch.OnExit
    public static void exit(@Patch.Argument(0) String path, @Patch.Argument(2) Object fromPack,
                            @Patch.Return(readOnly = false) String source) {
        if (!"glass_water.comp".equals(path)) return;
        source = ShaderFix.patchGlassWater(source);
    }
}
