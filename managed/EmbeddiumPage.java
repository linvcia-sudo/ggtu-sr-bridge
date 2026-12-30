package ggtusr.ui;

import com.google.common.collect.ImmutableList;
import ggtusr.Provider;
import me.jellysquid.mods.sodium.client.gui.options.*;
import me.jellysquid.mods.sodium.client.gui.options.control.Control;
import me.jellysquid.mods.sodium.client.gui.options.control.ControlElement;
import me.jellysquid.mods.sodium.client.gui.options.storage.OptionStorage;
import me.jellysquid.mods.sodium.client.util.Dim2i;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

// Embeddium and legacy Sodium have no external-page API. Use a real button,
// so their Apply/Undo pass never commits an old value over the manager's draft.
public final class EmbeddiumPage implements Control<Provider> {
    private final Option<Provider> option;

    private EmbeddiumPage(Option<Provider> option) { this.option = option; }
    public Option<Provider> getOption() { return option; }
    public int getMaxWidth() { return 96; }
    public ControlElement<Provider> createElement(Dim2i dim) {
        return new ControlElement<>(option, dim) {
            private boolean open() {
                playClickSound();
                ManagerScreen.open(ManagerScreen.currentScreen());
                return true;
            }
            @Override
            public boolean mouseClicked(double x, double y, int button) {
                return button == 0 && dim.containsCursor(x, y) && open();
            }
            @Override
            public boolean keyPressed(int key, int scan, int mods) {
                return focused && (key == 257 || key == 32 || key == 335) && open();
            }
            @Override
            public void render(GuiGraphics g, int x, int y, float tick) {
                super.render(g, x, y, tick);
                var value = Component.translatable("ggtusr.mode." + Provider.current());
                drawString(g, value, dim.getLimitX() - font.width(value) - 17, dim.getCenterY() - 4, 0xff7ae2a2);
                drawString(g, ">", dim.getLimitX() - 11, dim.getCenterY() - 4, 0xffffffff);
            }
        };
    }

    public static OptionPage build() {
        var storage = new OptionStorage<Provider>() {
            public Provider getData() { return Provider.current(); }
            public void save() {}
        };
        var option = OptionImpl.createBuilder(Provider.class, storage)
                .setName(Component.translatable("ggtusr.open"))
                .setTooltip(Component.translatable("ggtusr.provider.help"))
                .setBinding((old, value) -> {}, value -> value)
                .setControl(EmbeddiumPage::new).build();
        return new OptionPage(Component.translatable("ggtusr.page"),
                ImmutableList.of(OptionGroup.createBuilder().add(option).build()));
    }
}
