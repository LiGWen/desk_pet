package com.deskpet;

import java.util.List;

/** 一组帧动画。 */
public final class Sprite {

    public final String name;
    public final List<Frame> frames;
    public final boolean loopDefault;

    public Sprite(String name, List<Frame> frames, boolean loopDefault) {
        this.name = name;
        this.frames = frames;
        this.loopDefault = loopDefault;
    }

    public long totalDuration() {
        long total = 0;
        for (Frame f : frames) total += Math.max(1, f.delayMs);
        return total;
    }

    /**
     * 根据播放时间取帧下标。
     *
     * @param elapsedMs 从进入当前状态开始经过的毫秒数
     * @param loop      true 循环播放；false 播完停在最后一帧（用于点击 / 下落等一次性动画）
     */
    public int indexAt(long elapsedMs, boolean loop) {
        int n = frames.size();
        if (n <= 1) return 0;
        long total = 0;
        for (Frame f : frames) total += Math.max(1, f.delayMs);
        long t = Math.max(0, elapsedMs);
        if (loop) {
            t = t % total;
        } else if (t >= total) {
            return n - 1;
        }
        long acc = 0;
        for (int i = 0; i < n; i++) {
            acc += Math.max(1, frames.get(i).delayMs);
            if (t < acc) return i;
        }
        return n - 1;
    }
}
