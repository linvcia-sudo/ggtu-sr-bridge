package ggtusr;

import com.maxim.resolutionscaler.TemporalUpscalerConfig;
import com.maxim.resolutionscaler.compat.IrisCompat;
import ggtusr.ui.ManagerScreen;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.*;
import java.util.EnumSet;

public enum Provider {
    AUTO, SR, GGTU, FSR3, VIRA, OFF;

    private static final boolean HAS_FSR3 = false; // enabled only in the Forge FSR3 build
    private static boolean fsrReady, fsrFailed;

    public static boolean wantsFsr() { return selected == FSR3 && !fsrFailed; }
    public static void fsrStatus(boolean ready, boolean failed) {
        fsrReady = ready;
        fsrFailed = failed;
    }

    private static final Path FILE = BridgePlatform.configDir().resolve("ggtu-sr-provider.txt");
    private static volatile Provider selected = read();

    public static Provider current() { return selected; }

    private static boolean syncing;
    private static boolean pendingNotice;
    private static long lastNotice;

    public static Provider resolve(Provider choice) {
        if (choice == OFF || !IrisCompat.isShaderPackInUse()) return OFF;
        if (choice == FSR3 && fsrFailed) return GGTU;
        if (choice != AUTO) return choice;
        if (BridgePlatform.HAS_SR && SrSupport.compatible()) return SR;
        return BridgePlatform.hasVira() ? VIRA : GGTU;
    }

    public static boolean active(Provider target) {
        return switch (target) {
            case GGTU -> !wantsFsr() && TemporalUpscalerConfig.get().isUpscalingEnabled();
            case FSR3 -> wantsFsr() && fsrReady && TemporalUpscalerConfig.get().isUpscalingEnabled();
            case SR -> BridgePlatform.HAS_SR && SrSupport.active();
            case VIRA -> BridgePlatform.hasVira() && BridgePlatform.viraActive();
            default -> false;
        };
    }

    // Only native settings screens can request a notice. Our own writes, including
    // reload callbacks, must never look like user attempts to disable upscaling.
    public static boolean interceptDisable(Provider source) {
        if (syncing || selected == OFF || !ManagerScreen.editingNativeOptions()) return false;
        if (source == GGTU && wantsFsr()) source = FSR3;
        if (!(source == SR ? SrSupport.enabled() : active(source))) return false;
        pendingNotice = true;
        // Keep the active provider intact. Disabling and immediately restoring
        // SR would otherwise compile the shader pack twice before showing a toast.
        return resolve(selected) == source;
    }

    public static void syncNativeSwitches(boolean inWorld) {
        if (syncing) return;
        if (pendingNotice) {
            pendingNotice = false;
            long now = System.nanoTime();
            if (selected != OFF && (lastNotice == 0 || now - lastNotice >= 4_000_000_000L)) {
                ManagerScreen.showNotice();
                lastNotice = now;
            }
        }
        // A title screen has no world pipeline. Do not rewrite both configs on
        // every disconnect or before SR has initialized its work modes.
        if (!inWorld && selected != OFF) return;
        syncing = true;
        try {
            apply(resolve(selected));
        } finally {
            syncing = false;
        }
    }

    private static void apply(Provider target) {
        var ggtu = TemporalUpscalerConfig.get();
        boolean useGgtu = target == GGTU || target == FSR3;
        boolean changeGgtu = ggtu.isUpscalingEnabled() != useGgtu;
        if (changeGgtu && !useGgtu) ggtu.setUpscalingEnabled(false);
        if (target != VIRA) BridgePlatform.syncVira(target);
        if (BridgePlatform.HAS_SR) SrSupport.sync(target == SR);
        if (changeGgtu && useGgtu) ggtu.setUpscalingEnabled(true);
        if (target == VIRA) BridgePlatform.syncVira(target);
        if (changeGgtu && ggtu.isUpscalingEnabled() == useGgtu) ggtu.save();
    }

    public static EnumSet<Provider> available() {
        var options = EnumSet.allOf(Provider.class);
        if (!HAS_FSR3) options.remove(FSR3);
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
            System.getLogger("GGTU Render Manager").log(System.Logger.Level.WARNING, "Cannot read " + FILE, ex);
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
        fsrStatus(false, false);
        selected = next;
    }
}
