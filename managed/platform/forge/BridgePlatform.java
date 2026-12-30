package ggtusr;

import java.nio.file.Path;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.fml.loading.FMLLoader;

public final class BridgePlatform {
    public static final boolean HAS_SR = FMLLoader.getLoadingModList().getModFileById("super_resolution") != null;
    private static final boolean HAS_VIRA = false;

    private BridgePlatform() {}
    public static Path configDir() { return FMLPaths.CONFIGDIR.get(); }
    public static boolean hasVira() { return HAS_VIRA; }
    public static boolean viraActive() { return false; }
    public static void syncVira(Provider owner) {
        // This version offers SR and GGTU.
    }
}
