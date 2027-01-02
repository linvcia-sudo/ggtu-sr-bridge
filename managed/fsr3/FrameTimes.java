package ggtusr.fsr3;

import java.util.Arrays;

/** Frame boundaries measured on the client render thread, not the FPS overlay. */
public final class FrameTimes {
    public record Score(double fps, double low, int frames, boolean unstable) {
        public double gain(Score baseline) { return 100 * (fps / baseline.fps - 1); }
    }

    private static final long SECOND = 1_000_000_000L;
    private long[] times = new long[1024];
    private long first, last, start;
    private int warmup, count;

    public boolean sampling() { return warmup < 0; }

    public double progress() {
        if (!sampling()) return Math.min(0.25, (last - first) / (8.0 * SECOND));
        return Math.min(1, 0.25 + 0.75 * (last - start) / (5.0 * SECOND));
    }

    public Score frame(long now) {
        if (!sampling()) {
            if (warmup++ == 0) first = now;
            if (now - first >= 2 * SECOND && warmup >= 32) {
                start = now;
                warmup = -1;
            }
            last = now;
            return null;
        }
        if (now <= last) return null;
        if (count == times.length) times = Arrays.copyOf(times, times.length * 2);
        times[count++] = now - last;
        last = now;
        if (last - start < 5 * SECOND || count < 45) return null;
        long total = last - start, firstHalf = 0;
        for (int i = 0; i < count / 2; i++) firstHalf += times[i];
        double fraction = (double)firstHalf / total;
        Arrays.sort(times, 0, count);
        int worst = (count + 99) / 100;
        long tail = 0;
        for (int i = count - worst; i < count; i++) tail += times[i];
        return new Score(count * (double)SECOND / total, worst * (double)SECOND / tail, count,
                Math.abs(fraction - (double)(count / 2) / count) > 0.035);
    }

    // Input order follows the menu. Prefer the least aggressive scale that
    // meets the player's goal. Never suggest a preset that loses average FPS.
    public static int recommend(Score[] scores, int goal) {
        for (int i : new int[]{2, 1, 3}) {
            if (scores[i].gain(scores[0]) + 1e-6 >= goal) return i;
        }
        return 0;
    }
}
