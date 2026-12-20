package com.deskpet;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.Font;
import java.util.Enumeration;

/** 程序入口。 */
public class Main {

    public static void main(final String[] args) {
        final PetConfig cfg = PetConfig.load(args);
        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                try {
                    UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
                } catch (Exception ignore) {
                }
                applyUiFont(new Font("Microsoft YaHei", Font.PLAIN, 12));
                try {
                    new DeskPetApp(cfg).start();
                } catch (Throwable t) {
                    t.printStackTrace();
                    JOptionPane.showMessageDialog(null, "桌宠启动失败：" + t, "桌宠", JOptionPane.ERROR_MESSAGE);
                    System.exit(1);
                }
            }
        });
    }

    private static void applyUiFont(Font font) {
        Enumeration<Object> keys = UIManager.getDefaults().keys();
        while (keys.hasMoreElements()) {
            Object key = keys.nextElement();
            if (key instanceof String && key.toString().endsWith(".font")
                    && UIManager.get(key) instanceof Font) {
                UIManager.put(key, font);
            }
        }
    }
}
