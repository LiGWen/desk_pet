package com.deskpet;

import com.sun.jna.platform.win32.User32;

import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.Component;
import java.awt.GraphicsEnvironment;
import java.awt.MouseInfo;
import java.awt.PointerInfo;
import java.awt.Rectangle;
import java.util.Locale;
import java.util.Random;

/**
 * 应用主控：把配置、3D 视图 / 2D 精灵、状态机、窗口、输入法状态条、图鉴、气泡、托盘和主循环串起来。
 */
public class DeskPetApp implements PetController.Host, PetWindow.UiCallback {

    private final PetConfig cfg;
    private final Random rnd = new Random();
    private Rectangle workArea;
    private SpriteSet sprites;      // 仅 2D 模式
    private Pet3DView view;         // 仅 3D 模式
    private boolean use3D;
    private double zoom = 1.0;
    private int stageW, stageH;     // 当前桌宠画布尺寸（随 3D 缩放变化）
    private PetController controller;
    private PetWindow petWindow;
    private BubbleWindow bubble;
    private ImeHudWindow hud;
    private SkinGalleryWindow gallery;
    private TrayManager tray;
    private PetProgress progress;
    private ImeStatus imeStatus;
    private final TypingSpeedMeter speedMeter = new TypingSpeedMeter();
    private Timer timer;
    private long lastTickNanos;

    private boolean top;
    private boolean petVisible = true;
    private boolean trayAvailable;
    /** 全局键盘钩子当前是否在跑（即打字跟随是否生效）。 */
    private boolean typingOn;
    private boolean exiting;
    private int imeMode = ImeStatus.UNKNOWN;

    private long startedAtMs;
    private long lastHudSyncNanos;
    private long lastImePollNanos;
    private long lastSaveNanos;
    private long lastGalleryRefreshNanos;
    private long galleryClosedNanos;
    private String offWorkAnnouncedDay = "";
    /** 图鉴打开期间被“憋住”的一句话，等图鉴收起后再冒泡说出来。 */
    private String pendingSay;
    private boolean galleryButtonWasDown;
    private boolean mousePollingAvailable = true;
    private int tier5Keys;
    /** 桌宠画布顶边到宠物头顶的空白；3D 画布上方留白较多，状态条与气泡要跟着下移贴住头顶。 */
    private int hudCrownInset = 14;

    public DeskPetApp(PetConfig cfg) {
        this.cfg = cfg;
    }

