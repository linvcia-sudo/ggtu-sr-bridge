package ggtusr.ui;

import com.maxim.resolutionscaler.TemporalUpscalerConfig;
import com.maxim.resolutionscaler.client.UiTheme;
import com.maxim.resolutionscaler.compat.IrisCompat;
import com.maxim.resolutionscaler.compat.VersionCompat;
import ggtusr.BridgePlatform;
import ggtusr.Provider;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/** One screen for all loaders. Keep the draft separate until Apply. */
public final class ManagerScreen extends Screen {
    private static final int TEXT = 0xfff2f4f3, MUTED = 0xffb0b8bb;
    private final Screen parent;
    private final List<Provider> modes = Provider.available().stream().filter(p -> p != Provider.FSR3).toList();
    private final UiTheme theme = TemporalUpscalerConfig.get().getUiTheme();
    private final int accent = switch (theme.accent().name()) {
        case "BLUE" -> 0xff77baff;
        case "PURPLE" -> 0xffbf9bff;
        case "AMBER" -> 0xffffc263;
        default -> 0xff7ae2a2;
    };
    private boolean fsr = Provider.current() == Provider.FSR3;
    private Provider.FsrOptions draftOptions = Provider.HAS_FSR3 ? Provider.fsr() : null;
    private int picked = modes.indexOf(fsr ? draftOptions.resume() : Provider.current());
    private int previous = picked == modes.size() - 1
            ? (Provider.HAS_FSR3 ? modes.indexOf(draftOptions.resume()) : 0) : picked;
    private int left, top, panelW, panelH, row, controlW, card, focus, buttonW;

    private ManagerScreen(Screen parent) {
        super(tr("ggtusr.page"));
        this.parent = parent;
    }

    public static void open(Screen parent) {
        VersionCompat.setScreen(Minecraft.getInstance(), new ManagerScreen(parent));
    }

    public static Screen currentScreen() {
        return Minecraft.getInstance().screen;
    }

    public static boolean editingNativeOptions() {
        Screen screen = currentScreen();
        if (screen == null) return false;
        String name = screen.getClass().getName();
        return name.startsWith("com.maxim.resolutionscaler.") || name.startsWith("io.homo.superresolution.")
                || name.startsWith("me.shedaniel.clothconfig2.") || name.contains(".sodium.")
                || name.contains(".embeddium.");
    }

    public static void showNotice() {
        var client = Minecraft.getInstance();
        client.getToasts().addToast(SystemToast.multiline(client, new SystemToast.SystemToastId(),
                tr("ggtusr.notice.title"), tr("ggtusr.notice")));
    }

    private static Component tr(String key) { return Component.translatable(key); }

    @Override
    public void onClose() { VersionCompat.setScreen(Minecraft.getInstance(), parent); }

    private void apply() {
        if (Provider.HAS_FSR3) {
            new Provider.FsrOptions(draftOptions.quality(), draftOptions.sharpness(), draftOptions.stabilize(),
                    modes.get(picked == modes.size() - 1 ? previous : picked), draftOptions.aa()).save();
        }
        Provider.select(fsr ? Provider.FSR3 : modes.get(picked));
        Provider.save();
        onClose();
    }

    private void layout() {
        panelW = Math.min(460, width - 16);
        panelH = Math.min(height - 16, 176 + theme.rowHeight() * 3);
        if (Provider.HAS_FSR3) panelH = Math.min(height - 12, 286);
        left = (width - panelW) / 2;
        top = (height - panelH) / 2;
        controlW = Math.min(180, (panelW - 24) / 2);
        buttonW = Provider.HAS_FSR3 ? Math.min(68, (panelW - 40) / 4) : 68;
        row = Math.min(theme.rowHeight() + 2, (panelH - 142) / 3);
        if (Provider.HAS_FSR3) {
            row = Math.min(22, (panelH - 90) / 8);
            card = top + 35 + 3 * row;
        }
    }

    private static boolean hit(double x, double y, int l, int t, int w, int h) {
        return x >= l && x < l + w && y >= t && y < t + h;
    }

