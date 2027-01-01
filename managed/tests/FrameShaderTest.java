package ggtusr.framegen;

import java.nio.charset.StandardCharsets;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL45C.*;

/** Uses the GGTU resources supplied on the test classpath, never bundles them. */
final class FrameShaderTest {
    public static void main(String[] args) throws Exception {
        if (!glfwInit()) throw new IllegalStateException("GLFW");
        try {
            glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
            glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 4);
            glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 5);
            glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
            long window = glfwCreateWindow(64, 64, "Interpolation test", 0, 0);
            if (window == 0) throw new IllegalStateException("OpenGL 4.5 test context");
            glfwMakeContextCurrent(window);
            org.lwjgl.opengl.GL.createCapabilities();
            run();
            if (glGetError() != GL_NO_ERROR) throw new AssertionError("OpenGL error");
        } finally {
            glfwTerminate();
        }
    }

    private static String resource(String path) throws Exception {
        try (var in = FrameShaderTest.class.getResourceAsStream(path)) {
            if (in == null) throw new AssertionError(path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static int compile(int type, String source) {
        int shader = glCreateShader(type);
        glShaderSource(shader, source);
        glCompileShader(shader);
        if (glGetShaderi(shader, GL_COMPILE_STATUS) == GL_FALSE)
            throw new AssertionError(glGetShaderInfoLog(shader));
        return shader;
    }

    static void run() throws Exception {
        for (String name : new String[]{"framegen.fsh", "simplemask.fsh", "frameblend.fsh"}) {
            String original = resource("/assets/resolutionscaler/shaders/core/" + name);
            String patched = HudShaders.patch(name, original);
            if (original.equals(patched)) throw new AssertionError("No patch for " + name);
            glDeleteShader(compile(GL_FRAGMENT_SHADER, patched));
            String changed = original.replace("void main()", "void other()");
            if (!HudShaders.patch(name, changed).equals(changed)) throw new AssertionError("Unknown layout");
        }

        // Drive the same estimator against a tinted panel, dark panel and opaque label.
        String fit = resource("/assets/ggtu_sr_bridge/shaders/transmission.glsl");
        int shader = compile(GL_COMPUTE_SHADER, """
                #version 430
                layout(local_size_x=1) in;
                layout(binding=0) uniform sampler2D Scene;
                layout(binding=1) uniform sampler2D FullSampler;
                layout(binding=2, r32f) writeonly uniform image2D Result;
                vec3 bridgeVig(ivec2 p) { return vec3(1.0); }
                """ + fit + """
                void main() {
                    ivec2 p = ivec2(32);
                    float t = bridgeTransmission(Scene, p, texelFetch(FullSampler,p,0).rgb,
                                                 texelFetch(Scene,p,0).rgb);
                    imageStore(Result, ivec2(0), vec4(t));
                }
                """);
        int program = glCreateProgram();
        glAttachShader(program, shader);
        glLinkProgram(program);
        if (glGetProgrami(program, GL_LINK_STATUS) == GL_FALSE)
            throw new AssertionError(glGetProgramInfoLog(program));
        glDeleteShader(shader);
        int[] ids = new int[3];
        glCreateTextures(GL_TEXTURE_2D, ids);
        for (int i = 0; i < 2; ++i) {
            glTextureStorage2D(ids[i], 1, GL_RGBA8, 64, 64);
            glBindTextureUnit(i, ids[i]);
        }
        glTextureStorage2D(ids[2], 1, GL_R32F, 1, 1);
        glBindImageTexture(2, ids[2], 0, false, 0, GL_WRITE_ONLY, GL_R32F);
        glUseProgram(program);
        float[] background = new float[64 * 64 * 4], full = new float[background.length];
        for (int i = 0; i < background.length; ++i) background[i] = (i / 4 % 64 < 32) ? 0.2f : 0.8f;
        glTextureSubImage2D(ids[0], 0, 0, 0, 64, 64, GL_RGBA, GL_FLOAT, background);
        for (float t : new float[]{0.5f, 0.625f, 0.0f}) {
            for (int i = 0; i < full.length; ++i)
                full[i] = t * background[i] + (1 - t) * (t == 0.5f ? 0 : (i % 4) * 0.3f);
            glTextureSubImage2D(ids[1], 0, 0, 0, 64, 64, GL_RGBA, GL_FLOAT, full);
            glDispatchCompute(1, 1, 1);
            glMemoryBarrier(GL_TEXTURE_UPDATE_BARRIER_BIT);
            float[] result = new float[1];
            glGetTextureImage(ids[2], 0, GL_RED, GL_FLOAT, result);
            if (!(Math.abs(result[0] - t) < 0.01f)) throw new AssertionError(t + " vs " + result[0]);
        }
        glUseProgram(0);
        glDeleteProgram(program);
        glDeleteTextures(ids);
        System.out.println("Frame interpolation shaders and HUD transmission OK");
    }
}