    public void start() {
        workArea = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        top = cfg.alwaysOnTop;
        startedAtMs = System.currentTimeMillis();

        progress = new PetProgress(cfg.stateFile);
        use3D = cfg.render3D;
        if (use3D) {
            zoom = Math.max(Pet3DView.MIN_ZOOM, Math.min(Pet3DView.MAX_ZOOM, cfg.zoom));
            view = new Pet3DView(progress.equippedSkin(), zoom);
            view.setFxEnabled(cfg.fxEnabled);
            zoom = view.zoom();
            stageW = view.canvasW();
            stageH = view.canvasH();
        } else {
            sprites = SpriteLoader.load(cfg, progress.equippedSkin());
            stageW = sprites.canvasW;
            stageH = sprites.canvasH;
        }

        hudCrownInset = use3D ? Math.round(stageH * 0.19f) : 14;
        controller = new PetController(cfg, this);
        controller.setGeometry(workArea, stageW, stageH, cfg.groundMargin);

        bubble = new BubbleWindow(cfg, workArea);
        bubble.setAlwaysOnTop(top);

        petWindow = new PetWindow(controller, this, sprites, use3D);
        petWindow.setAlwaysOnTop(top);
        petWindow.setLocation(controller.x(), controller.y());
        petWindow.setVisible(true);

        hud = new ImeHudWindow(workArea, new ImeHudWindow.Callback() {
            @Override
            public void onHudClicked() {
                // 图鉴因点击状态条而失焦关闭时，不要立刻又被同一个点击重新打开
                if (System.nanoTime() - galleryClosedNanos < 300_000_000L) return;
                openGallery();
            }

            @Override
            public void onHudMenu(Component invoker, int x, int y) {
                showContextMenu(invoker, x, y);
            }
        });
        hud.setAlwaysOnTop(top);
        hud.showHud();
        hud.followPet(controller.x(), controller.y(), stageW, stageH, hudCrownInset);
        syncBubbleLift();

        gallery = new SkinGalleryWindow(new SkinGalleryWindow.Listener() {
            @Override
            public void onEquip(PetSkin skin) {
                if (progress.isUnlocked(skin)) {
                    equipSkin(skin);
                } else {
                    gallery.refresh();
                }
            }

            @Override
            public void onClosed() {
                galleryClosedNanos = System.nanoTime();
                String pending = pendingSay;
                pendingSay = null;
                if (pending != null && petVisible && !exiting) {
                    bubble.showText(pending, cfg.bubbleMillis);
                }
            }
        });

        tray = new TrayManager();
        trayAvailable = tray.install(this, trayIconImage());

        imeStatus = new ImeStatus();
        if (cfg.typingEnabled) {
            startTypingHook();
        } else {
            typingOn = false;
        }
        syncHudStats();
        syncHudSpeed();
        pollIme();
        syncTray();

        lastTickNanos = System.nanoTime();
        lastHudSyncNanos = lastTickNanos;
        lastImePollNanos = lastTickNanos;
        lastSaveNanos = lastTickNanos;
        lastGalleryRefreshNanos = lastTickNanos;
        timer = new Timer(Math.max(10, 1000 / cfg.fps), e -> tick());
        timer.start();

        // 开场打个招呼（顺便告诉用户：只数按键，不记内容）
        Timer greet = new Timer(1400, e -> {
            ((Timer) e.getSource()).stop();
            if (exiting || !petVisible || gallery.isOpened()) return;
            String hi;
            if (typingOn && use3D) {
                hi = "我是 3D 桌宠！滚轮缩放、右键拖动旋转、双击放技能～打字我会拍爪，只数按键不记内容！";
            } else if (typingOn) {
                hi = "噼里啪啦敲键盘，我会跟着拍爪子哦～只数按键，不记内容！";
            } else if (cfg.typingEnabled) {
                hi = "键盘小助手没连上，我先安静陪着你吧～";
            } else {
                hi = "今天也一起加油吧～（打字跟随已在右键菜单里暂停）";
            }
            bubble.showText(hi, 5600);
        });
        greet.setRepeats(false);
        greet.start();
    }

    private java.awt.image.BufferedImage trayIconImage() {
        if (use3D) return Pet3DView.happyPreview(progress.equippedSkin(), 64);
        return sprites.idle().frames.get(0).image;
    }

    // ---------------- 打字跟随 ----------------

    private void startTypingHook() {
        boolean ok = TypingHook.start(new TypingHook.Listener() {
            @Override
            public void onKeyPressed(int vkCode, String label, long nanoTime) {
                // 钩子线程只做转发，所有 UI / 统计逻辑都回到 EDT
                SwingUtilities.invokeLater(() -> handleKey(label, nanoTime));
            }
        });
        typingOn = ok;
        if (!ok) {
            System.err.println("[deskpet] typing hook unavailable: " + TypingHook.lastError());
        }
    }

    private void handleKey(String label, long nanoTime) {
        if (exiting || !typingOn || !petVisible) return;
        long nowMs = System.currentTimeMillis();
        controller.onTypingActivity(nowMs);

        int oldTier = speedMeter.tier();
        speedMeter.onKey(nanoTime);
        handleTierChange(oldTier);

        // 5 档持续输出：每 26 键自动放一个小技能，保持热闹
        if (speedMeter.tier() >= 5) {
            tier5Keys++;
            if (tier5Keys >= 26) {
                tier5Keys = 0;
                randomSkillInternal(false);
            }
        } else {
            tier5Keys = 0;
        }

        PetProgress.KeyResult res = progress.onKey(nanoTime);
        hud.setLastKey(label);
        syncHudStats();
        syncHudSpeed();
        if (gallery.isOpened()) {
            gallery.refresh();
        }
        if (res.newlyUnlockedSkin >= 0) {
            PetSkin skin = PetSkin.byIndex(res.newlyUnlockedSkin);
            progress.save();
            say("升级啦！Lv." + res.level + " 解锁「" + skin.displayName + "」，点状态条换装～");
        } else if (res.level > res.levelBefore) {
            progress.save();
            say("升到 Lv." + res.level + " 啦，手速真稳！");
        }
    }

