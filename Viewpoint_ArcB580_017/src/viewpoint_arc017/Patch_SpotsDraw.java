package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;
import org.lwjgl.opengl.GL42;

@Patch(className = "viewpoint.render.Spots", methodName = "draw")
public final class Patch_SpotsDraw {
    @Patch.OnExit
    public static void exit() {
        ArcBarriers.barrier(ArcConfig.GRP_LAMPS, ArcDiagnostics.P_SPOTS_DRAW, GL42.GL_UNIFORM_BARRIER_BIT | GL42.GL_BUFFER_UPDATE_BARRIER_BIT | GL42.GL_TEXTURE_FETCH_BARRIER_BIT | GL42.GL_FRAMEBUFFER_BARRIER_BIT);
    }
}
