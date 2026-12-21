package viewpoint;

/** Woven draw boundary around a real FrameStream reservation. */
public final class SceneDrawer {
    public interface Draw { void run() throws Throwable; }
    public static Draw draw;
    public static boolean submitted;

    private void drawFrame() throws Throwable {
        draw.run();
        submitted = true;
    }

    public void guarded() {
        try { drawFrame(); }
        catch (Throwable failure) { viewpoint.core.View.enabled = false; }
    }
}
