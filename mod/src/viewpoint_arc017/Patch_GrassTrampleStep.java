package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;
import org.lwjgl.opengl.GL42;

@Patch(className = "viewpoint.render.GrassTrample", methodName = "step")
public final class Patch_GrassTrampleStep {
    @Patch.OnExit
    public static void exit() {
        ArcBarriers.barrier(ArcConfig.GRP_WORLD, ArcDiagnostics.P_GRASS_TRAMPLE, GL42.GL_SHADER_IMAGE_ACCESS_BARRIER_BIT | GL42.GL_TEXTURE_FETCH_BARRIER_BIT);
    }
}
