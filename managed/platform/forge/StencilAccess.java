package ggtusr.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

// These Forge extensions are not in the unpatched SRG compile jar.
@Mixin(value = RenderTarget.class, remap = false)
public interface StencilAccess {
    @Invoker("isStencilEnabled") boolean ggtusr$hasStencil();
    @Invoker("enableStencil") void ggtusr$enableStencil();
}
