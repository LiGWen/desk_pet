package com.deskpet;

import javax.swing.JComponent;
import javax.swing.JWindow;
import javax.swing.SwingUtilities;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.Locale;

/**
 * 输入法风格的状态条：悬在团子头顶。
 * 第一行：中/英徽标、键帽回声、今日按键、等级经验、连击；
 * 第二行：五档手速条（悠闲 / 轻快 / 起飞 / 疾风 / 超神）与实时键/分。
 * 点一下打开图鉴，右键弹出桌宠菜单；不抢焦点，不打断打字。
 */
public class ImeHudWindow extends JWindow {

    public interface Callback {
        void onHudClicked();

        void onHudMenu(Component invoker, int x, int y);
    }

    public static final int HUD_W = 366;
    public static final int HUD_H = 56;

    private static final int KEY_FLASH_NANOS = 420 * 1000000;

    private static final Color BG = new Color(255, 251, 245, 248);
    private static final Color BORDER = new Color(231, 217, 203);
    private static final Color TEXT = new Color(74, 58, 48);
    private static final Color TEXT_DIM = new Color(160, 144, 130);
    private static final Color CN_COLOR = new Color(255, 122, 69);
    private static final Color EN_COLOR = new Color(79, 142, 247);
    private static final Color UNKNOWN_COLOR = new Color(186, 174, 164);
    private static final Color KEY_BG = new Color(245, 236, 226);
    private static final Color KEY_BORDER = new Color(224, 208, 192);
    private static final Color CHIP_BG = new Color(255, 240, 219);
    private static final Color CHIP_TEXT = new Color(184, 106, 30);
    private static final Color CHIP_BAR_BG = new Color(243, 222, 194);
    private static final Color CHIP_BAR_FG = new Color(242, 162, 75);
    private static final Color COMBO_BG = new Color(255, 230, 214);
    private static final Color COMBO_TEXT = new Color(208, 101, 42);
    private static final Color FIRE_BG = new Color(255, 107, 53);
    private static final Color DISABLED_BG = new Color(201, 192, 184);
    private static final Color SPEED_UNFILLED = new Color(238, 227, 216);
    private static final Color ROW_DIVIDER = new Color(247, 237, 227);

    private final Rectangle workArea;
    private final Callback callback;
    private final Canvas canvas = new Canvas();

    private final Font fontBold = new Font("Microsoft YaHei", Font.BOLD, 12);
    private final Font fontSmall = new Font("Microsoft YaHei", Font.BOLD, 10);
    private final Font fontTiny = new Font("Microsoft YaHei", Font.BOLD, 9);

    private int mode = ImeStatus.UNKNOWN;
    private boolean enabled = true;
    private String lastKey = "";
    private long flashUntilNanos;
    private int todayKeys;
    private int level = 1;
    private int xpPercent;
    private int combo;
    private boolean onFire;

    private int speedTier = 1;
    private String speedLabel = TypingSpeedMeter.LABELS[0];
    private int speedKpm;
    private double speedProgress;
    private boolean speedActive;

    private BufferedImage image;

