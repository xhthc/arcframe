package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;
import org.lwjgl.opengl.GL42;
import org.lwjgl.opengl.GL43;

@Patch(className = "viewpoint.render.GrassPass", methodName = "grow")
public final class Patch_GrassPassGrow {
    @Patch.OnExit
    public static void exit() {
        ArcBarriers.barrier(ArcConfig.GRP_COMPUTE, ArcDiagnostics.P_GRASS_PASS,
                GL43.GL_SHADER_STORAGE_BARRIER_BIT | GL42.GL_COMMAND_BARRIER_BIT
                        | GL42.GL_VERTEX_ATTRIB_ARRAY_BARRIER_BIT | GL42.GL_TEXTURE_FETCH_BARRIER_BIT);
    }
}
