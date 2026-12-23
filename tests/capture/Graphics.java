package viewpoint.platform;
public final class Graphics {
    public static boolean vanilla() { return false; }
    public static final Graphics FRAME_GENERATION = new Graphics();
    public static boolean fg;
    public boolean get() { return fg; }
}
final class ShaderPacks {
    static final ShaderPacks active = new ShaderPacks(), drawn = active;
    final ShaderPacks pack = this;
    int generation = 3;
    String id = "default";
    String name = "Default", version = "1.0";
}
final class GlProgram { static final ShaderPacks pack = ShaderPacks.drawn; }
final class LiveSettings { static Graphics find(String name) { return Graphics.FRAME_GENERATION; } }
