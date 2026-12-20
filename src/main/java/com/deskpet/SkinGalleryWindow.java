package com.deskpet;

import javax.swing.JComponent;
import javax.swing.JWindow;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/**
 * 3D 团子图鉴：展示打字统计与 12 款 3D 团子造型（6 款初始团子 + 6 款原创伙伴）。
 * 达到等级即可解锁，点一下卡片立即换装；悬停可看造型说明。
 * 窗口不抢键盘焦点，点外面自动收起，不会打断打字。
 */
public class SkinGalleryWindow extends JWindow {

    public interface Listener {
        void onEquip(PetSkin skin);

        void onClosed();
    }

    private static final int W = 760;
    private static final int H = 604;
    private static final int PAD = 22;
    private static final int COLS = 4;
    private static final int CARD_W = 170;
    private static final int CARD_H = 130;
    private static final int GAP_X = 12;
    private static final int GAP_Y = 12;
    private static final int GRID_Y = 136;
    private static final int PREVIEW_SIZE = 92;

    private static final Color PANEL_BG = new Color(255, 252, 247);
    private static final Color PANEL_BORDER = new Color(233, 219, 205);
    private static final Color TITLE = new Color(66, 50, 40);
    private static final Color SUBTITLE = new Color(150, 132, 118);
    private static final Color MUTED = new Color(165, 148, 134);
    private static final Color ACCENT = new Color(255, 122, 69);
    private static final Color ACCENT_DARK = new Color(184, 106, 30);
    private static final Color CARD_BG = new Color(255, 253, 249);
    private static final Color CARD_BORDER = new Color(234, 221, 208);
    private static final Color LOCKED_BG = new Color(249, 244, 238);
    private static final Color LOCKED_BORDER = new Color(237, 228, 219);

    private final Listener listener;
    private final Canvas canvas = new Canvas();
    private final Timer hintTimer;
    private final Map<PetSkin, BufferedImage> previews = new EnumMap<PetSkin, BufferedImage>(PetSkin.class);

    private PetProgress progress;
    private Rectangle workArea = new Rectangle(0, 0, 1280, 800);
    private String offWorkTime = "";

    private int todayKeys;
    private int totalKeys;
    private int level = 1;
    private int xpRemaining;
    private int xpPercent;
    private int unlockedCount = 1;
    private PetSkin equipped = PetSkin.CREAM;

    private int hoverCard = -1;
    private boolean hoverClose;
    private boolean opened;
    private String hintError;

    private BufferedImage image;

    public SkinGalleryWindow(Listener listener) {
        this.listener = listener;
        try {
            setBackground(new Color(0, 0, 0, 0));
        } catch (Exception ignore) {
        }
        setAutoRequestFocus(false);
        setFocusableWindowState(false);
        setSize(W, H);
        canvas.setOpaque(false);
        setContentPane(canvas);
        try {
            setShape(new RoundRectangle2D.Float(0, 0, W, H, 26, 26));
        } catch (Exception ignore) {
        }

        for (PetSkin skin : PetSkin.values()) {
            previews.put(skin, Pet3DView.preview(skin, PREVIEW_SIZE));
        }

        hintTimer = new Timer(2400, e -> {
            hintError = null;
            rebuild();
        });
        hintTimer.setRepeats(false);

        canvas.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (!SwingUtilities.isLeftMouseButton(e)) return;
                handleClick(e.getX(), e.getY());
            }

