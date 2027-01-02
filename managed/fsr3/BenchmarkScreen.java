package ggtusr.ui;

import com.maxim.resolutionscaler.TemporalUpscalerConfig;
import com.maxim.resolutionscaler.compat.IrisCompat;
import com.maxim.resolutionscaler.compat.VersionCompat;
import com.mojang.blaze3d.pipeline.RenderTarget;
import ggtusr.Provider;
import ggtusr.Provider.FsrOptions;
import ggtusr.Provider.Quality;
import ggtusr.fsr3.FrameTimes;
import ggtusr.fsr3.FsrRenderer;
import ggtusr.fsr3.FsrPack;
import java.util.Locale;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;

/** Keep the same view while switching at frame boundaries. Never count a
 *  shader reload, a fallback, a skipped world pass or an interpolated frame. */
public final class BenchmarkScreen extends Screen {
    private static final System.Logger LOG = System.getLogger("GGTU Render Manager");
    private static final Quality[] MODES = {null, Quality.BALANCED, Quality.QUALITY, Quality.PERFORMANCE};
    private static final int WHITE = 0xffeff6f5, MUTED = 0xffb4c6ca, GREEN = 0xff82e5b3, AMBER = 0xffffc271;
    private static BenchmarkScreen running;
    private static int goal = 20;

    private final Screen parent;
    private final FsrOptions settings;
    private final FrameTimes.Score[] scores = new FrameTimes.Score[4];
    private int step, dw, dh, worldW, worldH;
    private boolean next = true, focused, vsync, started;
    private long dispatches, since;
    private String pack, error, aa;
    private Object level;
    private Entity camera;
    private double x, y, z;
    private float yaw, pitch;
    private FrameTimes timer = new FrameTimes();

    private BenchmarkScreen(Screen parent, FsrOptions settings) {
        super(tr("title"));
        this.parent = parent;
        this.settings = settings;
    }

    public static void start(Screen parent, FsrOptions settings) {
        if (running != null) return;
        var page = new BenchmarkScreen(parent, settings);
        VersionCompat.setScreen(Minecraft.getInstance(), page);
        if (Minecraft.getInstance().screen == page) running = page;
    }

    public static void cancel() {
        if (running != null) running.finish("cancelled");
    }

    public static void beginFrame(Minecraft mc) {
        var page = running;
        if (page == null) return;
        try { page.before(mc); }
        catch (RuntimeException | LinkageError ex) { page.fail(ex); }
    }

    private void before(Minecraft mc) {
        if (mc.screen != this) { cancel(); return; }
        if (!started) {
            level = mc.f_91073_;
            camera = mc.m_91288_();
            pack = IrisCompat.getCurrentShaderPackName();
            if (level == null || camera == null || pack == null || !IrisCompat.isShaderPackInUse()) {
                finish("needWorld");
                return;
            }
            if (FsrPack.hasInternalUpscaling() || Provider.active(Provider.VIRA)) { finish("internal"); return; }
            x = camera.m_20185_(); y = camera.m_20186_(); z = camera.m_20189_();
            yaw = camera.m_146908_(); pitch = camera.m_146909_();
            dw = mc.m_91385_().f_83915_; dh = mc.m_91385_().f_83916_;
            focused = mc.m_91390_();
            vsync = mc.f_91066_.m_231817_().m_231551_();
            started = true;
            Provider.beginBenchmark();
            if (running != this) return;
            LOG.log(System.Logger.Level.INFO, "FSR benchmark started " + pack + " " + dw + "x" + dh + ", " + settings);
        }
        if (next) {
            if (step > 0) Provider.benchmarkPreset(settings.withQuality(MODES[step]));
            mc.m_91268_().m_85409_(false);
            since = System.nanoTime();
            timer = new FrameTimes();
            next = false;
        }
        worldW = worldH = 0;
        dispatches = FsrRenderer.dispatches();
    }

    public static void worldRendered(RenderTarget target) {
        var page = running;
        if (page != null && target != null) {
            page.worldW = target.f_83915_;
            page.worldH = target.f_83916_;
        }
    }

    public static void endFrame(Minecraft mc) {
        var page = running;
        if (page == null || !page.started || page.next) return;
        try { page.sample(mc, System.nanoTime()); }
        catch (RuntimeException | LinkageError ex) { page.fail(ex); }
    }

