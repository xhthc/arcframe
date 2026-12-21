package viewpoint_arc017;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Locale;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.EXTMemoryObject;
import org.lwjgl.opengl.EXTMemoryObjectWin32;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL43;

public final class ArcGpu {
    enum Family {
        A("A-series (Alchemist)"), B("B-series (Battlemage)"),
        XE_LPG_PLUS("Integrated Xe-LPG+"), XE2("Integrated Xe2"), XE3("Integrated Xe3"),
        ARC("Arc (series unknown)"), OTHER("Non-Arc"), UNKNOWN("Unknown");

        final String label;
        Family(String label) { this.label = label; }
        boolean isArc() { return this != OTHER && this != UNKNOWN; }
    }

    record Adapter(Family family, String model) {
        boolean alchemistFixes() {
            return family == Family.A && (model.equals("A580") || model.equals("A750") || model.equals("A770"));
        }

        String label() { return withModel(family.label); }

        String statusLabel() {
            return withModel(switch (family) {
                case A -> "Alchemist";
                case B -> "Battlemage";
                default -> family.label;
            });
        }

        private String withModel(String series) { return model.isEmpty() ? series : model + " \u00b7 " + series; }
    }

    private static final Pattern ARC_BRAND = Pattern.compile("\\bARC\\b");
    private static final Pattern DG2 = Pattern.compile("\\bDG2\\b");
    private static final Pattern BMG = Pattern.compile("\\bBMG\\s+G21\\b");
    private static final Pattern MODEL = Pattern.compile("\\b([AB]\\d{2,3}[A-Z]?|1[34]0[VT])\\b(?:\\s+(LP|SUPER)\\b)?");
    private static volatile boolean probed;
    private static volatile Adapter adapter = new Adapter(Family.UNKNOWN, "");
    private static volatile String vendor = "unknown";
    private static volatile String renderer = "unknown";
    private static volatile String glVersion = "unknown";
    private static volatile int maxFragUnits = -1;
    private static volatile int maxCombinedUnits = -1;
    private static volatile long luid;
    private static volatile String limits = "N/A";

    private ArcGpu() {}

    static Adapter identify(String vendor, String renderer) {
        if (vendor == null || renderer == null) return new Adapter(Family.UNKNOWN, "");
        String name = renderer.toUpperCase(Locale.ROOT);
        boolean a = name.contains("ALCHEMIST") || DG2.matcher(name).find();
        boolean b = name.contains("BATTLEMAGE") || BMG.matcher(name).find();
        String maker = vendor.toUpperCase(Locale.ROOT);
        boolean intel = maker.contains("INTEL") || (maker.startsWith("MESA") && (name.contains("INTEL") || a || b));
        if (!intel || (!ARC_BRAND.matcher(name).find() && !a && !b)) {
            return new Adapter(Family.OTHER, "");
        }
        var match = MODEL.matcher(name);
        if (!match.find()) return new Adapter(a == b ? Family.ARC : a ? Family.A : Family.B, "");
        String code = match.group(1), suffix = match.group(2);
        // Intel also uses B numbers on integrated Xe3. The first letter alone is ambiguous.
        Family family = switch (code) {
            case "A310", "A380", "A580", "A750", "A770",
                 "A350M", "A370M", "A530M", "A550M", "A570M", "A730M", "A770M",
                 "A310E", "A350E", "A370E", "A380E", "A580E", "A750E", "A760A",
                 "A30M", "A40", "A50", "A60", "A60M" -> Family.A;
            case "B570", "B580", "B50", "B60", "B65", "B70" -> Family.B;
            case "130T", "140T" -> Family.XE_LPG_PLUS;
            case "130V", "140V" -> Family.XE2;
            case "B370", "B390" -> Family.XE3;
            default -> Family.ARC;
        };
        if (match.find() || (a && family != Family.A) || (b && family != Family.B)) return new Adapter(Family.ARC, "");
        if (family == Family.ARC) {
            // Preserve the legacy Pro A40M family hint without advertising a separate SKU.
            return new Adapter(name.contains("PRO A40M") ? Family.A : Family.ARC, "");
        }
        if (code.equals("A310") && "LP".equals(suffix)) code += " LP";
        if (code.equals("B65") && "SUPER".equals(suffix)) code += " Super";
        return new Adapter(family, name.contains("PRO ") ? "Pro " + code : code);
    }

    public static boolean isIntelArc() {
        ensureProbed();
        return adapter.family.isArc();
    }

