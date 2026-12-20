package com.deskpet;

import org.w3c.dom.Node;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageOutputStream;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * 导出 12 款 3D 团子的可爱动图（GIF），可用于展示、聊天表情包或文档配图。
 * 用法：java -cp dist/desk-pet.jar com.deskpet.GifExporter [输出目录=dist/gifs]
 */
public class GifExporter {

    private static final int SIZE = 240;
    private static final int FRAMES = 24;
    private static final int DELAY_CS = 7; // 70ms/帧 ≈ 14fps

    public static void main(String[] args) throws Exception {
        File outDir = new File(args.length > 0 ? args[0] : "dist/gifs");
        if (!outDir.exists() && !outDir.mkdirs()) {
            throw new IllegalStateException("无法创建输出目录: " + outDir);
        }
        PetSkin[] skins = PetSkin.values();
        for (PetSkin skin : skins) {
            File f = new File(outDir, skin.slug() + ".gif");
            List<BufferedImage> frames = renderFrames(skin);
            writeGif(f, frames, DELAY_CS);
            System.out.println("gif: " + f.getPath() + " (" + f.length() / 1024 + " KB)");
        }
        System.out.println("done: " + skins.length + " gifs -> " + outDir.getAbsolutePath());
    }

    // ---------------- 逐帧绘制 ----------------

    private static List<BufferedImage> renderFrames(PetSkin skin) {
        List<BufferedImage> frames = new ArrayList<BufferedImage>(FRAMES);
        for (int i = 0; i < FRAMES; i++) {
            double ang = (i / (double) FRAMES) * Math.PI * 2.0;
            float yaw = (float) (13.0 * Math.sin(ang));
            float pitch = (float) (5.0 + 2.2 * Math.sin(ang * 2.0));
            float bob = (float) (-4.5 * Math.sin(ang));
            int eyes;
            if (i == 11 || i == 12) {
                eyes = Pet3DModel.EYES_OPEN;      // 眨一下眼
            } else if (i == 13 || i == 14) {
                eyes = Pet3DModel.EYES_STAR;      // 眼睛冒星星
            } else {
                eyes = Pet3DModel.EYES_HAPPY;
            }
            BufferedImage pet = Pet3DView.gifFrame(skin, SIZE - 28, yaw, pitch, eyes, i * 90L);

            BufferedImage frame = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = frame.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            drawBackground(g, skin, i);
            drawSparkles(g, skin, i);
            g.drawImage(pet, 14, 16 + Math.round(bob), null);
            g.dispose();
            frames.add(frame);
        }
        return frames;
    }

    private static void drawBackground(Graphics2D g, PetSkin skin, int frame) {
        Color a = skin.accent;
        Color top = mix(new Color(255, 252, 246), a, 0.16f);
        Color bottom = mix(new Color(255, 244, 230), a, 0.38f);
        g.setPaint(new GradientPaint(0, 0, top, 0, SIZE, bottom));
        g.fillRect(0, 0, SIZE, SIZE);

        // 柔光
        g.setPaint(new RadialGradientPaint(SIZE * 0.30f, SIZE * 0.24f, SIZE * 0.55f,
                new float[]{0f, 1f}, new Color[]{new Color(255, 255, 255, 150), new Color(255, 255, 255, 0)}));
        g.fillRect(0, 0, SIZE, SIZE);

        // 装饰圆点
        g.setColor(withAlpha(a, 34));
        g.fill(new Ellipse2D.Float(-28, 138, 108, 108));
        g.setColor(withAlpha(a, 26));
        g.fill(new Ellipse2D.Float(172, -34, 104, 104));
        g.setColor(new Color(255, 255, 255, 90));
        g.fill(new Ellipse2D.Float(196, 186, 24, 24));
        g.fill(new Ellipse2D.Float(26, 30, 14, 14));

        // 地面椭圆阴影
        g.setColor(new Color(90, 60, 30, 36));
        g.fill(new Ellipse2D.Float(70, 192, 100, 20));

        // 内描边
        g.setColor(new Color(255, 255, 255, 120));
        g.setStroke(new BasicStroke(3f));
        g.draw(new RoundRectangle2D.Float(5, 5, SIZE - 10, SIZE - 10, 46, 46));
    }

