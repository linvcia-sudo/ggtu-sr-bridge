package ggtusr.fsr3;

import org.joml.Matrix4f;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL45C.*;

public final class FsrGpuTest {
    private static void check(String phase) {
        int error = glGetError();
        if (error != GL_NO_ERROR) throw new AssertionError(phase + " GL error " + error);
    }

    private static int texture(int format, int w, int h) {
        int id = glCreateTextures(GL_TEXTURE_2D);
        glTextureStorage2D(id, 1, format, w, h);
        return id;
    }

    // Identical current samples should resolve differently with and without history.
    private static void temporalCheck(FsrPipeline fsr) {
        int w = 320, h = 180;
        int color = texture(GL_RGBA8, w, h);
        int depth = texture(GL_DEPTH_COMPONENT32F, w, h);
        int output = texture(GL_RGBA8, 2*w, 2*h);
        var pixels = java.nio.ByteBuffer.allocateDirect(4*w*h);
        for (int y=0; y<h; y++) for (int x=0; x<w; x++) {
            byte v = (byte)(((x+y)%3==0) ? 170 : 100);
            pixels.put(v).put(v).put(v).put((byte)255);
        }
        glTextureSubImage2D(color,0,0,0,w,h,GL_RGBA,GL_UNSIGNED_BYTE,pixels.flip());
        glClearTexImage(depth, 0, GL_DEPTH_COMPONENT, GL_FLOAT, new float[]{0.985f});
        var projection = new Matrix4f().perspective(1.2f, (float)w/h, 0.05f, 512);
        fsr.resize(w,h,w*2,h*2,true);
        float[][] samples = new float[3][16*16];
        for (int i=0; i<=9; i++) {
            try (var state = new ComputeState()) {
                fsr.render(color, depth, 0, output, new Matrix4f(), projection,
                        i==9 ? 0 : (i%4)*0.1f, 0, 0.7f, 32, i==0 || i==9);
            }
            if (i==0 || i>=8) {
                glMemoryBarrier(GL_TEXTURE_UPDATE_BARRIER_BIT);
                glGetTextureSubImage(output,0,w,h,0,16,16,1,GL_RED,GL_FLOAT,samples[i==0?0:i-7]);
            }
        }
        check("temporal");
        if (java.util.Arrays.equals(samples[0], samples[1]) || !java.util.Arrays.equals(samples[0], samples[2]))
            throw new AssertionError("Temporal history missing or reset failed");
        System.out.println("Temporal accumulation and history reset OK");
        glDeleteTextures(color);
        glDeleteTextures(depth);
        glDeleteTextures(output);
    }

    // One input pixel spans several blocks on a nearly edge-on floor.
    // A cycling sample on that plane should settle, while the nearby patch
    // with the same colour changes must still respond. Read the FSR output.
    private static void grazingCheck(FsrPipeline fsr) {
        int w = 320, h = 180;
        int color = texture(GL_RGBA8, w, h);
        int depth = texture(GL_DEPTH_COMPONENT32F, w, h);
        int output = texture(GL_RGBA8, 2*w, 2*h);
        var proj = new Matrix4f().perspective(1.2f, (float)w/h, 0.05f, 512);
        float[] z = new float[w*h], sample = new float[1];
        float[][] variation = new float[2][2];
        for (int pass = 0; pass < 2; pass++) {
            fsr.resize(w, h, 2*w, 2*h, pass == 1);
            float[] last = new float[2];
            for (int i=0; i<48; i++) {
                float jitter = i%2==0 ? 0.1f : -0.1f;
                float v = i%2==0 ? 0.95f : 0.12f;
                for (int y=0; y<h; y++) {
                    float inv = Math.max(1f/450, 1f/72 - (y - h/2 + jitter) / 800);
                    for (int x=0; x<w; x++)
                        z[y*w+x] = (1 - proj.m22() + proj.m32() * (x<w/2 ? inv : 0.2f)) * 0.5f;
                }
                glTextureSubImage2D(depth,0,0,0,w,h,GL_DEPTH_COMPONENT,GL_FLOAT,z);
                glClearTexImage(color,0,GL_RGBA,GL_FLOAT,new float[]{v,v,v,1});
                try (var state = new ComputeState()) {
                    fsr.render(color, depth, 0, output, new Matrix4f(), proj, 0, jitter, 0.7f, 32, i==0);
                }
                glMemoryBarrier(GL_TEXTURE_UPDATE_BARRIER_BIT);
                for (int j=0; j<2; j++) {
                    glGetTextureSubImage(output,0,w/2+j*w,h,0,1,1,1,GL_RED,GL_FLOAT,sample);
                    if (i>=16) variation[pass][j] += Math.abs(sample[0] - last[j])/32;
                    last[j] = sample[0];
                }
            }
        }
        check("grazing");
        System.out.println("Far/near mean absolute change, off/on: " + java.util.Arrays.deepToString(variation));
        if (!(variation[0][0] > 0.15f && variation[1][0] < variation[0][0]*0.3f
                && Math.abs(variation[1][1] - variation[0][1]) < 0.02f))
            throw new AssertionError("Unexpected grazing-angle response");
        glDeleteTextures(color);
        glDeleteTextures(depth);
        glDeleteTextures(output);
    }

