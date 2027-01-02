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

    public static final boolean HAS_FSR3 = false; // enabled only in the Forge FSR3 build
    private static volatile boolean fsrReady, fsrFailed;

    // Oculus preprocesses programs before its pipeline is marked active.
    public static boolean fsrSelected() { return selected == FSR3 && !fsrFailed; }
    public static boolean wantsFsr() { return fsrSelected() && IrisCompat.isShaderPackInUse(); }
    public static void fsrStatus(boolean ready, boolean failed) {
        fsrReady = ready;
        fsrFailed = failed;
    }

    private static final Path FILE = BridgePlatform.configDir().resolve("ggtu-sr-provider.txt");
    private static volatile Provider selected = read();

    public enum Quality {
        NATIVE(1), QUALITY(1.5f), BALANCED(1.7f), PERFORMANCE(2), ULTRA(3);
        public final float scale;
        public final float detailBias;
        Quality(float ratio) {
            scale = 1 / ratio;
            detailBias = (float)Math.max(-0.5, 0.5 * Math.log(scale) / Math.log(2));
        }
        public int phases() { return Math.round(8 / (scale * scale)); }
    }

    public enum ShaderAA {
        AUTO, TEMPORAL, KEEP, COMPACT_SHADOWS;
        public boolean automatic() { return this == AUTO || this == COMPACT_SHADOWS; }
    }

    public record FsrOptions(Quality quality, int sharpness, boolean stabilize, Provider resume, ShaderAA aa) {
        public static final FsrOptions DEFAULT = new FsrOptions(Quality.QUALITY, 30, true, AUTO, ShaderAA.AUTO);
        private static final Path PATH = FILE.resolveSibling("ggtu-fsr3.txt");

        public FsrOptions(Quality quality, int sharpness, boolean stabilize, Provider resume) {
            this(quality, sharpness, stabilize, resume, ShaderAA.AUTO);
        }

        public FsrOptions withQuality(Quality preset) {
            return new FsrOptions(preset, sharpness, stabilize, resume, aa);
        }

        public int adjustSharpness(int direction) {
            return Math.max(0, Math.min(100, sharpness + 5 * direction));
        }

        private static FsrOptions read() {
            if (!Files.isRegularFile(PATH)) return DEFAULT;
            try {
                var lines = Files.readAllLines(PATH);
                if (lines.size() < 4) return DEFAULT;
                Provider base = Provider.valueOf(lines.get(3));
                if (!available().contains(base) || base == FSR3 || base == OFF) base = AUTO;
                ShaderAA aa = ShaderAA.AUTO;
                if (lines.size() >= 5) {
                    try { aa = ShaderAA.valueOf(lines.get(4)); }
                    catch (IllegalArgumentException ignored) {}
                }
                return new FsrOptions(Quality.valueOf(lines.get(0)),
                        Math.max(0, Math.min(100, Integer.parseInt(lines.get(1)))),
                        Boolean.parseBoolean(lines.get(2)), base, aa);
            } catch (IOException | IllegalArgumentException ex) {
                return DEFAULT;
            }
        }

        public void save() {
            write(PATH, quality.name() + "\n" + sharpness + "\n" + stabilize + "\n" + resume.name() + "\n" + aa.name());
            fsr = this;
        }
    }
    private static volatile FsrOptions fsr = HAS_FSR3 ? FsrOptions.read() : null;
    public static FsrOptions fsr() { return fsr; }

    public static Provider current() { return selected; }

    // The benchmark borrows the renderer, never the saved selection. The two
    // GGTU getters are masked by Forge mixins, so its config stays untouched.
    private record Saved(Provider provider, FsrOptions settings, boolean failed, boolean srEnabled) {}
    private static volatile Saved saved;

    public static boolean benchmarking() { return saved != null; }

    public static void beginBenchmark() {
        if (!HAS_FSR3 || benchmarking()) throw new IllegalStateException("Benchmark not available");
        saved = new Saved(selected, fsr, fsrFailed, BridgePlatform.HAS_SR && SrSupport.enabled());
        selected = OFF;
        fsrStatus(false, false);
        if (saved.srEnabled()) SrSupport.preview(false);
    }

    public static void benchmarkPreset(FsrOptions settings) {
        if (!benchmarking()) throw new IllegalStateException("Benchmark not running");
        fsr = settings;
        selected = FSR3;
        fsrStatus(false, false);
    }

    public static void endBenchmark() {
        Saved back = saved;
        if (back == null) return;
        selected = back.provider();
        fsr = back.settings();
        fsrStatus(false, back.failed());
        try {
            if (BridgePlatform.HAS_SR && SrSupport.enabled() != back.srEnabled())
                SrSupport.preview(back.srEnabled());
        } finally { saved = null; }
    }

    // The pack-profile tick runs before the renderer. On upgrade from alpha.1
    // GGTU may still have its own upscaler enabled in its saved configuration.
    public static void prepareFsr() {
        if (selected == FSR3 && !fsrFailed && !syncing && !benchmarking()) {
            var config = TemporalUpscalerConfig.get();
            if (config.isUpscalingEnabled()) {
                config.setUpscalingEnabled(false);
                config.save();
            }
        }
    }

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
            case GGTU -> TemporalUpscalerConfig.get().isUpscalingEnabled();
            case FSR3 -> wantsFsr() && fsrReady;
            case SR -> BridgePlatform.HAS_SR && SrSupport.active();
            case VIRA -> BridgePlatform.hasVira() && BridgePlatform.viraActive();
            default -> false;
        };
    }

    // Only native settings screens can request a notice. Our own writes, including
    // reload callbacks, must never look like user attempts to disable upscaling.
    public static boolean interceptDisable(Provider source) {
        if (syncing || benchmarking() || selected == OFF || !ManagerScreen.editingNativeOptions()) return false;
        if (!(source == SR ? SrSupport.enabled() : active(source))) return false;
        pendingNotice = true;
        // Keep the active provider intact. Disabling and immediately restoring
        // SR would otherwise compile the shader pack twice before showing a toast.
        return resolve(selected) == source;
    }

    public static void syncNativeSwitches(boolean inWorld) {
        if (syncing || benchmarking()) return;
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
        boolean useGgtu = target == GGTU;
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
        if (!benchmarking()) write(FILE, selected.name());
    }

    private static void write(Path path, String value) {
        try {
            Files.createDirectories(FILE.getParent());
            Path tmp = Files.createTempFile(FILE.getParent(), "ggtu-provider-", ".tmp");
            try {
                Files.writeString(tmp, value + System.lineSeparator());
                try {
                    Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException ex) {
                    Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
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