    /** 右键菜单 / 托盘：开关打字跟随；关闭时会真正卸载全局键盘钩子。 */
    public void setTyping(boolean on) {
        if (on == typingOn) {
            syncTray();
            return;
        }
        if (on) {
            startTypingHook();
            if (typingOn) {
                pollIme();
                say("键盘小助手回来啦，继续拍爪子！");
            } else {
                say("键盘监听没启动成功，我先安静陪着你～");
            }
        } else {
            TypingHook.stop();
            typingOn = false;
            progress.resetCombo();
            speedMeter.reset();
            tier5Keys = 0;
            if (view != null) view.setTypingTier(1, false);
            say("好，我先不打拍子啦～");
        }
        syncHudStats();
        syncHudSpeed();
        syncTray();
    }

    // ---------------- 五档手速 ----------------

    private void handleTierChange(int oldTier) {
        int nt = speedMeter.tier();
        if (nt == oldTier) return;
        if (nt > oldTier) {
            if (use3D && view != null) {
                if (cfg.fxEnabled) view.celebrateTier(nt);
                if (nt >= 4) {
                    view.triggerSkill(nt >= 5 ? Pet3DView.Skill.STARS : Pet3DView.Skill.JUMP);
                }
            }
            String msg = tierUpMessage(nt);
            if (msg != null) say(msg);
        } else if (nt < 5) {
            tier5Keys = 0;
        }
        syncHudSpeed();
    }

    private static String tierUpMessage(int tier) {
        switch (tier) {
            case 2: return "手速档位 2 · 轻快！节奏不错哦～";
            case 3: return "手速档位 3 · 起飞～我跟上你的节奏啦！";
            case 4: return "手速档位 4 · 疾风！呼——要飞起来啦！";
            case 5: return "手速档位 5 · 超神！火力全开，星星都亮啦★";
            default: return null;
        }
    }

    private void syncHudSpeed() {
        if (hud == null) return;
        boolean active = typingOn && petVisible && controller != null && controller.state() == PetState.TYPE;
        hud.setSpeed(speedMeter.tier(), speedMeter.label(), speedMeter.kpm(), speedMeter.tierProgress(), active);
    }

    // ---------------- 主循环 ----------------

    private void tick() {
        if (exiting) return;
        long now = System.nanoTime();
        int dt = (int) Math.max(1, Math.min(60, (now - lastTickNanos) / 1_000_000L));
        lastTickNanos = now;

        // 图鉴不抢焦点，所以用全局鼠标键状态判断“点了外面”，点外面就收起
        if (gallery.isOpened()) checkGalleryOutsideClick();
        // 图鉴打开时暂停桌宠行为，免得它趁你看图鉴时自己溜达到别处
        if (!gallery.isOpened()) controller.tick(dt);

        int px = controller.x();
        int py = controller.y();
        if (petVisible) {
            if (petWindow.getX() != px || petWindow.getY() != py) {
                petWindow.setLocation(px, py);
            }
            if (use3D) {
                boolean active = typingOn && controller.state() == PetState.TYPE;
                view.setPose(controller.state(), controller.stateElapsedMs(), controller.tapFrame(), controller.facingLeft());
                view.setTypingTier(speedMeter.tier(), active);
                view.tick(dt);
                petWindow.setLive3DFrame(view.render());
            } else {
                PetState st = controller.state();
                Sprite sp = sprites.get(st);
                int idx;
                if (st == PetState.TYPE && sprites.isDedicated(PetState.TYPE)) {
                    idx = Math.min(controller.tapFrame(), sp.frames.size() - 1);
                } else {
                    boolean loop = !(st == PetState.REACT || st == PetState.FALL);
                    idx = sp.indexAt(controller.stateElapsedMs(), loop);
                }
                petWindow.setFrame(sp, idx, controller.facingLeft());
            }
            hud.followPet(px, py, stageW, stageH, hudCrownInset);
        }
        bubble.followPet(px, py, stageW, stageH);

        // 约 12Hz 的轻量同步：连击衰减、手速档位、状态条、键帽高亮
        if (now - lastHudSyncNanos >= 80_000_000L) {
            lastHudSyncNanos = now;
            progress.idleCheck(now);
            if (typingOn) {
                int oldTier = speedMeter.tier();
                speedMeter.update(now);
                handleTierChange(oldTier);
            } else if (speedMeter.tier() != 1) {
                speedMeter.reset();
            }
            hud.tick();
            syncHudStats();
            syncHudSpeed();
            if (gallery.isOpened() && now - lastGalleryRefreshNanos >= 20_000_000_000L) {
                lastGalleryRefreshNanos = now;
                gallery.refresh();
            }
        }
        // 输入法中 / 英状态每 300ms 查一次
        if (now - lastImePollNanos >= 300_000_000L) {
            lastImePollNanos = now;
            pollIme();
        }
        // 每 5 秒保存一次成长记录
        if (now - lastSaveNanos >= 5_000_000_000L) {
            lastSaveNanos = now;
            progress.saveIfDirty();
        }
        checkOffWork(System.currentTimeMillis());
    }

