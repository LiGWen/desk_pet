package com.deskpet;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

/** 下班时间的解析、倒计时与“刚刚到点”判断。配置为空或格式不对时全部安全退化。 */
public final class OffWorkClock {

    private OffWorkClock() {
    }

    /** 解析 "HH:mm" 为当天分钟数；无效返回 -1。 */
    public static int parseMinutes(String hhmm) {
        if (hhmm == null) return -1;
        String s = hhmm.trim().replace('：', ':');
        if (s.isEmpty()) return -1;
        int sep = s.indexOf(':');
        if (sep <= 0 || sep >= s.length() - 1) return -1;
        try {
            int h = Integer.parseInt(s.substring(0, sep).trim());
            int m = Integer.parseInt(s.substring(sep + 1).trim());
            if (h < 0 || h > 23 || m < 0 || m > 59) return -1;
            return h * 60 + m;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static int minutesOfDay(long epochMs) {
        LocalTime t = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalTime();
        return t.getHour() * 60 + t.getMinute();
    }

    /** 图鉴里的“距下班”展示文本：HH:mm / 即将下班 / 已下班 / --:--。 */
    public static String countdownText(String hhmm, long nowMs) {
        int off = parseMinutes(hhmm);
        if (off < 0) return "--:--";
        int now = minutesOfDay(nowMs);
        if (now >= off) return "已下班";
        int diff = off - now;
        if (diff == 0) return "即将下班";
        return String.format(java.util.Locale.ROOT, "%02d:%02d", diff / 60, diff % 60);
    }

    /**
     * 运行期间是否刚刚跨过下班时间（只在同一天、启动时还没到点、现在到点或过点时返回 true）。
     */
    public static boolean justCrossed(String hhmm, long startedAtMs, long nowMs) {
        int off = parseMinutes(hhmm);
        if (off < 0) return false;
        LocalDate startDay = Instant.ofEpochMilli(startedAtMs).atZone(ZoneId.systemDefault()).toLocalDate();
        LocalDate nowDay = Instant.ofEpochMilli(nowMs).atZone(ZoneId.systemDefault()).toLocalDate();
        if (!startDay.equals(nowDay)) return false;
        int start = minutesOfDay(startedAtMs);
        int now = minutesOfDay(nowMs);
        return start < off && now >= off;
    }
}
