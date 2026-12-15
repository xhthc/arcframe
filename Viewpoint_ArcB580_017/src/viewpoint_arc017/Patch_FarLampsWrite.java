package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;
import org.lwjgl.opengl.GL42;

@Patch(className = "viewpoint.render.FarLamps", methodName = "write")
public final class Patch_FarLampsWrite {
    @Patch.OnExit
    public static void exit() {
        ArcBarriers.barrier(ArcConfig.GRP_LAMPS, ArcDiagnostics.P_FAR_LAMPS, GL42.GL_VERTEX_ATTRIB_ARRAY_BARRIER_BIT | GL42.GL_BUFFER_UPDATE_BARRIER_BIT);
    }
}
