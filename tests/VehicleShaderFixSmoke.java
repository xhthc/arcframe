package viewpoint_arc017;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.regex.Pattern;
import viewpoint.platform.Settings;
import viewpoint.platform.ShaderPack;
import viewpoint.platform.ShaderPacks;

/** Use the real pack resolver and preprocessor in a disposable, offline test JVM. */
public final class VehicleShaderFixSmoke {
    private static final String GLASS = "vehicle_glass.frag", BODY = "vehicle_gbuffer.frag", LIB = "lib/vehicle.glsl";
    private static final String EARLY = "layout(early_fragment_tests) in;";
    private static final List<String> FILES = List.of(GLASS, BODY, "vehicle_shadow.frag", LIB, "glass_flow.frag", "iris/vehicle_fragment.glsl");
    private static Method read, load;

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    private static String stock(String path) throws Exception {
        try (var in = VehicleShaderFixSmoke.class.getResourceAsStream("/viewpoint/shaders/" + path)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String read(String path) throws Exception {
        return (String) read.invoke(null, path, null, new boolean[1]);
    }

    private static void gpu(String code) throws Exception {
        var adapter = ArcGpu.class.getDeclaredField("adapter");
        var probed = ArcGpu.class.getDeclaredField("probed");
        adapter.setAccessible(true);
        probed.setAccessible(true);
        adapter.set(null, ArcGpu.identify("Intel", "Intel Arc " + code));
        probed.setBoolean(null, true);
    }

    private static void balanced(String text) {
        var stack = new java.util.ArrayDeque<Character>();
        for (char c : text.replaceAll("(?s)/\\*.*?\\*/|//[^\\n]*", "").toCharArray()) {
            if (c == '(' || c == '{') stack.push(c);
            if (c == ')' || c == '}') check(stack.pop() == (c == ')' ? '(' : '{'), "mismatched GLSL delimiter");
        }
        check(stack.isEmpty(), "unclosed GLSL delimiter");
    }

    private static void inspect(String mode) throws Exception {
        for (String file : FILES) {
            String original = stock(file), text = read(file);
            boolean early = file.equals(GLASS) && !mode.equals("off");
            boolean full = mode.equals("full") && (file.equals(GLASS) || file.equals(BODY));
            check(text.contains(EARLY) == early && text.indexOf(EARLY) == text.lastIndexOf(EARLY), mode + " layout: " + file);
            if (!full) {
                check((early ? text.replace(EARLY + "\n", "") : text).equals(original), mode + " unexpected rewrite: " + file);
                continue;
            }
            balanced(text);
            for (String bad : List.of("ZONES[", "GUARDS[", "zonesAt(", "transpose(uSwitches", "dot(zones"))
                check(!text.contains(bad), file + ": " + bad);
            check(!Pattern.compile("\\btexture\\s*\\(").matcher(text).find(), "implicit material sample");
            var dynamic = Pattern.compile("\\[(?![0-9]+\\])[^]]*]").matcher(text);
            if (dynamic.find()) throw new AssertionError(file + " runtime index " + dynamic.group());
            String main = text.substring(text.indexOf("void main()"));
            for (String derivative : List.of("dFdx(vUv)", "dFdy(vUv)", "dFdx(uv2)", "dFdy(uv2)", "windowCover()"))
                check(main.indexOf(derivative) >= 0 && main.indexOf(derivative) < main.indexOf("cameraClear("), derivative);
            check(main.indexOf("discard;") > main.indexOf("cameraClear(") && main.indexOf("discard;") < main.indexOf("Vehicle v = vehicle("), "late window test");
            check(main.contains(early ? "if (window <= 0.0) discard;" : "if (window > fadeNoise()) discard;"), "coverage test");
            check(text.contains("if (gone > 0.5) discard;") == early, "glass-only removed part test");
            check(text.endsWith(original.substring(original.indexOf("  vec3 n = ", original.indexOf("void main()")))), "lamp, snow and output");
            for (String sampler : List.of("uZones", "uLamps")) check(text.contains("textureGrad(" + sampler + ", vUv, dx, dy)"), sampler);
            for (String sampler : List.of("uRustMap", "uDamage1Shell", "uDamage2Shell", "uDamage1Overlay", "uDamage2Overlay"))
                check(text.contains("textureGrad(" + sampler + ", uv2, dx2, dy2)"), sampler);
            String[] switches = {"gone", "lit", "damage1", "damage2", "intensity", "bloody"};
            for (int k = 0; k < 12; k += 2) {
                String select = "arcSwitch(z, uSwitches[" + k + "], uSwitches[" + (k+1) + "])";
                check(text.contains("float " + switches[k/2] + " = " + (k == 8 ? select : "step(0.5, " + select + ")") + ";"), "switch pair " + k);
            }
            for (String token : List.of("round(clamp(m, 0.0, 1.0) * 4.0)", "length(m - vec3(q) * 0.25) < 0.01", "100 * q.r + 10 * q.g + q.b",
                    "z & 3, r = (z >> 2) & 3", "if (z < 0) return 0.0;", "z == 0 || z == 17 || z == 18", "z == 1 || (z >= 19 && z <= 22)",
                    "arcWindow(base, last), arcWindow(base + ivec2(1, 0), last)", "arcWindow(base + ivec2(0, 1), last), arcWindow(base + ivec2(1, 1), last)",
                    "z < 16 ? (c == 0 ? a[0] : c == 1 ? a[1] : c == 2 ? a[2] : a[3])",
                    "c == 0 ? b[0] : c == 1 ? b[1] : c == 2 ? b[2] : b[3]", "r == 0 ? v.x : r == 1 ? v.y : r == 2 ? v.z : v.w",
                    "uKind != 2 && tex.a < 1.0", "uRust == 0.0 ? vec4(0.0)", "bloody > 0.0 && intensity >= 0.0001",
                    "damage1 > 0.0 ? textureGrad(uDamage1Shell", "damage2 > 0.0 ? textureGrad(uDamage2Shell",
                    "if (w1 > 0.0)", "if (w2 > 0.0)", "if (shell1.a > 0.0)", "if (shell2.a > 0.0)"))
                check(text.contains(token), token);
            check(ShaderFix.patchVehicle(file, text, null, new boolean[1]) == text, "double patch");
        }
    }

    private static void fallback(Path home) throws Exception {
        String lib = stock(LIB);
        var active = ShaderPacks.active();
        var pack = active.pack;
        Path override = home.resolve(LIB);
        Files.createDirectories(override.getParent());
        Settings.dev = true;
        Settings.shaderDir = home.toString();
        try {
            for (String changed : List.of(lib.replace("0.01", "0.02"), lib + "\nfloat windowCover() {}\n", lib.replace("uKind == 0", "false"))) {
                Files.writeString(override, changed);
                check(read(LIB).equals(changed), "override not resolved");
                check(read(GLASS).equals(stock(GLASS)) && read(BODY).equals(stock(BODY)), "partial library patch");
                check(ShaderFix.patchVehicle(BODY, stock(BODY), pack, new boolean[1]).equals(stock(BODY))
                        && ArcBridge.vehicleSource().contains("body: lib/vehicle.glsl SHA mismatch"), ArcBridge.vehicleSource());
                ArcBridge.setAlchemistVehicleShader("early_z");
                check(read(GLASS).equals(stock(GLASS)), "early tests on unknown vehicle library");
                ShaderFix.patchVehicle(GLASS, stock(GLASS), pack, new boolean[1]);
                check(ArcBridge.vehicleSource().contains("glass: lib/vehicle.glsl SHA mismatch") && ArcBridge.vehicleSource().contains("Early-Z"), ArcBridge.vehicleSource());
                check(ArcBridge.vehicleSource().length() <= 200 && ArcBridge.vehicleSource().contains("restart required"), "clipped: " + ArcBridge.vehicleSource());
                ArcBridge.setAlchemistVehicleShader("full");
            }
        } finally {
            Settings.dev = false;
            Settings.shaderDir = null;
        }
        for (String file : List.of(GLASS, BODY)) {
            String original = stock(file);
            String changed = original + " ";
            check(ShaderFix.patchVehicle(file, changed, pack, new boolean[1]) == changed
                    && ArcBridge.vehicleSource().contains((file.equals(GLASS) ? "glass" : "body") + ": fragment SHA mismatch"), ArcBridge.vehicleSource());
            check(ShaderFix.patchVehicle(file, original, pack, "invalid argument") == original
                    && ArcBridge.vehicleSource().contains("verification unavailable"), ArcBridge.vehicleSource());
            for (String drift : List.of(original.replace("vehicle();", "custom();"), original + EARLY, original + original))
                check(ShaderFix.patchVehicle(file, drift, null, new boolean[1]) == drift, "fragment drift");
            check(ShaderFix.patchVehicle("iris/" + file, original, null, new boolean[1]) == original, "path alias");
        }
        ArcConfig.enabled = false;
        inspect("off");
        for (String file : List.of(BODY, GLASS)) ShaderFix.patchVehicle(file, "stock", pack, new boolean[1]);
        check(!ArcBridge.vehicleSource().contains("SKIPPED"), ArcBridge.vehicleSource());
        ArcConfig.enabled = true;
    }

    private record RGB(float r, float g, float b) {
        boolean near(RGB other) {
            float x = r - other.r, y = g - other.g, z = b - other.b;
            return (float) Math.sqrt(x*x + y*y + z*z) < 0.01f;
        }

        int grid() {
            int x = Math.round(clamp(r)*4), y = Math.round(clamp(g)*4), z = Math.round(clamp(b)*4);
            return near(new RGB(x*.25f, y*.25f, z*.25f)) ? 100*x + 10*y + z : -1;
        }
    }

    private static float clamp(float x) { return Math.min(1, Math.max(0, x)); }
    private static float mix(float a, float b, float t) { return a*(1-t) + b*t; }
    private static float smooth(float lo, float hi, float x) {
        float t = clamp((x-lo)/(hi-lo));
        return t*t*(3-2*t);
    }

    // Read both palettes from the JAR and the integer case table from the emitted GLSL.
    private static void parity(String lib, String text) {
        var rgb = Pattern.compile("vec3\\(([0-9.]+), ([0-9.]+), ([0-9.]+)\\)");
        RGB[] colours = rgb.matcher(lib.substring(lib.indexOf("const vec3 ZONES"), lib.indexOf("float vehicleWindow"))).results()
                .map(m -> new RGB(Float.parseFloat(m.group(1)), Float.parseFloat(m.group(2)), Float.parseFloat(m.group(3))))
                .toArray(RGB[]::new);
        check(colours.length == 31, "stock zones and guards");
        var windows = new HashSet<Integer>();
        Pattern.compile("k == (\\d+)").matcher(text.substring(text.indexOf("float arcWindow"), text.indexOf("float windowCover")))
                .results().forEach(m -> windows.add(Integer.parseInt(m.group(1))));
        check(windows.size() == 6, "six window colours");
        int samples = 0;
        var random = new Random(750);
        var cases = Pattern.compile("case (\\d+): +return (?:uKind == 0 \\? (\\d+) : )?(\\d+);");
        float[] delta = {-.010001f, -.01f, -.005f, 0, .005f, .01f, .010001f};
        for (int kind = 0; kind < 2; kind++) {
            var palette = Arrays.copyOf(colours, 27);
            if (kind == 0) System.arraycopy(colours, 27, palette, 12, 4);
            var table = new HashMap<Integer, Integer>();
            var m = cases.matcher(text.substring(text.indexOf("int arcZone("), text.indexOf("bool vehicleWindscreen(")));
            while (m.find()) table.put(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(kind == 0 && m.group(2) != null ? 2 : 3)));
            check(table.size() == 27, "emitted zone cases");
            var inputs = new java.util.ArrayList<RGB>();
            for (int i = 0; i < 125; i++) inputs.add(new RGB(i/25*.25f, i/5%5*.25f, i%5*.25f));
            for (RGB c : palette) for (float r : delta) for (float g : delta) for (float b : delta)
                inputs.add(new RGB(c.r+r, c.g+g, c.b+b));
            for (RGB c : palette) inputs.add(new RGB(Math.round(c.r*255)/255f, Math.round(c.g*255)/255f, Math.round(c.b*255)/255f));
            for (int i = 0; i < 973; i++) inputs.add(new RGB(random.nextFloat(), random.nextFloat(), random.nextFloat()));
            for (RGB p : inputs) {
                int z = table.getOrDefault(p.grid(), -1), expected = -1;
                for (int j = 0; j < 27; j++) if (p.near(palette[j])) expected = j;
                check(z == expected && windows.contains(p.grid()) == (expected >= 6 && expected < 12), "zone or window mismatch at " + p);
                // Distinct values for all 192 column-major floats catch accidental transposition.
                for (int k = 0; k < 12; k += 2) {
                    float sum = 0;
                    for (int c = 0; c < 4; c++) for (int r = 0; r < 4; r++) {
                        if (expected == 4*c+r) sum += (16*k + 4*r+c+1)/193f;
                        if (expected == 16+4*c+r) sum += (16*(k+1) + 4*r+c+1)/193f;
                    }
                    float selected = z < 0 ? 0 : (16*(z < 16 ? k : k+1) + 4*(z & 3) + ((z >> 2) & 3)+1)/193f;
                    check(sum == selected, "switch mismatch");
                }
                samples++;
            }
        }
        check(samples == 20_772, "sample count");
        System.out.println("PASS: CPU zone/window and six switch pairs: 20,772/20,772 (10,386 per palette)");
        check(text.contains(lib.substring(lib.indexOf("vec3 painted("), lib.indexOf("vec3 blood("))), "stock painted HSV");
        check(text.contains(lib.substring(lib.indexOf("float vehicleSnow("), lib.indexOf("vec3 zone("))), "stock snow");
        check(text.contains(lib.substring(lib.indexOf("  float paint = (1.0 - tex.a)"))), "stock material outputs");
        check(text.contains(lib.substring(lib.indexOf("  float c = mix(mix(w.x"), lib.indexOf("float switched("))), "stock interpolation and fwidth");
        float[] stock = new float[4], patched = new float[4];
        for (int pattern = 0; pattern < 2401; pattern++) {
            int value = pattern;
            for (int i = 0; i < 4; i++, value /= 7) {
                RGB texel = colours[5 + value%7];
                stock[i] = 0;
                for (int j = 6; j < 12; j++) if (texel.near(colours[j])) stock[i]++;
                patched[i] = windows.contains(texel.grid()) ? 1 : 0;
            }
            for (float x : new float[]{0, .25f, .49f, .5f, .51f, .75f}) for (float y : new float[]{0, .33f, .5f, .67f})
                check(cover(stock, x, y) == cover(patched, x, y), "window edge " + pattern);
        }
        System.out.println("PASS: 2,401 four-texel patterns including mixed zones 6/8, bilinear and fwidth edges");
        materials();
    }

    private static float bilinear(float[] w, float x, float y) {
        return mix(mix(w[0], w[1], x), mix(w[2], w[3], x), y);
    }

    private static float cover(float[] w, float x, float y) {
        float c = bilinear(w,x,y);
        float edge = Math.max(.0001f, Math.abs(bilinear(w,x+.1f,y)-c) + Math.abs(bilinear(w,x,y+.1f)-c));
        return smooth(.5f-edge, .5f+edge, c);
    }

    private static float blood(float col, float intensity, float alpha) {
        if (intensity < .0001f) return col;
        float a = (1-.15f*.15f*.15f)*(1-.3f*.3f*.3f);
        a = clamp((a-(1-intensity))/intensity);
        return mix(col, .19f*a, a*.85f*alpha);
    }

    // Each channel blends independently. Use distinct outputs of the unchanged painted() for each input.
    private record Material(float colour, float paint, float lamp, float body, float glass) {}

    private static Material material(boolean fast, int kind, int zone, int flags, float window, float alpha, float intensity) {
        float rust = (flags & 1) == 0 ? 0 : .65f;
        float d1 = (flags >> 1) & 1, d2 = (flags >> 2) & 1, bloody = (flags >> 3) & 1;
        float lit = (flags >> 4) & 1, snow = (flags & 32) == 0 ? 0 : .54f, gone = (flags >> 6) & 1;
        float col = .37f;
        if (kind != 2 && (!fast || alpha < 1)) col = mix(col, .62f, 1-alpha);
        if (!fast || rust != 0) col = mix(col, .52f, .81f*rust);
        float shell1 = fast && d1 == 0 ? 0 : .63f, shell2 = fast && d2 == 0 ? 0 : .42f;
        if (kind == 0) {
            if (!fast || d1 != 0) {
                col = mix(col, .41f, shell1*d1);
                col = mix(col, .78f, .7f*d1);
            }
            if (!fast || d2 != 0) {
                col = mix(col, .12f, shell2*d2);
                col = mix(col, .19f, .85f*d2);
            }
        } else {
            boolean front = fast ? zone == 0 || zone == 17 || zone == 18 : zone == 0 || zone-16 == 1 || zone-16 == 2;
            boolean tail = fast ? zone == 1 || (zone >= 19 && zone <= 22) : zone == 1 || zone == 19 || zone == 20 || zone == 21 || zone == 22;
            float bare = clamp(window + (front ? 1 : 0) + (tail ? 1 : 0));
            boolean blood = bloody > 0 && intensity >= .0001f;
            if (!fast || (blood && window > 0)) col = blood(col, intensity, bloody*window);
            float w1 = shell1*.75f*(fast ? 1 : d1)*(1-bare), w2 = shell2*.75f*(fast ? 1 : d2)*(1-bare);
            if (!fast || w1 > 0) col = mix(col, kind == 1 ? .41f : .23f, w1);
            col = mix(col, .3f, shell1*(fast ? 1 : d1)*bare);
            if (!fast || w2 > 0) col = mix(col, kind == 1 ? .12f : .31f, w2);
            col = mix(col, .65f, shell2*(fast ? 1 : d2)*bare);
            if (!fast || (blood && window < 1)) col = blood(col, intensity, bloody*(1-window));
        }
        float paint = (1-alpha)*(1-.81f*rust)*(1-window)*(1-gone)*(1-shell1*d1)*(1-shell2*d2);
        col = mix(col, .2f, gone)*.93f;
        float lamp = .77f*lit;
        return new Material(col, paint, lamp, lamp > .5f ? .91f : mix(col,.86f,snow), mix(mix(col,.86f,snow),.91f,lamp));
    }

    private static void materials() {
        int tests = 0;
        for (int kind = 0; kind < 3; kind++) for (int zone : new int[]{-1,0,1,6,8,17,18,19,20,21,22,26})
            for (int flags = 0; flags < 128; flags++) for (float window : new float[]{0,.35f,1})
                for (float alpha : new float[]{1,.999999f,.27f}) for (float intensity : new float[]{.00009f,.0001f,.75f}) {
                    var stock = material(false, kind, zone, flags, window, alpha, intensity);
                    check(stock.equals(material(true, kind, zone, flags, window, alpha, intensity)), "material mismatch");
                    tests++;
                }
        System.out.println("PASS: " + tests + " CPU pristine/rusted/damaged/bloody/lamp/snow/removed material blends");
    }

    private static void expanded(Path folder, String mode) throws Exception {
        for (String file : List.of(GLASS, BODY, "vehicle_shadow.frag")) {
            Object shader = load.invoke(null, file);
            String text = (String) FrameFields.get(shader, "text");
            check(text.startsWith("#version 330\n") && !text.contains("#include"), file + " expansion");
            balanced(text);
            int ext = text.indexOf("#extension GL_ARB_shader_image_load_store : enable");
            check(ext > 0 && (text.indexOf(EARLY) > ext) == (file.equals(GLASS) && !mode.equals("off"))
                    && text.indexOf(EARLY) == text.lastIndexOf(EARLY), file + " extension/layout");
            check(text.contains("ZONES[27]") == (!mode.equals("full") || file.equals("vehicle_shadow.frag")), file + " material scope");
            if (mode.equals("full") && file.equals(GLASS)) parity(stock(LIB), text);
            Files.writeString(folder.resolve(mode + "-" + file), text);
        }
    }

    public static void main(String[] args) throws Exception {
        System.setProperty("arcframe.allowNonWindowsGl", "true");
        Path home = Path.of(System.getProperty("user.home"));
        check(home.getParent().getFileName().toString().startsWith("work-"), "use disposable build home");
        Files.createDirectories(home.resolve("Zomboid"));
        if (args.length > 0) Files.writeString(home.resolve("Zomboid/viewpoint-live.properties"),
                "addon.intel_arc_fix.alchemistVehicleShader=" + (args[0].equals("off") ? "full" : "off") + "\n");
        check(ArcCompatibility.status() == ArcCompatibility.Status.CANDIDATE_42_23_0172, "Viewpoint 0.1.7.2 SHA-256");
        Class<?> shaders = HookAbiSmoke.weave("viewpoint.platform.Shaders", Patch_ShaderRead.class, Patch_ShadersReadPack.class);
        read = shaders.getDeclaredMethod("read", String.class, ShaderPack.class, boolean[].class);
        load = shaders.getDeclaredMethod("load", String.class);
        read.setAccessible(true);
        load.setAccessible(true);
        gpu("B580");
        check(!ArcGpu.isAlchemist(), "B580 identification");
        if (args.length > 0) {
            boolean saved = args[0].equals("saved");
            if (!ArcConfig.FORCE_ALCHEMIST) gpu("A750");
            check(ArcConfig.vehicleShader.source().equals(saved ? "ui" : "jvm"), "boot source");
            if (!saved) ArcBridge.setAlchemistVehicleShader(args[0].equals("off") ? "full" : "off");
            inspect(saved ? "off" : args[0]);
            System.out.println("PASS: " + (ArcGpu.isAlchemist() ? "A750" : "forced B580") + " " + ArcConfig.vehicleShader);
            return;
        }
        inspect("off");
        ArcConfig.intelOnly = false;
        inspect("off");
        ArcConfig.intelOnly = true;
        check(ArcDiagnostics.count(ArcDiagnostics.P_SHADER_VEHICLE_GLASS_EARLY_Z) == 0
                && ArcDiagnostics.count(ArcDiagnostics.P_SHADER_VEHICLE_MATERIAL_OPT) == 0, "B580 rewrites");
        ShaderPacks.useBuiltIn("default");
        expanded(home, "off");
        check(!ArcBridge.vehicleSource().contains("SKIPPED"), "B580 warning");
        var selected = ShaderPacks.active().pack;
        Patch_ShadersReadPack.exit("custom/model.vert", selected, new boolean[1], "custom");
        check(ArcBridge.shaderWarning("model").equals("NOT SEEN"), "model alias");
        read.invoke(null, "model.vert", selected, new boolean[1]);
        check(List.of("already present", "pattern matched").contains(ArcBridge.shaderWarning("model")), "woven model observer");
        gpu("A750");
        check(ArcGpu.isAlchemist(), "A750 identification");
        check(ArcConfig.vehicleShader.source().equals("default"), "default source");
        inspect("full");
        check(ArcDiagnostics.count(ArcDiagnostics.P_SHADER_VEHICLE_GLASS_EARLY_Z) == 1
                && ArcDiagnostics.count(ArcDiagnostics.P_SHADER_VEHICLE_MATERIAL_OPT) == 2, "full patch counts");
        expanded(home, "full");
        ArcBridge.dumpNow();
        if (Capture.captureArmed) Capture.pending.expire(System.nanoTime()+2_100_000_000L);
        ArcDiagnostics.IO.submit(() -> {}).get(5, java.util.concurrent.TimeUnit.SECONDS);
        try (var files = Files.newDirectoryStream(home.resolve("Zomboid"), "viewpoint-arc-report-*.txt")) {
            String report = Files.readString(files.iterator().next());
            check(report.contains("alchemistVehicleShader requested=full source=default observed=body:full,glass:full generation=")
                    && report.contains("vehicleGlassEarlyZ=2 vehicleMaterialOpt=4"), "vehicle report");
        }
        ArcBridge.setAlchemistVehicleShader("early_z");
        check(ArcBridge.vehicleSource().contains("requested=early_z source=ui observed=body:full,glass:full")
                && ArcBridge.vehicleSource().contains("restart required"), "requested mode replaced observation");
        ShaderPacks.useBuiltIn("vivid");
        check(ArcBridge.vehicleSource().contains("observed=NOT SEEN"), "stale pack generation");
        ArcBridge.setAlchemistVehicleShader("full");
        fallback(home);
        ArcBridge.setAlchemistVehicleShader("early_z");
        ArcBridge.setAlchemistVehicleShader("invalid");
        inspect("early_z");
        expanded(home, "early_z");
        check(!ArcBridge.vehicleSource().contains("SKIPPED"), "successful reload");
        ArcBridge.setAlchemistVehicleShader("off");
        inspect("off");
        check(ArcDiagnostics.count(ArcDiagnostics.P_SHADER_VEHICLE_GLASS_EARLY_Z) == 4
                && ArcDiagnostics.count(ArcDiagnostics.P_SHADER_VEHICLE_MATERIAL_OPT) == 4, "reload counts");
        System.out.println("PASS: woven 0.1.7.2 read/expand, B580 zero rewrites, A750 full/early_z/off, shadow/flow/Iris unchanged");
    }
}
