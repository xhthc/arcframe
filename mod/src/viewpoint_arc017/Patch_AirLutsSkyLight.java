package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;
import org.lwjgl.opengl.GL42;

@Patch(className = "viewpoint.render.AirLuts", methodName = "skyLight")
public final class Patch_AirLutsSkyLight {
    @Patch.OnEnter
    public static void enter() {
        ArcBarriers.barrier(ArcConfig.GRP_SKY, ArcDiagnostics.P_AIR_LUTS_SKYLIGHT, GL42.GL_PIXEL_BUFFER_BARRIER_BIT | GL42.GL_UNIFORM_BARRIER_BIT | GL42.GL_BUFFER_UPDATE_BARRIER_BIT | GL42.GL_TEXTURE_FETCH_BARRIER_BIT | GL42.GL_FRAMEBUFFER_BARRIER_BIT);
    }

    @Patch.OnExit
    public static void exit() {
        ArcBarriers.barrier(ArcConfig.GRP_SKY, ArcDiagnostics.P_AIR_LUTS_SKYLIGHT, GL42.GL_PIXEL_BUFFER_BARRIER_BIT | GL42.GL_UNIFORM_BARRIER_BIT | GL42.GL_BUFFER_UPDATE_BARRIER_BIT | GL42.GL_TEXTURE_FETCH_BARRIER_BIT | GL42.GL_FRAMEBUFFER_BARRIER_BIT);
    }
}
