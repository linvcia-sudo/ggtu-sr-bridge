package ggtusr;

import java.nio.file.Path;
import net.neoforged.fml.loading.FMLLoader;

public final class BridgePlatform {
    public static final boolean HAS_SR = FMLLoader.getLoadingModList().getModFileById("super_resolution") != null;
    private static final boolean HAS_VIRA = FMLLoader.getLoadingModList().getModFileById("vira") != null;

    private BridgePlatform() {}
    public static Path configDir() { return net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get(); }
    public static boolean hasVira() { return HAS_VIRA; }
    public static boolean viraActive() { return HAS_VIRA && dev.vira.ViraConfig.enabled(); }
    public static void syncVira(Provider owner) {
        if (HAS_VIRA) ViraSupport.syncEnabled(owner == Provider.VIRA);
    }
}