    private void syncHudStats() {
        if (hud == null || progress == null) return;
        hud.setTypingEnabled(typingOn);
        hud.setStats(progress.todayKeys(), progress.level(), progress.levelProgress(),
                progress.combo(), progress.onFire());
    }

    private void pollIme() {
        if (imeStatus == null || hud == null) return;
        int r = imeStatus.query();
        if (r == ImeStatus.CHINESE || r == ImeStatus.ENGLISH) {
            imeMode = r;
            hud.setMode(imeMode);
        } else if (r == ImeStatus.UNKNOWN && !imeStatus.isAvailable()) {
            imeMode = ImeStatus.UNKNOWN;
            hud.setMode(imeMode);
        }
        // SELF（点到了自己的窗口）或暂时查不到时，沿用上一次的状态，避免闪烁
    }

    private void checkOffWork(long nowMs) {
        if (cfg.offWorkTime == null || cfg.offWorkTime.trim().isEmpty()) return;
        String today = java.time.LocalDate.now().toString();
        if (today.equals(offWorkAnnouncedDay)) return;
        if (OffWorkClock.justCrossed(cfg.offWorkTime, startedAtMs, nowMs)) {
            offWorkAnnouncedDay = today;
            say("下班时间到啦！今天也辛苦啦～");
            if (gallery.isOpened()) gallery.refresh();
        }
    }

    // ---------------- 3D 视角 / 缩放 / 技能 ----------------

    private static double clampZoom(double z) {
        z = Math.round(z * 10.0) / 10.0;
        return Math.max(Pet3DView.MIN_ZOOM, Math.min(Pet3DView.MAX_ZOOM, z));
    }

    /** 滚轮缩放：rotation < 0 放大，> 0 缩小；以脚底为锚点，不会瞬移。 */
    private void zoomByWheel(int rotation) {
        if (!use3D || view == null) return;
        double dir = rotation < 0 ? 1 : -1;
        setZoomInternal(clampZoom(zoom + dir * Pet3DView.ZOOM_STEP), false);
    }

    private void setZoomInternal(double target, boolean announce) {
        if (!use3D || view == null) return;
        double nz = clampZoom(target);
        if (Math.abs(nz - zoom) < 0.001) {
            if (announce) say("已经到缩放极限啦（" + Math.round(zoom * 100) + "%）");
            return;
        }
        if (!view.setZoom(nz)) return;
        zoom = view.zoom();
        stageW = view.canvasW();
        stageH = view.canvasH();
        hudCrownInset = Math.round(stageH * 0.19f);
        controller.resize(stageW, stageH, cfg.groundMargin);
        petWindow.setLiveFrameSize(stageW, stageH);
        petWindow.setLocation(controller.x(), controller.y());
        hud.followPet(controller.x(), controller.y(), stageW, stageH, hudCrownInset);
        bubble.followPet(controller.x(), controller.y(), stageW, stageH);
        if (announce) {
            say("3D 团子缩放 " + Math.round(zoom * 100) + "%");
        }
    }

    private void resetRotation() {
        if (use3D && view != null) {
            view.resetRotation();
            say("转回来啦～");
        }
    }

