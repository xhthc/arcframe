package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;
import org.lwjgl.opengl.GL42;

@Patch(className = "viewpoint.render.AirLuts", methodName = "skyLight")
public final class Patch_AirLutsSkyLight {
    // Viewpoint 0.1.7.2: draw@123 is the sole caller; draw's exit covers the result.
    @Patch.OnEnter
    public static void enter() {
        ArcBarriers.barrier(ArcConfig.GRP_SKY, ArcDiagnostics.P_AIR_LUTS_SKYLIGHT, GL42.GL_PIXEL_BUFFER_BARRIER_BIT | GL42.GL_UNIFORM_BARRIER_BIT | GL42.GL_BUFFER_UPDATE_BARRIER_BIT | GL42.GL_TEXTURE_FETCH_BARRIER_BIT | GL42.GL_FRAMEBUFFER_BARRIER_BIT);
    }
}
