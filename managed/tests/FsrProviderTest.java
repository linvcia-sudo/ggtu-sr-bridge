package ggtusr;

import com.maxim.resolutionscaler.TemporalUpscalerConfig;
import com.maxim.resolutionscaler.compat.IrisCompat;
import java.nio.file.*;
import static ggtusr.Provider.*;

public final class FsrProviderTest {
    public static void main(String[] args) throws Exception {
        var config = TemporalUpscalerConfig.get();
        Files.writeString(Path.of("ggtu-sr-provider.txt"), "FSR3");
        assert current() == FSR3;
        prepareFsr();
        assert !config.isUpscalingEnabled();
        assert fsr().quality() == Quality.QUALITY && fsr().stabilize();
        new FsrOptions(Quality.BALANCED, 40, false, GGTU).save();
        assert Files.readAllLines(Path.of("ggtu-fsr3.txt")).equals(java.util.List.of("BALANCED","40","false","GGTU"));
        IrisCompat.shaders = true;
        syncNativeSwitches(true);
        assert !active(SR) && !config.isUpscalingEnabled() && !active(FSR3);
        fsrStatus(true, false);
        assert active(FSR3) && !active(GGTU) && !interceptDisable(GGTU);
        IrisCompat.shaders = false;
        syncNativeSwitches(true);
        assert resolve(current()) == OFF && !config.isUpscalingEnabled() && current() == FSR3;
        IrisCompat.shaders = true;
        syncNativeSwitches(true);
        fsrStatus(false, true);
        assert !active(GGTU);
        syncNativeSwitches(true);
        assert resolve(current()) == GGTU && active(GGTU) && !active(FSR3);
        select(AUTO);
        ProviderTest.compatible = true;
        syncNativeSwitches(true);
        assert resolve(current()) == (BridgePlatform.HAS_SR ? SR : GGTU);
        select(FSR3);
        syncNativeSwitches(true);
        assert wantsFsr() && !active(SR) && !config.isUpscalingEnabled();
        select(OFF);
        syncNativeSwitches(true);
        assert !wantsFsr() && !config.isUpscalingEnabled();
    }
}
