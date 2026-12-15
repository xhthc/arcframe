package viewpoint_arc017;

import java.util.regex.Pattern;

public final class ShaderFix {
    private static final Pattern EPI_PARAM = Pattern.compile("\\bint\\s+sample\\b");
    private static final Pattern EPI_USE = Pattern.compile("\\bfloat\\s*\\(\\s*sample\\s*\\)");
    private static final Pattern TESS_EXT = Pattern.compile("(?m)^[ \\t]*#[ \\t]*extension[ \\t]+GL_ARB_tessellation_shader[ \\t]*:[ \\t]*require[ \\t]*\\r?\\n?");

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

    // Note: never skip zero-scale bone matrices — ViewpointBloodFX collapses cut limbs via zeroed matrices.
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

    public static String patchShader(String path, String source) {
        if (!ArcConfig.isEnabled() || source == null || source.isEmpty()) {
            return source;
        }
        String out = source;

        if (ArcConfig.epipolarFix && ((path != null && path.contains("epipolar.glsl"))
                || (out.contains("epiPlace") && out.contains("int sample")))) {
            String fixed = EPI_PARAM.matcher(out).replaceAll("int sampleIndex");
            fixed = EPI_USE.matcher(fixed).replaceAll("float(sampleIndex)");
            if (!fixed.equals(out)) {
                out = fixed;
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
                ArcDiagnostics.hit(ArcDiagnostics.P_SHADER_UPSCALE_GUARD);
                if (!loggedUpscaleGuard) {
                    loggedUpscaleGuard = true;
                    System.out.println("[Viewpoint ArcB580] Enabled XeSS upscale_inputs.frag depth/motion NaN/Inf guard");
                }
            }
        }

        return out;
    }

    public static String patchTessellation(String source, int patchId) {
        if (!ArcConfig.isEnabled() || !ArcConfig.tessellationFix || source == null || !source.contains("#version 330")) {
            return source;
        }
        String out = TESS_EXT.matcher(source).replaceAll("");
        out = out.replace("#version 330 core", "#version 400 core");
        if (!out.equals(source)) {
            ArcDiagnostics.hit(patchId);
            if (!loggedTess) {
                loggedTess = true;
                System.out.println("[Viewpoint ArcB580] Upgraded Iris tessellation shader to #version 400 core for Intel Arc");
            }
        }
        return out;
    }
}
