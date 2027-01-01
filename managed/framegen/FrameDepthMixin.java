package ggtusr.mixin;

import com.maxim.resolutionscaler.render.FrameGenerator;
import ggtusr.framegen.OpaqueDepth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(value = FrameGenerator.class, remap = false)
abstract class FrameDepthMixin {
    private static final String RENDER = "Lcom/maxim/resolutionscaler/render/";

    @ModifyArgs(method = "keepDepth", require = 0, at = @At(value = "INVOKE",
            target = RENDER + "GpuCompat;copyDepthTexture(" + RENDER + "Encoder;"
                    + RENDER + "Tex;" + RENDER + "Tex;II)V"))
    private static void useBackgroundDepth(Args args) {
        args.set(1, OpaqueDepth.take(args.get(1), args.get(3), args.get(4)));
    }

    @Inject(method = "releaseBuffers", at = @At("HEAD"))
    private static void freeDepth(CallbackInfo ci) {
        OpaqueDepth.release();
    }
}
