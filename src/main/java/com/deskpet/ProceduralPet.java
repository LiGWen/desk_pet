package com.deskpet;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 内置默认桌宠：一只糯米团子猫，完全用 Java2D 绘制，不依赖任何外部图片。
 * 颜色与配饰来自 {@link PetSkin}；当 assets/pet 下没有任何图片素材时使用。
 */
public final class ProceduralPet {

    public static final int SIZE = 128;

    private enum Eyes { OPEN, CLOSED, HAPPY, WIDE }

    private static final class Pose {
        double sx = 1, sy = 1, bob = 0, tilt = 0, tail = 0;
        Eyes eyes = Eyes.OPEN;
        int step = -1; // -1 无抬脚, 0 左脚抬起, 1 右脚抬起（走路用）
        int tap = -1;  // -1 不拍键盘, 0 左爪按下, 1 右爪按下（打字用）
    }

    private ProceduralPet() {
    }

    public static Map<PetState, List<Frame>> generate() {
        return generate(PetSkin.CREAM);
    }

    public static Map<PetState, List<Frame>> generate(PetSkin skin) {
        Map<PetState, List<Frame>> map = new EnumMap<PetState, List<Frame>>(PetState.class);

        // idle：呼吸 + 眨眼
        List<Frame> idle = new ArrayList<Frame>();
        idle.add(frame(skin, new Pose(), 560));
        idle.add(frame(skin, breath(1.015, 0.978, 3), 320));
        idle.add(frame(skin, blink(1.0, 1.0, 0), 130));
        idle.add(frame(skin, breath(1.015, 0.978, -3), 260));
        map.put(PetState.IDLE, idle);

        // walk：四帧小跑
        List<Frame> walk = new ArrayList<Frame>();
        Pose w0 = new Pose();
        w0.tilt = -2.2; w0.bob = 2; w0.step = 0; w0.tail = -3; w0.sy = 0.985;
        Pose w1 = new Pose();
        Pose w2 = new Pose();
        w2.tilt = 2.2; w2.bob = 2; w2.step = 1; w2.tail = 3; w2.sy = 0.985;
        Pose w3 = new Pose();
        walk.add(frame(skin, w0, 110));
        walk.add(frame(skin, w1, 110));
        walk.add(frame(skin, w2, 110));
        walk.add(frame(skin, w3, 110));
        map.put(PetState.WALK, walk);

        // sleep：趴下打盹
        List<Frame> sleep = new ArrayList<Frame>();
        Pose s0 = new Pose();
        s0.sx = 1.06; s0.sy = 0.91; s0.eyes = Eyes.CLOSED;
        Pose s1 = new Pose();
        s1.sx = 1.085; s1.sy = 0.875; s1.eyes = Eyes.CLOSED; s1.tail = 2;
        sleep.add(frame(skin, s0, 950));
        sleep.add(frame(skin, s1, 950));
        map.put(PetState.SLEEP, sleep);

        // drag：被拎起来左右晃
        List<Frame> drag = new ArrayList<Frame>();
        Pose d0 = new Pose();
        d0.sx = 0.93; d0.sy = 1.085; d0.eyes = Eyes.WIDE; d0.tilt = -4; d0.tail = -4;
        Pose d1 = new Pose();
        d1.sx = 0.93; d1.sy = 1.085; d1.eyes = Eyes.WIDE; d1.tilt = 4; d1.tail = 4;
        drag.add(frame(skin, d0, 240));
        drag.add(frame(skin, d1, 240));
        map.put(PetState.DRAG, drag);

        // fall：下落时拉长
        List<Frame> fall = new ArrayList<Frame>();
        Pose f0 = new Pose();
        f0.sx = 0.91; f0.sy = 1.10; f0.eyes = Eyes.WIDE;
        fall.add(frame(skin, f0, 200));
        map.put(PetState.FALL, fall);

        // react：被戳后 Q 弹一下（总时长 340ms，与控制器一致）
        List<Frame> click = new ArrayList<Frame>();
        Pose c0 = new Pose();
        c0.sx = 1.16; c0.sy = 0.83; c0.eyes = Eyes.HAPPY; c0.tail = 4;
        Pose c1 = new Pose();
        c1.sx = 0.95; c1.sy = 1.07; c1.eyes = Eyes.HAPPY; c1.bob = 2; c1.tail = -2;
        Pose c2 = new Pose();
        c2.sx = 1.02; c2.sy = 0.99; c2.eyes = Eyes.HAPPY;
        Pose c3 = new Pose();
        click.add(frame(skin, c0, 85));
        click.add(frame(skin, c1, 85));
        click.add(frame(skin, c2, 100));
        click.add(frame(skin, c3, 70));
        map.put(PetState.REACT, click);

        // type：打字拍爪，两帧分别对应左爪 / 右爪落下，由主循环按按键交替切换
        List<Frame> type = new ArrayList<Frame>();
        Pose t0 = new Pose();
        t0.sx = 1.035; t0.sy = 0.972; t0.tilt = -1.8; t0.bob = 2; t0.tail = 4;
        t0.eyes = Eyes.HAPPY; t0.tap = 0;
        Pose t1 = new Pose();
        t1.sx = 1.035; t1.sy = 0.972; t1.tilt = 1.8; t1.bob = 2; t1.tail = -4;
        t1.eyes = Eyes.HAPPY; t1.tap = 1;
        type.add(frame(skin, t0, 300));
        type.add(frame(skin, t1, 300));
        map.put(PetState.TYPE, type);

        return map;
    }

