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
            try (var state = new ComputeState().capture()) {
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
                try (var state = new ComputeState().capture()) {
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

    private static float halton(int i, int base) {
        float value = 0;
        for (float step = 1f/base; i>0; step /= base, i /= base)
            value += (i % base) * step;
        return value - 0.5f;
    }

    // Adjacent floor materials share depth. A narrow hanging bar interrupts
    // depth. Both regularly cross the jittered sample even with a fixed view.
    private static void edgeCheck(FsrPipeline fsr) {
        int w = 256, h = 144;
        int color = texture(GL_RGBA8, w, h);
        int depth = texture(GL_DEPTH_COMPONENT32F, w, h);
        int output = texture(GL_RGBA8, w*2, h*2);
        var proj = new Matrix4f().perspective(1.2f, (float)w/h, 0.05f, 512);
        var pixels = java.nio.ByteBuffer.allocateDirect(w*h*4);
        float[] z = new float[w*h], row = new float[16], col = new float[16];
        float[] last = new float[32], changes = new float[32];
        float minContrast = 1, worstPan = 0, worstClear = 0;
        fsr.resize(w, h, w*2, h*2, true);
        for (int i=0; i<=96; i++) {
            int phase = i%32+1;
            float jx = halton(phase, 2), jy = halton(phase, 3);
            float travel = Math.max(0, i-63) * 0.15f;
            pixels.clear();
            for (int y=0; y<h; y++) for (int x=0; x<w; x++) {
                boolean floor = x < w/2;
                boolean wire = Math.abs(x + 0.5f + jx - 192.6f - travel) < 0.8f;
                boolean dark = i<96 && (floor ? y + 0.5f + jy < 72.45f + travel : wire);
                byte c = (byte)(dark ? 25 : 230);
                pixels.put(c).put(c).put(c).put((byte)255);
                float inv = floor ? 1f/12 - (y + 0.5f + jy - travel - 72) / 220
                                  : dark ? 1f/8 : 1f/48;
                z[y*w+x] = (1 - proj.m22() + proj.m32() * Math.max(inv, 1f/400)) * 0.5f;
            }
            glTextureSubImage2D(color, 0, 0, 0, w, h, GL_RGBA, GL_UNSIGNED_BYTE, pixels.flip());
            glTextureSubImage2D(depth, 0, 0, 0, w, h, GL_DEPTH_COMPONENT, GL_FLOAT, z);
            var transform = new Matrix4f();
            if (i>=64) transform.translate(-0.3f/w, -0.3f/h, 0);
            fsr.render(color, depth, 0, output, transform, proj, jx, jy, 0.7f, 32, i==0);
            glMemoryBarrier(GL_TEXTURE_UPDATE_BARRIER_BIT);
            int offset = Math.round(2*travel);
            glGetTextureSubImage(output, 0, 128, h-8+offset, 0, 1, 16, 1, GL_RED, GL_FLOAT, col);
            glGetTextureSubImage(output, 0, 384-8+offset, h, 0, 16, 1, 1, GL_RED, GL_FLOAT, row);
            if (i>=32 && i<96) {
                float low = 1, centre = 0, mass = 0;
                for (int k=0; k<16; k++) {
                    low = Math.min(low, row[k]);
                    float weight = Math.max(0, 230f/255 - row[k]);
                    centre += (k-7.5f+offset) * weight;
                    mass += weight;
                }
                minContrast = Math.min(minContrast, Math.min(col[12]-col[4], row[1]-low));
                if (i>=64) worstPan = Math.max(worstPan, Math.abs(centre/mass - 1.2f - 2*travel));
            }
            for (int k=0; k<32; k++) {
                float v = k<16 ? col[k] : row[k-16];
                if (i>=32 && i<64) changes[k] += Math.abs(v-last[k])/32;
                if (i==96) worstClear = Math.max(worstClear, Math.abs(v-230f/255));
                last[k] = v;
            }
        }
        float floorPeak = 0, wirePeak = 0;
        for (int k=0; k<16; k++) {
            floorPeak = Math.max(floorPeak, changes[k]);
            wirePeak = Math.max(wirePeak, changes[k+16]);
        }
        check("seams and silhouettes");
        System.out.println("Floor/wire peak change " + floorPeak + "/" + wirePeak
                + ", min contrast " + minContrast + ", pan error " + worstPan + ", clear error " + worstClear);
        // Shimmer must not be traded for missing detail, lag, or trails.
        if (!(floorPeak < 0.015f && wirePeak < 0.015f && minContrast > 0.35f
                && worstPan < 0.4f && worstClear < 0.05f))
            throw new AssertionError("Unstable edge, missing wire or stale history");
        glDeleteTextures(color);
        glDeleteTextures(depth);
        glDeleteTextures(output);
    }


    // No velocity attachment from a shader pack. Check the camera fallback,
    // the optional entity override, and clean/cleared/invalid world depth.
    private static void inputs(FsrPipeline fsr) throws Exception {
        int w = 160, h = 90;
        int color = texture(GL_RGBA8, w, h);
        int z = texture(GL_DEPTH_COMPONENT32F, w, h);
        int entity = texture(GL_RGBA8, w, h);
        int output = texture(GL_RGBA8, w*2, h*2);
        int buffer = glCreateBuffers();
        glNamedBufferData(buffer, 2048L, GL_STREAM_READ);
        glBindBufferRange(GL_SHADER_STORAGE_BUFFER, 0, buffer, 256, 256);
        glBindBuffer(GL_SHADER_STORAGE_BUFFER, 0);
        var projection = new Matrix4f().perspective(1.2f, (float)w/h, 0.05f, 512);
        var transform = new Matrix4f().translation(0.125f, -0.25f, 0);
        glClearTexImage(color, 0, GL_RGBA, GL_FLOAT, new float[]{.8f,.5f,.25f,1});
        glClearTexImage(z, 0, GL_DEPTH_COMPONENT, GL_FLOAT, new float[]{0.99f});
        glClearTexImage(entity, 0, GL_RGBA, GL_FLOAT, new float[]{64/255f, 1/255f, 192/255f, 0});
        fsr.resize(w, h, w*2, h*2, true);
        var motion = FsrPipeline.class.getDeclaredField("motion");
        motion.setAccessible(true);
        for (int i=0; i<3; i++) {
            try (var state = new ComputeState().capture()) {
                fsr.render(color,z,i==2 ? entity : 0,output,transform,projection,.25f,-.125f,.7f,32,i==0);
            }
            glMemoryBarrier(GL_TEXTURE_UPDATE_BARRIER_BIT);
            float[] xy = new float[2];
            glGetTextureSubImage(motion.getInt(fsr),0,w/2,h/2,0,1,1,1,GL_RG,GL_FLOAT,xy);
            float ex = i == 0 ? 0 : i == 1 ? .0625f : .125f;
            float ey = i == 0 ? 0 : -.125f;
            if (Math.abs(xy[0]-ex) > 0.0002f || Math.abs(xy[1]-ey) > 0.0002f)
                throw new AssertionError("Motion " + i + " " + java.util.Arrays.toString(xy));
            if (glGetIntegeri(GL_SHADER_STORAGE_BUFFER_BINDING, 0) != buffer ||
                    glGetInteger64i(GL_SHADER_STORAGE_BUFFER_START, 0) != 256 ||
                    glGetInteger64i(GL_SHADER_STORAGE_BUFFER_SIZE, 0) != 256 ||
                    glGetInteger(GL_SHADER_STORAGE_BUFFER_BINDING) != 0)
                throw new AssertionError("Storage binding leaked");
        }
        if (!fsr.depthValid()) throw new AssertionError("Missing depth result");
        glClearTexImage(z, 0, GL_DEPTH_COMPONENT, GL_FLOAT, new float[]{1});
        for (int i=0; i<25; i++) {
            fsr.render(color,z,0,output,transform,projection,0,0,.7f,32,i==0);
            glFinish();
        }
        if (fsr.depthValid() || !fsr.depthEmpty()) throw new AssertionError("Unverified clear sky");
        glClearTexImage(z, 0, GL_DEPTH_COMPONENT, GL_FLOAT, new float[]{0});
        boolean rejected = false;
        for (int i=0; i<35 && !rejected; i++) {
            try {
                fsr.render(color,z,0,output,transform,projection,0,0,.7f,32,i==0);
                glFinish();
            } catch (IllegalStateException ex) {
                if (!ex.getMessage().startsWith("World depth")) throw ex;
                rejected = true;
            }
        }
        if (!rejected) throw new AssertionError("Accepted repeated zero depth");
        glDeleteBuffers(buffer);
        glDeleteTextures(color);
        glDeleteTextures(z);
        glDeleteTextures(entity);
        glDeleteTextures(output);
        check("motion and depth");
        System.out.println("Camera, entity, reset motion, sky and invalid depth OK");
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
                    try (var state = new ComputeState().capture()) {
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
            edgeCheck(fsr);
            inputs(fsr);
            FrameShaderTest.run();
            check("HUD");
        } finally { glfwTerminate(); }
    }
}
