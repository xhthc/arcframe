package viewpoint_arc017;

import java.lang.instrument.ClassDefinition;
import java.lang.instrument.Instrumentation;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import me.zed_0xff.zombie_buddy.*;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.description.type.TypeDescription;
import net.bytebuddy.dynamic.ClassFileLocator;
import net.bytebuddy.dynamic.DynamicType;
import net.bytebuddy.jar.asm.*;
import net.bytebuddy.pool.TypePool;
import viewpoint.addons.allowlist.ListedAllowList;
import viewpoint.addons.graph.ClassSource;

/** Test JVM only. Give ZB its normal instrumentation for its own annotation conversion.
 * No agent builder installation, transformer registration, game startup or definition of target classes. */
public final class HookAbiSmoke {
    private static final Set<String> OPTIONAL_EXTERNAL_TARGETS = Set.of("wt.rollinghills.Main");
    private static final int EXPECTED_EXTERNAL_PATCHES = 1;
    static Instrumentation instrumentation;

    private record ReflectionCheckResult(int classes, int fields, int methods) {}

    public static void premain(String args, Instrumentation api) throws Exception {
        instrumentation = api;
        var field = Loader.class.getDeclaredField("g_instrumentation");
        field.setAccessible(true);
        field.set(null, api);
    }

    private static void addon(Path jar) throws Exception {
        var loader = HookAbiSmoke.class.getClassLoader();
        try (var stream = loader.getResourceAsStream("viewpoint/addons/allowlist/42.23.0-jdk25-api1.0.0.properties")) {
            var list = ListedAllowList.read(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
            var scan = new viewpoint.addons.scan.Scanner(list, ClassSource.of(loader)).scan(Files.readAllBytes(jar));
            if (!scan.accepted()) throw new AssertionError(scan.refusals());
            for (var item : scan.findings()) if (item.grade() == viewpoint.addons.scan.Grade.RED ||
                    !item.subject().matches("viewpoint_arc017\\.(ArcBridge\\.(statusLine|dumpNow|reportResult|setReportListener|gpuValue|settingKey|setAlchemistIndirectMode|setAlchemistVehicleShader|bufferOwnership|vehicleSource|clothingSource|requestLayerSkip|viewpointFingerprint|copyViewpointFingerprint|shaderPack|shaderWarning)|ArcConfig\\.setDisplay)\\(.*"))
                throw new AssertionError(item);
            System.out.println("PASS: Viewpoint scanner accepted addon; 0 RED; reviewed bridge references=" + scan.findings().size());
        }
        try (var zip = new java.util.zip.ZipFile(jar.toFile())) {
            int classes = 0;
            for (var entry : Collections.list(zip.entries())) if (entry.getName().endsWith(".class")) {
                if (!entry.getName().equals("arcfixaddon/ArcFixAddon.class")) throw new AssertionError(entry.getName());
                classes++;
                var reader = new ClassReader(zip.getInputStream(entry));
                for (int i = 1; i < reader.getItemCount(); i++) {
                    int at = reader.getItem(i);
                    if (at == 0 || reader.readByte(at - 1) != 7) continue;
                    String type = reader.readUTF8(at, new char[reader.getMaxStringLength()]);
                    if (!type.matches("arcfixaddon/ArcFixAddon|viewpoint/api/[A-Za-z]+|viewpoint_arc017/Arc(Bridge|Config)"
                            + "|java/lang/(Object|String|Runnable|Throwable|System|NoSuchMethodError|invoke/(LambdaMetafactory|MethodHandles(\\$Lookup)?))"
                            + "|java/io/PrintStream|java/util/function/Supplier")) throw new AssertionError(type);
                }
            }
            if (classes != 1) throw new AssertionError("Expected one ArcFixAddon.class, found " + classes);
        }
    }

    private static void verifyArcInvocation(ClassLoader loader, String owner, String method, String desc) {
        try {
            var c = Class.forName(owner.replace('/', '.'), false, loader);
            if (!Modifier.isPublic(c.getModifiers())
                    || Arrays.stream(c.getMethods()).noneMatch(m -> m.getName().equals(method) && Type.getMethodDescriptor(m).equals(desc))) {
                throw new AssertionError("Missing or non-public hook target " + owner + "." + method + desc);
            }
        } catch (ClassNotFoundException ex) {
            throw new AssertionError("Missing hook helper class " + owner, ex);
        }
    }

    private static void verifySinglePatchWeave(
            Method apply, ClassLoader loader, ClassFileLocator locator, TypePool pool, String targetClass, TypeDescription type,
            String methodName, Class<?> patchClass) throws Exception {
        var builder = new ByteBuddy().redefine(type, locator);
        var out = (DynamicType.Builder<?>) apply.invoke(
                null, Map.of(methodName, List.of(patchClass)), targetClass, Map.of(), builder, type, loader, null, null);
        boolean[] matched = {false};
        try (var bytes = out.make(pool)) {
            new ClassReader(bytes.getBytes()).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int flags, String name, String desc, String signature, String[] exceptions) {
                    if (!methodName.equals(name)) return null;
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int op, String owner, String method, String d, boolean itf) {
                            if (!owner.startsWith("viewpoint_arc017/")) return;
                            verifyArcInvocation(loader, owner, method, d);
                            matched[0] = true;
                        }
                    };
                }
            }, 0);
        }
        if (!matched[0]) {
            throw new AssertionError("Patch " + patchClass.getName() + " did not weave into " + targetClass + "." + methodName);
        }
    }

    private static Class<?> loadClassNoInit(ClassLoader loader, Set<String> seenClasses, String className) {
        try {
            Class<?> cls = Class.forName(className, false, loader);
            seenClasses.add(className);
            return cls;
        } catch (ClassNotFoundException ex) {
            throw new AssertionError("Missing reflected class: " + className, ex);
        }
    }

    private static void checkField(
            ClassLoader loader, Set<String> seenClasses, int[] count,
            String className, String fieldName, String expectedTypeName, boolean expectStatic, boolean publicLookup) {
        Class<?> cls = loadClassNoInit(loader, seenClasses, className);
        Field field;
        try {
            field = publicLookup ? cls.getField(fieldName) : cls.getDeclaredField(fieldName);
        } catch (NoSuchFieldException ex) {
            throw new AssertionError("Missing " + (publicLookup ? "public " : "declared ")
                    + "field: " + className + "." + fieldName, ex);
        }
        if (Modifier.isStatic(field.getModifiers()) != expectStatic) {
            throw new AssertionError("Modifier mismatch on " + className + "." + fieldName
                    + ": expected static=" + expectStatic + ", actual static=" + Modifier.isStatic(field.getModifiers()));
        }
        String actualType = field.getType().getName();
        if (!expectedTypeName.equals(actualType)) {
            throw new AssertionError("Type mismatch on " + className + "." + fieldName
                    + ": expected " + expectedTypeName + ", actual " + actualType);
        }
        count[0]++;
    }

    private static void checkMethod(
            ClassLoader loader, Set<String> seenClasses, int[] count,
            String className, String methodName, String[] paramTypeNames, String expectedReturnName,
            boolean expectStatic, boolean publicLookup) {
        Class<?> cls = loadClassNoInit(loader, seenClasses, className);
        Class<?>[] paramTypes = new Class<?>[paramTypeNames.length];
        for (int i = 0; i < paramTypeNames.length; i++) {
            paramTypes[i] = switch (paramTypeNames[i]) {
                case "boolean" -> boolean.class;
                case "byte" -> byte.class;
                case "short" -> short.class;
                case "char" -> char.class;
                case "int" -> int.class;
                case "long" -> long.class;
                case "float" -> float.class;
                case "double" -> double.class;
                default -> loadClassNoInit(loader, seenClasses, paramTypeNames[i]);
            };
        }
        Method method;
        try {
            method = publicLookup ? cls.getMethod(methodName, paramTypes) : cls.getDeclaredMethod(methodName, paramTypes);
        } catch (NoSuchMethodException ex) {
            throw new AssertionError("Missing " + (publicLookup ? "public " : "declared ")
                    + "method: " + className + "." + methodName + Arrays.toString(paramTypeNames), ex);
        }
        if (Modifier.isStatic(method.getModifiers()) != expectStatic) {
            throw new AssertionError("Modifier mismatch on " + className + "." + methodName
                    + ": expected static=" + expectStatic + ", actual static=" + Modifier.isStatic(method.getModifiers()));
        }
        String actualReturn = method.getReturnType().getName();
        if (!expectedReturnName.equals(actualReturn)) {
            throw new AssertionError("Return type mismatch on " + className + "." + methodName
                    + ": expected " + expectedReturnName + ", actual " + actualReturn);
        }
        count[0]++;
    }

    private static void verifyPoseHandles(Class<?> shown) throws ReflectiveOperationException {
        var cache = BakedPoseCache.class.getDeclaredField("ACCESS");
        cache.setAccessible(true);
        var access = ((ClassValue<?>) cache.get(null)).get(shown);
        var getter = (MethodHandle) access.getClass().getDeclaredMethod("getter").invoke(access);
        var setter = (MethodHandle) access.getClass().getDeclaredMethod("setter").invoke(access);
        if (getter == null || !getter.type().equals(MethodType.methodType(int[].class, Object.class))
                || setter == null || !setter.type().equals(MethodType.methodType(void.class, Object.class, Object.class)))
            throw new AssertionError("BakedPoses.Shown handle types: " + getter + ", " + setter);
    }

    private static ReflectionCheckResult verifyReflectionContracts(ClassLoader loader) throws ReflectiveOperationException {
        Set<String> classes = new LinkedHashSet<>();
        int[] fields = {0};
        int[] methods = {0};

        // ArcBuildInfo
        loadClassNoInit(loader, classes, "viewpoint.Main");

        // FrameStreamSync / AlchemistFrameStream / FrameSnapshot / VehicleProbe
        checkField(loader, classes, fields, "viewpoint.render.FrameStream", "buffer", "int", true, false);
        checkField(loader, classes, fields, "viewpoint.render.FrameStream", "size", "long", true, false);
        checkField(loader, classes, fields, "viewpoint.render.FrameStream", "head", "long", true, false);
        checkField(loader, classes, fields, "viewpoint.render.FrameStream", "frameBytes", "long", true, false);
        checkMethod(loader, classes, methods, "viewpoint.render.Retirement", "retireDrawing",
                new String[]{"viewpoint.render.Retirement$Freeable"}, "void", true, true);

        // ArcBridge
        checkField(loader, classes, fields, "viewpoint.addons.AddonSystem", "loader", "viewpoint.addons.AddonLoader", false, false);
        checkField(loader, classes, fields, "viewpoint.addons.SettingsHub", "visible", "java.util.Map", false, false);

        // ArcDiagnostics
        checkField(loader, classes, fields, "viewpoint.FrameBetween", "decoupled", "boolean", true, false);
        checkField(loader, classes, fields, "viewpoint.core.View", "enabled", "boolean", true, true);
        checkField(loader, classes, fields, "viewpoint.core.View", "thirdPerson", "boolean", true, true);
        checkField(loader, classes, fields, "zombie.network.GameClient", "client", "boolean", true, true);
        checkField(loader, classes, fields, "zombie.network.GameServer", "server", "boolean", true, true);
        checkField(loader, classes, fields, "zombie.GameWindow", "states", "zombie.gameStates.GameStateMachine", true, true);
        checkField(loader, classes, fields, "zombie.gameStates.GameStateMachine", "current", "zombie.gameStates.GameState", false, true);
        checkMethod(loader, classes, methods, "zombie.core.opengl.RenderThread", "isWaitForRenderState", new String[0], "boolean", true, true);
        checkField(loader, classes, fields, "viewpoint.platform.ImGuiFrame", "failed", "boolean", true, false);
        checkField(loader, classes, fields, "viewpoint.platform.ImGuiFrame", "context", "imgui.internal.ImGuiContext", true, false);
        checkField(loader, classes, fields, "imgui.internal.ImGuiContext", "ptr", "long", false, true);

        // BakedPoseCache
        checkField(loader, classes, fields, "viewpoint.models.BakedPoses$Shown", "skinsOf", "zombie.core.skinnedmodel.model.ModelSlotRenderData", false, false);
        checkField(loader, classes, fields, "viewpoint.models.BakedPoses$Shown", "skins", "[I", false, false);
        verifyPoseHandles(loadClassNoInit(loader, classes, "viewpoint.models.BakedPoses$Shown"));

        // FrameSnapshot / FrameFields
        checkField(loader, classes, fields, "viewpoint.platform.Graphics", "FRAME_GENERATION", "viewpoint.platform.LiveSettings$Toggle", true, false);
        checkField(loader, classes, fields, "viewpoint.platform.ShaderPacks", "active", "viewpoint.platform.ShaderPacks$Active", true, false);
        checkField(loader, classes, fields, "viewpoint.platform.ShaderPacks", "drawn", "viewpoint.platform.ShaderPacks$Active", true, false);
        checkField(loader, classes, fields, "viewpoint.platform.GlProgram", "pack", "viewpoint.platform.ShaderPacks$Active", true, false);
        checkField(loader, classes, fields, "viewpoint.platform.ShaderPacks$Active", "pack", "viewpoint.platform.ShaderPack", false, false);
        checkField(loader, classes, fields, "viewpoint.platform.ShaderPacks$Active", "generation", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.platform.ShaderPack", "id", "java.lang.String", false, false);
        checkField(loader, classes, fields, "viewpoint.platform.ShaderPack", "name", "java.lang.String", false, false);
        checkField(loader, classes, fields, "viewpoint.platform.ShaderPack", "version", "java.lang.String", false, false);

        // Capture / CascadeProbe / FrameSnapshot
        checkField(loader, classes, fields, "viewpoint.render.WorldRenderer", "frame", "viewpoint.render.FrameContext", true, false);
        checkField(loader, classes, fields, "viewpoint.render.WorldRenderer", "shadows", "viewpoint.render.ShadowPass", true, false);
        checkField(loader, classes, fields, "viewpoint.render.WorldRenderer", "irisDrawn", "boolean", true, false);
        checkField(loader, classes, fields, "viewpoint.render.FrameContext", "scene", "viewpoint.render.SceneData", false, false);
        checkField(loader, classes, fields, "viewpoint.render.FrameContext", "pipeline", "viewpoint.platform.Pipeline", false, false);
        checkField(loader, classes, fields, "viewpoint.render.FrameContext", "index", "long", false, false);
        checkField(loader, classes, fields, "viewpoint.render.FrameContext", "width", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.render.FrameContext", "height", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.render.FrameContext", "outputWidth", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.render.FrameContext", "outputHeight", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.render.FrameContext", "upscaled", "boolean", false, false);
        checkField(loader, classes, fields, "viewpoint.render.FrameContext", "sun", "boolean", false, false);
        checkField(loader, classes, fields, "viewpoint.render.SceneData", "sunStrength", "float", false, false);
        for (String name : new String[]{"lightCount", "lampShadowCount"})
            checkField(loader, classes, fields, "viewpoint.render.SceneData", name, "int", false, false);
        checkField(loader, classes, fields, "viewpoint.render.WorldRenderer", "surfaces", "viewpoint.render.SurfacePass", true, false);
        checkField(loader, classes, fields, "viewpoint.render.SurfacePass", "lists", "viewpoint.render.LampLists", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ShadowPass", "lamps", "viewpoint.render.LampShadows", false, false);
        for (String name : new String[]{"frames", "handed", "kept", "clusterSum", "heldSum", "entries"})
            checkField(loader, classes, fields, "viewpoint.render.LampLists", name, "long", false, false);
        checkField(loader, classes, fields, "viewpoint.render.LampLists", "most", "int", false, false);
        for (String name : new String[]{"frames", "facesDrawn", "worldsDrawn", "posesDrawn"})
            checkField(loader, classes, fields, "viewpoint.render.LampShadows", name, "long", false, false);
        for (String name : new String[]{"count", "slots", "size"})
            checkField(loader, classes, fields, "viewpoint.render.LampShadows", name, "int", false, false);

        checkField(loader, classes, fields, "viewpoint.platform.Pipeline", "UPSCALING_MODES", "java.util.List", true, false);
        checkField(loader, classes, fields, "viewpoint.platform.Pipeline", "renderScale", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.platform.Pipeline", "upscaler", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.platform.Pipeline", "shadows", "boolean", false, false);
        checkField(loader, classes, fields, "viewpoint.platform.Pipeline", "shadowCascades", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.platform.Pipeline", "shadowResolution", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.platform.Pipeline", "farShadows", "boolean", false, false);
        checkField(loader, classes, fields, "viewpoint.platform.Pipeline", "lampShadows", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.platform.Pipeline", "contactShadows", "boolean", false, false);
        checkField(loader, classes, fields, "viewpoint.platform.Pipeline", "floorSurfaces", "boolean", false, false);

        // CascadeProbe
        checkField(loader, classes, fields, "viewpoint.render.ShadowPass", "fbos", "[I", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ShadowPass", "cascades", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ShadowPass", "size", "int", false, false);

        // SurfaceProbe
        checkField(loader, classes, fields, "viewpoint.render.SurfacePass", "targets", "viewpoint.render.Targets", false, false);
        checkField(loader, classes, fields, "viewpoint.render.Targets", "gbufferFbo", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.render.Targets", "width", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.render.Targets", "height", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.render.Targets", "depth", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.render.Targets", "albedo", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.render.Meshes", "wallArrays", "[I", true, false);
        checkField(loader, classes, fields, "viewpoint.render.Meshes", "floors", "viewpoint.render.FloorBakes", true, false);
        checkField(loader, classes, fields, "viewpoint.render.FloorBakes", "baked", "long", true, false);
        checkField(loader, classes, fields, "viewpoint.render.FloorBakes", "detail", "viewpoint.render.FloorSlices", false, false);
        checkField(loader, classes, fields, "viewpoint.render.FloorBakes", "low", "viewpoint.render.FloorSlices", false, false);
        checkField(loader, classes, fields, "viewpoint.render.FloorBakes", "ceilings", "viewpoint.render.CeilingBakes", false, false);
        checkField(loader, classes, fields, "viewpoint.render.CeilingBakes", "groups", "[Lviewpoint.render.FloorSlices;", false, false);
        checkField(loader, classes, fields, "viewpoint.render.FloorSlices", "arrays", "java.util.ArrayList", false, false);
        if (!List.class.isAssignableFrom(ArrayList.class)) throw new AssertionError("ArrayList not List");

        // VehicleProbe
        checkField(loader, classes, fields, "viewpoint.render.ModelPass", "draws", "viewpoint.render.ModelDraws", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelPass", "batches", "viewpoint.render.ModelBatches", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelPass", "uploads", "viewpoint.render.ModelUploads", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelDraws", "count", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelDraws", "material", "[I", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelDraws", "flags", "[I", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelDraws", "meshes", "[Lzombie.core.skinnedmodel.model.ModelMesh;", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelDraws", "bones", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelDraws", "baked", "viewpoint.render.BakedJobs", false, false);
        checkField(loader, classes, fields, "viewpoint.render.BakedJobs", "bones", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelBatches", "draws", "viewpoint.render.ModelDraws", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelBatches", "order", "[I", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelBatches", "count", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelBatches", "held", "[Lviewpoint.render.ModelMeshes$Held;", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelBatches", "textures", "[Lzombie.core.textures.Texture;", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelBatches", "runCount", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelBatches", "commands", "java.nio.IntBuffer", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelBatches", "instances", "java.nio.IntBuffer", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelBatches", "runs", "[I", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelBatches", "level", "[I", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelBatches", "bias", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelMeshes$Held", "firstVertex", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelMeshes$Held", "levels", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelMeshes$Held", "elements", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelMeshes$Held", "firstIndex", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelMeshes$Held", "levelElements", "[I", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelMeshes$Held", "levelFirst", "[I", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelUploads", "records", "viewpoint.render.ModelUploads$Range", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelUploads", "palettes", "viewpoint.render.ModelUploads$Range", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelUploads$Range", "buffer", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelUploads$Range", "at", "long", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelUploads$Range", "bytes", "long", false, false);

        // AlchemistIndirect shares the ModelBatches fields above with VehicleProbe.
        checkField(loader, classes, fields, "viewpoint.render.MeshArena", "commands", "java.nio.IntBuffer", true, false);
        checkField(loader, classes, fields, "viewpoint.render.MeshArena", "commandBuffer", "int", true, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelBatches", "slotDraws", "[I", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelMeshes$Held", "layout", "viewpoint.render.ModelMeshes$Layout", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ModelMeshes$Layout", "vao", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.render.PackDraws", "bucketCount", "int", true, false);
        checkField(loader, classes, fields, "viewpoint.render.PackDraws", "buckets", "java.util.ArrayList", true, false);
        checkField(loader, classes, fields, "viewpoint.render.PackDraws", "upload", "java.nio.IntBuffer", true, false);
        checkField(loader, classes, fields, "viewpoint.render.PackDraws$Bucket", "meshPage", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.render.PackDraws$Bucket", "artPage", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.render.PackDraws$Bucket", "count", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.render.PackDraws$Bucket", "commands", "[I", false, false);
        checkField(loader, classes, fields, "viewpoint.render.TextureFilter", "MODELS", "viewpoint.render.TextureFilter", true, false);
        checkField(loader, classes, fields, "viewpoint.render.TextureFilter", "SPRITES", "viewpoint.render.TextureFilter", true, false);
        checkField(loader, classes, fields, "viewpoint.render.ShellArena", "recordBytes", "long", true, false);
        checkField(loader, classes, fields, "viewpoint.render.ShellArena", "instanceBuffer", "int", true, false);
        checkField(loader, classes, fields, "viewpoint.render.ShellArena", "instancesAt", "long", true, false);
        checkField(loader, classes, fields, "viewpoint.render.ShellArena", "commands", "java.nio.IntBuffer", true, false);
        checkField(loader, classes, fields, "viewpoint.render.ShellArena", "pages", "[Lviewpoint.render.ShellArena$Page;", true, false);
        checkField(loader, classes, fields, "viewpoint.render.ShellArena", "spans", "viewpoint.render.ShellArena$IntList", true, false);
        checkField(loader, classes, fields, "viewpoint.render.ShellArena", "keys", "java.util.ArrayList", true, false);
        checkField(loader, classes, fields, "viewpoint.render.ShellArena", "atlasUnit", "int", true, false);
        checkField(loader, classes, fields, "viewpoint.render.ShellArena", "atlasesBound", "int", true, false);
        checkField(loader, classes, fields, "viewpoint.render.ShellArena$IntList", "a", "[I", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ShellArena$IntList", "n", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ShellArena$Page", "vao", "int", false, false);
        checkField(loader, classes, fields, "viewpoint.render.ShellArena$Page", "arrays", "java.util.IdentityHashMap", false, false);
        checkField(loader, classes, fields, "viewpoint.render.Meshes", "offlineAtlas", "int", true, true);
        checkMethod(loader, classes, methods, "viewpoint.render.FrameStream", "buffer", new String[0], "int", true, false);
        checkMethod(loader, classes, methods, "viewpoint.render.MeshArena", "bindForModels", new String[]{"int","int"}, "void", true, false);
        checkMethod(loader, classes, methods, "viewpoint.render.MeshArena", "unbindForModels", new String[]{"int","int"}, "void", true, false);
        checkMethod(loader, classes, methods, "viewpoint.render.ModelBatches$State", "set", new String[]{"int"}, "void", false, true);
        checkMethod(loader, classes, methods, "viewpoint.render.ModelBatches$State", "texture", new String[]{"int","int"}, "void", false, true);
        checkMethod(loader, classes, methods, "viewpoint.render.PackModels", "table", new String[0], "int", true, false);
        checkMethod(loader, classes, methods, "viewpoint.render.PackArena", "bind", new String[]{"int","int","long"}, "void", true, false);
        checkMethod(loader, classes, methods, "viewpoint.render.PackArt", "texture", new String[]{"int"}, "int", true, false);
        checkMethod(loader, classes, methods, "viewpoint.render.TextureFilter", "get", new String[0], "int", false, false);
        checkMethod(loader, classes, methods, "viewpoint.render.TextureFilter", "sampler", new String[]{"int"}, "int", false, false);
        checkMethod(loader, classes, methods, "viewpoint.render.TextureFilter", "apply", new String[]{"viewpoint.platform.GlProgram"}, "void", false, false);
        checkMethod(loader, classes, methods, "viewpoint.render.ShellArena", "bindRecords", new String[]{"long"}, "void", true, false);
        checkMethod(loader, classes, methods, "viewpoint.render.AtlasGroups", "bind", new String[]{"int","java.util.List","int","int","int"}, "void", true, false);
        checkMethod(loader, classes, methods, "viewpoint.render.AtlasGroups", "release", new String[]{"int","int"}, "void", true, false);
        checkMethod(loader, classes, methods, "viewpoint.render.Meshes", "bindFloorArray", new String[]{"int"}, "void", true, false);

        // Methods
        checkMethod(loader, classes, methods, "viewpoint.addons.AddonSystem", "current", new String[0], "viewpoint.addons.AddonSystem", true, true);
        checkMethod(loader, classes, methods, "viewpoint.addons.AddonLoader", "settings", new String[0], "viewpoint.addons.SettingsHub", false, false);
        checkMethod(loader, classes, methods, "viewpoint.addons.settings.HostSettings", "luaValue", new String[]{"java.lang.String"}, "java.lang.Object", false, true);
        checkMethod(loader, classes, methods, "viewpoint.platform.Profile", "report", new String[0], "java.lang.String", true, true);
        for (String name : new String[]{"shellsInView", "shellVertices", "shellUploads", "farLampCards", "farInView",
                "farDrawn", "farTrees", "farFullColours", "farHalfColours", "farQuarterColours"})
            checkField(loader, classes, fields, "viewpoint.platform.Profile", name, "int", true, true);
        for (String name : new String[]{"bandVertices", "shellVerticesDrawn"})
            checkField(loader, classes, fields, "viewpoint.platform.Profile", name, "long", true, true);
        for (String name : new String[]{"lampListsReport", "lampShadowsReport", "headlightsReport"})
            checkField(loader, classes, fields, "viewpoint.platform.Profile", name, "java.util.function.Supplier", true, true);
        checkMethod(loader, classes, methods, "viewpoint.platform.ProfileReports", "last", new String[0], "java.lang.String", true, false);
        checkMethod(loader, classes, methods, "zombie.core.GameVersion", "getPatch", new String[0], "int", false, true);
        checkMethod(loader, classes, methods, "viewpoint.platform.WindowsMemory", "video", new String[]{"long", "java.lang.String"}, "viewpoint.platform.WindowsMemory$Video", true, false);
        checkMethod(loader, classes, methods, "viewpoint.platform.WindowsMemory$Video", "luid", new String[0], "long", false, false);
        checkMethod(loader, classes, methods, "viewpoint.platform.WindowsMemory$Video", "name", new String[0], "java.lang.String", false, false);
        checkMethod(loader, classes, methods, "viewpoint.platform.WindowsMemory$Video", "dedicatedMiB", new String[0], "long", false, false);
        checkMethod(loader, classes, methods, "viewpoint.platform.WindowsMemory$Video", "unified", new String[0], "boolean", false, false);
        checkMethod(loader, classes, methods, "viewpoint.platform.LiveSettings", "find", new String[]{"java.lang.String"}, "viewpoint.platform.LiveSettings$Setting", true, false);
        checkMethod(loader, classes, methods, "viewpoint.platform.LiveSettings$Toggle", "get", new String[0], "boolean", false, true);
        checkMethod(loader, classes, methods, "viewpoint.platform.LiveSettings$Choice", "shownAs", new String[]{"[Ljava.lang.String;"}, "void", false, true);
        checkMethod(loader, classes, methods, "viewpoint.platform.LiveSettings$Setting", "describe", new String[]{"java.lang.String"}, "void", false, true);
        checkMethod(loader, classes, methods, "viewpoint.platform.Shaders", "read", new String[]{"java.lang.String", "viewpoint.platform.ShaderPack", "[Z"}, "java.lang.String", true, false);
        checkMethod(loader, classes, methods, "viewpoint.platform.LiveSettings$Choice", "labels", new String[0], "[Ljava.lang.String;", false, false);
        checkMethod(loader, classes, methods, "viewpoint.platform.Graphics", "vanilla", new String[0], "boolean", true, true);
        checkMethod(loader, classes, methods, "zombie.core.textures.Texture", "isReady", new String[0], "boolean", false, true);

        return new ReflectionCheckResult(classes.size(), fields[0], methods[0]);
    }

    static Method patcher() {
        var apply = Arrays.stream(PatchEngine.class.getDeclaredMethods())
                .filter(m -> m.getName().equals("lambda$applyPatches$1")).findFirst().orElseThrow();
        apply.setAccessible(true);
        return apply;
    }

    static Class<?> weave(String name, Class<?>... patches) throws Exception {
        var loader = HookAbiSmoke.class.getClassLoader();
        var pool = TypePool.Default.of(loader);
        var type = pool.describe(name).resolve();
        var methods = new HashMap<String, List<Class<?>>>();
        for (var patch : patches) methods.computeIfAbsent(patch.getAnnotation(Patch.class).methodName(),
                k -> new ArrayList<>()).add(patch);
        var builder = new ByteBuddy().redefine(type, ClassFileLocator.ForClassLoader.of(loader));
        var out = (DynamicType.Builder<?>) patcher().invoke(null, methods, name, Map.of(), builder, type, loader, null, null);
        var target = Class.forName(name, false, loader);
        try (var bytes = out.make(pool)) {
            instrumentation.redefineClasses(new ClassDefinition(target, bytes.getBytes()));
        }
        return target;
    }

    public static void main(String[] args) throws Exception {
        addon(Path.of(args[0]));
        var loader = HookAbiSmoke.class.getClassLoader();
        var locator = ClassFileLocator.ForClassLoader.of(loader);
        var pool = TypePool.Default.of(loader);
        var apply = patcher();

        List<Class<?>> discovered = PatchEngine.collectPatches("viewpoint_arc017", loader);
        if (discovered.size() != 78 || new HashSet<>(discovered).size() != 78)
            throw new AssertionError("Expected 78 distinct @Patch classes, found " + discovered.size());

        var patches = new TreeMap<String, Map<String, List<Class<?>>>>();
        var seenExternalTargets = new TreeSet<String>();
        int externalPatches = 0;
        int activePatches = 0;

        for (var c : discovered) {
            Patch p = c.getAnnotation(Patch.class);
            if (p == null || p.className().isBlank() || p.methodName().isBlank()) {
                throw new AssertionError("Invalid @Patch metadata on " + c.getName());
            }
            if (OPTIONAL_EXTERNAL_TARGETS.contains(p.className())) {
                if (p.className().startsWith("viewpoint.") || p.className().startsWith("zombie.")) {
                    throw new AssertionError("Refusing to allowlist core target: " + p.className());
                }
                // Rolling Hills is optional. Verify advice linkage without claiming an installed external ABI.
                try (var stub = new ByteBuddy().subclass(Object.class).name("wt.rollinghills.Main")
                        .defineMethod("selectRenderer", void.class, Modifier.PUBLIC).withParameters(Object.class)
                        .intercept(net.bytebuddy.implementation.StubMethod.INSTANCE).make()) {
                    var fixture = new ClassFileLocator.Compound(ClassFileLocator.Simple.of(stub.getAllTypes()), locator);
                    var fixturePool = TypePool.Default.of(fixture);
                    verifySinglePatchWeave(apply, loader, fixture, fixturePool, p.className(),
                            fixturePool.describe(p.className()).resolve(), p.methodName(), c);
                }
                seenExternalTargets.add(p.className());
                externalPatches++;
                continue;
            }
            patches.computeIfAbsent(p.className(), key -> new TreeMap<>())
                    .computeIfAbsent(p.methodName(), key -> new ArrayList<>()).add(c);
            activePatches++;
        }

        if (!seenExternalTargets.equals(OPTIONAL_EXTERNAL_TARGETS) || externalPatches != EXPECTED_EXTERNAL_PATCHES) {
            throw new AssertionError("External allowlist mismatch: expected=" + OPTIONAL_EXTERNAL_TARGETS
                    + " (" + EXPECTED_EXTERNAL_PATCHES + "), actual=" + seenExternalTargets + " (" + externalPatches + ")");
        }

        var wovenMethodDescs = new TreeSet<String>();
        int checkedMethods = 0;
        for (var target : patches.entrySet()) {
            String targetClass = target.getKey();
            Map<String, List<Class<?>>> methodMap = target.getValue();
            TypeDescription type = pool.describe(targetClass).resolve();
            var builder = new ByteBuddy().redefine(type, locator);
            var out = (DynamicType.Builder<?>) apply.invoke(null, methodMap, targetClass, Map.of(), builder, type, loader, null, null);
            var found = new TreeSet<String>();
            var puts = new HashSet<String>();
            var observers = new HashMap<String, Integer>();
            try (var bytes = out.make(pool)) {
                new ClassReader(bytes.getBytes()).accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override
                    public MethodVisitor visitMethod(int flags, String name, String desc, String signature, String[] exceptions) {
                        if (!methodMap.containsKey(name)) return null;
                        return new MethodVisitor(Opcodes.ASM9) {
                            boolean guard;
                            boolean wovenInMethod;
                            final boolean issue = targetClass.equals("viewpoint.render.ModelBatches") && name.equals("issue");
                            final boolean ahead = targetClass.equals("viewpoint.platform.ProgramsAhead") && name.equals("begin");
                            final List<String> order = new ArrayList<>();
                            final boolean startup = targetClass.equals("viewpoint.Main") && name.equals("main")
                                    && desc.equals("([Ljava/lang/String;)V");
                            final boolean fetch = targetClass.equals("zombie.iso.ISWorldObjectContextMenuLogic") && name.equals("fetch")
                                    && desc.equals("(Lse/krka/kahlua/vm/KahluaTable;Lzombie/iso/IsoObject;DZ)V");
                            int startupCalls;
                            Label handler;
                            int savedSprite = -1, lastLoad = -1;
                            boolean inExit, empty, patched, nullName, restored, rethrown;

                            @Override
                            public void visitTryCatchBlock(Label start, Label end, Label catchLabel, String exception) {
                                if (fetch && "java/lang/Throwable".equals(exception)) handler = catchLabel;
                            }

                            @Override
                            public void visitLabel(Label label) { if (label == handler) inExit = true; }

                            @Override
                            public void visitVarInsn(int op, int slot) {
                                if (patched && savedSprite < 0 && op == Opcodes.ASTORE) savedSprite = slot;
                                if (inExit && op == Opcodes.ALOAD) lastLoad = slot;
                            }

                            @Override
                            public void visitLdcInsn(Object value) { empty = "".equals(value); }

                            @Override
                            public void visitInsn(int op) {
                                nullName = op == Opcodes.ACONST_NULL;
                                if (restored && op == Opcodes.ATHROW) rethrown = true;
                            }

                            @Override
                            public void visitFieldInsn(int op, String owner, String field, String d) {
                                if (op == Opcodes.GETSTATIC && owner.equals("viewpoint_arc017/Capture")
                                        && field.equals("captureArmed") && d.equals("Z")) guard = true;
                            }

                            @Override
                            public void visitMethodInsn(int op, String owner, String method, String d, boolean itf) {
                                if (issue && (owner.equals("viewpoint_arc017/Capture") || owner.equals("viewpoint_arc017/AlchemistIndirect")))
                                    order.add(method);
                                if (ahead && (owner.equals("viewpoint_arc017/ArcGpu") && method.equals("ensureProbed")
                                        || owner.equals("java/lang/Thread") && method.equals("start"))) order.add(method);
                                if (startup && op == Opcodes.INVOKESTATIC && owner.equals("viewpoint_arc017/Main")
                                        && method.equals("onViewpointStartup") && d.equals("()V")) startupCalls++;
                                if (fetch && owner.equals("java/lang/ThreadLocal")) throw new AssertionError("ThreadLocal in fetch");
                                if (fetch && owner.equals("zombie/iso/sprite/IsoSprite") && method.equals("setName")
                                        && d.equals("(Ljava/lang/String;)V")) {
                                    if (!inExit && empty) patched = true;
                                    if (inExit && nullName && savedSprite >= 0 && lastLoad == savedSprite) restored = true;
                                }
                                empty = nullName = false;
                                if (!owner.startsWith("viewpoint_arc017/")) return;
                                wovenInMethod = true;
                                if (targetClass.endsWith(".Shaders") && desc.contains("ShaderPack;") && owner.endsWith("/ShaderFix")) order.add(method);
                                if (method.equals("patchGlassWater") || method.equals("patchVehicle") || method.equals("patchLook") || method.equals("observeModel")) {
                                    if (!desc.equals("(Ljava/lang/String;Lviewpoint/platform/ShaderPack;[Z)Ljava/lang/String;"))
                                        throw new AssertionError("Unexpected Shaders.read overload: " + desc);
                                    observers.merge(method, 1, Integer::sum);
                                }
                                if (name.equals("put") && method.equals("afterPut") && !puts.add(desc))
                                    throw new AssertionError("duplicate barrier");
                                if (method.equals("frameEnded")) observers.merge(method, 1, Integer::sum);
                                if (owner.endsWith("/Capture") || owner.endsWith("/CascadeProbe")) {
                                    if (!guard && owner.endsWith("/Capture")) throw new AssertionError("unguarded " + name);
                                    guard = false;
                                    if (name.equals("begin") || name.equals("finish")) observers.merge(method, 1, Integer::sum);
                                    if (name.equals("bindFloorArray") && !desc.equals("(II)V")
                                            || name.equals("put") && !desc.equals("(Ljava/nio/IntBuffer;I)J")) throw new AssertionError(desc);
                                }
                                verifyArcInvocation(loader, owner, method, d);
                            }

                            @Override
                            public void visitEnd() {
                                if (targetClass.endsWith(".Shaders") && desc.contains("ShaderPack;")) {
                                    if (Collections.frequency(order, "patchShader") != 1) throw new AssertionError(order);
                                    System.out.println("Woven: Shaders.read(pack) order=" + order);
                                }
                                if (issue && !order.equals(List.of("event", "modelBatchesIssue", "event")))
                                    throw new AssertionError("Capture must wrap ModelBatches.issue: " + order);
                                if (ahead && !order.equals(List.of("ensureProbed", "start")))
                                    throw new AssertionError("Probe must precede ProgramsAhead worker: " + order);
                                if (startup && startupCalls != 1) throw new AssertionError("startup calls: " + startupCalls);
                                if (fetch && !(patched && restored && rethrown))
                                    throw new AssertionError("missing sprite patch, restoration or rethrow");
                                if (wovenInMethod) {
                                    wovenMethodDescs.add(targetClass + "." + name + desc);
                                    if (found.add(name)) System.out.println("Woven: " + type.getName() + "." + name + desc);
                                }
                            }
                        };
                    }
                }, 0);
            }
            if (!found.equals(methodMap.keySet())) {
                var missing = new TreeSet<>(methodMap.keySet());
                missing.removeAll(found);
                throw new AssertionError(targetClass + " expected methods=" + methodMap.keySet()
                        + ", woven=" + found + ", missing=" + missing);
            }
            if (targetClass.endsWith(".WorldRenderer")
                    && !observers.equals(Map.of("begin", 1, "began", 1, "finishing", 1, "finished", 1, "finishFailed", 1, "frameEnded", 1))) {
                throw new AssertionError(observers);
            }
            if (targetClass.endsWith(".FrameStream") && puts.size() != 3) throw new AssertionError(puts);
            if (targetClass.endsWith(".Shaders") && !observers.equals(Map.of("patchGlassWater", 1, "patchVehicle", 1, "patchLook", 1, "observeModel", 1)))
                throw new AssertionError("Expected one pack-aware call per shader fix: " + observers);

            for (var methodEntry : methodMap.entrySet()) {
                List<Class<?>> patchList = methodEntry.getValue();
                if (patchList.size() > 1) {
                    for (Class<?> patchClass : patchList) {
                        verifySinglePatchWeave(apply, loader, locator, pool, targetClass, type, methodEntry.getKey(), patchClass);
                    }
                }
            }
            checkedMethods += found.size();
        }

        if (!wovenMethodDescs.contains("viewpoint.render.FrameStream.frameStarted()V"))
            throw new AssertionError("FrameStream.frameStarted missing");
        if (!wovenMethodDescs.contains("viewpoint.SceneDrawer.drawFrame()V")) throw new AssertionError("drawFrame guard missing");
        if (!wovenMethodDescs.contains("viewpoint.render.ModelBatches.issue(Lviewpoint/render/ModelBatches$State;)V")
                || !wovenMethodDescs.contains("viewpoint.platform.ProgramsAhead.begin(Ljava/util/List;)V"))
            throw new AssertionError("Missing model capture or shader worker hook");
        ReflectionCheckResult refl = verifyReflectionContracts(loader);
        if (!refl.equals(new ReflectionCheckResult(71, 161, 36))) throw new AssertionError(refl);
        System.out.println("PASS: @Patch discovery=" + discovered.size() + ", woven=" + (activePatches + externalPatches) + "/" + discovered.size()
                + ", verified Viewpoint/PZ patches=" + activePatches
                + " across " + patches.size() + " target classes (" + checkedMethods + " method names, "
                + wovenMethodDescs.size() + " method descriptors), in-memory only");
        System.out.println("PASS: optional external allowlist=" + seenExternalTargets
                + " (" + externalPatches + " patch, synthetic target)");
        System.out.println("PASS: reflection contracts verified: classes=" + refl.classes()
                + ", fields=" + refl.fields() + ", methods=" + refl.methods());
    }
}
