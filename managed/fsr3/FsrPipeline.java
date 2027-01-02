package ggtusr.fsr3;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.joml.Matrix4fc;
import static org.lwjgl.opengl.GL45C.*;

/** FidelityFX FSR 3.1.4, low-resolution unjittered motion, standard GL depth, SDR. */
final class FsrPipeline implements AutoCloseable {
    private final List<Integer> programs = new ArrayList<>();
    private final List<Integer> textures = new ArrayList<>();
    private final ByteBuffer constants = ByteBuffer.allocateDirect(160).order(ByteOrder.nativeOrder());
    private final float[] matrix = new float[16];
    private static final int[] FAR_DEPTH = {Float.floatToRawIntBits(1)};
    private int point, linear, mip, frameBuffer, spdBuffer;
    private int motionPass, prepare, luminance, pyramid, shading, reactivity, instability, accumulate;
    private int motion, color, priorColor, reactive, velocity, depth, nearest, far, halfFar, change, masks;
    private int locks, unstable, mips, counter, info, zero;
    private int[] luma, accumulation, history, lumaHistory;
    private int width, height, displayWidth, displayHeight, frame;
    private float oldX, oldY;
    private long lastTime;
    private DepthCheck depthCheck;

    boolean depthValid() { return depthCheck != null && depthCheck.valid(); }
    boolean depthEmpty() { return depthCheck != null && depthCheck.empty(); }

    void init() throws IOException {
        motionPass = program("motion");
        prepare = program("prepare_inputs");
        luminance = program("luma_pyramid");
        pyramid = program("shading_change_pyramid");
        shading = program("shading_change");
        reactivity = program("prepare_reactivity");
        instability = program("luma_instability");
        accumulate = program("accumulate");
        depthCheck = new DepthCheck(program("depth_check"));
        point = sampler(GL_NEAREST);
        linear = sampler(GL_LINEAR);
        mip = sampler(GL_LINEAR_MIPMAP_NEAREST);
        frameBuffer = glCreateBuffers();
        spdBuffer = glCreateBuffers();
    }

    private int program(String name) throws IOException {
        String path = "/assets/ggtu_sr_bridge/fsr3/" + name + ".comp";
        try (var in = FsrPipeline.class.getResourceAsStream(path)) {
            if (in == null) throw new IOException(path);
            int shader = glCreateShader(GL_COMPUTE_SHADER);
            try {
                glShaderSource(shader, new String(in.readAllBytes(), StandardCharsets.UTF_8));
                glCompileShader(shader);
                if (glGetShaderi(shader, GL_COMPILE_STATUS) == 0)
                    throw new IOException(name + ": " + glGetShaderInfoLog(shader));
                int id = glCreateProgram();
                programs.add(id);
                glAttachShader(id, shader);
                glLinkProgram(id);
                glDetachShader(id, shader);
                if (glGetProgrami(id, GL_LINK_STATUS) == 0)
                    throw new IOException(name + ": " + glGetProgramInfoLog(id));
                return id;
            } finally { glDeleteShader(shader); }
        }
    }