    public ImeHudWindow(Rectangle workArea, Callback callback) {
        this.workArea = new Rectangle(workArea);
        this.callback = callback;
        try {
            setBackground(new Color(0, 0, 0, 0));
        } catch (Exception ignore) {
        }
        setFocusableWindowState(false);
        setAutoRequestFocus(false);
        canvas.setOpaque(false);
        setContentPane(canvas);
        setSize(HUD_W, HUD_H);
        try {
            setShape(new RoundRectangle2D.Float(0, 0, HUD_W, HUD_H, 22, 22));
        } catch (Exception ignore) {
        }

        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (e.isPopupTrigger()) {
                    ImeHudWindow.this.callback.onHudMenu(canvas, e.getX(), e.getY());
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (e.isPopupTrigger()) {
                    ImeHudWindow.this.callback.onHudMenu(canvas, e.getX(), e.getY());
                    return;
                }
                if (SwingUtilities.isLeftMouseButton(e)) {
                    ImeHudWindow.this.callback.onHudClicked();
                }
            }
        };
        canvas.addMouseListener(mouse);
        rebuild();
    }

    // ---------------- 外部状态 ----------------

    public void setMode(int mode) {
        if (this.mode == mode) return;
        this.mode = mode;
        rebuild();
    }

    public void setTypingEnabled(boolean enabled) {
        if (this.enabled == enabled) return;
        this.enabled = enabled;
        if (!enabled) flashUntilNanos = 0;
        rebuild();
    }

    /** 按键回声：键帽高亮一小会儿。 */
    public void setLastKey(String keyLabel) {
        String label = keyLabel == null ? "" : keyLabel;
        this.lastKey = label;
        this.flashUntilNanos = System.nanoTime() + KEY_FLASH_NANOS;
        rebuild();
    }

    public void setStats(int todayKeys, int level, double xpProgress, int combo, boolean onFire) {
        int pct = (int) Math.round(Math.max(0.0, Math.min(1.0, xpProgress)) * 100.0);
        int c = Math.max(0, combo);
        if (this.todayKeys == todayKeys && this.level == level && this.xpPercent == pct
                && this.combo == c && this.onFire == onFire) {
            return;
        }
        this.todayKeys = todayKeys;
        this.level = level;
        this.xpPercent = pct;
        this.combo = c;
        this.onFire = onFire;
        rebuild();
    }

    /** 五档手速：tier 1~5，kpm 为当前估算键/分，progress 为档内进度。 */
    public void setSpeed(int tier, String label, int kpm, double progress, boolean active) {
        int t = Math.max(1, Math.min(5, tier));
        String lb = label == null ? TypingSpeedMeter.LABELS[t - 1] : label;
        int k = Math.max(0, kpm);
        int p = (int) Math.round(Math.max(0.0, Math.min(1.0, progress)) * 100.0);
        if (this.speedTier == t && this.speedKpm == k && this.speedLabel.equals(lb)
                && this.speedProgress == p && this.speedActive == active) {
            return;
        }
        this.speedTier = t;
        this.speedLabel = lb;
        this.speedKpm = k;
        this.speedProgress = p / 100.0;
        this.speedActive = active;
        rebuild();
    }

    /** 每帧或定时调用：让键帽高亮按时熄灭。 */
    public void tick() {
        if (flashUntilNanos != 0 && System.nanoTime() >= flashUntilNanos) {
            flashUntilNanos = 0;
            rebuild();
        }
    }

    public boolean isFlashing() {
        return flashUntilNanos != 0 && System.nanoTime() < flashUntilNanos;
    }

    // ---------------- 位置与显隐 ----------------

    public void followPet(int px, int py, int pw, int ph) {
        followPet(px, py, pw, ph, 14);
    }

    /**
     * @param crownInset 桌宠画布顶部到头顶的空白像素（3D 模式画布里团子上方留有边距，
     *                   状态条要贴着“头顶”而不是画布顶边）
     */
    public void followPet(int px, int py, int pw, int ph, int crownInset) {
        if (!isVisible()) return;
        int cx = px + pw / 2;
        int nx = cx - HUD_W / 2;
        int ny = py + crownInset - HUD_H;
        nx = Math.max(workArea.x + 4, Math.min(nx, workArea.x + workArea.width - HUD_W - 4));
        ny = Math.max(workArea.y + 4, Math.min(ny, workArea.y + workArea.height - HUD_H - 4));
        if (nx != getX() || ny != getY()) setLocation(nx, ny);
    }

    public void showHud() {
        if (!isVisible()) setVisible(true);
    }

    public void hideHud() {
        if (isVisible()) setVisible(false);
    }

    // ---------------- 绘制 ----------------

    private void rebuild() {
        BufferedImage img = new BufferedImage(HUD_W, HUD_H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);

        // 底
        RoundRectangle2D body = new RoundRectangle2D.Float(0.6f, 0.6f, HUD_W - 1.2f, HUD_H - 1.2f, 22, 22);
        g.setColor(BG);
        g.fill(body);
        g.setColor(BORDER);
        g.setStroke(new BasicStroke(1.2f));
        g.draw(body);
        g.setClip(body);
        g.setColor(new Color(255, 255, 255, 115));
        g.fillRect(12, 1, HUD_W - 24, 5);
        // 两行之间的细分隔线
        g.setColor(ROW_DIVIDER);
        g.drawLine(12, 30, HUD_W - 12, 30);
        g.setClip(null);

        // ---- 第一行（y 5..27）----
        Color badgeColor = !enabled ? DISABLED_BG
                : mode == ImeStatus.CHINESE ? CN_COLOR
                : mode == ImeStatus.ENGLISH ? EN_COLOR
                : UNKNOWN_COLOR;
        RoundRectangle2D badge = new RoundRectangle2D.Float(7, 5, 28, 22, 9, 9);
        g.setColor(badgeColor);
        g.fill(badge);
        String modeText = !enabled ? "停" : mode == ImeStatus.CHINESE ? "中" : mode == ImeStatus.ENGLISH ? "英" : "—";
        g.setFont(new Font("Microsoft YaHei", Font.BOLD, enabled ? 13 : 11));
        drawCentered(g, modeText, 7, 5, 28, 22, Color.WHITE, 0);

        // 键帽
        boolean flash = enabled && isFlashing();
        RoundRectangle2D cap = new RoundRectangle2D.Float(41, 5, 46, 22, 7, 7);
        g.setColor(!enabled ? new Color(240, 234, 228) : flash ? new Color(255, 231, 204) : KEY_BG);
        g.fill(cap);
        g.setColor(!enabled ? BORDER : flash ? new Color(255, 150, 80) : KEY_BORDER);
        g.setStroke(new BasicStroke(flash ? 1.6f : 1.2f));
        g.draw(cap);
        String capText = !enabled ? "暂停" : (lastKey == null || lastKey.isEmpty()) ? "…" : lastKey;
        Font capFont = !enabled ? fontTiny
                : capText.length() >= 4 ? fontTiny
                : capText.length() == 3 ? fontSmall
                : fontBold;
        g.setFont(capFont);
        Color capColor = !enabled ? TEXT_DIM
                : (lastKey == null || lastKey.isEmpty()) ? TEXT_DIM
                : flash ? new Color(196, 92, 22) : new Color(106, 86, 70);
        drawCentered(g, capText, 41, 5, 46, 22, capColor, 0);

        // 今日按键数
        g.setFont(fontBold);
        g.setColor(enabled ? TEXT : TEXT_DIM);
        String today = "今日 " + formatCount(todayKeys) + " 键";
        drawCentered(g, today, 93, 5, 89, 22, enabled ? TEXT : TEXT_DIM, 0);

        // 等级 + 经验条
        RoundRectangle2D chip = new RoundRectangle2D.Float(187, 5, 43, 22, 8, 8);
        g.setColor(enabled ? CHIP_BG : new Color(242, 237, 232));
        g.fill(chip);
        g.setFont(new Font("Microsoft YaHei", Font.BOLD, 11));
        drawCentered(g, "Lv." + level, 187, 4, 43, 19, enabled ? CHIP_TEXT : TEXT_DIM, 0);
        int barX = 194, barW = 29;
        g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(enabled ? CHIP_BAR_BG : new Color(226, 220, 214));
        g.draw(new java.awt.geom.Line2D.Float(barX, 23.5f, barX + barW, 23.5f));
        if (enabled && xpPercent > 0) {
            g.setColor(CHIP_BAR_FG);
            g.draw(new java.awt.geom.Line2D.Float(barX, 23.5f, barX + Math.max(1.5f, barW * xpPercent / 100f), 23.5f));
        }

        // 连击 / 手速全开
        if (enabled && combo >= 2) {
            RoundRectangle2D comboBox = new RoundRectangle2D.Float(236, 5, 72, 22, 8, 8);
            g.setColor(onFire ? FIRE_BG : COMBO_BG);
            g.fill(comboBox);
            Color fg = onFire ? Color.WHITE : COMBO_TEXT;
            g.setColor(fg);
            g.setFont(new Font("Microsoft YaHei", Font.BOLD, 11));
            String ct = "×" + combo;
            int tw = g.getFontMetrics().stringWidth(ct);
            if (onFire) {
                drawFlame(g, 246f, 16f, 1.05f, fg);
                g.drawString(ct, 255, 20);
            } else {
                int tx = 236 + (72 - tw) / 2;
                g.drawString(ct, tx, 20);
            }
        }

        // 3D 小标
        RoundRectangle2D tag = new RoundRectangle2D.Float(317, 6, 41, 20, 9, 9);
        g.setColor(new Color(240, 234, 255));
        g.fill(tag);
        g.setFont(new Font("Microsoft YaHei", Font.BOLD, 10));
        drawCentered(g, "3D", 317, 6, 41, 20, new Color(104, 84, 200), 0);

        // ---- 第二行：手速五档（y 33..51）----
        g.setFont(fontSmall);
        g.setColor(new Color(150, 128, 108));
        g.drawString("手速", 11, 45);

        int tier = Math.max(1, Math.min(5, speedTier));
        int tierColor = TypingSpeedMeter.TIER_COLORS[tier - 1];
        for (int i = 0; i < 5; i++) {
            float bx = 40 + i * 26;
            RoundRectangle2D seg = new RoundRectangle2D.Float(bx, 36, 23, 8, 5, 5);
            if (!enabled) {
                g.setColor(new Color(232, 226, 220));
                g.fill(seg);
            } else if (i < tier) {
                Color base = new Color(TypingSpeedMeter.TIER_COLORS[i]);
                g.setColor(i == tier - 1 && speedActive ? base : new Color(base.getRed(), base.getGreen(), base.getBlue(), speedActive ? 235 : 165));
                g.fill(seg);
            } else {
                g.setColor(SPEED_UNFILLED);
                g.fill(seg);
            }
        }

        // 当前档位说明
        String speedText;
        Color speedColor;
        if (!enabled) {
            speedText = "打字跟随已暂停，右键菜单可恢复";
            speedColor = TEXT_DIM;
        } else {
            speedText = "档" + tier + " · " + speedLabel + "   " + speedKpm + " 键/分";
            speedColor = speedActive ? new Color(tierColor) : new Color(
                    Math.min(255, tierColor + 40), Math.min(255, ((tierColor >> 8) & 255) + 40), Math.min(255, (tierColor & 255) + 40));
            if (tier == 1 && !speedActive) speedColor = new Color(150, 128, 108);
        }
        g.setFont(new Font("Microsoft YaHei", Font.BOLD, 11));
        g.setColor(speedColor);
        g.drawString(speedText, 176, 45);

        // 档 5 时右侧加个小闪电，强调“超神”
        if (enabled && tier >= 5) {
            g.setColor(new Color(255, 170, 40));
            drawMiniStar(g, 352, 40, 5.2f);
        } else if (enabled && tier == 4) {
            g.setColor(new Color(255, 138, 61));
            drawMiniStar(g, 352, 40, 4.8f);
        }

        g.dispose();
        image = img;
        canvas.repaint();
    }

    private static void drawMiniStar(Graphics2D g, float x, float y, float r) {
        Path2D.Float p = new Path2D.Float();
        for (int i = 0; i < 8; i++) {
            float rr = (i % 2 == 0) ? r : r * 0.4f;
            double a = -Math.PI / 2 + i * Math.PI / 4;
            float px = x + (float) Math.cos(a) * rr;
            float py = y + (float) Math.sin(a) * rr;
            if (i == 0) p.moveTo(px, py); else p.lineTo(px, py);
        }
        p.closePath();
        g.fill(p);
    }

    private static String formatCount(int n) {
        if (n >= 100000) {
            return String.format(Locale.ROOT, "%.1f万", n / 10000.0);
        }
        return String.format(Locale.ROOT, "%,d", n);
    }

    private static void drawCentered(Graphics2D g, String text, int x, int y, int w, int h, Color color, int dy) {
        FontMetrics fm = g.getFontMetrics();
        int tx = x + (w - fm.stringWidth(text)) / 2;
        int ty = y + (h - fm.getHeight()) / 2 + fm.getAscent() + dy;
        g.setColor(color);
        g.drawString(text, tx, ty);
    }

    private static void drawFlame(Graphics2D g, float x, float y, float s, Color color) {
        Path2D.Float f = new Path2D.Float();
        f.moveTo(x, y + 4.6f * s);
        f.quadTo(x - 5.2f * s, y + 3.2f * s, x - 2.4f * s, y - 1.2f * s);
        f.quadTo(x - 1.6f * s, y + 0.2f * s, x - 0.8f * s, y - 3.6f * s);
        f.quadTo(x + 0.4f * s, y - 1.6f * s, x + 1.6f * s, y - 4.8f * s);
        f.quadTo(x + 5.6f * s, y - 0.4f * s, x + 2.4f * s, y + 3.4f * s);
        f.quadTo(x + 1.2f * s, y + 4.6f * s, x, y + 4.6f * s);
        f.closePath();
        g.setColor(color);
        g.fill(f);
    }

    private final class Canvas extends JComponent {
        @Override
        protected void paintComponent(Graphics g) {
            if (image != null) g.drawImage(image, 0, 0, null);
        }
    }
}