    private void box(GuiGraphics g, int x, int y, int w, int h, int color) {
        int r = Math.min(Math.min(theme.radius(), 9), h / 2);
        if (h > 2 * r) g.fill(x, y + r, x + w, y + h - r, color);
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int dx = (int)Math.round(r - Math.sqrt(r * r - dy * dy));
            g.fill(x + dx, y + i, x + w - dx, y + i + 1, color);
            g.fill(x + dx, y + h - i - 1, x + w - dx, y + h - i, color);
        }
    }

    private void text(GuiGraphics g, String key, int x, int y, int color) {
        g.drawString(font, tr(key), x, y, color, false);
    }

    private int tint(int alpha) { return (accent & 0xffffff) | (alpha << 24); }

    private void centered(GuiGraphics g, String key, int cx, int y, int color) {
        text(g, key, cx - font.width(tr(key)) / 2, y, color);
    }

    private void button(GuiGraphics g, String key, int x, int y, boolean primary, int mx, int my) {
        boolean hover = hit(mx, my, x, y, buttonW, 20);
        box(g, x, y, buttonW, 20, primary ? tint(hover ? 255 : 215) : tint(hover ? 82 : 40));
        centered(g, key, x + buttonW / 2, y + 6, primary ? 0xff101712 : TEXT);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        layout();
        int x = left + 12, right = left + panelW - 12, bottom = top + panelH;
        int first = top + 35, second = first + row, third = second + row;
        g.fill(0, 0, width, height, 0x88000000);
        box(g, left, top, panelW, panelH, (Math.max(202, theme.opacity()) << 24) | 0x0c1010);
        box(g, left, top, panelW, panelH, tint(12));
        centered(g, "ggtusr.page", (x + right) / 2, top + 11, TEXT);
        boolean shaders = IrisCompat.isShaderPackInUse();
        String shader = shaders ? "ggtusr.shaders.on" : "ggtusr.shaders.off";
        text(g, shader, right - font.width(tr(shader)), top + 11, shaders ? accent : MUTED);
        g.fill(x, top + 26, right, top + 27, tint(84));

        Provider draft = modes.get(picked);
        boolean enabled = draft != Provider.OFF;
        text(g, "ggtusr.enabled", x + 6, first, TEXT);
        String toggle = enabled ? "options.on" : "options.off";
        text(g, toggle, right - 34 - font.width(tr(toggle)), first, MUTED);
        box(g, right - 29, first - 2, 23, 12, enabled ? tint(225) : 0xff515759);
        box(g, right - (enabled ? 16 : 27), first, 8, 8, TEXT);
        if (hit(mx, my, x, first - 5, right - x, row)) box(g, right - 29, first - 2, 23, 12, 0x39ffffff);

        text(g, fsr ? "ggtusr.resume" : "ggtusr.provider", x + 6, second, TEXT);
        boolean hover = hit(mx, my, right - controlW, second - 5, controlW, row)
                || (Provider.HAS_FSR3 && focus == 0);
        box(g, right - controlW, second - 3, controlW, 15, tint(hover ? 77 : 40));
        text(g, "ggtusr.prev", right - controlW + 8, second, MUTED);
        text(g, "ggtusr.next", right - 12, second, MUTED);
        centered(g, "ggtusr.mode." + draft, right - controlW / 2, second, TEXT);

        Provider current = Provider.current(), target = Provider.resolve(current);
        String status = current == Provider.OFF ? "ggtusr.mode.OFF" : target == Provider.OFF ?
                "ggtusr.paused" : Provider.active(target) ? "ggtusr.mode." + target : "ggtusr.waiting";
        text(g, "ggtusr.status", x + 6, third, MUTED);
        centered(g, status, right - controlW / 2, third, target == Provider.OFF ? MUTED : accent);

        if (Provider.HAS_FSR3) {
            renderFsr(g, mx, my, x, right, bottom);
        } else {
            int info = third + row - 3;
            box(g, x, info, right - x, bottom - 40 - info, 0x62000000);
            String help = "ggtusr.help." + draft;
            if (draft == Provider.AUTO) help += (BridgePlatform.HAS_SR ? ".sr" : "") + (BridgePlatform.hasVira() ? ".vira" : "");
            int lineY = info + 9;
            for (var line : font.split(tr(help), right - x - 18)) {
                g.drawString(font, line, x + 9, lineY, TEXT, false);
                lineY += 11;
            }
            text(g, "ggtusr.frames", x + 9, bottom - 58, MUTED);
        }
        button(g, "ggtusr.reset", x, bottom - 32, false, mx, my);
        if (Provider.HAS_FSR3) {
            button(g, "ggtusr.bench", x + buttonW + 4, bottom - 32, focus == 6, mx, my);
        }
        button(g, "gui.cancel", right - 2 * buttonW - 8, bottom - 32, false, mx, my);
        button(g, "ggtusr.apply", right - buttonW, bottom - 32, true, mx, my);
    }

    private void renderFsr(GuiGraphics g, int mx, int my, int x, int right, int bottom) {
        box(g, x, card, right - x, row * 5 + 8, 0x76000000);
        for (int i = 0; i < 5; i++) {
            int y = card + 4 + i * row;
            int mid = right - controlW / 2;
            boolean hover = hit(mx, my, right - controlW, y, controlW, row) || focus == i + 1;
            int baseline = y + (row - 9) / 2;
            String key = switch (i) {
                case 0 -> "ggtusr.mode.FSR3";
                case 1 -> "ggtusr.quality";
                case 2 -> "ggtusr.sharpness";
                case 3 -> "ggtusr.stabilize";
                default -> "ggtusr.aa";
            };
            text(g, key, x + 8, baseline, i == 0 ? accent : TEXT);
            String value = switch (i) {
                case 0 -> fsr ? "options.on" : "options.off";
                case 1 -> "ggtusr.quality." + draftOptions.quality();
                case 2 -> Integer.toString(draftOptions.sharpness());
                case 3 -> draftOptions.stabilize() ? "options.on" : "options.off";
                default -> "ggtusr.aa." + draftOptions.aa();
            };
            box(g, right - controlW, y + 1, controlW - 4, row - 2, tint(hover ? 92 : 36));
            if (i == 1 || i == 2 || i == 4) {
                text(g, "ggtusr.prev", right - controlW + 7, baseline, MUTED);
                text(g, "ggtusr.next", right - 15, baseline, MUTED);
            }
            centered(g, value, mid - 2, baseline, i == 0 && fsr ? accent : TEXT);
        }
        if (bottom - 32 - (card + 5 * row + 8) >= 13) {
            String info = fsr ? "ggtusr.fsr.exclusive" : "ggtusr.frames";
            if (Provider.active(Provider.FSR3)) {
                // FSR_AA_STATUS
            }
            if (focus == 6 || hit(mx, my, x + buttonW + 4, bottom - 32, buttonW, 20)) info = "ggtusr.bench.hint";
            text(g, info, x + 6, bottom - 44, MUTED);
        }
    }

    private void benchmark() {
        // FSR_BENCHMARK
    }

    private void adjust(int index, int direction) {
        if (index == 0) { cycle(direction); return; }
        if (index == 1) {
            fsr = !fsr;
            if (fsr && modes.get(picked) == Provider.OFF) picked = previous;
            return;
        }
        var presets = Provider.Quality.values();
        var q = draftOptions.quality();
        int sharp = draftOptions.sharpness();
        boolean stable = draftOptions.stabilize();
        var aa = draftOptions.aa();
        if (index == 2) q = presets[Math.floorMod(q.ordinal() + direction, presets.length)];
        if (index == 3) sharp = draftOptions.adjustSharpness(direction);
        if (index == 4) stable = !stable;
        if (index == 5) {
            var options = Provider.ShaderAA.values();
            aa = options[Math.floorMod(aa.ordinal() + direction, options.length)];
        }
        draftOptions = new Provider.FsrOptions(q, sharp, stable, draftOptions.resume(), aa);
    }

    private void toggle() {
        fsr = false;
        if (modes.get(picked) == Provider.OFF) picked = previous;
        else {
            previous = picked;
            picked = modes.size() - 1;
        }
    }

    private void cycle(int direction) {
        if (modes.get(picked) != Provider.OFF) previous = picked;
        picked = Math.floorMod(picked + direction, modes.size() - (fsr ? 1 : 0));
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button != 0) return false;
        layout();
        int right = left + panelW - 12, by = top + panelH - 32;
        if (hit(x, y, right - buttonW, by, buttonW, 20)) apply();
        else if (hit(x, y, right - 2 * buttonW - 8, by, buttonW, 20)) onClose();
        else if (hit(x, y, left + 12, by, buttonW, 20)) {
            picked = previous = focus = 0;
            fsr = false;
            if (Provider.HAS_FSR3) draftOptions = Provider.FsrOptions.DEFAULT;
        }
        else if (Provider.HAS_FSR3 && hit(x, y, left + buttonW + 16, by, buttonW, 20)) benchmark();
        else if (Provider.HAS_FSR3 && hit(x, y, right - controlW, card + 4, controlW, 5 * row)) {
            focus = 1 + (int)(y - card - 4) / row;
            adjust(focus, x < right - controlW / 2 ? -1 : 1);
        }
        else if (hit(x, y, left + 12, top + 30, panelW - 24, row)) toggle();
        else if (hit(x, y, right - controlW, top + 30 + row, controlW, row)) {
            focus = 0;
            cycle(x < right - controlW / 2 ? -1 : 1);
        }
        else return false;
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (Provider.HAS_FSR3) {
            if (key == 264 || key == 265 || key == 258) {
                focus = Math.floorMod(focus + (key == 265 ? -1 : 1), 7);
                return true;
            }
            if (focus == 6 && (key == 257 || key == 335 || key == 32)) { benchmark(); return true; }
            if (key == 262 || key == 263) { adjust(focus, key == 262 ? 1 : -1); return true; }
        }
        switch (key) {
            case 264, 262, 258 -> cycle(1);
            case 265, 263 -> cycle(-1);
            case 32 -> toggle();
            case 257, 335 -> apply();
            default -> { return super.keyPressed(key, scan, mods); }
        }
        return true;
    }
}
