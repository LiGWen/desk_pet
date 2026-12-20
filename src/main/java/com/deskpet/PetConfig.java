package com.deskpet;

import java.io.IOException;
import java.io.Reader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;

/**
 * 桌宠配置：内置默认值 + assets/pet/config.properties + assets/pet/messages.txt + 命令行参数。
 * 命令行参数优先级最高：
 * <pre>
 * --scale=1.5  --fps=60  --assets=path  --state=path
 * --3d / --2d  --zoom=1.2  --no-top  --no-typing  --no-fx  --wander=120  --off-work=18:00
 * </pre>
 */
public class PetConfig {

    public double scale = 1.0;
    public double walkSpeed = 70.0;
    public int sleepAfterSeconds = 20;
    public double followDistance = 80.0;
    public int bubbleMillis = 2800;
    public boolean alwaysOnTop = true;
    public boolean smoothScaling = true;
    public int groundMargin = 4;
    public int fps = 30;
    public double gravity = 2200.0;
    /** 是否启用全局打字跟随（只统计按键，不记录内容）。 */
    public boolean typingEnabled = true;
    /** 原地闲逛时围绕“家”左右活动的半径（像素）；0 表示不主动闲逛。 */
    public int wanderRadius = 140;
    /** 下班时间，格式 HH:mm；留空表示不提醒。 */
    public String offWorkTime = "18:00";

    // ---- 3D 与手速反馈 ----
    /** 是否使用 3D 团子（renderMode=3d）。改为 2d 可回到精灵帧模式，兼容自定义图片/GIF 素材。 */
    public boolean render3D = true;
    /** 3D 团子初始缩放，范围 0.6 ~ 2.0；运行中可用鼠标滚轮调整。 */
    public double zoom = 1.0;
    /** 是否显示技能/手速光环粒子（still 保留状态与表情变化）。 */
    public boolean fxEnabled = true;

    /** 成长记录保存位置。 */
    public Path stateFile = Paths.get(System.getProperty("user.home", "."), ".deskpet", "progress.properties");
    public Path assetsDir = Paths.get("assets", "pet");
    public final List<String> messages = new ArrayList<String>();

    public static final List<String> DEFAULT_MESSAGES = Arrays.asList(
            "喵？", "摸摸头~", "在忙什么呀？", "好无聊，陪我玩嘛", "记得喝口水呀",
            "今天也要加油哦", "别戳我啦 >_<", "工作辛苦啦~", "我一直在这里陪着你", "要不要休息一下？");

    public static PetConfig load(String[] args) {
        PetConfig cfg = new PetConfig();
        cfg.messages.addAll(DEFAULT_MESSAGES);
        boolean explicitAssets = false;
        if (args != null) {
            for (String arg : args) {
                if (arg.startsWith("--assets=")) {
                    cfg.assetsDir = Paths.get(arg.substring("--assets=".length()));
                    explicitAssets = true;
                } else if (arg.startsWith("--state=")) {
                    cfg.stateFile = Paths.get(arg.substring("--state=".length()));
                }
            }
        }
        if (!explicitAssets) {
            cfg.assetsDir = resolveDefaultAssetsDir();
        }
        cfg.loadProperties();
        cfg.loadMessages();
        if (args != null) {
            for (String arg : args) {
                if (arg.startsWith("--scale=")) {
                    try {
                        cfg.scale = Double.parseDouble(arg.substring("--scale=".length()));
                    } catch (NumberFormatException ignore) {
                    }
                } else if (arg.startsWith("--fps=")) {
                    try {
                        cfg.fps = Integer.parseInt(arg.substring("--fps=".length()));
                    } catch (NumberFormatException ignore) {
                    }
                } else if (arg.equals("--no-top")) {
                    cfg.alwaysOnTop = false;
                } else if (arg.equals("--no-typing")) {
                    cfg.typingEnabled = false;
                } else if (arg.equals("--no-fx")) {
                    cfg.fxEnabled = false;
                } else if (arg.equals("--3d")) {
                    cfg.render3D = true;
                } else if (arg.equals("--2d")) {
                    cfg.render3D = false;
                } else if (arg.startsWith("--zoom=")) {
                    try {
                        cfg.zoom = Double.parseDouble(arg.substring("--zoom=".length()));
                    } catch (NumberFormatException ignore) {
                    }
                } else if (arg.startsWith("--wander=")) {
                    try {
                        cfg.wanderRadius = Integer.parseInt(arg.substring("--wander=".length()));
                    } catch (NumberFormatException ignore) {
                    }
                } else if (arg.startsWith("--off-work=")) {
                    cfg.offWorkTime = arg.substring("--off-work=".length()).trim();
                }
            }
        }
        if (cfg.scale < 0.2) cfg.scale = 0.2;
        if (cfg.scale > 6.0) cfg.scale = 6.0;
        if (cfg.zoom < Pet3DView.MIN_ZOOM) cfg.zoom = Pet3DView.MIN_ZOOM;
        if (cfg.zoom > Pet3DView.MAX_ZOOM) cfg.zoom = Pet3DView.MAX_ZOOM;
        if (cfg.fps < 10) cfg.fps = 10;
        if (cfg.fps > 120) cfg.fps = 120;
        return cfg;
    }

