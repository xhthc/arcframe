package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;
import org.lwjgl.opengl.GL42;
import org.lwjgl.opengl.GL43;

@Patch(className = "viewpoint.render.BakedPoseGpu", methodName = "expand")
public final class Patch_BakedPoseExpand {
    @Patch.OnExit
    public static void exit() {
        ArcBarriers.barrier(ArcConfig.GRP_COMPUTE, ArcDiagnostics.P_BAKED_POSE_EXPAND,
                GL43.GL_SHADER_STORAGE_BARRIER_BIT | GL42.GL_TEXTURE_FETCH_BARRIER_BIT
                        | GL42.GL_VERTEX_ATTRIB_ARRAY_BARRIER_BIT);
    }
}
