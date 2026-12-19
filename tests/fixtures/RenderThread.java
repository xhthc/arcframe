package zombie.core.opengl;
public final class RenderThread {
    public static Thread renderThread = Thread.currentThread();
    private static volatile boolean waitForRenderState;
    public static boolean isWaitForRenderState() { return waitForRenderState; }
    public static void setWaitForRenderState(boolean wait) { waitForRenderState = wait; }
}
