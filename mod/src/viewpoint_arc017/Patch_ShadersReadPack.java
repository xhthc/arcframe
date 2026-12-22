package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;

@Patch(className = "viewpoint.platform.Shaders", methodName = "read", warmUp = true, strictMatch = true)
public final class Patch_ShadersReadPack {
    // ZombieBuddy 2.3.4 matches annotated arrays by component type; keep the boolean[] argument as Object.
    @Patch.OnExit
    public static void exit(@Patch.Argument(0) String path, @Patch.Argument(1) Object pack, @Patch.Argument(2) Object fromPack,
                            @Patch.Return(readOnly = false) String source) {
        if ("model.vert".equals(path)) ShaderFix.observeModel(source, pack);
        else if ("glass_water.comp".equals(path)) source = ShaderFix.patchGlassWater(source, pack);
        else if ("lib/look.glsl".equals(path)) source = ShaderFix.patchLook(source, pack);
        else if ("vehicle_glass.frag".equals(path) || "vehicle_gbuffer.frag".equals(path))
            source = ShaderFix.patchVehicle(path, source, pack, fromPack);
    }
}
