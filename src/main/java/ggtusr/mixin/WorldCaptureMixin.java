package ggtusr.mixin;

import com.maxim.resolutionscaler.render.GpuCompat;
import com.maxim.resolutionscaler.render.WorldRenderHook;
import com.mojang.blaze3d.pipeline.RenderTarget;
import ggtusr.IrisWorldDepth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(value = WorldRenderHook.class, remap = false)
abstract class WorldCaptureMixin {
    private static final String GENERATOR = "Lcom/maxim/resolutionscaler/render/FrameGenerator;";
    private static final String TARGET = "Lcom/mojang/blaze3d/pipeline/RenderTarget;";
    private static final String VIEW = "Lcom/maxim/resolutionscaler/render/TexView;";
    private static final String MAT = "Lorg/joml/Matrix4f;";

    @ModifyArgs(method = "afterLevelRenderUnguarded()V", at = @At(value = "INVOKE",
            target = GENERATOR + "captureSimple(" + TARGET + VIEW + "II" + MAT + MAT + "F)V"))
    private static void feedSimpleHandMask(Args args) {
        RenderTarget main = args.get(0);
        RenderTarget depth = IrisWorldDepth.forCapture(main);
        if (depth != main) {
            args.set(1, GpuCompat.depthView(depth));
            args.set(2, depth.width);
            args.set(3, depth.height);
        }
    }

    @ModifyArgs(method = "afterLevelRenderUnguarded()V", at = @At(value = "INVOKE",
            target = GENERATOR + "captureWorld(" + TARGET + TARGET + VIEW + MAT + MAT + MAT
                    + MAT + MAT + MAT + "FFFFFZZ" + VIEW + ")V"))
    private static void feedQualityDepthHistory(Args args) {
        RenderTarget main = args.get(0);
        RenderTarget depth = IrisWorldDepth.forCapture(main);
        if (depth != main) {
            args.set(1, depth);
            args.set(2, GpuCompat.depthView(depth));
        }
    }
}
