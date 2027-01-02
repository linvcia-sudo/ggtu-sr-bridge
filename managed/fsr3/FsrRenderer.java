package ggtusr.fsr3;

import com.maxim.resolutionscaler.TemporalUpscalerConfig;
import com.maxim.resolutionscaler.compat.IrisCompat;
import com.maxim.resolutionscaler.render.*;
import com.mojang.blaze3d.pipeline.RenderTarget;
import ggtusr.Provider;
import ggtusr.mixin.FsrViewAccess;
import java.io.IOException;
import java.util.Objects;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL;
import static org.lwjgl.opengl.GL45C.*;

public final class FsrRenderer {
    private static final System.Logger LOG = System.getLogger("GGTU Render Manager");
    private static final Matrix4f reprojection = new Matrix4f();
    private static final ComputeState bindings = new ComputeState();
    private static FsrPipeline pipeline;
    private static Tex output;
    private static TexView view;
    private static int width, height, lastInput, lastDepth;
    private static int inputWidth, inputHeight;
    private static Provider.FsrOptions options;
    private static Object level;
    private static String pack;
    private static int packGeneration;
    private static long dispatches;

    private FsrRenderer() {}

    public static long dispatches() { return dispatches; }
    public static boolean depthValid() { return pipeline != null && pipeline.depthValid(); }
    public static boolean depthEmpty() { return pipeline != null && pipeline.depthEmpty(); }
    public static boolean matches(int dw, int dh, Provider.Quality quality) {
        return pipeline != null && width == dw && height == dh && options != null
                && options.quality() == quality && inputWidth == Math.round(dw * quality.scale)
                && inputHeight == Math.round(dh * quality.scale);
    }

    public static void beginFrame(Object currentLevel) {
        if (pipeline != null && (currentLevel != level || !Provider.wantsFsr() || !IrisCompat.isShaderPackInUse()))
            close();
        level = currentLevel;
    }

    public static void draw(RenderTarget world, RenderTarget main, TexView depth, TexView entities,
                            int dw, int dh, TemporalUpscalerConfig config, Matrix4f projection,
                            Matrix4f inverse, Matrix4f previous, float dx, float dy, float dz,
                            float jx, float jy, boolean valid) throws IOException {
        // Minecraft requests a 3.2 context even on drivers exposing the full
        // compute and DSA feature set via ARB extensions.
        var caps = GL.getCapabilities();
        if (!caps.OpenGL45 && !(caps.GL_ARB_direct_state_access && caps.GL_ARB_clear_texture
                && caps.GL_ARB_compute_shader && caps.GL_ARB_shader_image_load_store
                && caps.GL_ARB_sampler_objects && caps.GL_ARB_explicit_uniform_location))
            throw new IOException("FSR 3.1 needs OpenGL 4.5 or equivalent compute and DSA extensions");
        int w = world.f_83915_, h = world.f_83916_;
        int input = GpuCompat.glTextureId(world);
        int z = ((FsrViewAccess)depth).ggtusr$textureId();
        int entity = entities instanceof FsrViewAccess access ? access.ggtusr$textureId() : 0;
        String current = IrisCompat.getCurrentShaderPackName();
        var settings = Provider.fsr();
        boolean changed = packGeneration != FsrPack.generation || !Objects.equals(pack, current)
                || input != lastInput || width != dw || height != dh
                || w != inputWidth || h != inputHeight || !settings.equals(options);
        if (pipeline == null) {
            pipeline = new FsrPipeline();
            pipeline.init();
            TemporalAccumulator.release();
            GeometryHistory.release();
            TexelInfo.release();
            FsrUpscaler.releaseSpatialTargets();
        }
        if (output == null || width != dw || height != dh) {
            releaseOutput();
            output = GpuCompat.createTexture(() -> "ggtusr_fsr3", TexFmt.RGBA8, dw, dh);
            view = GpuCompat.view(output);
            width = dw;
            height = dh;
        }
        int target = GpuCompat.glTextureIdOf(output);
        if (input <= 0 || z <= 0 || target <= 0) throw new IOException("Missing world textures");
        if ((changed || z != lastDepth) && (glGetTextureLevelParameteri(z,0,GL_TEXTURE_WIDTH) != w ||
                glGetTextureLevelParameteri(z,0,GL_TEXTURE_HEIGHT) != h ||
                glGetTextureLevelParameteri(target,0,GL_TEXTURE_WIDTH) != dw ||
                glGetTextureLevelParameteri(target,0,GL_TEXTURE_HEIGHT) != dh))
            throw new IOException("Inconsistent FSR texture sizes");
        boolean reset = changed || !valid || dx*dx + dy*dy + dz*dz > 64;
        if (reset) reprojection.identity();
        else reprojection.set(previous).translate(dx, dy, dz).mul(inverse);
        try (var state = bindings.capture()) {
            pipeline.resize(w, h, dw, dh, settings.stabilize());
            pipeline.render(input, z, entity, target, reprojection, projection, jx, jy,
                    TemporalAccumulator.handDepthMax(), settings.quality().phases(), reset);
        }
        FsrUpscaler.sharpen(view, dw, dh, GpuCompat.colorView(main), settings.sharpness() / 100f,
                config.getMcasTuning(), ColorGrader.paramsFor(config.getColorGrading()));
        if (changed) LOG.log(System.Logger.Level.INFO, "FSR 3.1.4 active: " + current + " " + w + "x" + h
                + " -> " + dw + "x" + dh + ", jitter=" + jx + "," + jy + ", " + settings);
        options = settings;
        inputWidth = w;
        inputHeight = h;
        pack = current;
        packGeneration = FsrPack.generation;
        lastInput = input;
        lastDepth = z;
        dispatches++;
        Provider.fsrStatus(true, false);
    }

    public static void fallback(Throwable e) {
        LOG.log(System.Logger.Level.WARNING, "FSR 3.1 unavailable, using GGTU", e);
        close();
        Provider.fsrStatus(false, true);
    }

    private static void releaseOutput() {
        if (view != null) view.close();
        if (output != null) output.close();
        view = null;
        output = null;
    }

    public static void close() {
        if (pipeline != null) pipeline.close();
        pipeline = null;
        releaseOutput();
        lastInput = 0;
        pack = null;
        level = null;
        Provider.fsrStatus(false, false);
    }
}
