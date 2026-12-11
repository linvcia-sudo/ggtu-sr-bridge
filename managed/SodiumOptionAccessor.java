package ggtusr.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Invoker;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.config.structure.StatefulOption", remap = false)
public interface SodiumOptionAccessor {
    @Invoker("resetFromBinding")
    void ggtusr$reloadFromBinding();
}
