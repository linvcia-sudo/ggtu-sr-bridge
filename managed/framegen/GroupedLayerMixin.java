package ggtusr.mixin;

import ggtusr.framegen.OpaqueDepth;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = LevelRenderer.class, remap = false)
abstract class GroupedLayerMixin {
    private static final String GROUP = "Lnet/minecraft/client/renderer/chunk/ChunkSectionLayerGroup;";

    @Inject(method = "lambda$addMainPass$0", at = @At(value = "FIELD", target = GROUP + "TRANSLUCENT:" + GROUP))
    private void beforeTranslucentGroup(CallbackInfo ci) {
        OpaqueDepth.capture();
    }
}
