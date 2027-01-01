package ggtusr.mixin;

import com.mojang.blaze3d.opengl.GlStateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = GlStateManager.class, remap = false)
abstract class ModernTextureMixin {
    // The command encoder binds the quality pass through vanilla's texture
    // cache, including unit 12. Keep all 16 core fragment units trackable
    // even without Iris. Leave larger caches supplied by other mods alone.
    @ModifyArg(method = "<clinit>", index = 1, require = 0, at = @At(value = "INVOKE",
            target = "Ljava/util/stream/IntStream;range(II)Ljava/util/stream/IntStream;"))
    private static int ggtusr$textureSlots(int count) {
        return count == 12 ? 16 : count;
    }
}
