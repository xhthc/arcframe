package viewpoint_arc017;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.regex.Pattern;

public final class ShaderFix {
    private static final Pattern EPI_PARAM = Pattern.compile("\\bint\\s+sample\\b");
    private static final Pattern EPI_USE = Pattern.compile("\\bfloat\\s*\\(\\s*sample\\s*\\)");
    private static final Pattern TESS_VERSION = Pattern.compile("(\\A\\s*)#[ \\t]*version[ \\t]+(330|400)(?:[ \\t]+(core|compatibility))?(?=[ \\t]*(?://|\\R|\\z))");
    private static final Pattern TESS_EXT = Pattern.compile("(?m)^[ \\t]*#[ \\t]*extension[ \\t]+GL_ARB_tessellation_shader[ \\t]*:[ \\t]*require[ \\t]*(?:\\R|\\z)");

    private static final String SKIN_OLD =
            "      int at = (palette + int(aBones[k])) * 3;\n"
            + "      r0 += uPalettes[at] * w;\n"
            + "      r1 += uPalettes[at + 1] * w;\n"
            + "      r2 += uPalettes[at + 2] * w;";
    private static final String SKIN_NEW =
            "      int palLimit = uPalettes.length();\n"
            + "      int at = (palette + int(floor(aBones[k] + 0.5))) * 3;\n"
            + "      if (at >= 0 && at + 2 < palLimit) {\n"
            + "        r0 += uPalettes[at] * w;\n"
            + "        r1 += uPalettes[at + 1] * w;\n"
            + "        r2 += uPalettes[at + 2] * w;\n"
            + "      }";

    // Never skip zero-scale bone matrices: ViewpointBloodFX collapses cut limbs via zeroed matrices.
    private static final String VERTEX_GUARD =
            "\n  if (isnan(gl_Position.x) || isinf(gl_Position.x) || isnan(gl_Position.y) || isinf(gl_Position.y)"
            + " || isnan(gl_Position.z) || isinf(gl_Position.z) || abs(gl_Position.x) > 100000.0"
            + " || abs(gl_Position.y) > 100000.0 || abs(gl_Position.z) > 100000.0) {\n"
            + "    gl_Position = vec4(2.0, 2.0, 2.0, 1.0);\n"
            + "  }";

    private static final String UPSCALE_OLD =
            "  if (motion.w > 0.5) {\n"
            + "    fragMotion = -motion.xy;\n"
            + "    return;\n"
            + "  }\n"
            + "  vec4 scene = farWorld ? uFarUnproject * vec4(vUv * 2.0 - 1.0, far * 2.0 - 1.0, 1.0)\n"
            + "                        : uUnproject * vec4(vUv * 2.0 - 1.0, min(near, 1.0) * 2.0 - 1.0, 1.0);\n"
            + "  vec4 previous = uPrevious * vec4(scene.xyz / scene.w, 1.0);\n"
            + "  fragMotion = previous.xy / previous.w * 0.5 + 0.5 - vUv;";

    private static final String UPSCALE_NEW =
            "  if (isnan(fragDepth) || isinf(fragDepth)) fragDepth = 1.0;\n"
            + "  if (motion.w > 0.5) {\n"
            + "    vec2 fm = -motion.xy;\n"
            + "    fragMotion = (any(isnan(fm)) || any(isinf(fm))) ? vec2(0.0) : fm;\n"
            + "    return;\n"
            + "  }\n"
            + "  vec4 scene = farWorld ? uFarUnproject * vec4(vUv * 2.0 - 1.0, far * 2.0 - 1.0, 1.0)\n"
            + "                        : uUnproject * vec4(vUv * 2.0 - 1.0, min(near, 1.0) * 2.0 - 1.0, 1.0);\n"
            + "  float sw = abs(scene.w) < 1.0e-6 ? 1.0e-6 : scene.w;\n"
            + "  vec4 previous = uPrevious * vec4(scene.xyz / sw, 1.0);\n"
            + "  float pw = abs(previous.w) < 1.0e-6 ? 1.0e-6 : previous.w;\n"
            + "  vec2 fm = previous.xy / pw * 0.5 + 0.5 - vUv;\n"
            + "  fragMotion = (any(isnan(fm)) || any(isinf(fm))) ? vec2(0.0) : fm;";

    private static volatile boolean loggedEpipolar;
    private static volatile boolean loggedTess;
    private static volatile boolean loggedModelSkin;
    private static volatile boolean loggedVertexGuard;
    private static volatile boolean loggedUpscaleGuard;

    private ShaderFix() {}

