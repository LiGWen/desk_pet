package com.deskpet;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.Properties;

/**
 * 打字成长记录：按键数、今日按键、经验、连击、等级与当前皮肤，并负责落盘。
 *
 * <p>只保存计数类数据（数字和皮肤编号），不保存任何输入内容。</p>
 */
public final class PetProgress {

    /** 升到 Lv.1 ~ Lv.12 所需的累计经验；与 12 款 {@link PetSkin} 一一对应。 */
    public static final int[] LEVEL_XP = {0, 60, 150, 280, 450, 650, 900, 1200, 1550, 1950, 2400, 2900};
    public static final int MAX_LEVEL = LEVEL_XP.length;
    /** 两次按键间隔不超过该值算连击。 */
    public static final long COMBO_WINDOW_NANOS = 1500L * 1000000L;
    /** 连击达到该值时进入“手速全开”，每键经验翻倍。 */
    public static final int FIRE_COMBO = 8;

    /** 一次按键带来的成长结果，供界面做升级 / 解锁提示。 */
    public static final class KeyResult {
        public final int xpGain;
        public final int combo;
        public final boolean onFire;
        public final int level;
        public final int levelBefore;
        /** 本次升级新解锁的皮肤下标；没有新解锁时为 -1。 */
        public final int newlyUnlockedSkin;

        KeyResult(int xpGain, int combo, boolean onFire, int level, int levelBefore, int newlyUnlockedSkin) {
            this.xpGain = xpGain;
            this.combo = combo;
            this.onFire = onFire;
            this.level = level;
            this.levelBefore = levelBefore;
            this.newlyUnlockedSkin = newlyUnlockedSkin;
        }
    }

    private final Path stateFile;
    private int totalKeys;
    private int todayKeys;
    private String day = "";
    private int xp;
    private int skinIndex;
    private boolean dirty;

    // 会话内的连击状态，不落盘
    private int combo;
    private long lastKeyNanos;

    public PetProgress(Path stateFile) {
        this.stateFile = stateFile;
        load();
        rolloverIfNeeded();
    }

    // ---------------- 按键与连击 ----------------

    /** 记录一次有效按键（非修饰键）。 */
    public KeyResult onKey(long nanoTime) {
        rolloverIfNeeded();
        if (lastKeyNanos != 0 && nanoTime >= lastKeyNanos
                && nanoTime - lastKeyNanos <= COMBO_WINDOW_NANOS) {
            combo++;
        } else {
            combo = 1;
        }
        lastKeyNanos = nanoTime;
        boolean fire = combo >= FIRE_COMBO;
        int gain = fire ? 2 : 1;
        int before = level();
        xp += gain;
        totalKeys++;
        todayKeys++;
        dirty = true;
        int after = level();
        int unlocked = -1;
        if (after > before) {
            int idx = Math.min(PetSkin.values().length - 1, after - 1);
            if (idx >= 0 && idx != before - 1) unlocked = idx;
        }
        return new KeyResult(gain, combo, fire, after, before, unlocked);
    }

    /**
     * 空闲检查：停手超过连击窗口就清空连击。
     *
     * @return 连击状态是否发生了变化
     */
    public boolean idleCheck(long nanoTime) {
        if (combo != 0 && nanoTime - lastKeyNanos > COMBO_WINDOW_NANOS) {
            combo = 0;
            return true;
        }
        return false;
    }

    /** 清空连击（例如暂停打字跟随或隐藏桌宠时）。 */
    public void resetCombo() {
        combo = 0;
        lastKeyNanos = 0;
    }

    // ---------------- 查询 ----------------

    public int totalKeys() {
        return totalKeys;
    }

    public int todayKeys() {
        rolloverIfNeeded();
        return todayKeys;
    }

    public int xp() {
        return xp;
    }

    public int combo() {
        return combo;
    }

    public boolean onFire() {
        return combo >= FIRE_COMBO;
    }

    public int level() {
        return levelForXp(xp);
    }

    public static int levelForXp(int value) {
        int lv = 1;
        for (int i = 0; i < LEVEL_XP.length; i++) {
            if (value >= LEVEL_XP[i]) lv = i + 1;
        }
        return lv;
    }

