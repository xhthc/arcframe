package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;
import org.lwjgl.opengl.GL42;

@Patch(className = "viewpoint.render.LampReadbacks", methodName = "start")
public final class Patch_LampReadbacksStart {
    @Patch.OnExit
    public static void exit() {
        ArcBarriers.barrier(ArcConfig.GRP_LAMPS, ArcDiagnostics.P_LAMP_READBACKS, GL42.GL_PIXEL_BUFFER_BARRIER_BIT | GL42.GL_BUFFER_UPDATE_BARRIER_BIT | GL42.GL_FRAMEBUFFER_BARRIER_BIT);
    }
}