    private static final String[] TARGETS = {"epipolar.glsl", "model skinning", "model.vert guard", "shadow.vert guard",
            "mesh.vert guard", "upscale_inputs.frag", "tessellation control", "tessellation evaluation"};
    private static final String[] last = new String[TARGETS.length];
    private static final boolean[] warned = new boolean[TARGETS.length];
    private static final String UNAVAILABLE = "verification unavailable";
    private static final String NOT_SEEN = "NOT SEEN";
    private static final String POSITION_GUARD = "isnan(gl_Position.x)";
    private record Source(int generation, String result, String reason) {
        boolean applied() {
            return reason == null && switch (result) {
                case "applied", "full", "early_z", "early skip" -> true;
                default -> false;
            };
        }

        boolean previous(int current) { return this != UNSEEN && generation < current; }

        String display(int current) {
            if (this == UNSEEN) return NOT_SEEN;
            String detail = reason == null ? result : "SKIPPED: " + reason;
            if (generation == current) return applied() ? "APPLIED (gen " + current + ")" : detail;
            return "LAST OBSERVED (gen " + generation + "; current gen " + current + " \u2014 pack reused expanded source)"
                    + (applied() ? "" : ": " + detail);
        }
    }
    private static final Source UNSEEN = new Source(-1, NOT_SEEN, null);
    private static final java.util.Map<String, Source> sources = new java.util.HashMap<>();
    private static Object sourcePack;
    private static String sourceName;
    private record UiSnapshot(Object active, Object pack, String name, Verification checks) {}
    private static volatile UiSnapshot ui;
    private static volatile java.lang.reflect.Method packRead;

    private static synchronized void observed(int id, boolean enabled, boolean applied, boolean present) {
        last[id] = !enabled ? "DISABLED" : applied ? "APPLIED" : present ? "ALREADY PRESENT" : "PATTERN MISMATCH";
        if (enabled && !applied && !present && !warned[id]) {
            warned[id] = true;
            try {
                ArcDiagnostics.IO.execute(() -> System.out.println("[ArcFrame] shader pattern mismatch (session): " + TARGETS[id]));
            } catch (RuntimeException | LinkageError unavailable) { /* Diagnostics may already be shut down. */ }
        }
    }

    static synchronized String[] snapshot() {
        String[] result = last.clone();
        for (int i=0;i<result.length;i++) if (result[i]==null) {
            boolean enabled = i==0 ? ArcConfig.epipolarFix : i>=6 ? ArcConfig.tessellationFix : ArcConfig.modelSkinFix;
            result[i] = enabled && ArcConfig.isEnabled() ? "NOT SEEN" : "DISABLED";
        }
        return result;
    }

    static void report(java.io.PrintWriter w, String[] states) {
        w.println("\n[Shader Patch Verification]");
        if (states==null) { w.println("unavailable (snapshot failed)"); return; }
        w.println("Last source observation per target, session only; may predate pack switch. APPLIED verifies text replacement only.");
        for (int i=0;i<TARGETS.length;i++) w.println(TARGETS[i] + "=" + states[i]);
    }

    private static boolean skinAnchor(String text) {
        return text.contains("void skin(int palette, out vec4 r0, out vec4 r1, out vec4 r2)") && text.contains(SKIN_OLD);
    }

    private static String positionAnchor(String text) {
        if (text.contains("gl_Position = uViewProjection * world;")) return "gl_Position = uViewProjection * world;";
        if (text.contains("gl_Position = uViewProjection * vec4(lifted, 1.0);")) return "gl_Position = uViewProjection * vec4(lifted, 1.0);";
        if (text.contains("gl_Position = uViewProjection * vec4(vPos, 1.0);")) return "gl_Position = uViewProjection * vec4(vPos, 1.0);";
        return null;
    }

    public static void observeModel(String source, Object pack) {
        Object active = selected(pack);
        if (active == null) return;
        if (!ArcConfig.isEnabled() || !ArcConfig.modelSkinFix) publish(active, "model", "stock", null);
        else if (source == null) publish(active, "model", "skipped", UNAVAILABLE);
        else {
            boolean skin = source.contains(SKIN_NEW), guard = source.contains(POSITION_GUARD);
            boolean missingSkin = !skin && !skinAnchor(source);
            boolean missingGuard = !guard && positionAnchor(source) == null;
            String reason = missingSkin ? (missingGuard ? "skin and position guard" : "skin") : missingGuard ? "position guard" : null;
            publish(active, "model", skin && guard ? "already present" : "pattern matched",
                    reason == null ? null : reason + ", pattern mismatch");
        }
    }

