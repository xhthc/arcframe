package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;

@Patch(className = "viewpoint.render.MeshArena", methodName = "multiDrawSlots", isAdvice = true, strictMatch = true)
public final class Patch_AlchemistMeshMultiDrawSlots {
    @Patch.OnEnter(skipOn = true)
    public static boolean enter(@Patch.Argument(0) int first, @Patch.Argument(1) int count) {
        return AlchemistIndirect.meshMultiDrawSlots(first, count);
    }
}
