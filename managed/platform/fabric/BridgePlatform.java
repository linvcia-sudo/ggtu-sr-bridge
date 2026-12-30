package ggtusr;

import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

public final class BridgePlatform {
    public static final boolean HAS_SR = FabricLoader.getInstance().isModLoaded("super_resolution");
    private static final boolean HAS_VIRA = FabricLoader.getInstance().isModLoaded("vira");

    private BridgePlatform() {}
    public static Path configDir() { return FabricLoader.getInstance().getConfigDir(); }
    public static boolean hasVira() { return HAS_VIRA; }
    public static boolean viraActive() { return HAS_VIRA && dev.vira.ViraConfig.enabled(); }
    public static void syncVira(Provider owner) {
        if (HAS_VIRA) ViraSupport.syncEnabled(owner == Provider.VIRA);
    }
}