    public static String patchShader(String path, String source) {
        if (!ArcConfig.isEnabled() || source == null || source.isEmpty()) {
            return source;
        }
        String out = source;
        boolean epipolarChanged = false, upscaleChanged = false;

        if (ArcConfig.epipolarFix && "lib/epipolar.glsl".equals(path)) {
            String fixed = EPI_PARAM.matcher(out).replaceAll("int sampleIndex");
            fixed = EPI_USE.matcher(fixed).replaceAll("float(sampleIndex)");
            if (!fixed.equals(out)) {
                out = fixed;
                epipolarChanged = true;
                ArcDiagnostics.hit(ArcDiagnostics.P_SHADER_EPIPOLAR);
                if (!loggedEpipolar) {
                    loggedEpipolar = true;
                    System.out.println("[Viewpoint ArcB580] Patched epipolar.glsl (renamed GLSL reserved keyword 'sample' -> 'sampleIndex')");
                }
            }
        }

        if (ArcConfig.modelSkinFix && "model.vert".equals(path) && skinAnchor(out)) {
            String fixed = out.replace(SKIN_OLD, SKIN_NEW);
            if (!fixed.equals(out)) {
                out = fixed;
                ArcDiagnostics.hit(ArcDiagnostics.P_SHADER_MODEL_SKIN);
                if (!loggedModelSkin) {
                    loggedModelSkin = true;
                    System.out.println("[Viewpoint ArcB580] Patched model.vert skinning (rounded bone index + SSBO bounds; BloodFX-safe)");
                }
            }
        }

        int guard = switch (path) { case "model.vert" -> 2; case "shadow.vert" -> 3; case "mesh.vert" -> 4; case null, default -> -1; };
        if (ArcConfig.modelSkinFix && guard >= 0 && !out.contains(POSITION_GUARD)) {
            String anchor = positionAnchor(out);
            if (anchor != null) {
                out = out.replace(anchor, anchor + VERTEX_GUARD);
                ArcDiagnostics.hit(ArcDiagnostics.P_SHADER_VERTEX_GUARD);
                if (!loggedVertexGuard) {
                    loggedVertexGuard = true;
                    System.out.println("[Viewpoint ArcB580] Enabled vertex NaN/Inf sanitization on vertex shaders");
                }
            }
        }

        if (ArcConfig.modelSkinFix && "upscale_inputs.frag".equals(path)
                && !out.contains("isnan(fragDepth)") && out.contains("fragMotion = previous.xy / previous.w")) {
            String fixed = out.replace(UPSCALE_OLD, UPSCALE_NEW);
            if (!fixed.equals(out)) {
                out = fixed;
                upscaleChanged = true;
                ArcDiagnostics.hit(ArcDiagnostics.P_SHADER_UPSCALE_GUARD);
                if (!loggedUpscaleGuard) {
                    loggedUpscaleGuard = true;
                    System.out.println("[Viewpoint ArcB580] Enabled XeSS upscale_inputs.frag depth/motion NaN/Inf guard");
                }
            }
        }

        if ("lib/epipolar.glsl".equals(path))
            observed(0,ArcConfig.epipolarFix,epipolarChanged,source.contains("int sampleIndex"));
        if ("model.vert".equals(path))
            observed(1,ArcConfig.modelSkinFix,!source.contains(SKIN_NEW) && out.contains(SKIN_NEW),source.contains(SKIN_NEW));
        if (guard>=0) observed(guard,ArcConfig.modelSkinFix,!source.contains(VERTEX_GUARD) && out.contains(VERTEX_GUARD),source.contains(POSITION_GUARD));
        if ("upscale_inputs.frag".equals(path)) observed(5,ArcConfig.modelSkinFix,upscaleChanged,source.contains("isnan(fragDepth)"));
        return out;
    }

    private static boolean shaderGpuReady() {
        // AheadPlan expands on a worker. Only the render thread may publish a new GPU probe.
        if (!ArcGpu.isProbed() && Capture.currentContext() != 0L) ArcGpu.ensureProbed();
        return ArcGpu.isProbed();
    }