    /**
     * 解析素材目录，兼容三种启动方式：
     * 1) 源码/构建目录运行（classes 或 out 目录的上一级有 assets/pet）；
     * 2) 项目根或 dist 目录运行 shaded jar；
     * 3) 安装后由 jpackage 启动器运行（app/desk-pet.jar 与 app/assets/pet 同目录，或 ../assets/pet）。
     * 也可用 -Ddeskpet.home=安装目录 或环境变量 DESKPET_HOME 显式指定。
     */
    public static Path resolveDefaultAssetsDir() {
        List<Path> candidates = new ArrayList<Path>();
        String home = System.getProperty("deskpet.home");
        if (home != null && !home.trim().isEmpty()) {
            candidates.add(Paths.get(home.trim(), "assets", "pet"));
            candidates.add(Paths.get(home.trim(), "app", "assets", "pet"));
        }
        String env = System.getenv("DESKPET_HOME");
        if (env != null && !env.trim().isEmpty()) {
            candidates.add(Paths.get(env.trim(), "assets", "pet"));
            candidates.add(Paths.get(env.trim(), "app", "assets", "pet"));
        }
        try {
            URI uri = PetConfig.class.getProtectionDomain().getCodeSource().getLocation().toURI();
            Path loc = Paths.get(uri);
            Path dir = Files.isDirectory(loc) ? loc : loc.getParent();
            if (dir != null) {
                candidates.add(dir.resolve("assets").resolve("pet"));
                candidates.add(dir.resolve("..").resolve("assets").resolve("pet"));
                candidates.add(dir.resolve("..").resolve("..").resolve("assets").resolve("pet"));
            }
        } catch (Throwable ignore) {
        }
        candidates.add(Paths.get("assets", "pet"));
        candidates.add(Paths.get("..", "assets", "pet"));
        for (Path p : candidates) {
            try {
                if (Files.isDirectory(p)) return p.normalize();
            } catch (Exception ignore) {
            }
        }
        return Paths.get("assets", "pet");
    }

    private void loadProperties() {
        Path file = assetsDir.resolve("config.properties");
        if (!Files.isRegularFile(file)) return;
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            p.load(r);
            scale = readDouble(p, "scale", scale);
            walkSpeed = readDouble(p, "walkSpeed", walkSpeed);
            sleepAfterSeconds = (int) readDouble(p, "sleepAfterSeconds", sleepAfterSeconds);
            followDistance = readDouble(p, "followDistance", followDistance);
            bubbleMillis = (int) readDouble(p, "bubbleMillis", bubbleMillis);
            alwaysOnTop = readBoolean(p, "alwaysOnTop", alwaysOnTop);
            smoothScaling = readBoolean(p, "smoothScaling", smoothScaling);
            groundMargin = (int) readDouble(p, "groundMargin", groundMargin);
            fps = (int) readDouble(p, "fps", fps);
            gravity = readDouble(p, "gravity", gravity);
            typingEnabled = readBoolean(p, "typingEnabled", typingEnabled);
            wanderRadius = Math.max(0, (int) readDouble(p, "wanderRadius", wanderRadius));
            fxEnabled = readBoolean(p, "fxEnabled", fxEnabled);
            zoom = readDouble(p, "zoom", zoom);
            String off = p.getProperty("offWorkTime");
            if (off != null) offWorkTime = off.trim();
            String state = p.getProperty("stateFile");
            if (state != null && !state.trim().isEmpty()) stateFile = Paths.get(state.trim());
            String mode = p.getProperty("renderMode");
            if (mode != null) {
                String m = mode.trim().toLowerCase();
                if (m.equals("2d") || m.equals("sprite") || m.equals("gif")) render3D = false;
                else if (m.equals("3d")) render3D = true;
            }
        } catch (IOException ignore) {
        }
    }

    private void loadMessages() {
        Path file = assetsDir.resolve("messages.txt");
        if (!Files.isRegularFile(file)) return;
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            List<String> out = new ArrayList<String>();
            for (String line : lines) {
                String s = line.trim();
                if (!s.isEmpty() && !s.startsWith("#")) out.add(s);
            }
            if (!out.isEmpty()) {
                messages.clear();
                messages.addAll(out);
            }
        } catch (IOException ignore) {
        }
    }

    private static double readDouble(Properties p, String key, double def) {
        String v = p.getProperty(key);
        if (v == null) return def;
        try {
            return Double.parseDouble(v.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static boolean readBoolean(Properties p, String key, boolean def) {
        String v = p.getProperty(key);
        if (v == null) return def;
        v = v.trim().toLowerCase();
        if (v.equals("true") || v.equals("1") || v.equals("yes")) return true;
        if (v.equals("false") || v.equals("0") || v.equals("no")) return false;
        return def;
    }
}
