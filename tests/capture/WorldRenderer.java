package viewpoint.render;
import java.util.List;
import java.nio.IntBuffer;

/** Synthetic fields only. No game classes, assets, native methods or scene coordinates. */
public final class WorldRenderer {
    public static final WorldRenderer frame = new WorldRenderer(), targets = frame, shadows = frame;
    public static final WorldRenderer surfaces = frame;
    public final LampLists lists = new LampLists();
    public final LampShadows lamps = new LampShadows();
    public int lightCount = 37, lampShadowCount = 9;
    public static final List<int[]> lowArrays = java.util.Arrays.asList(new int[]{21,1,0}, new int[]{22,1,32}, new int[]{23,1,33});
    public static boolean irisDrawn;
    public WorldRenderer scene = this, draws = this, batches = this, uploads = this;
    public static final class Baked { public int bones; }
    public final Baked baked = new Baked();
    public Pipeline pipeline = new Pipeline();
    public static class Pipeline {
    public boolean shadows = true, farShadows = true, contactShadows, floorSurfaces = true;
    public int lampShadows = 1, shadowResolution = 2048, shadowCascades = 3, renderScale = 50, upscaler = 2;
    public List<String> UPSCALING_MODES = List.of("off", "fsr3", "xess", "dlss");
    }
    public int width = 800, height = 600, outputWidth = 1600, outputHeight = 1200;
    public boolean sun = true, upscaled = true;
    public float sunStrength = .8f;
    public long index = 77;
    public int gbufferFbo = 40, albedo = 21, depth = 22, size = 2048, cascades = 87;
    public int[] fbos = {41,42,43};
    public int count = 90, bones, runCount = 2;
    public int[] order = new int[90], material = new int[90], flags = new int[90], runs = {0, 1, 0, 0, 1, 1, 1, 1, 1, 1};
    public Object[] held = new Object[90], textures = new Object[90], meshes = new Object[90];
    public IntBuffer instances = IntBuffer.allocate(4).put(0).put(1);
    public IntBuffer commands = IntBuffer.allocate(40).put(new int[]{1320,1,100,-4,0,180,1,1,1,1});
    public record Range(int buffer, long at, long bytes) {}
    public Range records = new Range(1302, 4294967552L, 24480);
    public Object palettes;
    public boolean isReady() { return true; }
    public WorldRenderer() {
        java.util.Arrays.fill(material, -1);
        for (int i = 0; i < count; i++) order[i] = i;
        for (int i = 0; i < 2; i++) { held[i] = meshes[i] = textures[i] = this; material[i] = 0; flags[i] = 1; }
    }
}
final class Meshes {
    static int[] wallArrays = {111,0,112};
    static final Meshes floors = new Meshes();
    record Slices(List<int[]> arrays) {}
    final Slices detail = new Slices(List.of(new int[]{12,0,14}, new int[]{0,0,22}));
    final Slices low = new Slices(WorldRenderer.lowArrays);
}
final class LampLists {
    private long frames=8, handed=177, kept=88, clusterSum=340, heldSum=97, entries=239;
    private int most=11;
}
final class LampShadows {
    private long frames=7, facesDrawn=12, worldsDrawn=8, posesDrawn=4;
    private int count=6, slots=8, size=512;
}
final class FloorBakes { static long baked = 71; }
final class FrameStream { static long size = 268435456, frameBytes = 1835008, head = size-4; public static int buffer = 1302; }