    public static String patchGlassWater(String source, Object pack) {
        if (!Capture.abi()) return source;
        Object active = selected(pack);
        if (!shaderGpuReady()) return source;
        if (!ArcConfig.alchemistGlassWaterActive()) {
            if (ArcGpu.isAlchemist() || ArcConfig.FORCE_ALCHEMIST) ArcDiagnostics.glassWaterStatus = "SKIPPED";
            publish(active, "glass_water", "stock", null);
            return source;
        }

        String merge = "        uint j = imageLoad(uLists, ivec2(b.x, b.y * SLOTS + int(s))).r - 1u;";
        String wipe = "  int reach = int(ceil(d.size.x / WIPE_CELL));";
        String append = "  glassTexels[at] = uint(t.x) | uint(t.y) << 16u;";
        String trail = "  uint at = uint(from + count - ring) + atomicAdd(taken[total + region], 1u) % uint(ring);";
        String text = source == null ? "" : source.replace("\r\n", "\n");
        for (String anchor : new String[]{merge, wipe, append, trail,
                merge + "\n        if (j == i) continue;\n        Drop o = drops[j];",
                "          atomicAdd(taken[j], units(d.size.x));", wipe + "\n  for (int dy = -reach; dy <= reach; dy++) {",
                "  uint at = atomicAdd(glassCount, 1u);\n" + append, "  if (ring == 0) return;\n" + trail}) {
            int at = text.indexOf(anchor);
            if (at < 0 || text.lastIndexOf(anchor) != at) {
                ArcDiagnostics.glassWaterStatus = "SKIPPED";
                boolean present = text.contains("uint raw = imageLoad(uLists,") && text.contains("int(clamp(cells, 0.0, 32.0))")
                        && text.contains("atomicMin(glassCount, uint(glassTexels.length()))") && text.contains("if (ring < 0 || uint(total + region)");
                if (present) publish(active, "glass_water", "already present", null);
                else publish(active, "glass_water", "skipped", source == null ? UNAVAILABLE : "pattern mismatch");
                return source;
            }
        }
        String fixed = text.replace(merge,
                "        uint raw = imageLoad(uLists, ivec2(b.x, b.y * SLOTS + int(s))).r;\n"
              + "        if (raw == 0u) continue;\n"
              + "        uint j = raw - 1u;\n"
              + "        if (j >= uint(drops.length())) continue;\n"
              + "        if (j >= uint(taken.length())) continue;")
            .replace(wipe, "  float cells = ceil(d.size.x / WIPE_CELL);\n"
              + "  if (isnan(cells) || isinf(cells)) return;\n"
              + "  int reach = int(clamp(cells, 0.0, 32.0));")
            .replace(append, "  if (at < uint(glassTexels.length())) " + append.trim() + "\n"
              + "  else atomicMin(glassCount, uint(glassTexels.length()));")
            .replace(trail, "  if (ring < 0 || uint(total + region) >= uint(taken.length())) return;\n" + trail + "\n"
              + "  if (at >= uint(drops.length()) || at >= uint(taken.length())) return;");
        ArcDiagnostics.glassWaterStatus = "APPLIED";
        publish(active, "glass_water", "applied", null);
        return fixed;
    }

