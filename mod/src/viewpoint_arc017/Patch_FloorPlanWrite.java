package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;
import org.lwjgl.opengl.GL42;

@Patch(className = "viewpoint.render.FloorPlan", methodName = "update")
public final class Patch_FloorPlanWrite {
    // The tile uploads are consumed after update returns.
    @Patch.OnExit
    public static void exit() {
        ArcBarriers.barrier(ArcConfig.GRP_WORLD, ArcDiagnostics.P_FLOOR_PLAN,
                GL42.GL_TEXTURE_FETCH_BARRIER_BIT | GL42.GL_TEXTURE_UPDATE_BARRIER_BIT);
    }
}