    public static void main(String[] args) throws Exception {
        if (!glfwInit()) throw new IllegalStateException("GLFW");
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 2);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        long window = glfwCreateWindow(64, 64, "FSR3 GPU test", 0, 0);
        glfwMakeContextCurrent(window);
        org.lwjgl.opengl.GL.createCapabilities();
        var caps = org.lwjgl.opengl.GL.getCapabilities();
        System.out.println(glGetString(GL_RENDERER)+" "+glGetString(GL_VERSION)+" GLSL "+glGetString(GL_SHADING_LANGUAGE_VERSION)
                +" DSA "+caps.GL_ARB_direct_state_access+" GL45 "+caps.OpenGL45);
        try (var fsr = new FsrPipeline()) {
            fsr.init();
            check("init");
            for (int w : new int[]{320, 427, 640}) {
                int h = w * 9 / 16;
                int color = texture(GL_RGBA8, w, h);
                int depth = texture(GL_DEPTH_COMPONENT32F, w, h);
                int output = texture(GL_RGBA8, 640, 360);
                glClearTexImage(color, 0, GL_RGBA, GL_FLOAT, new float[]{0.75f,0.5f,0.25f,1});
                glClearTexImage(depth, 0, GL_DEPTH_COMPONENT, GL_FLOAT, new float[]{0.99f});
                glBindTextureUnit(7, depth);
                glActiveTexture(GL_TEXTURE6);
                var projection = new Matrix4f().perspective(1.2f, (float)w/h, 0.05f, 512);
                fsr.resize(w,h,640,360,w!=427);
                check("resize");
                for (int i=0; i<12; i++) {
                    try (var state = new ComputeState()) {
                        check("save");
                        fsr.render(color, depth, 0, output, new Matrix4f(), projection,
                                (i%4-1.5f)*0.25f, 0.2f, 0.7f, 16, i == 7);
                        check("dispatch");
                    }
                    check("restore");
                    if (glGetInteger(GL_ACTIVE_TEXTURE) != GL_TEXTURE6 ||
                            glGetIntegeri(GL_TEXTURE_BINDING_2D, 7) != depth || glGetInteger(GL_CURRENT_PROGRAM) != 0)
                        throw new AssertionError("state leak");
                    glMemoryBarrier(GL_TEXTURE_UPDATE_BARRIER_BIT);
                    float[] pixel = new float[4];
                    glGetTextureSubImage(output,0,320,180,0,1,1,1,GL_RGBA,GL_FLOAT,pixel);
                    check("readback");
                    for (int c=0; c<4; c++) {
                        float expected = c == 3 ? 1 : 0.75f-c*0.25f;
                        if (!(Math.abs(pixel[c]-expected)<0.02f))
                            throw new AssertionError(i + " " + java.util.Arrays.toString(pixel));
                    }
                }
                glDeleteTextures(color);
                glDeleteTextures(depth);
                glDeleteTextures(output);
                System.out.println(w+"x"+h+" -> 640x360 OK");
            }
            temporalCheck(fsr);
            grazingCheck(fsr);
            FrameShaderTest.run();
            check("HUD");
        } finally { glfwTerminate(); }
    }
}
