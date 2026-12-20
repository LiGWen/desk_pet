package com.deskpet;

import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JWindow;
import javax.swing.SwingUtilities;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;

/**
 * 透明无边框的桌宠窗口：
 * - 背景全透明，2D 模式绘制精灵帧，3D 模式绘制实时渲染的 BufferedImage；
 * - 用窗口形状（setShape）裁出实体像素区域，其余地方鼠标穿透；
 * - 左键点击 = 戳一下，左键拖动 = 拎起来，双击 = 放一个互动小技能；
 * - 右键单击 = 菜单，右键按住拖动 = 旋转 3D 团子，滚轮 = 放大 / 缩小。
 */
public class PetWindow extends JWindow {

    public interface UiCallback {
        void showContextMenu(Component invoker, int x, int y);

        /** 滚轮：rotation < 0 放大，> 0 缩小。 */
        void onZoomWheel(int rotation);

        /** 右键拖动旋转：dx / dy 为屏幕像素增量。 */
        void onRotateDrag(int dx, int dy);

        /** 双击：随机放一个小技能。 */
        void onDoubleClickSkill();
    }

    private final PetController controller;
    private final UiCallback callback;
    private final PetCanvas canvas = new PetCanvas();
    private final boolean live3d;

    private SpriteSet sprites;
    private Sprite curSprite;
    private int curIndex = -1;
    private boolean curFlip;

    // 3D 实时帧
    private BufferedImage liveFrame;
    private long lastShapeNanos;
    private int lastShapeW = -1, lastShapeH = -1;
    private int frameCounter;

    private boolean pressed;
    private boolean dragging;
    private int pressScreenX, pressScreenY, pressWinX, pressWinY;

    private boolean rightPressed, rightDragging;
    private int rightPressX, rightPressY, rightLastX, rightLastY;
    private boolean suppressPoke;