    private void sample(Minecraft mc, long now) {
        if (mc.screen != this || level != mc.f_91073_ || camera != mc.m_91288_()
                || (focused && !mc.m_91390_()) || mc.m_91265_() != null
                || dw != mc.m_91385_().f_83915_ || dh != mc.m_91385_().f_83916_
                || !Objects.equals(pack, IrisCompat.getCurrentShaderPackName())
                || !IrisCompat.isShaderPackInUse()) {
            finish("changed"); return;
        }
        if (Math.abs(camera.m_20185_() - x) + Math.abs(camera.m_20186_() - y)
                + Math.abs(camera.m_20189_() - z) > 0.05 || Math.abs(camera.m_146908_() - yaw) > 0.1
                || Math.abs(camera.m_146909_() - pitch) > 0.1) {
            finish("moved"); return;
        }
        if (FsrPack.hasInternalUpscaling()) { finish("internal"); return; }
        if (step > 0 && (!Provider.fsrSelected() || FsrPack.retrying())) {
            finish("fallback"); return;
        }
        // FramePacer.isGenerationActive() reports whether pacing permits
        // interpolation; it can stay true even with generation switched off.
        boolean clean = !Provider.active(Provider.GGTU) && !Provider.active(Provider.SR)
                && !TemporalUpscalerConfig.get().isFrameGenerationEnabled();
        boolean nativeFrame = step == 0 && Provider.current() == Provider.OFF
                && worldW == dw && worldH == dh && FsrRenderer.dispatches() == dispatches;
        boolean reconstructed = step > 0 && Provider.active(Provider.FSR3)
                && FsrRenderer.dispatches() > dispatches && FsrRenderer.matches(dw, dh, MODES[step])
                && worldW == Math.round(dw * MODES[step].scale) && worldH == Math.round(dh * MODES[step].scale);
        if (!clean || !(nativeFrame || reconstructed) || (step > 0 && !FsrRenderer.depthValid())) {
            if (timer.sampling() || now - since > 15_000_000_000L)
                finish(step > 0 && !FsrRenderer.depthValid() && reconstructed ? "depth" : "fallback");
            else if (timer.progress() > 0) timer = new FrameTimes();
            return;
        }
        if (now - since > 35_000_000_000L) { finish("slow"); return; }
        var result = timer.frame(now);
        if (result == null) return;
        scores[step] = result;
        if (step > 0) aa = FsrPack.statusKey();
        LOG.log(System.Logger.Level.INFO, "FSR benchmark " + (step == 0 ? "OFF" : MODES[step])
                + " " + worldW + "x" + worldH + " " + result);
        if (++step == scores.length) finish(null);
        else next = true;
    }

    private void fail(Throwable ex) {
        LOG.log(System.Logger.Level.WARNING, "FSR benchmark stopped", ex);
        finish("fallback");
    }

    private void finish(String reason) {
        if (running != this) return;
        running = null;
        error = reason;
        if (started) {
            try { Provider.endBenchmark(); }
            catch (RuntimeException | LinkageError ex) {
                error = "restore";
                LOG.log(System.Logger.Level.WARNING, "Cannot restore the previous upscaler", ex);
            } finally { Minecraft.getInstance().m_91268_().m_85409_(vsync); }
        }
        LOG.log(System.Logger.Level.INFO, "FSR benchmark " + (error == null ? "complete" : error)
                + ", restored " + Provider.current());
    }

    @Override public void m_7861_() { // removed, also invoked on disconnect
        if (running == this) cancel();
        super.m_7861_();
    }

    @Override public void onClose() {
        if (running == this) cancel();
        VersionCompat.setScreen(Minecraft.getInstance(), parent);
    }

    private static Component tr(String suffix, Object... args) {
        return Component.m_237110_("ggtusr.bench." + suffix, args);
    }

    private static Component mode(int i) {
        return i == 0 ? tr("off") : Component.translatable("ggtusr.quality." + MODES[i]);
    }

    private static Component literal(String value) { return Component.m_237113_(value); }

    private void label(GuiGraphics g, Component text, int x, int y, int color) {
        g.drawString(font, text, x, y, color, false);
    }

    private void right(GuiGraphics g, Component text, int x, int y, int color) {
        label(g, text, x - font.width(text), y, color);
    }

    private void center(GuiGraphics g, Component text, int cx, int y, int color) {
        label(g, text, cx - font.width(text) / 2, y, color);
    }