    /** 双击 / 托盘 / 菜单：随机放一个互动小技能。 */
    public void randomSkill() {
        randomSkillInternal(true);
    }

    private void randomSkillInternal(boolean announce) {
        if (!use3D || view == null) {
            if (announce) controller.poke();
            return;
        }
        Pet3DView.Skill s = Pet3DView.SKILLS[rnd.nextInt(Pet3DView.SKILLS.length)];
        triggerSkill(s, announce);
    }

    private void triggerSkill(Pet3DView.Skill s, boolean announce) {
        if (!use3D || view == null || s == null) return;
        view.triggerSkill(s);
        if (announce) {
            switch (s) {
                case SPIN: say("转圈圈～看我转得圆不圆！"); break;
                case JUMP: say("蹦蹦高！接住我呀～"); break;
                case HEARTS: say("爱心发射！biu biu～"); break;
                case STARS: say("星星魔法，今天也会闪闪发光！"); break;
                case ROLL: say("滚来滚去～咕噜咕噜！"); break;
                default: break;
            }
        }
    }

    private void setFx(boolean on) {
        cfg.fxEnabled = on;
        if (view != null) view.setFxEnabled(on);
        if (on && view != null && use3D) view.celebrateTier(3);
        say(on ? "粒子特效打开啦～" : "粒子特效先关掉，省点性能～");
    }

    // ---------------- 皮肤 ----------------

    /** 右键菜单 / 托盘 / 状态条：打开或收起团子图鉴。 */
    public void openGallery() {
        if (gallery == null || !petVisible) return;
        if (gallery.isOpened()) {
            gallery.close();
            return;
        }
        pendingSay = null;
        bubble.hideNow();
        lastGalleryRefreshNanos = System.nanoTime();
        galleryButtonWasDown = true; // 忽略“打开图鉴的那一下”还按着的鼠标键
        gallery.setAlwaysOnTop(top);
        gallery.open(workArea, controller.x(), controller.y(), stageW, progress, cfg.offWorkTime);
    }

    private void checkGalleryOutsideClick() {
        if (!mousePollingAvailable || !TypingHook.isSupported()) return;
        try {
            boolean down = isAsyncDown(0x01) || isAsyncDown(0x02) || isAsyncDown(0x04);
            if (down && !galleryButtonWasDown) {
                PointerInfo pi = MouseInfo.getPointerInfo();
                if (pi != null && gallery.isOpened() && !gallery.getBounds().contains(pi.getLocation())) {
                    galleryButtonWasDown = true;
                    gallery.close();
                    return;
                }
            }
            galleryButtonWasDown = down;
        } catch (Throwable t) {
            mousePollingAvailable = false;
        }
    }

    private static boolean isAsyncDown(int vk) {
        return (User32.INSTANCE.GetAsyncKeyState(vk) & 0x8000) != 0;
    }

    private void equipSkin(PetSkin skin) {
        if (!progress.isUnlocked(skin)) return;
        boolean changed = progress.equippedSkin() != skin;
        if (!changed) {
            if (gallery != null) gallery.refresh();
            return;
        }
        try {
            progress.setEquippedSkin(skin);
            if (use3D) {
                view = new Pet3DView(skin, zoom);
                view.setFxEnabled(cfg.fxEnabled);
                stageW = view.canvasW();
                stageH = view.canvasH();
                hudCrownInset = Math.round(stageH * 0.19f);
                controller.resize(stageW, stageH, cfg.groundMargin);
                petWindow.setLiveFrameSize(stageW, stageH);
            } else {
                SpriteSet ns = SpriteLoader.load(cfg, skin);
                sprites = ns;
                stageW = ns.canvasW;
                stageH = ns.canvasH;
                hudCrownInset = 14;
                petWindow.applySprites(ns);
                controller.setGeometry(workArea, ns.canvasW, ns.canvasH, cfg.groundMargin);
            }
            petWindow.setLocation(controller.x(), controller.y());
            hud.followPet(controller.x(), controller.y(), stageW, stageH, hudCrownInset);
            bubble.followPet(controller.x(), controller.y(), stageW, stageH);
            if (trayAvailable) tray.setIcon(trayIconImage());
            progress.save();
            if (gallery != null) gallery.refresh();
            syncHudStats();
            syncHudSpeed();
            say("换上新造型「" + skin.displayName + "」～");
        } catch (Exception e) {
            say("换装失败了，先保持原样");
        }
    }

