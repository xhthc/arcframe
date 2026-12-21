package viewpoint_arc017;

import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL;
import viewpoint.platform.LookFormat;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL43.*;
import static viewpoint_arc017.LookShaderFixSmoke.check;

/** Standalone hidden context. Compare the full library and real LookFormat definitions in RGBA32F. */
public final class LookPixels {
    private static final int SIDE = 256, PIXELS = SIDE * SIDE;
    private static final String[] SAMPLERS = {"uLookBits", "uLookParts", "uLookMasks", "uLookOverlays", "uLookDecals", "uLookTextures"};

    private static String stock(String path) throws Exception {
        try (var in = LookPixels.class.getResourceAsStream("/viewpoint/shaders/" + path)) {
            return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    private static int compile(int type, String src) {
        int shader = glCreateShader(type);
        glShaderSource(shader, src);
        glCompileShader(shader);
        check(glGetShaderi(shader, GL_COMPILE_STATUS) != 0, glGetShaderInfoLog(shader));
        return shader;
    }

    private static int program(String prefix, String library) {
        int program = glCreateProgram();
        int vertex = compile(GL_VERTEX_SHADER, """
                #version 430 core
                void main() { gl_Position = vec4(vec2((gl_VertexID << 1) & 2, gl_VertexID & 2) * 2.0 - 1.0, 0.0, 1.0); }
                """);
        int fragment = compile(GL_FRAGMENT_SHADER, prefix + library + """

                layout(location=0) out vec4 pixel;
                void main() {
                  vec2 uv = gl_FragCoord.xy / 256.0;
                  pixel = look(0, uv, vec4(uv * 0.5, 0.25, 0.75));
                }
                """);
        glAttachShader(program, vertex);
        glAttachShader(program, fragment);
        glLinkProgram(program);
        check(glGetProgrami(program, GL_LINK_STATUS) != 0, glGetProgramInfoLog(program));
        glDeleteShader(vertex);
        glDeleteShader(fragment);
        glUseProgram(program);
        for (int i = 0; i < SAMPLERS.length; i++) {
            int location = glGetUniformLocation(program, SAMPLERS[i]);
            check(location >= 0, SAMPLERS[i]);
            glUniform1i(location, i);
        }
        return program;
    }

    private static void textures() {
        int layers = 2 + LookFormat.PATCH_KINDS * Integer.bitCount(LookFormat.PATCHED_PARTS);
        int[] depth = {1, 2, 2 * LookFormat.PARTS, layers, 1, 3};
        for (int i = 0; i < depth.length; i++) {
            glActiveTexture(GL_TEXTURE0 + i);
            int target = i == 0 ? GL_TEXTURE_2D : GL_TEXTURE_2D_ARRAY;
            glBindTexture(target, glGenTextures());
            glTexParameteri(target, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
            glTexParameteri(target, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
            ByteBuffer data = BufferUtils.createByteBuffer(PIXELS * depth[i] * (i == 0 ? 8 : 4));
            for (int k = 0; k < depth[i]; k++) for (int p = 0; p < PIXELS; p++) {
                int x = p % SIDE, y = p / SIDE;
                if (i == 0) data.putInt(x & 7).putInt(y & 3);
                else if (i == 1) data.putInt(((x >> 2) ^ y ^ k) & 7);
                else data.put((byte)(x + 31*k)).put((byte)(y + 17*k)).put((byte)(x ^ y ^ k)).put((byte)(32 + (x + y + k) % 192));
            }
            data.flip();
            if (i == 0) glTexImage2D(target, 0, GL_RG32UI, SIDE, SIDE, 0, GL_RG_INTEGER, GL_UNSIGNED_INT, data);
            else glTexImage3D(target, 0, i == 1 ? GL_R32UI : GL_RGBA8, SIDE, SIDE, depth[i], 0,
                    i == 1 ? GL_RED_INTEGER : GL_RGBA, i == 1 ? GL_UNSIGNED_INT : GL_UNSIGNED_BYTE, data);
        }
    }

    private static int[] records(String scenario) {
        int layers = scenario.equals("empty") ? 0 : 6;
        int[] words = new int[LookFormat.ints(layers)];
        words[0] = layers;
        for (int i = 0; i < layers; i++) {
            int at = LookFormat.layerAt(i);
            words[at] = (i % 4) | (i >= 3 ? LookFormat.BODY_ORDER : 0);
            words[at+1] = i % 4;
            words[at+2] = Float.floatToRawIntBits(0.375f);
            words[at+3] = 1;
            for (int j = 0; j < 3; j++) words[at+4+j] = Float.floatToRawIntBits(0.5f + j * 0.125f);
            words[at+7] = switch (scenario) {
                case "visible" -> LookFormat.ALL_VISIBLE;
                case "mixed" -> i % 3 == 0 ? 0 : i % 3 == 1 ? 7 : LookFormat.ALL_VISIBLE;
                case "masked" -> 1 << (i % 3);
                default -> 0;
            };
            words[at+8] = i & 1;
            words[at+9] = (64 << 16) | 32;
            words[at+10] = (128 << 16) | 96;
            words[at+11] = i % 2;
            words[at+12] = scenario.equals("holes-over") || scenario.equals("mixed") && i % 3 == 1 ? 3 : 0;
            words[at+13] = words[at+14] = 7;
            words[at+15+i%3] = 1 << (i % 3);
            words[at+LookFormat.BLOOD_WORD] = 0x7f55fe;
            words[at+LookFormat.DIRT_WORD] = 0xf0af42;
        }
        return words;
    }

    private static float[] draw(int program) {
        glUseProgram(program);
        glClearColor(-1, -1, -1, -1);
        glClear(GL_COLOR_BUFFER_BIT);
        glDrawArrays(GL_TRIANGLES, 0, 3);
        float[] pixels = new float[PIXELS * 4];
        glReadPixels(0, 0, SIDE, SIDE, GL_RGBA, GL_FLOAT, pixels);
        int error = glGetError();
        check(error == GL_NO_ERROR, "GL error " + error);
        return pixels;
    }

    public static void main(String[] args) throws Exception {
        String raw = stock("lib/look.glsl"), rewritten = Files.readString(Path.of(args[0]));
        LookShaderFixSmoke.stock(raw);
        check(!raw.equals(rewritten) && rewritten.contains("if (times == 0) continue;"), "early skip missing");
        var defines = LookFormat.class.getDeclaredMethod("defines");
        defines.setAccessible(true);
        String prefix = "#version 430 core\n" + defines.invoke(null) + "\n" + stock("lib/hsv.glsl") + "\n";
        check(glfwInit(), "GLFW init");
        long window = 0;
        try {
            glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
            glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 4);
            glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
            glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
            window = glfwCreateWindow(SIDE, SIDE, "ArcFrame offline", 0, 0);
            check(window != 0, "GLFW context");
            glfwMakeContextCurrent(window);
            GL.createCapabilities();
            String renderer = glGetString(GL_RENDERER);
            System.out.println("GL_RENDERER=" + renderer + " GL_VERSION=" + glGetString(GL_VERSION));
            check(renderer.contains("B580") && glGetString(GL_VENDOR).contains("Intel"), "B580 required");
            Path work = Path.of(args[0]).getParent().getParent();
            for (String mode : List.of("look-default", "look-on")) for (String file : LookShaderFixSmoke.FRAGMENTS) {
                glDeleteShader(compile(GL_FRAGMENT_SHADER, Files.readString(work.resolve(mode).resolve(file))));
                System.out.println("PASS: B580 compile " + mode + "/" + file);
            }
            int a = program(prefix, raw), b = program(prefix, rewritten);
            glBindVertexArray(glGenVertexArrays());
            glBindFramebuffer(GL_FRAMEBUFFER, glGenFramebuffers());
            int target = glGenTextures();
            glBindTexture(GL_TEXTURE_2D, target);
            glTexStorage2D(GL_TEXTURE_2D, 1, GL_RGBA32F, SIDE, SIDE);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, target, 0);
            check(glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE, "FBO");
            glViewport(0, 0, SIDE, SIDE);
            textures();
            int ssbo = glGenBuffers();
            glBindBuffer(GL_SHADER_STORAGE_BUFFER, ssbo);
            for (String scenario : List.of("visible", "occluded", "mixed", "masked", "holes-over", "empty")) {
                glBufferData(GL_SHADER_STORAGE_BUFFER, records(scenario), GL_DYNAMIC_DRAW);
                glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 0, ssbo);
                float[] left = draw(a), right = draw(b);
                int diff = 0, covered = 0;
                for (int p = 0; p < PIXELS; p++) {
                    boolean different = false;
                    for (int j = p*4; j < p*4+4; j++) {
                        if (!Float.isFinite(left[j]) || left[j] == -1) throw new AssertionError("invalid pixel " + p);
                        different |= Float.floatToRawIntBits(left[j]) != Float.floatToRawIntBits(right[j]);
                    }
                    if (left[p*4+3] > 0) covered++;
                    if (different) diff++;
                }
                System.out.println("RGBA32F " + scenario + " covered=" + covered + " differingPixels=" + diff + "/" + PIXELS);
                check(diff == 0 && (covered == 0) == (scenario.equals("occluded") || scenario.equals("empty")), scenario);
                if (scenario.equals("masked") || scenario.equals("holes-over")) check(covered < PIXELS, "missing invisible texels");
            }
            System.out.println("PASS: B580 stock and rewritten look.glsl compile/link, bitwise RGBA32F equivalence");
        } finally {
            if (window != 0) glfwDestroyWindow(window);
            glfwTerminate();
        }
    }
}
