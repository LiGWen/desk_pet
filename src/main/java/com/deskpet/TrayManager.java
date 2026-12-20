package com.deskpet;

import java.awt.CheckboxMenuItem;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.MenuItem;
import java.awt.PopupMenu;
import java.awt.RenderingHints;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.awt.image.BufferedImage;

/** 系统托盘图标与菜单。 */
public class TrayManager {

    private SystemTray tray;
    private TrayIcon icon;
    private CheckboxMenuItem typingItem;
    private CheckboxMenuItem followItem;
    private CheckboxMenuItem topItem;
    private MenuItem hideItem;

    public boolean install(final DeskPetApp app, BufferedImage spriteFrame) {
        if (!SystemTray.isSupported()) return false;
        try {
            PopupMenu pm = new PopupMenu();
            Font f = new Font("Microsoft YaHei", Font.PLAIN, 12);
            pm.setFont(f);

            typingItem = new CheckboxMenuItem("打字跟随");
            typingItem.addItemListener(e -> app.setTyping(typingItem.getState()));
            pm.add(typingItem);

            followItem = new CheckboxMenuItem("跟随鼠标");
            followItem.addItemListener(e -> app.setFollow(followItem.getState()));
            pm.add(followItem);

            topItem = new CheckboxMenuItem("始终置顶");
            topItem.addItemListener(e -> app.setTop(topItem.getState()));
            pm.add(topItem);

            pm.addSeparator();

            MenuItem galleryMenu = new MenuItem("团子图鉴 / 换装");
            galleryMenu.addActionListener(e -> app.openGallery());
            pm.add(galleryMenu);

            MenuItem speak = new MenuItem("说句话");
            speak.addActionListener(e -> app.speak());
            pm.add(speak);

            MenuItem nap = new MenuItem("打个盹");
            nap.addActionListener(e -> app.nap());
            pm.add(nap);

            MenuItem reload = new MenuItem("重新加载素材");
            reload.addActionListener(e -> app.reload());
            pm.add(reload);

            pm.addSeparator();

            hideItem = new MenuItem("隐藏桌宠");
            hideItem.addActionListener(e -> app.toggleVisible());
            pm.add(hideItem);

            MenuItem exit = new MenuItem("退出");
            exit.addActionListener(e -> app.exit());
            pm.add(exit);

            icon = new TrayIcon(toTrayImage(spriteFrame), "桌宠", pm);
            icon.setImageAutoSize(true);
            // 双击托盘图标切换显示 / 隐藏
            icon.addActionListener(e -> app.toggleVisible());
            tray = SystemTray.getSystemTray();
            tray.add(icon);
            return true;
        } catch (Exception e) {
            icon = null;
            return false;
        }
    }

    public void sync(boolean follow, boolean typing, boolean top, boolean petVisible) {
        if (icon == null) return;
        if (typingItem != null) typingItem.setState(typing);
        if (followItem != null) followItem.setState(follow);
        if (topItem != null) topItem.setState(top);
        if (hideItem != null) hideItem.setLabel(petVisible ? "隐藏桌宠" : "显示桌宠");
    }

    public void setIcon(BufferedImage frame) {
        if (icon != null && frame != null) icon.setImage(toTrayImage(frame));
    }

    public void remove() {
        if (tray != null && icon != null) {
            try {
                tray.remove(icon);
            } catch (Exception ignore) {
            }
        }
        icon = null;
    }

    public static BufferedImage toTrayImage(BufferedImage src) {
        int size = 16;
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        if (src == null) return out;
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        double s = Math.min((double) size / src.getWidth(), (double) size / src.getHeight());
        int w = Math.max(1, (int) Math.round(src.getWidth() * s));
        int h = Math.max(1, (int) Math.round(src.getHeight() * s));
        g.drawImage(src, (size - w) / 2, (size - h) / 2, w, h, null);
        g.dispose();
        return out;
    }
}