    // ---------------- PetController.Host ----------------

    @Override
    public void say(String text) {
        if (!petVisible || exiting) return;
        if (gallery != null && gallery.isOpened()) {
            pendingSay = text;
            return;
        }
        bubble.showText(text, cfg.bubbleMillis);
    }

    // ---------------- 菜单 / 托盘动作 ----------------

    public void setFollow(boolean on) {
        controller.setFollowMode(on);
        syncTray();
    }

    public void setTop(boolean on) {
        top = on;
        if (petWindow != null) petWindow.setAlwaysOnTop(on);
        if (bubble != null) bubble.setAlwaysOnTop(on);
        if (hud != null) hud.setAlwaysOnTop(on);
        if (gallery != null) gallery.setAlwaysOnTop(on);
        syncTray();
    }

    public void speak() {
        controller.speakRandom();
    }

    public void nap() {
        controller.sleepNow();
    }

    public void toggleVisible() {
        petVisible = !petVisible;
        if (petVisible) {
            petWindow.setLocation(controller.x(), controller.y());
            petWindow.setVisible(true);
            hud.showHud();
            hud.followPet(controller.x(), controller.y(), stageW, stageH, hudCrownInset);
            pollIme();
            syncHudStats();
            syncHudSpeed();
        } else {
            bubble.hideNow();
            if (gallery.isOpened()) gallery.close();
            hud.hideHud();
            petWindow.setVisible(false);
            progress.resetCombo();
            speedMeter.reset();
            tier5Keys = 0;
            if (view != null) view.setTypingTier(1, false);
            syncHudStats();
            syncHudSpeed();
        }
        syncBubbleLift();
        syncTray();
    }

    public void reload() {
        try {
            if (use3D) {
                view = new Pet3DView(progress.equippedSkin(), zoom);
                view.setFxEnabled(cfg.fxEnabled);
                stageW = view.canvasW();
                stageH = view.canvasH();
                hudCrownInset = Math.round(stageH * 0.19f);
                controller.resize(stageW, stageH, cfg.groundMargin);
                petWindow.setLiveFrameSize(stageW, stageH);
            } else {
                SpriteSet ns = SpriteLoader.load(cfg, progress.equippedSkin());
                sprites = ns;
                stageW = ns.canvasW;
                stageH = ns.canvasH;
                hudCrownInset = 14;
                petWindow.applySprites(ns);
                controller.setGeometry(workArea, ns.canvasW, ns.canvasH, cfg.groundMargin);
            }
            petWindow.setLocation(controller.x(), controller.y());
            hud.followPet(controller.x(), controller.y(), stageW, stageH, hudCrownInset);
            if (trayAvailable) tray.setIcon(trayIconImage());
            say(use3D ? "3D 团子重新上线，视角已归位～" : "换个新造型~");
        } catch (Exception e) {
            say("素材加载失败，继续用现在的样子");
        }
    }

    public void exit() {
        if (exiting) return;
        exiting = true;
        if (timer != null) timer.stop();
        if (progress != null) progress.save();
        TypingHook.stop();
        if (gallery != null) gallery.dispose();
        if (tray != null) tray.remove();
        if (hud != null) hud.dispose();
        if (petWindow != null) petWindow.dispose();
        if (bubble != null) bubble.dispose();
        System.exit(0);
    }

    private void syncBubbleLift() {
        if (bubble != null) {
            bubble.setBottomLift(petVisible && hud != null && hud.isVisible() ? Math.max(0, ImeHudWindow.HUD_H + 16 - hudCrownInset) : 0);
        }
    }

    private void syncTray() {
        if (tray != null) tray.sync(controller.isFollowMode(), typingOn, top, petVisible);
    }

    // ---------------- PetWindow.UiCallback ----------------

    @Override
    public void onZoomWheel(int rotation) {
        zoomByWheel(rotation);
    }