    private void paragraph(GuiGraphics g, Component text, int x, int y, int max, int color) {
        for (var line : font.split(text, max)) {
            g.drawString(font, line, x, y, color, false);
            y += 11;
        }
    }

    private int panel() { return Math.min(424, width - 12); }
    private int top() { return (height - 224) / 2; }

    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        int w = panel(), left = (width - w) / 2, l = left + 10, r = left + w - 10, mid = width / 2;
        if (running == this) {
            int t = height - 53;
            g.fill(left, t, left + w, height - 6, 0xe50b1619);
            label(g, tr("progress", step + 1, mode(step)), l, t + 7, GREEN);
            right(g, tr(timer.sampling() ? "sampling" : "warming"), r, t + 7, WHITE);
            g.fill(l, t + 22, r, t + 25, 0xff304244);
            g.fill(l, t + 22, l + (int)((r - l) * (step + timer.progress()) / 4), t + 25, GREEN);
            center(g, tr("hold"), mid, t + 32, MUTED);
            return;
        }
        int t = top();
        g.fill(0, 0, width, height, 0x66000000);
        g.fill(left, t, left + w, t + 224, 0xf40d161a);
        label(g, tr("title"), l, t + 10, GREEN);
        if (error != null) {
            paragraph(g, tr(error), l, t + 54, r - l, AMBER);
        } else {
            right(g, literal(dw + " × " + dh), r, t + 10, MUTED);
            label(g, literal(font.m_92834_(pack, r - l)), l, t + 25, MUTED);
            int avg = r - 128, low = r - 63;
            label(g, tr("preset"), l + 3, t + 43, MUTED);
            right(g, tr("fps"), avg, t + 43, MUTED);
            right(g, tr("low"), low, t + 43, MUTED);
            right(g, tr("gain"), r - 3, t + 43, MUTED);
            int best = FrameTimes.recommend(scores, goal);
            boolean unstable = false;
            double peak = 0;
            for (int i = 0; i < 4; i++) {
                var s = scores[i];
                unstable |= s.unstable();
                double pct = s.gain(scores[0]);
                peak = Math.max(peak, pct);
                int yy = t + 61 + 17 * i;
                g.fill(l, yy - 4, r, yy + 11, i == best ? 0x3541d493 : 0x15b8d4ce);
                label(g, mode(i), l + 3, yy, i == best ? GREEN : WHITE);
                right(g, literal(String.format(Locale.ROOT, "%.1f", s.fps())), avg, yy, WHITE);
                right(g, literal(String.format(Locale.ROOT, "%.1f", s.low())), low, yy, MUTED);
                right(g, literal(i == 0 ? "—" : String.format(Locale.ROOT, "%+.1f%%", pct)),
                        r - 3, yy, pct < 0 ? AMBER : pct >= goal ? GREEN : MUTED);
            }
            g.fill(l, t + 131, r, t + 149, 0x2945898c);
            center(g, tr("goal", goal), mid, t + 136, WHITE);
            Component message = best != 0 ? tr("recommend", mode(best)) : tr(peak < 5 ? "native" : "below");
            paragraph(g, message, l, t + 155, r - l, GREEN);
            paragraph(g, unstable ? tr("unstable") : Component.translatable(aa), l, t + 178, r - l, unstable ? AMBER : MUTED);
        }
        boolean over = mx >= mid - 50 && mx < mid + 50 && my >= t + 198 && my < t + 217;
        g.fill(mid - 50, t + 198, mid + 50, t + 217, over ? GREEN : 0xff488468);
        center(g, tr("back"), mid, t + 203, over ? 0xff081513 : WHITE);
    }

    private void adjust(int change) { goal = Math.max(5, Math.min(100, goal + change)); }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (button != 0 || running == this) return false;
        if (error == null && Math.abs(x - width / 2) <= panel() / 2 - 10 && y >= top()+131 && y < top()+149)
            adjust(x < width / 2 ? -5 : 5);
        else if (Math.abs(x - width / 2) < 50 && y >= top()+198 && y < top()+217) onClose();
        else return false;
        return true;
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (running != this && error == null && (key == 262 || key == 263)) {
            adjust(key == 262 ? 5 : -5);
            return true;
        }
        if (key == 256 || (running != this && (key == 257 || key == 335))) { onClose(); return true; }
        return super.keyPressed(key, scan, mods);
    }
}