    // Pin the entire resolved 0.1.7.2 sources, including the palette and the material blend order.
    private static boolean pinned(String text, String sha) throws NoSuchAlgorithmException {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))).equals(sha);
    }

    // Resolve the volatile Active field and its immutable keys once on supported builds.
    private static final class Packs {
        static final MethodHandle ACTIVE, PACK, GENERATION, NAME;
        static {
            MethodHandle active = null, pack = null, generation = null, name = null;
            try {
                active = getter(FrameFields.type("platform.ShaderPacks"), "active");
                pack = getter(active.type().returnType(), "pack");
                generation = getter(active.type().returnType(), "generation");
                name = getter(pack.type().returnType(), "name");
            } catch (ReflectiveOperationException | LinkageError | RuntimeException unavailable) { active = null; }
            ACTIVE = active; PACK = pack; GENERATION = generation; NAME = name;
        }

        private static MethodHandle getter(Class<?> owner, String name) throws ReflectiveOperationException {
            var field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return MethodHandles.lookup().unreflectGetter(field);
        }
    }

    // AheadPlan may also expand a different pack. Only attribute reads matching the selected pack.
    private static Object active() {
        try { return Capture.abi() && Packs.ACTIVE != null ? Packs.ACTIVE.invoke() : null; }
        catch (Throwable unavailable) { return null; }
    }

    private static Object selected(Object pack) {
        if (pack == null) return null;
        Object active = active();
        return FrameFields.get(active, "pack") == pack ? active : null;
    }

    // ProgramLinker reuses bodies only for the same ShaderPack object. Never key by a redacted label.
    private static void select(Object pack, String name) {
        if (sourcePack == pack && java.util.Objects.equals(sourceName, name)) return;
        sources.clear();
        sourcePack = pack;
        sourceName = name;
        ui = null;
    }

    static void publish(Object active, String target, String result, String reason) {
        if (active == null || !(FrameFields.get(active, "generation") instanceof Integer generation) || generation < 0) return;
        synchronized (sources) {
            if (active != active()) return;
            Object pack = FrameFields.get(active, "pack");
            if (!(FrameFields.get(pack, "name") instanceof String name) || name == FrameFields.NA) return;
            select(pack, name);
            sources.put(target, new Source(generation, result, reason));
            ui = null;
        }
    }

    private static Source source(String target, int generation) {
        Source source = sources.get(target);
        return source != null && source.generation <= generation ? source : UNSEEN;
    }

    record Verification(String pack, int generation, Source model, Source water, Source body, Source glass, Source look) {
        String warning(String target) {
            return switch (target) {
                case "model" -> model.display(generation);
                case "glass_water" -> water.display(generation);
                case null, default -> NOT_SEEN;
            };
        }

        private String vehiclePart(Source source) {
            String result = source.reason == null ? source.result : "SKIPPED (see TXT)";
            return source.previous(generation) ? "LAST OBSERVED (gen " + source.generation + ") " + result : result;
        }

        String vehicle(String requested, boolean panel) {
            boolean oldBody = body.previous(generation), oldGlass = glass.previous(generation);
            if (oldBody || oldGlass) {
                // HostPage cuts values at 200 characters, including the restart notice.
                if (panel && ((oldBody && oldGlass) || body.reason != null || glass.reason != null))
                    return requested + " observed=body:" + vehiclePart(body) + ",glass:" + vehiclePart(glass) + "; current gen " + generation;
                return requested + " observed=body:" + body.display(generation) + ",glass:" + glass.display(generation);
            }
            String observed = body == UNSEEN && glass == UNSEEN ? NOT_SEEN : "body:" + body.result + ",glass:" + glass.result;
            String reason = body.reason == null ? "" : "body: " + body.reason;
            if (glass.reason != null) reason += (reason.isEmpty() ? "" : "; ") + "glass: " + glass.reason;
            if (!reason.isEmpty()) return "SKIPPED: " + reason + " | " + requested + suffix();
            return requested + " observed=" + observed + suffix() + applied(body.applied() || glass.applied());
        }

        String clothing(boolean requested) {
            if (look.previous(generation)) return "requested=" + requested + " observed=" + look.display(generation);
            return (look.reason == null ? "" : look.display(generation) + " | ") + "requested=" + requested
                    + " observed=" + look.result + suffix() + applied(look.applied());
        }

        private String applied(boolean changed) { return changed ? " APPLIED (gen " + generation + ")" : ""; }
        private String suffix() { return generation < 0 ? "" : " generation=" + generation; }

        void print(java.io.PrintWriter w) {
            w.println("Selected pack: " + pack);
            w.println("model.vert: " + model.display(generation));
            w.println("glass_water.comp: " + water.display(generation));
            w.println("vehicle_gbuffer.frag: " + body.display(generation));
            w.println("vehicle_glass.frag: " + glass.display(generation));
            w.println("lib/look.glsl: " + look.display(generation));
        }
    }

    static Verification verification(boolean report) {
        Object active = active();
        Object pack = null;
        String name = null;
        int g = -1;
        if (active != null) try {
            pack = Packs.PACK.invoke(active);
            name = (String) Packs.NAME.invoke(pack);
            g = (int) Packs.GENERATION.invoke(active);
        } catch (Throwable unavailable) { active = null; }
        if (!report) {
            UiSnapshot cached = ui;
            if (cached != null && cached.active == active && cached.pack == pack
                    && cached.name == name && cached.checks.generation == g) return cached.checks;
        }
        synchronized (sources) {
            if (active != active()) return new Verification("unavailable", -1, UNSEEN, UNSEEN, UNSEEN, UNSEEN, UNSEEN);
            String label = g < 0 ? "unavailable" : FrameFields.selectedPack(active, report);
            if (report && (sourcePack != pack || !java.util.Objects.equals(sourceName, name)))
                return new Verification(label, g, UNSEEN, UNSEEN, UNSEEN, UNSEEN, UNSEEN);
            if (!report) select(pack, name);
            var result = new Verification(label, g, source("model", g), source("glass_water", g), source("body", g), source("glass", g), source("look", g));
            if (!report) ui = new UiSnapshot(active, pack, name, result);
            return result;
        }
    }

    public static String patchLook(String source, Object pack) {
        if (source == null || ArcCompatibility.status() != ArcCompatibility.Status.CANDIDATE_42_23_0172) return source;
        Object active = selected(pack);
        String label = "stock", reason = null;
        try {
            if (!ArcConfig.skipLayersAtBoot || !ArcConfig.isEnabled()) return source;
            label = "skipped";
            String apply = "    lookApply(c, layer, texel, lookFull(layer, uv, own, texel));";
            boolean verified = pinned(source, "08b4fadd981e86c4eb7c4dcd6f6c917212924f1f30d4754de785c457ab515757");
            int at = source.indexOf(apply);
            boolean ambiguous = at < 0 || at != source.lastIndexOf(apply);
            if (!verified || ambiguous) {
                if (at < 0 && source.contains("int times = lookTimes(layer, texel, bits.y);") && source.contains("if (times == 0) continue;")) {
                    label = "already present";
                } else {
                    reason = verified ? "lib/look.glsl" : "lib/look.glsl SHA mismatch";
                    if (ambiguous) reason += ": anchor missing/ambiguous";
                }
                return source;
            }
            String text = source.replace("uint flags, vec2 uv, ivec2 texel)", "uint flags, vec2 uv, ivec2 texel, uint parts)")
                    .replace("texelFetch(uLookBits, texel, 0).x", "parts")
                    .replace("vec4 own, ivec2 texel)", "vec4 own, ivec2 texel, uint parts)")
                    .replace("lookParts(c, layer, flags, uv, texel);", "lookParts(c, layer, flags, uv, texel, parts);")
                    .replace("void lookApply(inout vec4 c, int layer, ivec2 texel, vec4 full)", "int lookTimes(int layer, ivec2 texel, uint holesOver)")
                    .replace("texelFetch(uLookBits, texel, 0).y", "holesOver")
                    .replace("  for (int i = 0; i < times; i++) lookOver(c, full);", "  return times;")
                    .replace("  for (int l = 0; l < layers; l++) {", "  if (layers <= 0) return c;\n"
                            + "  uvec2 bits = texelFetch(uLookBits, texel, 0).xy;\n  for (int l = 0; l < layers; l++) {")
                    .replace(apply, "    int times = lookTimes(layer, texel, bits.y);\n"
                            + "    if (times == 0) continue;\n    vec4 full = lookFull(layer, uv, own, texel, bits.x);\n"
                            + "    for (int i = 0; i < times; i++) lookOver(c, full);");
            label = "early skip";
            return text;
        } catch (NoSuchAlgorithmException | RuntimeException | LinkageError unavailable) {
            reason = UNAVAILABLE;
            return source;
        } finally {
            publish(active, "look", label, reason);
        }
    }

    public static String patchVehicle(String path, String source, Object pack, Object fromPack) {
        boolean glass = "vehicle_glass.frag".equals(path);
        if (source == null || (!glass && !"vehicle_gbuffer.frag".equals(path))) return source;
        String mode = ArcConfig.vehicleShader.mode();
        boolean full = mode.equals("full");
        Object active = selected(pack);
        String label = "stock", reason = null;
        try {
            if (mode.equals("off") || (!glass && !full) || !ArcConfig.alchemistSupported()
                    || !shaderGpuReady() || !ArcConfig.alchemistActive()) return source;
            label = "skipped";
            if (!pinned(source, glass ? "b07b7f44d5213305e7759f05efcb66ed111354b3785e30dfbf1e42283a6e62d9"
                                      : "7f32098574033731beb7ffd9eea6a12ab2f4fce447ea6f9529695f289b031b43")) {
                if ((!full || source.contains("int arcGrid(vec3 m)")) && (!glass || source.startsWith("#version 330\nlayout(early_fragment_tests) in;\n")))
                    label = "already present";
                else reason = "fragment SHA mismatch";
                return source;
            }
            // Resolve the pack's own include. Inline only here: shadow, flow and Iris share the same library.
            var read = packRead;
            if (read == null) {
                read = FrameFields.type("platform.Shaders").getDeclaredMethod("read", String.class,
                        FrameFields.type("platform.ShaderPack"), boolean[].class);
                if (!read.trySetAccessible()) { reason = UNAVAILABLE; return source; }
                packRead = read;
            }
            String lib = (String) read.invoke(null, "lib/vehicle.glsl", pack, fromPack);
            if (lib == null) { reason = UNAVAILABLE; return source; }
            if (!pinned(lib, "a17426eb6dc9dbb34c13a2a232a749f1e7e0b393b9ea26ee64ce3968d14b006b")) {
                reason = "lib/vehicle.glsl SHA mismatch";
                return source;
            }
            String out = full ? vehicleMaterial(source, lib, glass) : source;
            // Shaders.expand enables ARB_shader_image_load_store after #version. VehiclePass.glass masks depth writes.
            if (glass) {
                out = out.replace("#version 330\n", "#version 330\nlayout(early_fragment_tests) in;\n");
                ArcDiagnostics.hit(ArcDiagnostics.P_SHADER_VEHICLE_GLASS_EARLY_Z);
            }
            if (full) ArcDiagnostics.hit(ArcDiagnostics.P_SHADER_VEHICLE_MATERIAL_OPT);
            label = mode;
            return out;
        } catch (ReflectiveOperationException | NoSuchAlgorithmException | RuntimeException | LinkageError unavailable) {
            reason = UNAVAILABLE;
            return source;
        } finally {
            if (reason != null) reason += glass ? (full ? " (material + Early-Z)" : " (Early-Z)") : " (material)";
            publish(active, glass ? "glass" : "body", label, reason);
        }
    }

    private static String vehicleMaterial(String source, String lib, boolean glass) {
        String material = lib.substring(0, lib.indexOf("vec3 zone(int z)")) + """
                // At most one grid point is within 0.01. Encode its RGB coordinates as decimal digits.
                int arcGrid(vec3 m) {
                  ivec3 q = ivec3(round(clamp(m, 0.0, 1.0) * 4.0));
                  return length(m - vec3(q) * 0.25) < 0.01 ? 100 * q.r + 10 * q.g + q.b : -1;
                }
                int arcZone(vec3 m) {
                  switch (arcGrid(m)) {
                    case 400: return 0;  case 40: return 1;   case 44: return 2;  case 440: return 3;
                    case 404: return 4;  case 4: return 5;    case 22: return 6;  case 220: return 7;
                    case 202: return 8;  case 2: return 9;    case 200: return 10; case 20: return 11;
                    case 33:  return uKind == 0 ? 14 : 12;
                    case 330: return uKind == 0 ? 15 : 13;
                    case 303: return uKind == 0 ? 12 : 14;
                    case 3:   return uKind == 0 ? 13 : 15;
                    case 0: return 16;   case 100: return 17; case 300: return 18; case 30: return 19;
                    case 10: return 20;  case 210: return 21; case 230: return 22; case 333: return 23;
                    case 111: return 24; case 402: return 25; case 42: return 26;
                    default: return -1;
                  }
                }
                bool vehicleWindscreen() {
                  ivec2 size = textureSize(uZones, 0), t = clamp(ivec2(floor(vUv * vec2(size))), ivec2(0), size - 1);
                  return length(texelFetch(uZones, t, 0).rgb - vec3(0.5, 0.0, 0.0)) < 0.01;
                }
                float arcWindow(ivec2 t, ivec2 last) {
                  int k = arcGrid(texelFetch(uZones, clamp(t, ivec2(0), last), 0).rgb);
                  return float(k == 22 || k == 220 || k == 202 || k == 2 || k == 200 || k == 20);
                }
                float windowCover() {
                  vec2 size = vec2(textureSize(uZones, 0)), p = vUv * size - 0.5, f = fract(p);
                  ivec2 base = ivec2(floor(p)), last = ivec2(size) - 1;
                  vec4 w = vec4(arcWindow(base, last), arcWindow(base + ivec2(1, 0), last),
                                arcWindow(base + ivec2(0, 1), last), arcWindow(base + ivec2(1, 1), last));
                """ + lib.substring(lib.indexOf("  float c = mix(mix(w.x"), lib.indexOf("float switched(")) + """
                // Undo the stock transpose by selecting a literal column and then a component, never an indirect index.
                float arcSwitch(int z, mat4 a, mat4 b) {
                  if (z < 0) return 0.0;
                  int c = z & 3, r = (z >> 2) & 3;
                  vec4 v = z < 16 ? (c == 0 ? a[0] : c == 1 ? a[1] : c == 2 ? a[2] : a[3])
                                  : (c == 0 ? b[0] : c == 1 ? b[1] : c == 2 ? b[2] : b[3]);
                  return r == 0 ? v.x : r == 1 ? v.y : r == 2 ? v.z : v.w;
                }
                """ + lib.substring(lib.indexOf("vec3 painted("), lib.indexOf("vec4 zonesAt("))
                        .replace("if (i < 0.0001)", "if (i < 0.0001 || alpha == 0.0)") + """
                Vehicle vehicle(float window, vec2 dx, vec2 dy, vec2 uv2, vec2 dx2, vec2 dy2) {
                  int z = arcZone(textureGrad(uZones, vUv, dx, dy).rgb);
                  float gone = step(0.5, arcSwitch(z, uSwitches[0], uSwitches[1]));
                """ + (glass ? "  if (gone > 0.5) discard;\n" : "")
                + lib.substring(lib.indexOf("  vec2 size = vec2(textureSize(uTexture"), lib.indexOf("  vec2 uv2 = uKind"))
                        .replace("  vec2 dx = dFdx(vUv), dy = dFdy(vUv);\n", "") + """
                  vec3 col = tex.rgb;
                  if (uKind != 2 && tex.a < 1.0) col = mix(col, painted(col, uPaint), 1.0 - tex.a);
                  vec4 rust = uRust == 0.0 ? vec4(0.0) : textureGrad(uRustMap, uv2, dx2, dy2);
                  col = mix(col, rust.rgb, rust.a * uRust);
                  float damage1 = step(0.5, arcSwitch(z, uSwitches[4], uSwitches[5]));
                  float damage2 = step(0.5, arcSwitch(z, uSwitches[6], uSwitches[7]));
                  vec4 shell1 = damage1 > 0.0 ? textureGrad(uDamage1Shell, uv2, dx2, dy2) : vec4(0.0);
                  vec4 shell2 = damage2 > 0.0 ? textureGrad(uDamage2Shell, uv2, dx2, dy2) : vec4(0.0);
                  if (uKind == 0) {
                    if (damage1 > 0.0) {
                      if (shell1.a > 0.0) col = mix(col, painted(shell1.rgb, uPaint), shell1.a);
                      vec4 overlay1 = textureGrad(uDamage1Overlay, uv2, dx2, dy2);
                      col = mix(col, overlay1.rgb, overlay1.a);
                    }
                    if (damage2 > 0.0) {
                      if (shell2.a > 0.0) col = mix(col, painted(shell2.rgb, uPaint), shell2.a);
                      vec4 overlay2 = textureGrad(uDamage2Overlay, uv2, dx2, dy2);
                      col = mix(col, overlay2.rgb, overlay2.a);
                    }
                  } else {
                    float front = float(z == 0 || z == 17 || z == 18);
                    float tail = float(z == 1 || (z >= 19 && z <= 22));
                    float bare = clamp(window + front + tail, 0.0, 1.0);
                    float intensity = arcSwitch(z, uSwitches[8], uSwitches[9]);
                    float bloody = step(0.5, arcSwitch(z, uSwitches[10], uSwitches[11]));
                    vec4 overlay1 = vec4(0.0), overlay2 = vec4(0.0);
                    if (bloody > 0.0 && intensity >= 0.0001) {
                      overlay1 = textureGrad(uDamage1Overlay, uv2, dx2, dy2);
                      overlay2 = textureGrad(uDamage2Overlay, uv2, dx2, dy2);
                      col = blood(overlay2, overlay1, intensity, window, col);
                    }
                    float w1 = shell1.a * 0.75 * (1.0 - bare), w2 = shell2.a * 0.75 * (1.0 - bare);
                    vec3 paint = uPaint;
                    if (uKind != 1 && (w1 > 0.0 || w2 > 0.0)) paint = rgb2hsv(tex.rgb);
                    if (w1 > 0.0) col = mix(col, painted(shell1.rgb, paint), w1);
                    col = mix(col, shell1.rgb, shell1.a * bare);
                    if (w2 > 0.0) col = mix(col, painted(shell2.rgb, paint), w2);
                    col = mix(col, shell2.rgb, shell2.a * bare);
                    col = blood(overlay2, overlay1, intensity, bloody * (1.0 - window), col);
                  }
                  float lit = step(0.5, arcSwitch(z, uSwitches[2], uSwitches[3]));
                  vec4 lights = textureGrad(uLamps, vUv, dx, dy);
                """ + lib.substring(lib.indexOf("  float paint = (1.0 - tex.a)"));

        // cameraClear can discard too. Compute both UV gradients and coverage derivatives before it.
        String main = """
                  vec2 uvDx = dFdx(vUv), uvDy = dFdy(vUv);
                  vec2 uv2 = uKind == 0 ? vUv : vUv2;
                  vec2 uv2Dx = dFdx(uv2), uv2Dy = dFdy(uv2);
                  float window = windowCover();
                  cameraClear(vPos, vClear);
                """ + (glass ? "  if (window <= 0.0) discard;\n" : "  if (window > fadeNoise()) discard;\n")
                + "  Vehicle v = vehicle(window, uvDx, uvDy, uv2, uv2Dx, uv2Dy);\n";
        String out = source.substring(0, source.indexOf("  cameraClear(vPos, vClear);")) + main
                + source.substring(source.indexOf("  vec3 n = ", source.indexOf("void main()")));
        if (glass) out = out.replace("cross(dFdx(vCar), dFdy(vCar))", "cross(carDx, carDy)")
                .replace("vec2 d = vec2(down[(k + 1) % 3], down[(k + 2) % 3]), uv = vec2(vCar[(k + 1) % 3], vCar[(k + 2) % 3]);",
                        "vec2 d = k == 0 ? down.yz : k == 1 ? down.zx : down.xy;\n  vec2 uv = k == 0 ? vCar.yz : k == 1 ? vCar.zx : vCar.xy;");
        return out.replace("#include \"lib/vehicle.glsl\"", material);
    }

    public static String patchTessellation(String source, int patchId) {
        if (source == null || source.isBlank()) return source;
        int target = patchId==ArcDiagnostics.P_TESS_CTRL ? 6 : 7;
        boolean enabled = ArcConfig.isEnabled() && ArcConfig.tessellationFix;
        var version = TESS_VERSION.matcher(source);
        if (!enabled || !version.find()) {
            observed(target, enabled, false, false);
            return source;
        }
        boolean present = version.group(2).equals("400");
        String out = source;
        if (!present) {
            out = version.replaceFirst(version.group(3) == null ? "$1#version 400" : "$1#version 400 $3");
            ArcDiagnostics.hit(patchId);
            if (!loggedTess) {
                loggedTess = true;
                System.out.println("[Viewpoint ArcB580] Upgraded Iris tessellation shader to #version 400 for Intel Arc");
            }
        }
        observed(target, true, !present, present);
        return TESS_EXT.matcher(out).replaceAll("");
    }
}
