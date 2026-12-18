package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;
import org.lwjgl.opengl.GL42;

@Patch(className = "viewpoint.render.ShadowPass", methodName = "draw", warmUp = true)
public final class Patch_ShadowPassDraw {
    @Patch.OnEnter
    public static void enter() {
        if (Capture.captureArmed) Capture.event(1,null,0);
    }

    @Patch.OnExit
    public static void exit() {
        if (Capture.captureArmed) Capture.event(-1,null,0);
        ArcBarriers.barrier(ArcConfig.GRP_SHADOWS, ArcDiagnostics.P_SHADOW_DRAW, GL42.GL_TEXTURE_FETCH_BARRIER_BIT | GL42.GL_TEXTURE_UPDATE_BARRIER_BIT | GL42.GL_FRAMEBUFFER_BARRIER_BIT | GL42.GL_UNIFORM_BARRIER_BIT | GL42.GL_BUFFER_UPDATE_BARRIER_BIT);
    }
}