    private static int sampler(int filter) {
        int id = glGenSamplers();
        glSamplerParameteri(id, GL_TEXTURE_MIN_FILTER, filter);
        glSamplerParameteri(id, GL_TEXTURE_MAG_FILTER, filter == GL_NEAREST ? GL_NEAREST : GL_LINEAR);
        glSamplerParameteri(id, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glSamplerParameteri(id, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        return id;
    }

    private int texture(int format, int w, int h, int levels) {
        int id = glCreateTextures(GL_TEXTURE_2D);
        textures.add(id);
        glTextureStorage2D(id, levels, format, w, h);
        if (glGetTextureLevelParameteri(id, 0, GL_TEXTURE_WIDTH) != w)
            throw new IllegalStateException("Cannot allocate FSR texture " + w + "x" + h);
        return id;
    }

    private int texture(int format) { return texture(format, width, height, 1); }

    private int[] pair(int format, int w, int h) {
        return new int[]{texture(format, w, h, 1), texture(format, w, h, 1)};
    }

    void resize(int w, int h, int dw, int dh, boolean stabilize) {
        if (w == width && h == height && dw == displayWidth && dh == displayHeight
                && stabilize == (priorColor != 0)) return;
        releaseTextures();
        width = w;
        height = h;
        displayWidth = dw;
        displayHeight = dh;
        motion = texture(GL_RG16F);
        color = texture(GL_RGBA16F);
        priorColor = stabilize ? texture(GL_RGBA16F) : 0;
        reactive = texture(GL_R8);
        velocity = texture(GL_RG16F);
        depth = texture(GL_R32F);
        nearest = texture(GL_R32UI);
        far = texture(GL_R16F);
        halfFar = texture(GL_R16F, w/2, h/2, 1);
        change = texture(GL_R8, w/2, h/2, 1);
        masks = texture(GL_RGBA8);
        unstable = texture(GL_R16F);
        locks = texture(GL_R8, dw, dh, 1);
        mips = texture(GL_RG16F, w/2, h/2, 6);
        counter = texture(GL_R32UI, 1, 1, 1);
        info = texture(GL_RGBA32F, 1, 1, 1);
        zero = texture(GL_R8, 1, 1, 1);
        luma = pair(GL_R16F, w, h);
        accumulation = pair(GL_R8, w, h);
        history = pair(GL_RGBA16F, dw, dh);
        lumaHistory = pair(GL_RGBA8, w, h);
        int count = Math.min(12, 31 - Integer.numberOfLeadingZeros(Math.max(w, h)));
        glNamedBufferData(spdBuffer, new int[]{count, groups(w,64)*groups(h,64), 0,0, w,h, 0,0}, GL_STATIC_DRAW);
        lastTime = 0;
    }

    private static int groups(int length, int tile) { return (length + tile - 1) / tile; }

    private static void clear(int id) {
        glClearTexImage(id, 0, GL_RED, GL_FLOAT, (ByteBuffer)null);
    }

    private void parameters(Matrix4fc proj, float x, float y, int phases, float dt) {
        // std140 cbFSR3UPSCALER_t. GGTU adds m20/m21 to projection, moving pixels
        // in the opposite direction to FSR's raster jitter. Both textures use GL UVs.
        constants.clear();
        for (int i=0; i<2; i++) constants.putInt(width).putInt(height);
        for (int i=0; i<2; i++) constants.putInt(displayWidth).putInt(displayHeight);
        constants.putInt(width).putInt(height).putInt(displayWidth).putInt(displayHeight);
        constants.putFloat((1-proj.m22())*0.5f).putFloat(proj.m32()*0.5f)
                .putFloat(1/proj.m00()).putFloat(1/proj.m11());
        constants.putFloat(-x).putFloat(-y).putFloat(-oldX).putFloat(-oldY);
        constants.putFloat(1).putFloat(1).putFloat((float)width/displayWidth).putFloat((float)height/displayHeight);
        constants.putFloat(0).putFloat(0).putFloat(1/proj.m00()).putFloat(phases);
        constants.putFloat(dt).putFloat(1).putFloat(1).putFloat(frame);
        // FSR reaches its minimum history weight at 0.5 pixels in 4K
        // coordinates. With stabilization, ramp down over a 5-pixel pan
        // instead. Fast motion and disocclusions still get the SDK limits.
        float velocityFactor = priorColor != 0 ? 0.1f : 1f;
        constants.putFloat(velocityFactor).putFloat(1).putFloat(1).putFloat(1f/3).putFloat(-1f/3);
        constants.rewind();
        glNamedBufferData(frameBuffer, constants, GL_STREAM_DRAW);
        glBindBufferBase(GL_UNIFORM_BUFFER, 0, frameBuffer);
        glBindBufferBase(GL_UNIFORM_BUFFER, 1, spdBuffer);
        oldX = x;
        oldY = y;
    }

    private static void begin(int program, int... inputs) {
        glUseProgram(program);
        for (int i=0; i<inputs.length; i++) glBindTextureUnit(i, inputs[i]);
    }

    private static void image(int unit, int id, int format) {
        glBindImageTexture(unit, id, 0, false, 0, GL_READ_WRITE, format);
    }

    private static void dispatch(int w, int h, int tile) {
        glDispatchCompute(groups(w, tile), groups(h, tile), 1);
        glMemoryBarrier(GL_SHADER_IMAGE_ACCESS_BARRIER_BIT | GL_TEXTURE_FETCH_BARRIER_BIT);
    }

    void render(int input, int z, int entity, int output, Matrix4fc transform, Matrix4fc proj,
                float x, float y, float hand, int phases, boolean reset) {
        long now = System.nanoTime();
        float dt = (now - lastTime) * 1e-9f;
        if (reset || lastTime == 0) depthCheck.reset();
        reset |= lastTime == 0 || dt > 0.5f;
        lastTime = now;
        glMemoryBarrier(GL_TEXTURE_UPDATE_BARRIER_BIT);
        if (reset) {
            frame = 0;
            oldX = x;
            oldY = y;
            clear(history[1]);
            clear(luma[1]);
            clear(lumaHistory[1]);
            clear(accumulation[1]);
            clear(zero);
            // Accumulate writes zero to every new-lock pixel on completion.
            clear(locks);
            glClearTexImage(info, 0, GL_RGBA, GL_FLOAT, new float[]{-1,1,0,0});
            glClearTexImage(counter, 0, GL_RED_INTEGER, GL_UNSIGNED_INT, (ByteBuffer)null);
        }
        int cur = frame & 1, prev = cur ^ 1;
        depthCheck.sample(z, point);
        glClearTexImage(nearest, 0, GL_RED_INTEGER, GL_UNSIGNED_INT, FAR_DEPTH);
        parameters(proj, x, y, phases, reset ? 1f/60 : dt);

        // Only unit 0 switches away from linear filtering during these passes.
        for (int i = 0; i < 9; i++) glBindSampler(i, linear);
        begin(motionPass, input, z, entity == 0 ? zero : entity, history[prev],
                priorColor == 0 ? zero : priorColor);
        glUniformMatrix4fv(0, false, transform.get(matrix));
        glUniform2f(4, x, y);
        glUniform1f(5, hand);
        glUniform1i(6, entity == 0 ? 0 : 1);
        glUniform1i(7, reset ? 1 : 0);
        glUniform2f(8, proj.m22(), proj.m32());
        glUniform1i(9, priorColor == 0 ? 0 : 1);
        // Converge quickly after a cut, and limit the lifetime in real time
        // so a low rendering rate doesn't leave a long trail.
        glUniform1f(10, Math.min(frame / (frame + 1f), (float)Math.exp(-3.5f * dt)));
        image(0, motion, GL_RG16F);
        image(1, color, GL_RGBA16F);
        image(2, reactive, GL_R8);
        dispatch(width, height, 8);

        begin(prepare, motion, z, color);
        image(0, velocity, GL_RG16F);
        image(1, depth, GL_R32F);
        image(2, nearest, GL_R32UI);
        image(3, far, GL_R16F);
        image(4, luma[cur], GL_R16F);
        dispatch(width, height, 8);

        begin(luminance, luma[cur], far);
        image(0, counter, GL_R32UI);
        image(1, info, GL_RGBA32F);
        image(2, halfFar, GL_R16F);
        glBindImageTexture(7, mips, 5, false, 0, GL_READ_WRITE, GL_RG16F);
        dispatch(width, height, 64);

        begin(pyramid, luma[cur], luma[prev], velocity, zero);
        image(0, counter, GL_R32UI);
        for (int i=0; i<6; i++) glBindImageTexture(i+1, mips, i, false, 0, GL_READ_WRITE, GL_RG16F);
        dispatch(width, height, 64);

        glBindSampler(0, mip);
        begin(shading, mips);
        image(0, change, GL_R8);
        dispatch(width/2, height/2, 8);

        glBindSampler(0, point);
        begin(reactivity, nearest, velocity, depth, reactive, zero, accumulation[prev], change, luma[cur], zero);
        image(0, masks, GL_RGBA8);
        image(1, locks, GL_R8);
        image(2, accumulation[cur], GL_R8);
        dispatch(width, height, 8);

        glBindSampler(0, linear);
        begin(instability, zero, masks, velocity, info, lumaHistory[prev], halfFar, luma[cur]);
        image(0, lumaHistory[cur], GL_RGBA8);
        image(1, unstable, GL_R16F);
        dispatch(width, height, 8);

        // No exposure correction or Lanczos LUT for the SDR/reference permutation.
        begin(accumulate, zero, masks, velocity, history[prev], zero, halfFar, luma[cur], unstable, color);
        image(0, history[cur], GL_RGBA16F);
        image(1, output, GL_RGBA8);
        image(2, locks, GL_R8);
        dispatch(displayWidth, displayHeight, 8);
        if (priorColor != 0) {
            int tmp = priorColor;
            priorColor = color;
            color = tmp;
        }
        frame++;
    }

    private void releaseTextures() {
        textures.forEach(id -> glDeleteTextures(id));
        textures.clear();
    }

    @Override public void close() {
        if (depthCheck != null) depthCheck.close();
        releaseTextures();
        programs.forEach(id -> glDeleteProgram(id));
        programs.clear();
        glDeleteBuffers(frameBuffer);
        glDeleteBuffers(spdBuffer);
        glDeleteSamplers(point);
        glDeleteSamplers(linear);
        glDeleteSamplers(mip);
    }
}
