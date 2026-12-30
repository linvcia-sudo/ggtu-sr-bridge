package ggtusr.ui;

import ggtusr.BridgePlatform;
import ggtusr.ViraSupport;
import ggtusr.mixin.SodiumOptionAccessor;
import net.caffeinemc.mods.sodium.api.config.ConfigEntryPoint;
import net.caffeinemc.mods.sodium.client.config.ConfigManager;
import net.caffeinemc.mods.sodium.api.config.structure.ConfigBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

// NEO_ANNOTATION
public final class SodiumPage implements ConfigEntryPoint {
    public void registerConfigLate(ConfigBuilder builder) {
        if (BridgePlatform.hasVira()) ViraSupport.refreshSettings = SodiumPage::refreshViraSettings;
        builder.registerOwnModOptions().addPage(builder.createExternalPage()
                .setName(Component.translatable("ggtusr.page"))
                .setScreenConsumer(ManagerScreen::open));
    }

    private static void refreshViraSettings() {
        if (ConfigManager.CONFIG == null) return;
        reload("enabled");
    }

    private static void reload(String key) {
        var option = ConfigManager.CONFIG.getOption(ResourceLocation.fromNamespaceAndPath("vira", key));
        if (option instanceof SodiumOptionAccessor accessor) accessor.ggtusr$reloadFromBinding();
    }
}
