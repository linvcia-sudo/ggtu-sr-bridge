package ggtusr;

import com.maxim.resolutionscaler.compat.IrisCompat;
import ggtusr.ui.ManagerScreen;
import java.nio.file.Files;
import java.nio.file.Path;

import static ggtusr.Provider.*;

/** Runs in an empty directory with loader and native settings test doubles. */
public final class ProviderTest {
    public static boolean compatible;

    private static void check(Provider expected) {
        syncNativeSwitches(true);
        for (Provider source : new Provider[] {GGTU, SR, VIRA}) {
            assert active(source) == (expected == source) : current() + " expected " + expected + " checking " + source;
        }
    }

    public static void main(String[] args) throws Exception {
        boolean sr = BridgePlatform.HAS_SR, vira = BridgePlatform.hasVira();
        Path file = Path.of("ggtu-sr-provider.txt");
        Files.writeString(file, "SR");
        assert current() == (sr ? SR : AUTO);
        assert available().contains(SR) == sr && available().contains(VIRA) == vira;

        // Both native configs start enabled. A pause must not lose the preference.
        for (boolean support : new boolean[] {false, true}) {
            compatible = support;
            for (Provider selection : available()) {
                select(selection);
                save();
                IrisCompat.shaders = false;
                check(OFF);
                assert current() == selection;
                assert Files.readString(file).trim().equals(selection.name());
                IrisCompat.shaders = true;
                Provider automatic = sr && support ? SR : vira ? VIRA : GGTU;
                check(selection == AUTO ? automatic : selection);
                assert ManagerScreen.notices == 0;
            }
        }

        select(sr ? SR : GGTU);
        check(current());
        ManagerScreen.editing = false;
        assert !interceptDisable(current());
        ManagerScreen.editing = true;
        for (int attempt = 0; attempt < 2; attempt++) {
            assert interceptDisable(current());
            check(current());
            assert ManagerScreen.notices == 1;
        }
        select(OFF);
        assert !interceptDisable(sr ? SR : GGTU);
        check(OFF);
        assert ManagerScreen.notices == 1;
    }
}
