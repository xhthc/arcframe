package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;
import org.lwjgl.opengl.GL42;
import org.lwjgl.opengl.GL43;

@Patch(className = "viewpoint.render.LampLists", methodName = "upload")
public final class Patch_LampListsUpload {
    @Patch.OnExit
    public static void exit() {
        ArcBarriers.barrier(ArcConfig.GRP_LAMPS, ArcDiagnostics.P_LAMP_LISTS,
                GL43.GL_SHADER_STORAGE_BARRIER_BIT | GL42.GL_BUFFER_UPDATE_BARRIER_BIT);
    }
}
