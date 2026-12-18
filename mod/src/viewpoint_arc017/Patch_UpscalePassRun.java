package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;
import org.lwjgl.opengl.GL42;

@Patch(className = "viewpoint.render.UpscalePass", methodName = "run")
public final class Patch_UpscalePassRun {
    @Patch.OnEnter
    public static void enter() {
        if (Capture.captureArmed) Capture.post(false);
        ArcDiagnostics.phase("vendor:upscale");
        ArcBarriers.barrier(ArcConfig.GRP_POST, ArcDiagnostics.P_UPSCALE_RUN, GL42.GL_TEXTURE_FETCH_BARRIER_BIT | GL42.GL_TEXTURE_UPDATE_BARRIER_BIT | GL42.GL_FRAMEBUFFER_BARRIER_BIT | GL42.GL_SHADER_IMAGE_ACCESS_BARRIER_BIT);
    }

    @Patch.OnExit
    public static void exit() {
        ArcBarriers.barrier(ArcConfig.GRP_POST, ArcDiagnostics.P_UPSCALE_RUN, GL42.GL_TEXTURE_FETCH_BARRIER_BIT | GL42.GL_TEXTURE_UPDATE_BARRIER_BIT | GL42.GL_FRAMEBUFFER_BARRIER_BIT | GL42.GL_SHADER_IMAGE_ACCESS_BARRIER_BIT);
        ArcDiagnostics.phase("vendor:upscale:returned");
    }
}
