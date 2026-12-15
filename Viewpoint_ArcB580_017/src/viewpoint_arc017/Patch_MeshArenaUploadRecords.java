package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;
import org.lwjgl.opengl.GL42;
import org.lwjgl.opengl.GL43;

@Patch(className = "viewpoint.render.MeshArena", methodName = "uploadRecords")
public final class Patch_MeshArenaUploadRecords {
    @Patch.OnExit
    public static void exit() {
        ArcBarriers.barrier(ArcConfig.GRP_WORLD, ArcDiagnostics.P_MESH_ARENA_RECORDS, GL42.GL_VERTEX_ATTRIB_ARRAY_BARRIER_BIT | GL42.GL_BUFFER_UPDATE_BARRIER_BIT | GL42.GL_TEXTURE_FETCH_BARRIER_BIT | GL43.GL_SHADER_STORAGE_BARRIER_BIT);
    }
}