    @Override
    public void onRotateDrag(int dx, int dy) {
        if (use3D && view != null) view.rotateBy(dx, dy);
    }

    @Override
    public void onDoubleClickSkill() {
        randomSkillInternal(true);
    }

    @Override
    public void showContextMenu(Component invoker, int x, int y) {
        JPopupMenu menu = new JPopupMenu();

        JCheckBoxMenuItem typing = new JCheckBoxMenuItem("打字跟随", typingOn);
        typing.setEnabled(TypingHook.isSupported());
        typing.addActionListener(e -> setTyping(typing.isSelected()));
        menu.add(typing);

        JCheckBoxMenuItem follow = new JCheckBoxMenuItem("跟随鼠标", controller.isFollowMode());
        follow.addActionListener(e -> setFollow(follow.isSelected()));
        menu.add(follow);

        JCheckBoxMenuItem topItem = new JCheckBoxMenuItem("始终置顶", top);
        topItem.addActionListener(e -> setTop(topItem.isSelected()));
        menu.add(topItem);

        menu.addSeparator();

        JMenuItem galleryItem = new JMenuItem(use3D ? "3D 团子图鉴 / 换装" : "团子图鉴 / 换装");
        galleryItem.addActionListener(e -> openGallery());
        menu.add(galleryItem);

        if (use3D) {
            JMenu interactive = new JMenu("3D 互动 · 技能与视角");
            JMenuItem random = new JMenuItem("随机放个技能（双击桌宠）");
            random.addActionListener(e -> randomSkill());
            interactive.add(random);
            interactive.addSeparator();
            for (final Pet3DView.Skill s : Pet3DView.SKILLS) {
                JMenuItem item = new JMenuItem(s.label);
                item.addActionListener(e -> triggerSkill(s, true));
                interactive.add(item);
            }
            interactive.addSeparator();
            JMenuItem zoomIn = new JMenuItem("放大（滚轮向上）");
            zoomIn.addActionListener(e -> setZoomInternal(zoom + Pet3DView.ZOOM_STEP, true));
            interactive.add(zoomIn);
            JMenuItem zoomOut = new JMenuItem("缩小（滚轮向下）");
            zoomOut.addActionListener(e -> setZoomInternal(zoom - Pet3DView.ZOOM_STEP, true));
            interactive.add(zoomOut);
            JMenuItem zoomMini = new JMenuItem("迷你 70%");
            zoomMini.addActionListener(e -> setZoomInternal(0.7, true));
            interactive.add(zoomMini);
            JMenuItem zoomStd = new JMenuItem("标准 100%");
            zoomStd.addActionListener(e -> setZoomInternal(1.0, true));
            interactive.add(zoomStd);
            JMenuItem zoomBig = new JMenuItem("大只 140%");
            zoomBig.addActionListener(e -> setZoomInternal(1.4, true));
            interactive.add(zoomBig);
            JMenuItem resetRot = new JMenuItem("旋转归位");
            resetRot.addActionListener(e -> resetRotation());
            interactive.add(resetRot);
            interactive.addSeparator();
            JCheckBoxMenuItem fxItem = new JCheckBoxMenuItem("粒子特效", cfg.fxEnabled);
            fxItem.addActionListener(e -> setFx(fxItem.isSelected()));
            interactive.add(fxItem);
            menu.add(interactive);
        }

        JMenuItem speak = new JMenuItem("说句话");
        speak.addActionListener(e -> speak());
        menu.add(speak);

        JMenuItem nap = new JMenuItem("打个盹");
        nap.addActionListener(e -> nap());
        menu.add(nap);

        JMenuItem reload = new JMenuItem("重新加载桌宠");
        reload.addActionListener(e -> reload());
        menu.add(reload);

        if (trayAvailable) {
            JMenuItem hide = new JMenuItem("隐藏桌宠");
            hide.addActionListener(e -> toggleVisible());
            menu.add(hide);
        }

        menu.addSeparator();

        JMenuItem note = new JMenuItem("只统计按键，不记录输入内容");
        note.setEnabled(false);
        menu.add(note);

        JMenuItem exit = new JMenuItem("退出");
        exit.addActionListener(e -> exit());
        menu.add(exit);

        menu.show(invoker, x, y);
    }
}
