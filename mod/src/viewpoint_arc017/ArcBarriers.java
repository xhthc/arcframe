package viewpoint_arc017;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL42;

public final class ArcBarriers {
    private ArcBarriers() {}

    public static void barrier(int group, int patchId, int bits) {
        try {
            if (!ArcConfig.groupActive(group)) return;
            ArcDiagnostics.hit(patchId);
            GL42.glMemoryBarrier(bits);
        } catch (Throwable failure) {
            ArcConfig.disableGroup(group, failure);
        }
    }

    public static void unbindReflections() {
        try {
            if (!ArcConfig.groupActive(ArcConfig.GRP_POST)) return;
            ArcDiagnostics.hit(ArcDiagnostics.P_REFLECTIONS);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        } catch (Throwable failure) {
            ArcConfig.disableGroup(ArcConfig.GRP_POST, failure);
        }
    }
}
