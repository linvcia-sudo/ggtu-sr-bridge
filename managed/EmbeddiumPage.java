package ggtusr.ui;

import com.google.common.collect.ImmutableList;
import ggtusr.Provider;
import me.jellysquid.mods.sodium.client.gui.options.*;
import me.jellysquid.mods.sodium.client.gui.options.control.CyclingControl;
import me.jellysquid.mods.sodium.client.gui.options.storage.OptionStorage;
import net.minecraft.network.chat.Component;
import java.util.Arrays;

public final class EmbeddiumPage {
    private EmbeddiumPage() {}

    private enum Mode { AUTO, SR, GGTU, OFF }

    public static OptionPage build() {
        var storage = new OptionStorage<Provider>() {
            public Provider getData() { return Provider.current(); }
            public void save() { Provider.save(); }
        };
        var names = Arrays.stream(Mode.values()).map(v -> Component.m_237115_("ggtusr.mode." + v.name())).toArray(Component[]::new);
        var option = OptionImpl.createBuilder(Mode.class, storage)
                .setName(Component.m_237115_("ggtusr.provider"))
                .setTooltip(Component.m_237115_("ggtusr.provider.help"))
                .setBinding((old, value) -> Provider.select(Provider.valueOf(value.name())), value -> Mode.valueOf(value.name()))
                .setControl(o -> new CyclingControl<>(o, Mode.class, names)).build();
        return new OptionPage(Component.m_237115_("ggtusr.page"), ImmutableList.of(OptionGroup.createBuilder().add(option).build()));
    }
}
