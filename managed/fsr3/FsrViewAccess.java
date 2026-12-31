package ggtusr.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "com.maxim.resolutionscaler.render.GpuCompat$ViewHandle", remap = false)
public interface FsrViewAccess {
    @Accessor("id") int ggtusr$textureId();
}