    // Snapshot getters never try to acquire a GL context from a UI/diagnostics thread.
    public static boolean isAlchemist() { return probed && adapter.alchemistFixes(); }
    public static boolean isBattlemage() { return probed && adapter.family == Family.B; }
    public static String family() { return adapter.label(); }
    static Adapter detected() { return isProbed() ? adapter : null; }
    static long luid() { return luid; }
    static String limits() { return limits; }

    public static void ensureProbed() {
        if (!probed) {
            probeOnGlThread();
        }
    }

    public static boolean hasCurrentGlContext() {
        try {
            return GL.getCapabilities() != null && GLFW.glfwGetCurrentContext() != 0L;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void probeOnGlThread() {
        if (probed || !hasCurrentGlContext()) {
            return;
        }
        try {
            String v = GL11.glGetString(GL11.GL_VENDOR);
            String r = GL11.glGetString(GL11.GL_RENDERER);
            String ver = GL11.glGetString(GL11.GL_VERSION);
            if (v == null || r == null) {
                return;
            }
            vendor = v;
            renderer = r;
            glVersion = ver != null ? ver : "unknown";
            maxFragUnits = GL11.glGetInteger(GL20.GL_MAX_TEXTURE_IMAGE_UNITS);
            maxCombinedUnits = GL11.glGetInteger(GL20.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS);
            adapter = identify(v, r);
            readDetails();
            probed = true;
            ArcConfig.refreshFrameBetweenBlocked();
            String description = "[ArcFrame] GPU detected: " + renderer + " | vendor=" + vendor + " | family=" + family()
                    + " | GL=" + glVersion + " | texUnits=" + maxFragUnits + "/" + maxCombinedUnits
                    + " | " + limits + " | GL LUID=" + (luid == 0 ? "N/A" : "0x" + Long.toHexString(luid))
                    + " | IntelArc=" + isIntelArc() + " | GL fixes=" + ArcConfig.glActive();
            ArcDiagnostics.IO.execute(() -> System.out.println(description + " | Intel OpenGL ICD: " + icd()));
        } catch (Throwable ignored) {
            // GL context not current yet
        }
    }

    // Both callers run on the diagnostics worker, after a current GL context loaded the ICD.
    static String icd() {
        if (!probed || !ArcConfig.WINDOWS) return "n/a";
        return intelIcd(vendor, adapter, () -> Icd.VALUE);
    }

    static String intelIcd(String vendor, Adapter gpu, Supplier<String> lookup) {
        return gpu.family.isArc() || vendor.toUpperCase(Locale.ROOT).contains("INTEL") ? lookup.get() : "n/a";
    }

    private static final class Icd {
        static final String VALUE = detect();

        private static String detect() {
            try { return WindowsGpu.loadedIcd(); }
            catch (RuntimeException | LinkageError unavailable) { return "n/a"; }
        }
    }

    private static void readDetails() {
        try {
            var caps = GL.getCapabilities();
            if (caps.OpenGL43) {
                limits = "arrayLayers=" + GL11.glGetInteger(GL30.GL_MAX_ARRAY_TEXTURE_LAYERS)
                        + " ssboBindings=" + GL11.glGetInteger(GL43.GL_MAX_SHADER_STORAGE_BUFFER_BINDINGS)
                        + " MDI=" + (caps.glMultiDrawElementsIndirect != 0L)
                        + " copyImage=" + (caps.glCopyImageSubData != 0L);
            }
            if (caps.GL_EXT_memory_object && caps.GL_EXT_memory_object_win32) {
                ByteBuffer id = ByteBuffer.allocateDirect(EXTMemoryObjectWin32.GL_LUID_SIZE_EXT).order(ByteOrder.LITTLE_ENDIAN);
                EXTMemoryObject.glGetUnsignedBytevEXT(EXTMemoryObjectWin32.GL_DEVICE_LUID_EXT, id);
                luid = id.getLong(0);
            }
        } catch (RuntimeException | LinkageError e) {
            System.out.println("[ArcFrame] Optional GPU details unavailable: " + e);
        }
    }

    public static String vendor() { return vendor; }
    public static String renderer() { return renderer; }
    public static String glVersion() { return glVersion; }
    public static int maxFragUnits() { return maxFragUnits; }
    public static int maxCombinedUnits() { return maxCombinedUnits; }
    public static boolean isProbed() { return probed; }
}