    public int unlockedCount() {
        return Math.min(PetSkin.values().length, level());
    }

    public boolean isUnlocked(PetSkin skin) {
        return skin != null && skin.unlockLevel <= level();
    }

    /** 当前等级内已获得的经验。 */
    public int xpIntoLevel() {
        return Math.max(0, xp - LEVEL_XP[level() - 1]);
    }

    /** 当前等级升到下一级所需的总经验；满级返回 0。 */
    public int xpSpanOfLevel() {
        int lv = level();
        if (lv >= MAX_LEVEL) return 0;
        return LEVEL_XP[lv] - LEVEL_XP[lv - 1];
    }

    /** 距离下一级还差多少经验；满级返回 0。 */
    public int xpRemaining() {
        int lv = level();
        if (lv >= MAX_LEVEL) return 0;
        return Math.max(0, LEVEL_XP[lv] - xp);
    }

    /** 当前等级进度 0~1；满级返回 1。 */
    public double levelProgress() {
        int lv = level();
        if (lv >= MAX_LEVEL) return 1.0;
        int span = LEVEL_XP[lv] - LEVEL_XP[lv - 1];
        if (span <= 0) return 1.0;
        double p = (double) (xp - LEVEL_XP[lv - 1]) / span;
        return Math.max(0.0, Math.min(1.0, p));
    }

    public PetSkin equippedSkin() {
        PetSkin s = PetSkin.byIndex(skinIndex);
        return isUnlocked(s) ? s : PetSkin.CREAM;
    }

    public void setEquippedSkin(PetSkin skin) {
        if (skin == null || !isUnlocked(skin)) return;
        if (skinIndex != skin.ordinal()) {
            skinIndex = skin.ordinal();
            dirty = true;
        }
    }

    // ---------------- 持久化 ----------------

    private void rolloverIfNeeded() {
        String today = LocalDate.now().toString();
        if (!today.equals(day)) {
            day = today;
            todayKeys = 0;
            dirty = true;
        }
    }

    private void load() {
        if (stateFile == null || !Files.isRegularFile(stateFile)) return;
        Properties p = new Properties();
        try (Reader r = new InputStreamReader(Files.newInputStream(stateFile), StandardCharsets.UTF_8)) {
            p.load(r);
        } catch (Exception ignore) {
            return;
        }
        totalKeys = Math.max(0, parseInt(p.getProperty("totalKeys"), 0));
        xp = Math.max(0, parseInt(p.getProperty("xp"), 0));
        todayKeys = Math.max(0, parseInt(p.getProperty("todayKeys"), 0));
        day = p.getProperty("day", "");
        int idx = parseInt(p.getProperty("skin"), 0);
        skinIndex = Math.max(0, Math.min(PetSkin.values().length - 1, idx));
        PetSkin saved = PetSkin.byIndex(skinIndex);
        if (!isUnlocked(saved)) skinIndex = 0;
    }

    private static int parseInt(String value, int def) {
        if (value == null) return def;
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /** 有改动时写盘；写盘失败不抛异常，下次继续尝试。 */
    public void saveIfDirty() {
        if (!dirty) return;
        save();
    }

    public void save() {
        if (stateFile == null) return;
        Properties p = new Properties();
        p.setProperty("totalKeys", String.valueOf(totalKeys));
        p.setProperty("todayKeys", String.valueOf(todayKeys));
        p.setProperty("day", day);
        p.setProperty("xp", String.valueOf(xp));
        p.setProperty("skin", String.valueOf(skinIndex));
        Path tmp = stateFile.resolveSibling(stateFile.getFileName().toString() + ".tmp");
        try {
            Path parent = stateFile.toAbsolutePath().getParent();
            if (parent != null) Files.createDirectories(parent);
            try (Writer w = new OutputStreamWriter(Files.newOutputStream(tmp), StandardCharsets.UTF_8)) {
                p.store(w, "desk-pet typing progress (counts only, no input content)");
            }
            try {
                Files.move(tmp, stateFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, stateFile, StandardCopyOption.REPLACE_EXISTING);
            }
            dirty = false;
        } catch (IOException ignore) {
        }
    }

    public Path stateFile() {
        return stateFile;
    }
}
