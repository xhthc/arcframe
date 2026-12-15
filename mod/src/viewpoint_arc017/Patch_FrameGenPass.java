package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;
import org.lwjgl.opengl.GL42;

@Patch(className = "viewpoint.upscale.FrameGeneration", methodName = "generate")
public final class Patch_FrameGenPass {
    public static final int BITS =
            GL42.GL_TEXTURE_FETCH_BARRIER_BIT
            | GL42.GL_TEXTURE_UPDATE_BARRIER_BIT
            | GL42.GL_FRAMEBUFFER_BARRIER_BIT
            | GL42.GL_SHADER_IMAGE_ACCESS_BARRIER_BIT;

    @Patch.OnEnter
    public static void enter() {
        ArcDiagnostics.phase("vendor:frame-generation");
        ArcBarriers.barrier(ArcConfig.GRP_POST, ArcDiagnostics.P_FRAME_GEN, BITS);
    }

    @Patch.OnExit
    public static void exit() {
        ArcBarriers.barrier(ArcConfig.GRP_POST, ArcDiagnostics.P_FRAME_GEN, BITS);
        ArcDiagnostics.phase("vendor:frame-generation:returned");
    }
}
