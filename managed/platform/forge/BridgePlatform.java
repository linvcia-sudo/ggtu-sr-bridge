package ggtusr;

import java.nio.file.Path;
import net.minecraftforge.fml.loading.FMLPaths;

public final class BridgePlatform {
    public static final boolean HAS_SR = true;
    private static final boolean HAS_VIRA = false;

    private BridgePlatform() {}
    public static Path configDir() { return FMLPaths.CONFIGDIR.get(); }
    public static boolean hasVira() { return HAS_VIRA; }
    public static void syncVira(Provider owner) {
        // This version offers SR and GGTU.
    }
}
