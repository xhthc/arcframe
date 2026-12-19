package viewpoint_arc017;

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

    private static synchronized void observed(int id, boolean enabled, boolean applied, boolean present) {
        last[id] = !enabled ? "DISABLED" : applied ? "APPLIED" : present ? "ALREADY PRESENT" : "PATTERN MISMATCH";
        if (enabled && !applied && !present && !warned[id]) {
            warned[id] = true;
            ArcDiagnostics.IO.execute(() -> System.out.println("[ArcFrame] shader pattern mismatch (session): " + TARGETS[id]));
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

    public static String patchShader(String path, String source) {
        if (!ArcConfig.isEnabled() || source == null || source.isEmpty()) {
            return source;
        }
        String out = source;
        boolean epipolarChanged = false, upscaleChanged = false;

        if (ArcConfig.epipolarFix && ((path != null && path.contains("epipolar.glsl"))
                || (out.contains("epiPlace") && out.contains("int sample")))) {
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

        if (ArcConfig.modelSkinFix && out.contains("void skin(int palette, out vec4 r0, out vec4 r1, out vec4 r2)")
                && out.contains("uPalettes[at]")) {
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

        boolean isVert = path != null && (path.endsWith("model.vert") || path.endsWith("shadow.vert") || path.endsWith("mesh.vert"));
        if (ArcConfig.modelSkinFix && isVert && !out.contains("isnan(gl_Position.x)")) {
            String fixed = out;
            if (fixed.contains("gl_Position = uViewProjection * world;")) {
                fixed = fixed.replace("gl_Position = uViewProjection * world;",
                        "gl_Position = uViewProjection * world;" + VERTEX_GUARD);
            } else if (fixed.contains("gl_Position = uViewProjection * vec4(lifted, 1.0);")) {
                fixed = fixed.replace("gl_Position = uViewProjection * vec4(lifted, 1.0);",
                        "gl_Position = uViewProjection * vec4(lifted, 1.0);" + VERTEX_GUARD);
            } else if (fixed.contains("gl_Position = uViewProjection * vec4(vPos, 1.0);")) {
                fixed = fixed.replace("gl_Position = uViewProjection * vec4(vPos, 1.0);",
                        "gl_Position = uViewProjection * vec4(vPos, 1.0);" + VERTEX_GUARD);
            }
            if (!fixed.equals(out)) {
                out = fixed;
                ArcDiagnostics.hit(ArcDiagnostics.P_SHADER_VERTEX_GUARD);
                if (!loggedVertexGuard) {
                    loggedVertexGuard = true;
                    System.out.println("[Viewpoint ArcB580] Enabled vertex NaN/Inf sanitization on vertex shaders");
                }
            }
        }

        if (ArcConfig.modelSkinFix && path != null && path.endsWith("upscale_inputs.frag")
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

        String file = path == null ? "" : path.substring(Math.max(path.lastIndexOf('/'),path.lastIndexOf('\\'))+1);
        if (file.equals("epipolar.glsl") || source.contains("epiPlace") && source.contains("int sample"))
            observed(0,ArcConfig.epipolarFix,epipolarChanged,source.contains("int sampleIndex"));
        if (file.equals("model.vert") || source.contains("void skin(int palette, out vec4 r0, out vec4 r1, out vec4 r2)") && source.contains("uPalettes[at]"))
            observed(1,ArcConfig.modelSkinFix,!source.contains(SKIN_NEW) && out.contains(SKIN_NEW),source.contains(SKIN_NEW));
        int guard = switch (file) { case "model.vert" -> 2; case "shadow.vert" -> 3; case "mesh.vert" -> 4; default -> -1; };
        if (guard>=0) observed(guard,ArcConfig.modelSkinFix,!source.contains(VERTEX_GUARD) && out.contains(VERTEX_GUARD),source.contains("isnan(gl_Position.x)"));
        if (file.equals("upscale_inputs.frag")) observed(5,ArcConfig.modelSkinFix,upscaleChanged,source.contains("isnan(fragDepth)"));
        return out;
    }

    public static String patchGlassWater(String source) {
        // AheadPlan expands on a worker. Only the render thread may publish a new GPU probe.
        if (!ArcGpu.isProbed()) {
            if (Capture.currentContext() == 0L) return source;
            ArcGpu.ensureProbed();
            if (!ArcGpu.isProbed()) return source;
        }
        if (!ArcConfig.alchemistGlassWaterActive()) {
            if (ArcGpu.isAlchemist() || ArcConfig.FORCE_ALCHEMIST) ArcDiagnostics.glassWaterStatus = "SKIPPED";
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
        return fixed;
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
