package com.deskpet;

import java.awt.Shape;
import java.awt.image.BufferedImage;

/** 一帧精灵图（已按 scale 缩放），带帧时长以及在画布中的摆放位置。 */
public final class Frame {

    public final BufferedImage image;
    public final int delayMs;
    /** 帧左下角在统一画布中的位置（由 SpriteSet 统一排版）。 */
    int dx;
    int dy;
    private Shape shape;

    public Frame(BufferedImage image, int delayMs, int dx, int dy) {
        this.image = image;
        this.delayMs = Math.max(15, delayMs);
        this.dx = dx;
        this.dy = dy;
    }

    void layout(int dx, int dy) {
        this.dx = dx;
        this.dy = dy;
    }

    /** 该帧在画布坐标系下的可点击形状（懒加载并缓存）。 */
    public Shape shape() {
        if (shape == null) {
            shape = ShapeUtil.fromAlpha(image, dx, dy, ShapeUtil.ALPHA_THRESHOLD);
        }
        return shape;
    }
}
