package ggtusr.mixin;

import com.maxim.resolutionscaler.render.WorldRenderHook;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = WorldRenderHook.class, remap = false)
abstract class WorldStencilMixin {
    // Both GGTU factory signatures pass the newly allocated target here, before
    // any view is cached. Forge's enableStencil recreates the attachments.
    @ModifyArg(method = "ensureWorldTarget(IIF)V", index = 0, require = 0,
            at = @At(value = "INVOKE", target = "Lcom/maxim/resolutionscaler/render/GpuCompat;"
                    + "colorView(Lcom/mojang/blaze3d/pipeline/RenderTarget;)Lcom/maxim/resolutionscaler/render/TexView;"))
    private static RenderTarget matchMainDepthFormat(RenderTarget world) {
        var main = Minecraft.m_91087_().m_91385_();
        if (main != null && world != null && main != world
                && ((StencilAccess) main).ggtusr$hasStencil() && !((StencilAccess) world).ggtusr$hasStencil()) {
            ((StencilAccess) world).ggtusr$enableStencil();
        }
        return world;
    }
}