    /** 生成一张正脸待机预览图（用于图鉴卡片）。 */
    public static BufferedImage preview(PetSkin skin, int size) {
        Pose p = new Pose();
        p.tail = 1;
        BufferedImage full = render(skin, p);
        if (size <= 0 || size == SIZE) return full;
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.drawImage(full, 0, 0, size, size, null);
        g.dispose();
        return out;
    }

    private static Pose breath(double sx, double sy, double tail) {
        Pose p = new Pose();
        p.sx = sx;
        p.sy = sy;
        p.tail = tail;
        return p;
    }

    private static Pose blink(double sx, double sy, double tail) {
        Pose p = breath(sx, sy, tail);
        p.eyes = Eyes.CLOSED;
        return p;
    }

    private static Frame frame(PetSkin skin, Pose p, int delay) {
        return new Frame(render(skin, p), delay, 0, 0);
    }

    private static BufferedImage render(PetSkin skin, Pose p) {
        BufferedImage img = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        drawCat(g, p, skin);
        g.dispose();
        return img;
    }

    private static void drawCat(Graphics2D g, Pose p, PetSkin skin) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        Color bodyTop = new Color(skin.bodyTop);
        Color bodyMid = new Color(skin.bodyMid);
        Color bodyBottom = new Color(skin.bodyBottom);
        Color earOut = new Color(skin.earOut);
        Color earIn = new Color(skin.earIn);
        Color paw = new Color(skin.paw);
        Color tailColor = new Color(skin.tail);
        Color face = new Color(skin.face);
        Color blush = withAlpha(new Color(skin.blush), 110);
        Color whisker = withAlpha(new Color(skin.whisker), 160);

        // 地面阴影（半透明，低于形状阈值，不参与点击区域）
        g.setColor(new Color(0, 0, 0, p.tap >= 0 ? 22 : 32));
        g.fill(new Ellipse2D.Double(64 - 30, 121 - 5, 60, 10));

        AffineTransform saved = g.getTransform();
        g.translate(0, -p.bob);
        g.translate(64, 118);
        g.rotate(Math.toRadians(p.tilt));
        g.scale(p.sx, p.sy);
        g.translate(-64, -118);

