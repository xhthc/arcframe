package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;
import org.lwjgl.opengl.GL42;
import org.lwjgl.opengl.GL44;

@Patch(className = "viewpoint.render.SnowTrails", methodName = "poll")
public final class Patch_SnowTrailsPoll {
    @Patch.OnExit
    public static void exit() {
        ArcBarriers.barrier(ArcConfig.GRP_WORLD, ArcDiagnostics.P_SNOW_TRAILS,
                GL44.GL_CLIENT_MAPPED_BUFFER_BARRIER_BIT | GL42.GL_BUFFER_UPDATE_BARRIER_BIT
                        | GL42.GL_TEXTURE_FETCH_BARRIER_BIT);
    }
}