    public PetWindow(PetController controller, UiCallback callback, SpriteSet sprites, boolean live3d) {
        this.controller = controller;
        this.callback = callback;
        this.sprites = sprites;
        this.live3d = live3d;

        try {
            setBackground(new Color(0, 0, 0, 0));
        } catch (Exception ignore) {
        }
        setAutoRequestFocus(false);
        setFocusableWindowState(true);

        JPanel root = new JPanel(null);
        root.setOpaque(false);
        canvas.setOpaque(false);
        root.add(canvas);
        setContentPane(root);
        if (!live3d) applyCanvasSize();

        canvas.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (SwingUtilities.isRightMouseButton(e)) {
                    rightPressed = true;
                    rightDragging = false;
                    rightPressX = rightLastX = e.getXOnScreen();
                    rightPressY = rightLastY = e.getYOnScreen();
                    return;
                }
                if (SwingUtilities.isLeftMouseButton(e)) {
                    if (e.getClickCount() >= 2) {
                        suppressPoke = true;
                        callback.onDoubleClickSkill();
                        return;
                    }
                    pressed = true;
                    dragging = false;
                    suppressPoke = false;
                    pressScreenX = e.getXOnScreen();
                    pressScreenY = e.getYOnScreen();
                    pressWinX = PetWindow.this.getX();
                    pressWinY = PetWindow.this.getY();
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (SwingUtilities.isRightMouseButton(e)) {
                    if (rightPressed) {
                        rightPressed = false;
                        if (rightDragging) {
                            rightDragging = false;
                        } else {
                            callback.showContextMenu(canvas, e.getX(), e.getY());
                        }
                    }
                    return;
                }
                if (pressed && SwingUtilities.isLeftMouseButton(e)) {
                    pressed = false;
                    if (dragging) {
                        dragging = false;
                        controller.dragEnd();
                    } else if (!suppressPoke) {
                        controller.poke();
                    }
                    suppressPoke = false;
                }
            }
        });

        canvas.addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseDragged(MouseEvent e) {
                if (rightPressed && (e.getModifiersEx() & MouseEvent.BUTTON3_DOWN_MASK) != 0) {
                    int dx = e.getXOnScreen() - rightLastX;
                    int dy = e.getYOnScreen() - rightLastY;
                    if (!rightDragging && (Math.abs(e.getXOnScreen() - rightPressX) > 2
                            || Math.abs(e.getYOnScreen() - rightPressY) > 2)) {
                        rightDragging = true;
                    }
                    if (rightDragging) {
                        rightLastX = e.getXOnScreen();
                        rightLastY = e.getYOnScreen();
                        if (dx != 0 || dy != 0) callback.onRotateDrag(dx, dy);
                    }
                    return;
                }
                if (!pressed) return;
                int dx = e.getXOnScreen() - pressScreenX;
                int dy = e.getYOnScreen() - pressScreenY;
                if (!dragging && (Math.abs(dx) > 3 || Math.abs(dy) > 3)) {
                    dragging = true;
                    controller.dragStart();
                }
                if (dragging) {
                    controller.dragMove(pressWinX + dx, pressWinY + dy);
                    setLocation(controller.x(), controller.y());
                }
            }
        });

        canvas.addMouseWheelListener(new MouseAdapter() {
            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                if (e.getWheelRotation() != 0) callback.onZoomWheel(e.getWheelRotation());
            }
        });
    }

    /** 2D 模式重新加载素材后调用：更新画布尺寸与精灵缓存。 */
    public void applySprites(SpriteSet ns) {
        this.sprites = ns;
        this.curSprite = null;
        this.curIndex = -1;
        if (!live3d) {
            applyCanvasSize();
            validate();
        }
    }

    private void applyCanvasSize() {
        canvas.setBounds(0, 0, sprites.canvasW, sprites.canvasH);
        setSize(sprites.canvasW, sprites.canvasH);
    }

    /** 2D 模式：每帧由主循环调用，切换精灵帧并更新窗口形状。 */
    public void setFrame(Sprite sprite, int idx, boolean flip) {
        if (live3d || sprite == null || sprite.frames.isEmpty()) return;
        if (idx < 0) idx = 0;
        if (idx >= sprite.frames.size()) idx = sprite.frames.size() - 1;
        if (sprite == curSprite && idx == curIndex && flip == curFlip) return;

        curSprite = sprite;
        curIndex = idx;
        curFlip = flip;

        Frame f = sprite.frames.get(idx);
        Shape s = f.shape();
        if (flip) s = ShapeUtil.mirrored(s, sprites.canvasW);
        try {
            if (s.getBounds().isEmpty()) setShape(new Rectangle(0, 0, 0, 0));
            else setShape(s);
        } catch (Exception ignore) {
        }
        canvas.repaint();
    }

    /** 3D 模式：显示实时渲染帧；窗口尺寸随帧变化（缩放），形状约 110ms 更新一次以跟随姿态。 */
    public void setLive3DFrame(BufferedImage img) {
        if (!live3d || img == null) return;
        boolean sizeChanged = img.getWidth() != lastShapeW || img.getHeight() != lastShapeH;
        if (sizeChanged) {
            lastShapeW = img.getWidth();
            lastShapeH = img.getHeight();
            canvas.setBounds(0, 0, lastShapeW, lastShapeH);
            setSize(lastShapeW, lastShapeH);
            validate();
        }
        liveFrame = img;
        long now = System.nanoTime();
        frameCounter++;
        if (sizeChanged || lastShapeNanos == 0 || now - lastShapeNanos >= 110_000_000L) {
            lastShapeNanos = now;
            applyLiveShape(img);
        }
        canvas.repaint();
    }

    /** 用实时帧的 alpha 轮廓做窗口形状：每列取最上/最下的不透明范围，保证透明区域鼠标穿透。 */
    private void applyLiveShape(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        int[] argb = img.getRGB(0, 0, w, h, null, 0, w);
        Path2D.Double shape = new Path2D.Double(Path2D.WIND_NON_ZERO);
        boolean any = false;
        for (int x = 0; x < w; x++) {
            int top = -1, bottom = -1;
            for (int y = 0; y < h; y++) {
                int a = (argb[y * w + x] >>> 24) & 255;
                if (a >= 26) {
                    if (top < 0) top = y;
                    bottom = y;
                }
            }
            if (top >= 0) {
                shape.append(new Rectangle(x, top, 1, bottom - top + 1), false);
                any = true;
            }
        }
        try {
            if (any) setShape(shape);
        } catch (Exception ignore) {
        }
    }

    public void setLiveFrameSize(int w, int h) {
        if (w <= 0 || h <= 0) return;
        if (w != lastShapeW || h != lastShapeH) {
            lastShapeW = w;
            lastShapeH = h;
            canvas.setBounds(0, 0, w, h);
            setSize(w, h);
            validate();
        }
    }

    private final class PetCanvas extends JComponent {
        @Override
        protected void paintComponent(Graphics g) {
            if (PetWindow.this.live3d) {
                if (liveFrame != null) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                            java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                    g2.drawImage(liveFrame, 0, 0, null);
                    g2.dispose();
                }
                return;
            }
            if (curSprite == null || curIndex < 0 || curIndex >= curSprite.frames.size()) return;
            Frame f = curSprite.frames.get(curIndex);
            Graphics2D g2 = (Graphics2D) g.create();
            int w = f.image.getWidth();
            int h = f.image.getHeight();
            if (!curFlip) {
                g2.drawImage(f.image, f.dx, f.dy, null);
            } else {
                g2.drawImage(f.image, sprites.canvasW - f.dx, f.dy, -w, h, null);
            }
            g2.dispose();
        }
    }
}
