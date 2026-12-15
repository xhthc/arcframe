package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;
import org.lwjgl.opengl.GL42;

@Patch(className = "viewpoint.render.LampShadows", methodName = "draw")
public final class Patch_LampShadowsDraw {
    @Patch.OnExit
    public static void exit() {
        ArcBarriers.barrier(ArcConfig.GRP_SHADOWS, ArcDiagnostics.P_LAMP_SHADOWS, GL42.GL_TEXTURE_FETCH_BARRIER_BIT | GL42.GL_TEXTURE_UPDATE_BARRIER_BIT | GL42.GL_FRAMEBUFFER_BARRIER_BIT);
    }
}