    /** 环绕团子漂浮的小星星 / 爱心 / 音符。 */
    private static void drawSparkles(Graphics2D g, PetSkin skin, int frame) {
        double t = frame / (double) FRAMES;
        Color[] cols = {skin.accent, new Color(255, 138, 162), new Color(255, 196, 84), new Color(96, 170, 255)};
        for (int k = 0; k < 4; k++) {
            double phase = (t + k * 0.27) % 1.0;
            double x = 36 + k * 54 + Math.sin((t + k * 0.31) * Math.PI * 2.0) * 12.0;
            double y = 176 - phase * 150.0;
            double fade = Math.sin(phase * Math.PI);
            float alpha = (float) (0.25 + 0.75 * fade);
            int r = 7 + (k % 2) * 2;
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0.05f, alpha)));
            Color c = cols[k % cols.length];
            double cx = x, cy = y, rot = (t + k * 0.2) * Math.PI * 0.8;
            if (k % 3 == 0) {
                drawStar(g2, cx, cy, r + 3, r * 0.52, rot, c);
            } else if (k % 3 == 1) {
                drawHeart(g2, cx, cy, r * 0.95, rot * 0.25, new Color(255, 110, 150));
            } else {
                drawNote(g2, cx, cy, r * 0.8, rot * 0.35, c.darker());
            }
            g2.dispose();
        }
    }

    private static void drawStar(Graphics2D g, double cx, double cy, double outer, double inner, double rot, Color c) {
        Path2D.Double p = new Path2D.Double();
        for (int i = 0; i < 10; i++) {
            double r = (i % 2 == 0) ? outer : inner;
            double a = rot + i * Math.PI / 5.0 - Math.PI / 2.0;
            double px = cx + Math.cos(a) * r, py = cy + Math.sin(a) * r;
            if (i == 0) p.moveTo(px, py); else p.lineTo(px, py);
        }
        p.closePath();
        g.setColor(c);
        g.fill(p);
    }

    private static void drawHeart(Graphics2D g, double cx, double cy, double r, double rot, Color c) {
        Path2D.Double p = new Path2D.Double();
        p.moveTo(0, 0.9 * r);
        p.curveTo(-1.5 * r, -0.2 * r, -0.55 * r, -1.35 * r, 0, -0.45 * r);
        p.curveTo(0.55 * r, -1.35 * r, 1.5 * r, -0.2 * r, 0, 0.9 * r);
        p.closePath();
        g.translate(cx, cy);
        g.rotate(rot);
        g.setColor(c);
        g.fill(p);
        g.setColor(new Color(255, 255, 255, 150));
        g.fill(new Ellipse2D.Double(-0.62 * r, -0.86 * r, 0.36 * r, 0.28 * r));
    }

    private static void drawNote(Graphics2D g, double cx, double cy, double r, double rot, Color c) {
        g.translate(cx, cy);
        g.rotate(rot);
        g.setColor(c);
        g.fill(new Ellipse2D.Double(-0.8 * r, 0.35 * r, 1.0 * r, 0.74 * r));
        g.setStroke(new BasicStroke((float) (0.26 * r), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new java.awt.geom.Line2D.Double(-0.32 * r, 0.5 * r, -0.32 * r, -0.95 * r));
        g.draw(new java.awt.geom.Line2D.Double(-0.32 * r, -0.95 * r, 0.62 * r, -0.62 * r));
        g.draw(new java.awt.geom.Line2D.Double(0.62 * r, -0.62 * r, 0.62 * r, 0.28 * r));
    }

    private static Color mix(Color a, Color b, float t) {
        return new Color(
                Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
                Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }

    private static Color withAlpha(Color c, int alpha) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), alpha);
    }

    // ---------------- GIF 编码 ----------------

    private static void writeGif(File f, List<BufferedImage> frames, int delayCs) throws Exception {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("gif").next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        ImageOutputStream ios = ImageIO.createImageOutputStream(f);
        try {
            writer.setOutput(ios);
            writer.prepareWriteSequence(null);
            for (int i = 0; i < frames.size(); i++) {
                BufferedImage img = frames.get(i);
                ImageTypeSpecifier type = ImageTypeSpecifier.createFromRenderedImage(img);
                IIOMetadata meta = writer.getDefaultImageMetadata(type, param);
                configureFrame(meta, delayCs, i == 0);
                writer.writeToSequence(new IIOImage(img, null, meta), param);
            }
            writer.endWriteSequence();
        } finally {
            writer.dispose();
            ios.close();
        }
    }

    private static void configureFrame(IIOMetadata meta, int delayCs, boolean first) throws Exception {
        String fmt = meta.getNativeMetadataFormatName();
        IIOMetadataNode root = (IIOMetadataNode) meta.getAsTree(fmt);

        IIOMetadataNode gce = child(root, "GraphicControlExtension");
        gce.setAttribute("disposalMethod", "none");
        gce.setAttribute("userInputFlag", "FALSE");
        gce.setAttribute("transparentColorFlag", "FALSE");
        gce.setAttribute("delayTime", String.valueOf(delayCs));
        gce.setAttribute("transparentColorIndex", "0");

        if (first) {
            // 第一帧图像元数据里写 NETSCAPE2.0 循环播放扩展（GIF 规范中它紧跟在第一帧前）
            IIOMetadataNode appExts = new IIOMetadataNode("ApplicationExtensions");
            IIOMetadataNode app = new IIOMetadataNode("ApplicationExtension");
            app.setAttribute("applicationID", "NETSCAPE");
            app.setAttribute("authenticationCode", "2.0");
            app.setUserObject(new byte[]{0x1, 0x0, 0x0}); // 无限循环
            appExts.appendChild(app);
            root.appendChild(appExts);
        }
        meta.setFromTree(fmt, root);
    }

    private static IIOMetadataNode child(IIOMetadataNode root, String name) {
        for (Node n = root.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n.getNodeName().equalsIgnoreCase(name)) return (IIOMetadataNode) n;
        }
        IIOMetadataNode node = new IIOMetadataNode(name);
        root.appendChild(node);
        return node;
    }
}