        // 尾巴
        g.setColor(tailColor);
        g.setStroke(new BasicStroke(9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        Path2D tail = new Path2D.Double();
        tail.moveTo(93, 108);
        tail.quadTo(121, 110, 117 + p.tail, 88 - Math.abs(p.tail) * 0.4);
        g.draw(tail);

        // 耳朵（外耳 + 内耳），画在身体后面
        g.setColor(earOut);
        g.setStroke(new BasicStroke(7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        Path2D earL = new Path2D.Double();
        earL.moveTo(35, 63); earL.lineTo(25, 24); earL.lineTo(58, 44); earL.closePath();
        Path2D earR = new Path2D.Double();
        earR.moveTo(93, 63); earR.lineTo(103, 24); earR.lineTo(70, 44); earR.closePath();
        g.fill(earL); g.draw(earL);
        g.fill(earR); g.draw(earR);

        g.setColor(earIn);
        Path2D inL = new Path2D.Double();
        inL.moveTo(37, 55); inL.lineTo(30, 32); inL.lineTo(51, 43); inL.closePath();
        Path2D inR = new Path2D.Double();
        inR.moveTo(91, 55); inR.lineTo(98, 32); inR.lineTo(77, 43); inR.closePath();
        g.fill(inL);
        g.fill(inR);

        // 身体：奶油到主色的渐变团子
        LinearGradientPaint bodyPaint = new LinearGradientPaint(
                64f, 44f, 64f, 122f,
                new float[]{0f, 0.55f, 1f},
                new Color[]{bodyTop, bodyMid, bodyBottom});
        g.setPaint(bodyPaint);
        g.fill(new Ellipse2D.Double(26, 46, 76, 72));

        // 小脚（打字时由键盘和前爪代替）
        g.setColor(paw);
        if (p.tap < 0) {
            if (p.step == 0) {
                g.fill(new Ellipse2D.Double(47 - 10, 112 - 6, 20, 12));
                g.fill(new Ellipse2D.Double(81 - 11, 118 - 6.5, 22, 13));
            } else if (p.step == 1) {
                g.fill(new Ellipse2D.Double(47 - 11, 118 - 6.5, 22, 13));
                g.fill(new Ellipse2D.Double(81 - 10, 112 - 6, 20, 12));
            } else {
                g.fill(new Ellipse2D.Double(47 - 11, 118 - 6.5, 22, 13));
                g.fill(new Ellipse2D.Double(81 - 11, 118 - 6.5, 22, 13));
            }
        }

        // 腮红
        g.setColor(blush);
        g.fill(new Ellipse2D.Double(31, 90, 15, 9));
        g.fill(new Ellipse2D.Double(82, 90, 15, 9));

        // 眼睛
        drawEye(g, 49, 82, p.eyes, face);
        drawEye(g, 79, 82, p.eyes, face);

        // 鼻子
        g.setColor(new Color(0xE8, 0x82, 0x7A));
        g.fill(new Ellipse2D.Double(64 - 2.4, 86.4, 4.8, 3.8));

        // 嘴巴 ω
        g.setColor(face);
        g.setStroke(new BasicStroke(1.9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        Path2D mouth = new Path2D.Double();
        mouth.moveTo(64, 90.2);
        mouth.quadTo(62.5, 94.8, 57.6, 92.6);
        mouth.moveTo(64, 90.2);
        mouth.quadTo(65.5, 94.8, 70.4, 92.6);
        g.draw(mouth);

        // 胡须
        g.setColor(whisker);
        g.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(40, 88, 25, 85));
        g.draw(new Line2D.Double(40, 92.5, 26, 94.5));
        g.draw(new Line2D.Double(88, 88, 103, 85));
        g.draw(new Line2D.Double(88, 92.5, 102, 94.5));

        // 配饰
        drawAccessory(g, skin);

        g.setTransform(saved);

        // 键盘与前爪不跟随身体倾斜，保持稳定，像趴在键盘上敲字
        if (p.tap >= 0) {
            drawKeyboardAndPaws(g, p.tap, skin);
        }
    }

    private static Color withAlpha(Color c, int alpha) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), alpha);
    }

    private static void drawAccessory(Graphics2D g, PetSkin skin) {
        switch (skin.accessory) {
            case LEAF: {
                g.setColor(new Color(0x3E, 0x9B, 0x6B));
                g.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(new Line2D.Double(64, 50, 64, 36));
                drawLeaf(g, 64, 36, -148, 15, 8, new Color(0x56, 0xC5, 0x96));
                drawLeaf(g, 64, 36, -32, 15, 8, new Color(0x7A, 0xDD, 0xB3));
                break;
            }
            case BOW: {
                double cx = 94, cy = 54;
                Path2D left = new Path2D.Double();
                left.moveTo(cx, cy);
                left.lineTo(cx - 12, cy - 8);
                left.lineTo(cx - 12, cy + 8);
                left.closePath();
                Path2D right = new Path2D.Double();
                right.moveTo(cx, cy);
                right.lineTo(cx + 12, cy - 8);
                right.lineTo(cx + 12, cy + 8);
                right.closePath();
                g.setColor(new Color(0xFF, 0x6F, 0x91));
                g.fill(left);
                g.fill(right);
                g.setColor(new Color(0xE2, 0x4E, 0x73));
                g.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(left);
                g.draw(right);
                g.setColor(new Color(0xFF, 0x9D, 0xB2));
                g.fill(new Ellipse2D.Double(cx - 4, cy - 4, 8, 8));
                g.setColor(new Color(0xFF, 0xF1, 0xF4));
                g.fill(new Ellipse2D.Double(cx - 2, cy - 2.2, 2.4, 2.4));
                break;
            }
            case GLASSES: {
                g.setColor(new Color(0xF2, 0xC1, 0x4E));
                g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(new Ellipse2D.Double(49 - 9.5, 82 - 9.5, 19, 19));
                g.draw(new Ellipse2D.Double(79 - 9.5, 82 - 9.5, 19, 19));
                Path2D bridge = new Path2D.Double();
                bridge.moveTo(58.5, 81.2);
                bridge.quadTo(64, 77.5, 69.5, 81.2);
                g.draw(bridge);
                g.draw(new Line2D.Double(39.8, 79.5, 32.5, 75.5));
                g.draw(new Line2D.Double(88.2, 79.5, 95.5, 75.5));
                // 镜片高光
                g.setColor(new Color(255, 255, 255, 90));
                g.fill(new Ellipse2D.Double(43, 76, 5, 3));
                g.fill(new Ellipse2D.Double(73, 76, 5, 3));
                break;
            }
            case STAR: {
                drawStar(g, 37, 52, 7.5, 3.4, new Color(0xFF, 0xD5, 0x4F), new Color(0xF0, 0xA9, 0x3B));
                drawStar(g, 107, 40, 4.2, 1.9, new Color(0xFF, 0xE0, 0x82), new Color(0xF0, 0xA9, 0x3B));
                drawStar(g, 20, 47, 3.2, 1.4, new Color(0xFF, 0xE0, 0x82), null);
                drawStar(g, 99, 66, 3.0, 1.3, new Color(0xFF, 0xF3, 0xC4), null);
                break;
            }
            case BELL: {
                g.setColor(new Color(0xD9, 0x4F, 0x45));
                g.setStroke(new BasicStroke(5.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                Path2D collar = new Path2D.Double();
                collar.moveTo(38, 99);
                collar.quadTo(64, 110, 90, 99);
                g.draw(collar);
                g.setColor(new Color(0xFF, 0xD5, 0x4F));
                g.fill(new Ellipse2D.Double(64 - 6.5, 105 - 6.5, 13, 13));
                g.setColor(new Color(0xC9, 0x8A, 0x1C));
                g.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(new Ellipse2D.Double(64 - 6.5, 105 - 6.5, 13, 13));
                g.draw(new Line2D.Double(64, 106, 64, 110.5));
                g.fill(new Ellipse2D.Double(62.6, 109, 2.8, 2.8));
                g.setColor(new Color(255, 255, 255, 150));
                g.fill(new Ellipse2D.Double(59.5, 101.2, 3, 2.2));
                break;
            }
            case NONE:
            default:
                break;
        }
    }

    private static void drawLeaf(Graphics2D g, double x, double y, double angleDeg, double w, double h, Color fill) {
        AffineTransform old = g.getTransform();
        g.translate(x, y);
        g.rotate(Math.toRadians(angleDeg));
        g.setColor(fill);
        g.fill(new Ellipse2D.Double(0, -h / 2.0, w, h));
        g.setColor(new Color(255, 255, 255, 70));
        g.setStroke(new BasicStroke(1.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(3.5, 0, w - 4, 0));
        g.setTransform(old);
    }

    private static void drawStar(Graphics2D g, double cx, double cy, double outer, double inner, Color fill, Color stroke) {
        Path2D star = new Path2D.Double();
        for (int i = 0; i < 10; i++) {
            double r = (i % 2 == 0) ? outer : inner;
            double a = -Math.PI / 2 + i * Math.PI / 5.0;
            double x = cx + Math.cos(a) * r;
            double y = cy + Math.sin(a) * r;
            if (i == 0) star.moveTo(x, y);
            else star.lineTo(x, y);
        }
        star.closePath();
        g.setColor(fill);
        g.fill(star);
        if (stroke != null) {
            g.setColor(stroke);
            g.setStroke(new BasicStroke(1.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(star);
        }
    }

    private static void drawKeyboardAndPaws(Graphics2D g, int tap, PetSkin skin) {
        // 小键盘
        RoundRectangle2D kb = new RoundRectangle2D.Double(16, 111, 96, 14.5, 6, 6);
        g.setColor(new Color(0xFF, 0xFD, 0xF8, 252));
        g.fill(kb);
        g.setColor(new Color(0xD8, 0xC6, 0xB6));
        g.setStroke(new BasicStroke(1.2f));
        g.draw(kb);

        int cols = 9;
        double keyW = 8.2, keyH = 3.4, gap = 1.6;
        double startX = 21.2, row1Y = 113.6, row2Y = 118.4;
        int pressedCol = tap == 0 ? 3 : 5;
        for (int row = 0; row < 2; row++) {
            for (int c = 0; c < cols; c++) {
                boolean pressed = row == 1 && c == pressedCol;
                g.setColor(pressed ? new Color(0xFF, 0xB3, 0x5C) : new Color(0xF1, 0xE3, 0xD5));
                double ky = row == 0 ? row1Y : row2Y;
                g.fill(new RoundRectangle2D.Double(startX + c * (keyW + gap), ky, keyW, keyH, 1.6, 1.6));
            }
        }

        // 两只前爪：未按下的抬起，按下的落在键帽上
        double leftY = tap == 0 ? 102.5 : 95.5;
        double rightY = tap == 1 ? 102.5 : 95.5;
        drawPaw(g, 49, leftY, tap == 0, skin);
        drawPaw(g, 79, rightY, tap == 1, skin);
    }

    private static void drawPaw(Graphics2D g, double cx, double topY, boolean pressed, PetSkin skin) {
        Color paw = new Color(skin.paw);
        Color earIn = new Color(skin.earIn);
        Ellipse2D pawShape = new Ellipse2D.Double(cx - 12, topY, 24, 16.5);
        g.setColor(new Color(0xFF, 0xF9, 0xF0));
        g.fill(pawShape);
        g.setColor(withAlpha(paw, 235));
        g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(pawShape);

        // 肉垫
        g.setColor(withAlpha(earIn, 190));
        g.fill(new Ellipse2D.Double(cx - 4.6, topY + 8.2, 9.2, 5.6));
        g.fill(new Ellipse2D.Double(cx - 7.6, topY + 5.2, 3.6, 3.4));
        g.fill(new Ellipse2D.Double(cx - 1.8, topY + 4.2, 3.6, 3.4));
        g.fill(new Ellipse2D.Double(cx + 4.0, topY + 5.2, 3.6, 3.4));

        if (pressed) {
            // 敲下去的小动效
            g.setColor(withAlpha(skin.accent, 200));
            g.setStroke(new BasicStroke(1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Line2D.Double(cx - 10, topY - 2, cx - 14, topY - 6.5));
            g.draw(new Line2D.Double(cx + 10, topY - 2, cx + 14, topY - 6.5));
            g.draw(new Line2D.Double(cx - 3, topY - 4, cx - 4.5, topY - 9));
            g.draw(new Line2D.Double(cx + 3, topY - 4, cx + 4.5, topY - 9));
        }
    }

    private static void drawEye(Graphics2D g, double cx, double cy, Eyes eyes, Color face) {
        switch (eyes) {
            case OPEN: {
                g.setColor(face);
                g.fill(new Ellipse2D.Double(cx - 5, cy - 6.5, 10, 13));
                g.setColor(Color.WHITE);
                g.fill(new Ellipse2D.Double(cx - 3.4, cy - 4.4, 4.2, 4.2));
                g.fill(new Ellipse2D.Double(cx + 1.2, cy + 1.4, 1.8, 1.8));
                break;
            }
            case CLOSED: {
                g.setColor(face);
                g.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                Path2D p = new Path2D.Double();
                p.moveTo(cx - 6, cy + 1);
                p.quadTo(cx, cy + 5.5, cx + 6, cy + 1);
                g.draw(p);
                break;
            }
            case HAPPY: {
                g.setColor(face);
                g.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                Path2D p = new Path2D.Double();
                p.moveTo(cx - 6, cy + 2.5);
                p.quadTo(cx, cy - 6.5, cx + 6, cy + 2.5);
                g.draw(p);
                break;
            }
            case WIDE: {
                g.setColor(Color.WHITE);
                g.fill(new Ellipse2D.Double(cx - 6.5, cy - 8, 13, 15));
                g.setColor(face);
                g.setStroke(new BasicStroke(1.6f));
                g.draw(new Ellipse2D.Double(cx - 6.5, cy - 8, 13, 15));
                g.fill(new Ellipse2D.Double(cx - 2.7, cy - 1.5, 5.4, 5.4));
                break;
            }
            default:
                break;
        }
    }
}
