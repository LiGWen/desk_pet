package com.deskpet;

import javax.swing.JWindow;
import javax.swing.Timer;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/** 气泡提示窗：独立的透明小窗，跟随桌宠头顶显示，定时自动消失，点一下气泡可提前关闭。 */
public class BubbleWindow extends JWindow {

    private final PetConfig cfg;
    private final Rectangle workArea;
    private final Timer hideTimer;
    private final Font font = new Font("Microsoft YaHei", Font.PLAIN, 14);
    private final Rectangle lastPet = new Rectangle();

    private BufferedImage image;
    private int bubbleW;
    private int bubbleH;
    private final int tailH = 9;
    private int extraMillis;
    /** 气泡整体上移量：给桌宠头顶的输入法状态条让位。 */
    private int bottomLift;

    public BubbleWindow(PetConfig cfg, Rectangle workArea) {
        this.cfg = cfg;
        this.workArea = workArea;
        try {
            setBackground(new Color(0, 0, 0, 0));
        } catch (Exception ignore) {
        }
        setFocusableWindowState(false);
        setAutoRequestFocus(false);
        hideTimer = new Timer(Math.max(500, cfg.bubbleMillis), e -> hideNow());
        hideTimer.setRepeats(false);
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                hideNow();
            }
        });
    }

    /** 显示一句话；durationMs 后可加长（多行文字多停留一会儿）。 */
    public void showText(String text, int durationMs) {
        if (text == null || text.trim().isEmpty()) return;
        build(text);
        setSize(image.getWidth(), image.getHeight());
        try {
            setShape(buildShape());
        } catch (Exception ignore) {
        }
        if (!isVisible()) setVisible(true);
        hideTimer.setInitialDelay(Math.max(700, durationMs + extraMillis));
        hideTimer.restart();
        if (lastPet.width > 0) positionOnPet();
        repaint();
    }

    /** 每帧调用：记录桌宠位置并让气泡跟随（气泡不可见时只记录不移动）。 */
    public void followPet(int px, int py, int pw, int ph) {
        lastPet.setBounds(px, py, pw, ph);
        if (!isVisible() || image == null) return;
        positionOnPet();
    }

    /** 设置气泡底部相对桌宠头顶的上移像素（状态条可见时使用）。 */
    public void setBottomLift(int lift) {
        int v = Math.max(0, lift);
        if (this.bottomLift == v) return;
        this.bottomLift = v;
        if (isVisible() && lastPet.width > 0) positionOnPet();
    }

    private void positionOnPet() {
        int w = getWidth();
        int h = getHeight();
        int cx = lastPet.x + lastPet.width / 2;
        int nx = cx - w / 2;
        // 气泡尾巴尖搭在桌宠头顶略靠里一点（状态条可见时再整体上移）
        int ny = lastPet.y + 12 - h - bottomLift;
        nx = Math.max(workArea.x + 4, Math.min(nx, workArea.x + workArea.width - w - 4));
        ny = Math.max(workArea.y + 4, ny);
        if (nx != getX() || ny != getY()) setLocation(nx, ny);
    }

    public void hideNow() {
        hideTimer.stop();
        if (isVisible()) setVisible(false);
    }

    private Shape buildShape() {
        Area area = new Area(new RoundRectangle2D.Float(0, 0, bubbleW, bubbleH, 16, 16));
        double cx = bubbleW / 2.0;
        Path2D tail = new Path2D.Float();
        tail.moveTo(cx - 7, bubbleH - 1);
        tail.lineTo(cx + 7, bubbleH - 1);
        tail.lineTo(cx, bubbleH + tailH);
        tail.closePath();
        area.add(new Area(tail));
        return area;
    }

    private void build(String text) {
        BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D pg = probe.createGraphics();
        pg.setFont(font);
        FontMetrics fm = pg.getFontMetrics();
        int maxTextW = 210;

        // 按字符折行（中文没有空格，直接按宽度断）
        List<String> lines = new ArrayList<String>();
        for (String para : text.split("\\r?\\n")) {
            StringBuilder cur = new StringBuilder();
            for (int i = 0; i < para.length(); i++) {
                char ch = para.charAt(i);
                cur.append(ch);
                if (fm.stringWidth(cur.toString()) > maxTextW && cur.length() > 1) {
                    cur.setLength(cur.length() - 1);
                    lines.add(cur.toString());
                    cur.setLength(0);
                    cur.append(ch);
                }
            }
            lines.add(cur.toString());
        }
        if (lines.isEmpty()) lines.add("");

        int textW = 0;
        for (String l : lines) textW = Math.max(textW, fm.stringWidth(l));
        int lineH = fm.getHeight();
        int padX = 12;
        int padY = 8;
        bubbleW = Math.max(44, textW + padX * 2);
        bubbleH = lines.size() * lineH + padY * 2 - 2;
        int imgW = bubbleW;
        int imgH = bubbleH + tailH;

        BufferedImage img = new BufferedImage(imgW, imgH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        Area area = new Area(new RoundRectangle2D.Float(0.5f, 0.5f, bubbleW - 1f, bubbleH - 1f, 16, 16));
        double cx = bubbleW / 2.0;
        Path2D tail = new Path2D.Float();
        tail.moveTo(cx - 7, bubbleH - 1.5);
        tail.lineTo(cx + 7, bubbleH - 1.5);
        tail.lineTo(cx, bubbleH + tailH - 0.5);
        tail.closePath();
        area.add(new Area(tail));

        g.setColor(new Color(255, 252, 246, 248));
        g.fill(area);
        g.setColor(new Color(228, 208, 188));
        g.setStroke(new BasicStroke(1.2f));
        g.draw(area);

        g.setFont(font);
        g.setColor(new Color(74, 58, 48));
        int ty = padY + fm.getAscent();
        for (String l : lines) {
            int tx = (bubbleW - fm.stringWidth(l)) / 2;
            g.drawString(l, tx, ty);
            ty += lineH;
        }
        g.dispose();
        pg.dispose();

        image = img;
        extraMillis = Math.max(0, (lines.size() - 1) * 220);
    }

    @Override
    public void paint(Graphics g) {
        if (image != null) g.drawImage(image, 0, 0, null);
    }
}
