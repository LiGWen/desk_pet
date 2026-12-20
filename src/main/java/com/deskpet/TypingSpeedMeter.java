package com.deskpet;

/**
 * 打字速度计：用最近 2~4 秒的滑动窗口估算键/分（KPM），并映射到五个手速档位。
 *
 * <pre>
 * 档 1 悠闲    &lt; 80 键/分
 * 档 2 轻快    80 ~ 159
 * 档 3 起飞    160 ~ 239
 * 档 4 疾风    240 ~ 319
 * 档 5 超神    ≥ 320
 * </pre>
 *
 * <p>升档 / 降档带 400ms 冷却与回差（降档阈值比升档低约 15%），避免在临界速度反复闪烁。
 * 只保存最近按键的时间戳，不记录任何按键内容。</p>
 */
final class TypingSpeedMeter {

    static final int TIERS = 5;
    static final String[] LABELS = {"悠闲", "轻快", "起飞", "疾风", "超神"};
    /** 各档代表色（HUD 手速条和光环使用）。 */
    static final int[] TIER_COLORS = {0x7D8B99, 0x3BA7F2, 0x2BB89A, 0xFF8A3D, 0xE23D6D};
    /** UP[t] 表示从档 t 升到 t+1 所需的 KPM（t=1..4）。 */
    static final int[] UP_KPM = {0, 80, 160, 240, 320};
    /** EXIT[t] 表示留在档 t 所需的最低 KPM（t=2..5）。 */
    static final int[] EXIT_KPM = {0, 0, 62, 128, 198, 272};

    private static final int CAP = 512;
    private static final long WINDOW_NANOS = 4_000_000_000L;
    private static final long MIN_SPAN_NANOS = 2_000_000_000L;
    private static final long COOLDOWN_NANOS = 400_000_000L;
    private static final long IDLE_RESET_NANOS = 5_000_000_000L;

    private final long[] stamps = new long[CAP];
    private int head;   // 下一个写入位置
    private int size;
    private int tier = 1;
    private long lastChangeNanos;
    private long lastKeyNanos;
    private double kpm;

    void reset() {
        head = 0;
        size = 0;
        tier = 1;
        kpm = 0;
        lastChangeNanos = 0;
        lastKeyNanos = 0;
    }

    /** 记录一次有效按键（非修饰键）。 */
    void onKey(long nanoTime) {
        if (size > 0 && nanoTime < lastKeyNanos) nanoTime = lastKeyNanos;
        stamps[head] = nanoTime;
        head = (head + 1) % CAP;
        if (size < CAP) size++;
        lastKeyNanos = nanoTime;
        recompute(nanoTime);
        maybeChangeTier(nanoTime);
    }

    /** 空闲推进：定时调用，让速度和档位随停手自然回落。 */
    void update(long nanoTime) {
        if (size > 0 && nanoTime - lastKeyNanos > IDLE_RESET_NANOS) {
            // 停手超过 5 秒：直接回到 1 档，清空窗口
            size = 0;
            kpm = 0;
            if (tier != 1) {
                tier = 1;
                lastChangeNanos = nanoTime;
            }
            return;
        }
        recompute(nanoTime);
        maybeChangeTier(nanoTime);
    }

    private void recompute(long now) {
        // 丢掉滑出窗口的旧时间戳
        int removed = 0;
        while (removed < size) {
            long oldest = stamps[oldestIndex()];
            if (now - oldest <= WINDOW_NANOS) break;
            removedOne();
            removed++;
        }
        if (size == 0) {
            kpm = 0;
            return;
        }
        long oldest = stamps[oldestIndex()];
        long span = now - oldest;
        if (span < MIN_SPAN_NANOS) span = MIN_SPAN_NANOS;
        if (span > WINDOW_NANOS) span = WINDOW_NANOS;
        // 键/分 = 窗口内按键数 × 60 ÷ 实际跨度（秒）
        kpm = size * 60.0 / (span / 1_000_000_000.0);
    }

    private int oldestIndex() {
        int idx = head - size;
        if (idx < 0) idx += CAP;
        return idx;
    }

    private void removedOne() {
        size--;
    }

    private void maybeChangeTier(long now) {
        if (now - lastChangeNanos < COOLDOWN_NANOS) return;
        int old = tier;
        int t = tier;
        // 升档：可以一次连升多档（极快爆发时）
        while (t < TIERS && kpm >= UP_KPM[t]) t++;
        // 降档：带 15% 左右的回差，避免临界反复跳
        while (t > 1 && kpm < EXIT_KPM[t]) t--;
        if (t != old) {
            tier = t;
            lastChangeNanos = now;
        }
    }

    int tier() {
        return tier;
    }

    String label() {
        return LABELS[tier - 1];
    }

    int color() {
        return TIER_COLORS[tier - 1];
    }

    int kpm() {
        return (int) Math.round(kpm);
    }

    /** 当前档位内到下一档的进度 0~1；满档返回 1。 */
    double tierProgress() {
        if (tier >= TIERS) return 1.0;
        return Math.max(0.0, Math.min(1.0, kpm / UP_KPM[tier]));
    }
}