            @Override
            public void mouseExited(MouseEvent e) {
                if (hoverCard != -1 || hoverClose) {
                    hoverCard = -1;
                    hoverClose = false;
                    canvas.setCursor(Cursor.getDefaultCursor());
                    rebuild();
                }
            }
        });
        canvas.addMouseMotionListener(new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                int card = cardAt(e.getX(), e.getY());
                boolean close = closeRect().contains(e.getX(), e.getY());
                if (card != hoverCard || close != hoverClose) {
                    hoverCard = card;
                    hoverClose = close;
                    boolean clickable = close || (card >= 0 && isUnlocked(card));
                    canvas.setCursor(clickable ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
                    rebuild();
                }
            }
        });
    }

    // ---------------- 外部接口 ----------------

    public void open(Rectangle workArea, int petX, int petY, int petW, PetProgress progress,
                     String offWorkTime) {
        this.workArea = new Rectangle(workArea);
        this.progress = progress;
        this.offWorkTime = offWorkTime == null ? "" : offWorkTime;
        refresh();

        int nx = petX + petW / 2 - W / 2;
        int ny = petY - 36 - H;
        nx = Math.max(workArea.x + 8, Math.min(nx, workArea.x + workArea.width - W - 8));
        ny = Math.max(workArea.y + 8, Math.min(ny, workArea.y + workArea.height - H - 8));
        hintError = null;
        hoverCard = -1;
        hoverClose = false;
        setLocation(nx, ny);
        opened = true;
        setVisible(true);
        toFront();
        rebuild();
    }

    public void refresh() {
        if (progress == null) return;
        todayKeys = progress.todayKeys();
        totalKeys = progress.totalKeys();
        level = progress.level();
        xpRemaining = progress.xpRemaining();
        xpPercent = (int) Math.round(progress.levelProgress() * 100.0);
        unlockedCount = progress.unlockedCount();
        equipped = progress.equippedSkin();
        if (opened) rebuild();
    }

    public void close() {
        if (!opened) return;
        opened = false;
        hintTimer.stop();
        setVisible(false);
        listener.onClosed();
    }

    public boolean isOpened() {
        return opened;
    }

    // ---------------- 交互 ----------------

    private boolean isUnlocked(int index) {
        return index >= 0 && index < PetSkin.values().length
                && PetSkin.values()[index].unlockLevel <= level;
    }

    private void handleClick(int x, int y) {
        if (closeRect().contains(x, y)) {
            close();
            return;
        }
        int card = cardAt(x, y);
        if (card < 0) return;
        PetSkin skin = PetSkin.values()[card];
        if (isUnlocked(card)) {
            hintError = null;
            hintTimer.stop();
            listener.onEquip(skin);
            refresh();
        } else {
            int targetXp = PetProgress.LEVEL_XP[Math.min(skin.unlockLevel, PetProgress.MAX_LEVEL) - 1];
            int need = Math.max(0, targetXp - (progress == null ? 0 : progress.xp()));
            hintError = "还差 " + need + " 经验（约 " + need + " 次按键）解锁「" + skin.displayName + "」";
            hintTimer.restart();
            rebuild();
        }
    }

    private static Rectangle closeRect() {
        return new Rectangle(W - 46, 18, 28, 28);
    }

    private static Rectangle cardRect(int index) {
        int col = index % COLS;
        int row = index / COLS;
        return new Rectangle(PAD + col * (CARD_W + GAP_X), GRID_Y + row * (CARD_H + GAP_Y), CARD_W, CARD_H);
    }

    private static int cardAt(int x, int y) {
        for (int i = 0; i < PetSkin.values().length; i++) {
            if (cardRect(i).contains(x, y)) return i;
        }
        return -1;
    }

    // ---------------- 绘制 ----------------

    private void rebuild() {
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);

        // 面板底
        Shape panel = new RoundRectangle2D.Float(0.5f, 0.5f, W - 1f, H - 1f, 26, 26);
        g.setPaint(new GradientPaint(0, 0, new Color(255, 253, 249), 0, H, new Color(255, 248, 240)));
        g.fill(panel);
        g.setColor(PANEL_BORDER);
        g.setStroke(new BasicStroke(1.2f));
        g.draw(panel);

        // 标题区
        g.setColor(TITLE);
        g.setFont(new Font("Microsoft YaHei", Font.BOLD, 21));
        g.drawString("3D 团子图鉴", PAD + 2, 40);
        int titleW = g.getFontMetrics().stringWidth("3D 团子图鉴");
        Rectangle tagBox = new Rectangle(PAD + 2 + titleW + 10, 22, 78, 21);
        RoundRectangle2D tag = new RoundRectangle2D.Float(tagBox.x, tagBox.y, tagBox.width, tagBox.height, 10, 10);
        g.setColor(new Color(255, 240, 219));
        g.fill(tag);
        g.setColor(ACCENT_DARK);
        g.setFont(new Font("Microsoft YaHei", Font.BOLD, 10));
        drawCentered(g, "输入法桌宠", tagBox, 0);

        g.setColor(SUBTITLE);
        g.setFont(new Font("Microsoft YaHei", Font.PLAIN, 11));
        String sub = "Lv." + level + " · 已收集 " + unlockedCount + "/" + PetSkin.values().length
                + (xpRemaining > 0 ? " · 再敲 " + xpRemaining + " 下升级" : " · 已满级")
                + " · 右键拖动旋转，滚轮缩放 3D 团子";
        g.drawString(sub, PAD + 2, 61);

        // 关闭按钮
        Rectangle cr = closeRect();
        if (hoverClose) {
            g.setColor(new Color(244, 232, 219));
            g.fill(new Ellipse2D.Float(cr.x, cr.y, cr.width, cr.height));
        }
        g.setColor(hoverClose ? TITLE : SUBTITLE);
        g.setStroke(new BasicStroke(1.9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Float(cr.x + 9.5f, cr.y + 9.5f, cr.x + 18.5f, cr.y + 18.5f));
        g.draw(new Line2D.Float(cr.x + 18.5f, cr.y + 9.5f, cr.x + 9.5f, cr.y + 18.5f));

        // 统计条
        RoundRectangle2D stats = new RoundRectangle2D.Float(PAD, 76, W - PAD * 2, 48, 15, 15);
        g.setColor(new Color(255, 243, 231));
        g.fill(stats);
        g.setColor(new Color(246, 229, 211));
        g.setStroke(new BasicStroke(1.1f));
        g.draw(stats);
        int colW = (W - PAD * 2) / 3;
        drawStat(g, PAD + colW / 2, 91, "今日按键", formatCount(todayKeys));
        drawStat(g, PAD + colW + colW / 2, 91, "累计按键", formatCount(totalKeys));
        drawStat(g, PAD + colW * 2 + colW / 2, 91, "距下班", OffWorkClock.countdownText(offWorkTime, System.currentTimeMillis()));
        g.setColor(new Color(240, 222, 202));
        g.setStroke(new BasicStroke(1f));
        g.draw(new Line2D.Float(PAD + colW, 84, PAD + colW, 116));
        g.draw(new Line2D.Float(PAD + colW * 2, 84, PAD + colW * 2, 116));

        // 12 张卡片（4 × 3）
        PetSkin[] skins = PetSkin.values();
        for (int i = 0; i < skins.length; i++) {
            drawCard(g, i, skins[i]);
        }

        // 底部提示
        String footer;
        Color footerColor;
        if (hintError != null) {
            footer = hintError;
            footerColor = new Color(226, 96, 52);
            g.setFont(new Font("Microsoft YaHei", Font.BOLD, 11));
        } else if (hoverCard >= 0) {
            PetSkin hs = skins[hoverCard];
            footer = hs.displayName + "：" + hs.hint + (isUnlocked(hoverCard) ? " · 点击换上" : " · Lv." + hs.unlockLevel + " 解锁");
            footerColor = new Color(122, 96, 78);
            g.setFont(new Font("Microsoft YaHei", Font.PLAIN, 11));
        } else {
            footer = "敲键盘涨经验 · 连击 8 次进入手速全开（经验 ×2）· 手速五档：悠闲 / 轻快 / 起飞 / 疾风 / 超神";
            footerColor = MUTED;
            g.setFont(new Font("Microsoft YaHei", Font.PLAIN, 11));
        }
        g.setColor(footerColor);
        g.drawString(footer, PAD + 2, H - 17);
        if (hintError == null && hoverCard < 0) {
            String right = "6 款初始团子 + 6 款原创伙伴";
            int rw = g.getFontMetrics().stringWidth(right);
            g.setColor(new Color(184, 150, 120));
            g.drawString(right, W - PAD - 2 - rw, H - 17);
        }

        g.dispose();
        image = img;
        canvas.repaint();
    }

    private void drawStat(Graphics2D g, int cx, int y, String label, String value) {
        g.setFont(new Font("Microsoft YaHei", Font.PLAIN, 10));
        drawCentered(g, label, new Rectangle(cx - 70, y, 140, 13), 0, new Color(166, 144, 126));
        g.setFont(new Font("Microsoft YaHei", Font.BOLD, 16));
        drawCentered(g, value, new Rectangle(cx - 70, y + 14, 140, 22), 0, TITLE);
    }

    private void drawCard(Graphics2D g, int index, PetSkin skin) {
        Rectangle r = cardRect(index);
        boolean unlocked = isUnlocked(index);
        boolean isEquipped = equipped == skin && unlocked;
        boolean hovered = hoverCard == index;

        RoundRectangle2D rect = new RoundRectangle2D.Float(r.x + 0.8f, r.y + 0.8f, r.width - 1.6f, r.height - 1.6f, 18, 18);
        if (isEquipped) {
            g.setColor(new Color(255, 249, 242));
            g.fill(rect);
            g.setColor(skin.accent);
            g.setStroke(new BasicStroke(2.2f));
            g.draw(rect);
        } else if (hovered && unlocked) {
            g.setColor(new Color(255, 253, 250));
            g.fill(rect);
            g.setColor(new Color(skin.accent.getRed(), skin.accent.getGreen(), skin.accent.getBlue(), 180));
            g.setStroke(new BasicStroke(1.8f));
            g.draw(rect);
        } else if (!unlocked) {
            g.setColor(LOCKED_BG);
            g.fill(rect);
            g.setColor(LOCKED_BORDER);
            g.setStroke(new BasicStroke(1.2f));
            g.draw(rect);
        } else {
            g.setColor(CARD_BG);
            g.fill(rect);
            g.setColor(hovered ? skin.accent : CARD_BORDER);
            g.setStroke(new BasicStroke(1.2f));
            g.draw(rect);
        }

        // 预览圆底
        float ccx = r.x + r.width / 2f;
        float ccy = r.y + 44f;
        Ellipse2D circle = new Ellipse2D.Float(ccx - 39, ccy - 39, 78, 78);
        Color tint = unlocked ? mix(new Color(255, 250, 244), skin.accent, 0.16) : new Color(239, 232, 225);
        g.setColor(tint);
        g.fill(circle);
        if (unlocked) {
            g.setColor(new Color(skin.accent.getRed(), skin.accent.getGreen(), skin.accent.getBlue(), 55));
            g.setStroke(new BasicStroke(1.3f));
            g.draw(circle);
        }

        // 3D 预览
        BufferedImage pv = previews.get(skin);
        if (pv != null) {
            int px = Math.round(ccx - pv.getWidth() / 2f);
            int py = Math.round(ccy - pv.getHeight() / 2f);
            if (unlocked) {
                g.drawImage(pv, px, py, null);
            } else {
                Composite old = g.getComposite();
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.34f));
                g.drawImage(pv, px, py, null);
                g.setComposite(old);
            }
        }

        // 右上角状态徽标
        int bx = r.x + r.width - 16;
        int by = r.y + 16;
        if (isEquipped) {
            g.setColor(skin.accent);
            g.fill(new Ellipse2D.Float(bx - 9.5f, by - 9.5f, 19, 19));
            g.setColor(Color.WHITE);
            g.setStroke(new BasicStroke(2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            Path2D check = new Path2D.Float();
            check.moveTo(bx - 4, by + 0.2);
            check.lineTo(bx - 1, by + 3.4);
            check.lineTo(bx + 4.6, by - 3.2);
            g.draw(check);
        } else if (!unlocked) {
            g.setColor(new Color(181, 168, 157));
            g.fill(new Ellipse2D.Float(bx - 9.5f, by - 9.5f, 19, 19));
            g.setColor(Color.WHITE);
            g.setStroke(new BasicStroke(1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            Path2D shackle = new Path2D.Float();
            shackle.moveTo(bx - 2.6, by - 0.6);
            shackle.lineTo(bx - 2.6, by - 2.6);
            shackle.quadTo(bx - 2.6, by - 5.0, bx, by - 5.0);
            shackle.quadTo(bx + 2.6, by - 5.0, bx + 2.6, by - 2.6);
            shackle.lineTo(bx + 2.6, by - 0.6);
            g.draw(shackle);
            g.fill(new RoundRectangle2D.Float(bx - 4, by - 1.2f, 8, 6, 2, 2));
        } else {
            // 已解锁的小序号
            g.setColor(new Color(skin.accent.getRed(), skin.accent.getGreen(), skin.accent.getBlue(), 38));
            g.fill(new Ellipse2D.Float(bx - 9.5f, by - 9.5f, 19, 19));
            g.setFont(new Font("Microsoft YaHei", Font.BOLD, 9));
            drawCentered(g, String.valueOf(index + 1), new Rectangle(bx - 10, by - 9, 20, 18), 0,
                    new Color(skin.accent.getRed() / 2 + 60, skin.accent.getGreen() / 2 + 50, skin.accent.getBlue() / 2 + 40));
        }

        // 名称
        g.setFont(new Font("Microsoft YaHei", Font.BOLD, 13));
        drawCentered(g, skin.displayName, new Rectangle(r.x, r.y + 86, r.width, 17), 0,
                unlocked ? TITLE : new Color(156, 143, 132));

        // 状态行
        g.setFont(new Font("Microsoft YaHei", Font.BOLD, isEquipped ? 11 : 10));
        String status;
        Color sc;
        if (isEquipped) {
            status = "使用中";
            sc = skin.accent.darker();
        } else if (unlocked) {
            status = hovered ? "点击换上它" : "点击使用";
            sc = hovered ? skin.accent.darker() : new Color(138, 119, 104);
        } else {
            status = "Lv." + skin.unlockLevel + " 解锁";
            sc = new Color(166, 151, 138);
        }
        drawCentered(g, status, new Rectangle(r.x, r.y + 104, r.width, 15), 0, sc);
    }

    private static Color mix(Color a, Color b, double t) {
        t = Math.max(0, Math.min(1, t));
        return new Color(
                (int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
                (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }

    private static String formatCount(int n) {
        if (n >= 100000) return String.format(Locale.ROOT, "%.1f万", n / 10000.0);
        return String.format(Locale.ROOT, "%,d", n);
    }

    private static void drawCentered(Graphics2D g, String text, Rectangle box, int dy) {
        drawCentered(g, text, box, dy, g.getColor());
    }

    private static void drawCentered(Graphics2D g, String text, Rectangle box, int dy, Color color) {
        FontMetrics fm = g.getFontMetrics();
        int tx = box.x + (box.width - fm.stringWidth(text)) / 2;
        int ty = box.y + (box.height - fm.getHeight()) / 2 + fm.getAscent() + dy;
        g.setColor(color);
        g.drawString(text, tx, ty);
    }

    private final class Canvas extends JComponent {
        @Override
        protected void paintComponent(Graphics g) {
            if (image != null) g.drawImage(image, 0, 0, null);
        }
    }
}
