package ggtusr;

import java.util.List;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class SodiumMixinPlugin implements IMixinConfigPlugin {
    public boolean shouldApplyMixin(String target, String mixin) {
        if (mixin.endsWith(".LegacyViraPageMixin"))
            return FabricLoader.getInstance().isModLoaded("sodium") && FabricLoader.getInstance().isModLoaded("vira");
        return !mixin.endsWith(".SodiumMotionWriterMixin") || FabricLoader.getInstance().isModLoaded("sodium");
    }
    public void onLoad(String pkg) {}
    public String getRefMapperConfig() { return null; }
    public List<String> getMixins() { return null; }
    public void acceptTargets(Set<String> own, Set<String> others) {}
    public void preApply(String target, ClassNode node, String name, IMixinInfo info) {}
    public void postApply(String target, ClassNode node, String name, IMixinInfo info) {}
}
