package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;
import org.lwjgl.opengl.GL42;

@Patch(className = "viewpoint.render.AirLuts", methodName = "draw")
public final class Patch_AirLutsDraw {
    @Patch.OnExit
    public static void exit() {
        ArcBarriers.barrier(ArcConfig.GRP_SKY, ArcDiagnostics.P_AIR_LUTS_DRAW, GL42.GL_TEXTURE_FETCH_BARRIER_BIT | GL42.GL_FRAMEBUFFER_BARRIER_BIT | GL42.GL_PIXEL_BUFFER_BARRIER_BIT | GL42.GL_UNIFORM_BARRIER_BIT | GL42.GL_BUFFER_UPDATE_BARRIER_BIT);
    }
}
