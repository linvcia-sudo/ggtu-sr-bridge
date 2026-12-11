package ggtusr.ui;

import com.google.common.collect.ImmutableList;
import ggtusr.Provider;
import me.jellysquid.mods.sodium.client.gui.options.*;
import me.jellysquid.mods.sodium.client.gui.options.control.CyclingControl;
import me.jellysquid.mods.sodium.client.gui.options.storage.OptionStorage;
import net.minecraft.class_2561;

public final class LegacySodiumPage {
    private enum Mode implements TextProvider {
        AUTO, SR, GGTU, VIRA, OFF;

        public class_2561 getLocalizedName() {
            return class_2561.method_43471("ggtusr.mode." + name());
        }
    }

    public static OptionPage build() {
        var storage = new OptionStorage<Provider>() {
            public Provider getData() { return Provider.current(); }
            public void save() { Provider.save(); }
        };
        Mode[] modes = Provider.available().stream().map(v -> Mode.valueOf(v.name())).toArray(Mode[]::new);
        var option = OptionImpl.createBuilder(Mode.class, storage)
                .setName(class_2561.method_43471("ggtusr.provider"))
                .setTooltip(class_2561.method_43471("ggtusr.provider.help"))
                .setBinding((old, value) -> Provider.select(Provider.valueOf(value.name())), v -> Mode.valueOf(v.name()))
                .setControl(o -> new CyclingControl<>(o, Mode.class, modes)).build();
        return new OptionPage(class_2561.method_43471("ggtusr.page"),
                ImmutableList.of(OptionGroup.createBuilder().add(option).build()));
    }
}
