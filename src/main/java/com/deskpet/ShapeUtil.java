package com.deskpet;

import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.image.BufferedImage;

/** 根据图片 alpha 通道生成窗口形状（不透明像素才接收鼠标、才显示）。 */
public final class ShapeUtil {

    /** alpha 大于等于该值的像素视为“实体”，参与窗口形状。 */
    public static final int ALPHA_THRESHOLD = 128;

    private ShapeUtil() {
    }

    public static Area fromAlpha(BufferedImage img, int dx, int dy, int threshold) {
        int w = img.getWidth();
        int h = img.getHeight();
        int[] row = new int[w];
        Area area = new Area();
        for (int y = 0; y < h; y++) {
            img.getRGB(0, y, w, 1, row, 0, w);
            int runStart = -1;
            for (int x = 0; x <= w; x++) {
                boolean solid = x < w && ((row[x] >>> 24) >= threshold);
                if (solid) {
                    if (runStart < 0) runStart = x;
                } else if (runStart >= 0) {
                    area.add(new Area(new Rectangle(dx + runStart, dy + y, x - runStart, 1)));
                    runStart = -1;
                }
            }
        }
        return area;
    }

    /** 以画布中线水平镜像。 */
    public static Shape mirrored(Shape s, int canvasW) {
        AffineTransform at = AffineTransform.getTranslateInstance(canvasW, 0);
        at.scale(-1, 1);
        return at.createTransformedShape(s);
    }
}
