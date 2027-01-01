package ggtusr.mixin;

import com.google.common.collect.ImmutableMap;
import com.mojang.blaze3d.shaders.ShaderType;
import ggtusr.framegen.HudShaders;
import java.util.Map;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = ShaderManager.class, remap = false)
abstract class ManagedShaderMixin {
    // Before preprocessing, while the original resource path is still available.
    // Later exception handlers can reuse the same slot for a Throwable.
    @ModifyVariable(method = "loadShader", at = @At(value = "STORE", ordinal = 0), ordinal = 0)
    private static String patchFrameShader(String source, Identifier id, Resource resource,
            ShaderType type, Map<?, ?> resources, ImmutableMap.Builder<?, ?> builder) {
        String path = id.toString();
        String prefix = "resolutionscaler:shaders/core/";
        return path.startsWith(prefix) ? HudShaders.patch(path.substring(prefix.length()), source) : source;
    }
}
