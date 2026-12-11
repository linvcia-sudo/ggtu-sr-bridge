package ggtusr;

import com.maxim.resolutionscaler.TemporalUpscalerConfig;
import io.homo.superresolution.common.config.SuperResolutionConfig;
import io.homo.superresolution.common.workmode.SRWorkModeManager;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.*;
import java.util.EnumSet;

public enum Provider {
    AUTO, SR, GGTU, VIRA, OFF;

    private static final Path FILE = BridgePlatform.configDir().resolve("ggtu-sr-provider.txt");
    private static volatile Provider selected = read();

    public static Provider current() { return selected; }

    private static Provider resolve() {
        Provider choice = selected;
        if (choice != AUTO) return choice;
        // The experimental "hack" provider can accept packs without native SR support.
        if (BridgePlatform.HAS_SR && SRWorkModeManager.isCurrentMode(SRWorkModeManager.SHADER_COMPAT)) return SR;
        return BridgePlatform.hasVira() ? VIRA : GGTU;
    }

    public static void syncNativeSwitches() {
        Provider target = resolve();
        var ggtu = TemporalUpscalerConfig.get();
        boolean changeGgtu = ggtu.isUpscalingEnabled() != (target == GGTU);
        boolean changeSr = BridgePlatform.HAS_SR
                && SuperResolutionConfig.isEnableUpscaleOriginal() != (target == SR);

        // Switch off the previous upscaler before calling a setter that may reload shaders.
        if (changeGgtu && target != GGTU) ggtu.setUpscalingEnabled(false);
        if (target != VIRA) BridgePlatform.syncVira(target);
        if (changeSr && SuperResolutionConfig.setEnableUpscale(target == SR)) {
            SuperResolutionConfig.SPEC.save();
        }
        if (changeGgtu && target == GGTU) ggtu.setUpscalingEnabled(true);
        if (target == VIRA) BridgePlatform.syncVira(target);
        if (changeGgtu) ggtu.save();
    }

    public static EnumSet<Provider> available() {
        var options = EnumSet.allOf(Provider.class);
        if (!BridgePlatform.hasVira()) options.remove(VIRA);
        if (!BridgePlatform.HAS_SR) options.remove(SR);
        return options;
    }

    private static Provider read() {
        try {
            if (Files.isRegularFile(FILE)) {
                var value = valueOf(Files.readString(FILE).trim());
                if (available().contains(value)) return value;
            }
        } catch (IOException | IllegalArgumentException ex) {
            System.getLogger("GGTU SR Bridge").log(System.Logger.Level.WARNING, "Cannot read " + FILE, ex);
        }
        return AUTO;
    }

    public static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Path tmp = Files.createTempFile(FILE.getParent(), "ggtu-provider-", ".tmp");
            try {
                Files.writeString(tmp, selected.name() + System.lineSeparator());
                try {
                    Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException ex) {
                    Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally { Files.deleteIfExists(tmp); }
        } catch (IOException ex) { throw new UncheckedIOException(ex); }
    }

    public static void select(Provider next) {
        if (next == selected || !available().contains(next)) return;
        selected = next;
    }
}
