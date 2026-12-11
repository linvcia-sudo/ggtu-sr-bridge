package ggtusr.ui;

import ggtusr.Provider;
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
        var option = builder.createEnumOption(ResourceLocation.fromNamespaceAndPath("ggtu_sr_bridge", "provider"), Provider.class)
                .setName(Component.translatable("ggtusr.provider"))
                .setTooltip(Component.translatable("ggtusr.provider.help"))
                .setDefaultValue(Provider.AUTO)
                .setAllowedValues(Provider.available())
                .setElementNameProvider(value -> Component.translatable("ggtusr.mode." + value.name()))
                .setBinding(Provider::select, Provider::current)
                .setStorageHandler(Provider::save);
        builder.registerOwnModOptions().addPage(builder.createOptionPage()
                .setName(Component.translatable("ggtusr.page"))
                .addOptionGroup(builder.createOptionGroup().addOption(option)));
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
