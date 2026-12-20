package com.deskpet;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.MultipleGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * 3D 团子的实时视图：软件光栅化渲染（透视投影 + 顶点光照 + Z-buffer + 2x 超采样）、
 * 鼠标旋转/归位、缩放、5 个互动小技能与五档手速光环粒子。
 *
 * <p>渲染完全基于 Java2D 与纯 Java 数学，不依赖 OpenGL/JavaFX，打包后在任何带 Java 的 Windows 上都能跑。</p>
 */
final class Pet3DView {

    static final int BASE = 236;
    static final double MIN_ZOOM = 0.6;
    static final double MAX_ZOOM = 2.0;
    static final double ZOOM_STEP = 0.1;

    enum Skill {
        SPIN("转圈圈"), JUMP("蹦蹦高"), HEARTS("爱心发射"), STARS("星星魔法"), ROLL("滚来滚去");

        final String label;

        Skill(String label) {
            this.label = label;
        }
    }

    static final Skill[] SKILLS = Skill.values();
    private static final int[] SKILL_DURATION = {1200, 1050, 1500, 1600, 1300};

    // 相机与透视
    private static final float CAM_D = 8.0f;
    private static final float PIVOT_Y = 0.22f;
    private static final float KEY_X = -0.343f, KEY_Y = 0.647f, KEY_Z = 0.686f;
    private static final float FILL_X = 0.596f, FILL_Y = 0.099f, FILL_Z = 0.797f;
    private static final float HALF_X = -0.187f, HALF_Y = 0.352f, HALF_Z = 0.918f;

    // 粒子类型
    private static final int P_HEART = 0, P_STAR = 1, P_STAR4 = 2, P_NOTE = 3, P_CONFETTI = 4,
            P_ZZZ = 5, P_FLAME = 6, P_BOLT = 7, P_DUST = 8;

    private static final class Particle {
        int type;
        float x, y, vx, vy, g, drag;
        float size, rot, vr;
        float age, life;
        int color;
    }

    private final PetSkin skin;
    private final Random rnd = new Random();
    private final MeshBuilder mesh = new MeshBuilder();
    private final List<Particle> particles = new ArrayList<Particle>();

    private double zoom;
    private int canvasW, canvasH;

    // 状态输入
    private PetState state = PetState.IDLE;
    private long stateElapsedMs;
    private int tapSide = -1;
    private boolean facingLeft;
    private int typingTier = 1;
    private boolean typingActive;
    private float walkPhase;

    // 交互：旋转、缩放、技能
    private float userYaw, userPitch;
    private float autoYaw;
    private long lastRotateAtMs = -100000L;
    private Skill activeSkill;
    private long skillStartMs;
    private int skillDuration;
    private long lastSkillSpawnMs;
    private boolean skillLanded;
    private long clockMs;

    // 粒子计时
    private long lastAmbientMs = -100000L, lastZzzMs = -100000L, lastTapFxMs = -100000L;
    private int lastTapSide = -1;
    private boolean fxEnabled = true;

    // 渲染工作缓冲（复用，减少 GC）
    private float[] zbuf = new float[0];
    private int[] cbuf = new int[0];

    Pet3DView(PetSkin skin, double zoom) {
        this.skin = skin == null ? PetSkin.CREAM : skin;
        setZoomInternal(zoom);
    }

    // ---------------- 查询 / 缩放 ----------------

    PetSkin skin() {
        return skin;
    }

    double zoom() {
        return zoom;
    }

    int canvasW() {
        return canvasW;
    }

    int canvasH() {
        return canvasH;
    }

    private void setZoomInternal(double z) {
        double clamped = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, z));
        zoom = Math.round(clamped * 100.0) / 100.0;
        canvasW = (int) Math.round(BASE * zoom);
        canvasH = canvasW;
    }

    /** 返回是否真的变化了。 */
    boolean setZoom(double z) {
        double old = zoom;
        int ow = canvasW, oh = canvasH;
        setZoomInternal(z);
        return old != zoom || ow != canvasW || oh != canvasH;
    }

    float userYaw() {
        return userYaw;
    }

    float userPitch() {
        return userPitch;
    }

    boolean isUserRotated() {
        return Math.abs(userYaw) > 0.5f || Math.abs(userPitch) > 0.5f;
    }

    void setPose(PetState st, long elapsedMs, int tap, boolean faceLeft) {
        this.state = st == null ? PetState.IDLE : st;
        this.stateElapsedMs = Math.max(0, elapsedMs);
        this.tapSide = tap;
        this.facingLeft = faceLeft;
    }

    void setTypingTier(int tier, boolean active) {
        this.typingTier = Math.max(1, Math.min(5, tier));
        this.typingActive = active;
    }

    /** 关闭后不再产生新粒子/光环，但技能动作与表情仍保留。 */
    void setFxEnabled(boolean enabled) {
        this.fxEnabled = enabled;
        if (!enabled) particles.clear();
    }

    // ---------------- 旋转 ----------------

    /** 右键拖动：按屏幕像素增量旋转 3D 团子。 */
    void rotateBy(float dxPixels, float dyPixels) {
        userYaw = normalizeAngle(userYaw + dxPixels * 0.65f);
        userPitch = Math.max(-32f, Math.min(40f, userPitch + dyPixels * 0.45f));
        lastRotateAtMs = clockMs;
    }

    void nudgeRotation(float dYaw, float dPitch) {
        rotateBy(dYaw / 0.65f, dPitch / 0.45f);
    }

    void resetRotation() {
        userYaw = 0;
        userPitch = 0;
        lastRotateAtMs = -100000L;
    }

    private static float normalizeAngle(float a) {
        while (a > 180f) a -= 360f;
        while (a < -180f) a += 360f;
        return a;
    }

    // ---------------- 技能 ----------------

    void triggerSkill(Skill s) {
        if (s == null) return;
        activeSkill = s;
        skillStartMs = clockMs;
        skillDuration = SKILL_DURATION[s.ordinal()];
        lastSkillSpawnMs = 0;
        skillLanded = false;
        // 立刻给一小波粒子，点击就有反馈
        if (s == Skill.HEARTS) {
            for (int i = 0; i < 6; i++) spawnHeart(0.5f, 0.5f);
        } else if (s == Skill.STARS) {
            for (int i = 0; i < 8; i++) spawnStarOrbit((float) (Math.PI * 2 * i / 8), 0);
        } else if (s == Skill.SPIN) {
            for (int i = 0; i < 6; i++) spawnSparkAround();
        } else if (s == Skill.JUMP) {
            for (int i = 0; i < 4; i++) spawnDust(0.5f + (rnd.nextFloat() - 0.5f) * 0.3f, 0.8f);
        }
    }

    boolean isSkillActive() {
        return activeSkill != null && clockMs - skillStartMs < skillDuration;
    }

    Skill activeSkill() {
        return isSkillActive() ? activeSkill : null;
    }

    /** 升档庆祝：不同档位冒出不同的粒子。 */
    void celebrateTier(int tier) {
        if (tier <= 1) return;
        spawnBurstAt(0.5f, 0.5f, Math.min(18, 4 + tier * 3), tier);
    }

    private void spawnBurstAt(float cx, float cy, int n, int tier) {
        for (int i = 0; i < n; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            float sp = 0.14f + rnd.nextFloat() * 0.22f;
            int type;
            int col;
            if (tier <= 2) {
                type = P_NOTE;
                col = new int[]{0x4A9BF0, 0x7C6CF5, 0x39B6C9}[rnd.nextInt(3)];
            } else if (tier == 3) {
                type = (i % 3 == 0) ? P_STAR : P_STAR4;
                col = new int[]{0x2BB89A, 0x4A9BF0, 0x8A7CFF}[rnd.nextInt(3)];
            } else if (tier == 4) {
                type = (i % 2 == 0) ? P_STAR : P_HEART;
                col = new int[]{0xFF9F43, 0xFF6B5A, 0xFFD24A}[rnd.nextInt(3)];
            } else {
                type = i % 3 == 0 ? P_HEART : (i % 3 == 1 ? P_STAR : P_CONFETTI);
                col = new int[]{0xFFD24A, 0xFF6F9C, 0x4AC8FF, 0x8A7CFF, 0xFF9F43}[rnd.nextInt(5)];
            }
            addParticle(type, cx + (rnd.nextFloat() - 0.5f) * 0.2f, cy + (rnd.nextFloat() - 0.5f) * 0.2f,
                    (float) Math.cos(a) * sp, (float) Math.sin(a) * sp - 0.08f, 0.05f, 0.8f,
                    11f + rnd.nextFloat() * 8f, col, (rnd.nextFloat() - 0.5f) * 4f);
        }
    }

    // ---------------- 每帧推进 ----------------

    void tick(int dtMs) {
        if (dtMs <= 0) return;
        clockMs += dtMs;
        float dt = dtMs / 1000f;

        if (state == PetState.WALK) walkPhase += dtMs * 0.011f;

        float targetYaw = state == PetState.WALK || state == PetState.FALL ? (facingLeft ? -15f : 15f) : 0f;
        autoYaw += (targetYaw - autoYaw) * Math.min(1f, dt * 6.5f);

        // 手动旋转后 8 秒没有继续拖动：慢慢回正
        if (activeSkill == null && clockMs - lastRotateAtMs > 8000 && (userYaw != 0 || userPitch != 0)) {
            double k = 1.0 - Math.exp(-dtMs / 650.0);
            userYaw += (float) ((0 - userYaw) * k);
            userPitch += (float) ((0 - userPitch) * k);
            if (Math.abs(userYaw) < 0.15f) userYaw = 0;
            if (Math.abs(userPitch) < 0.15f) userPitch = 0;
        }

        // 拍爪键帽变化 -> 小火花
        if (state == PetState.TYPE && tapSide >= 0 && tapSide != lastTapSide) {
            lastTapSide = tapSide;
            spawnTapSpark();
        } else if (state != PetState.TYPE) {
            lastTapSide = -1;
        }

        tickSkillSpawn();
        tickAmbientSpawn();

        // 粒子推进
        for (Iterator<Particle> it = particles.iterator(); it.hasNext(); ) {
            Particle p = it.next();
            p.age += dt;
            if (p.age >= p.life) {
                it.remove();
                continue;
            }
            p.vy += p.g * dt;
            if (p.drag > 0) {
                float f = Math.max(0f, 1f - p.drag * dt);
                p.vx *= f;
                p.vy *= f;
            }
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.rot += p.vr * dt;
            if (p.x < -0.2f || p.x > 1.2f || p.y < -0.25f || p.y > 1.3f) it.remove();
        }
        while (particles.size() > 150) particles.remove(0);
    }

    private void tickSkillSpawn() {
        if (activeSkill == null) return;
        long elapsed = clockMs - skillStartMs;
        if (elapsed >= skillDuration) {
            activeSkill = null;
            return;
        }
        float u = elapsed / (float) skillDuration;
        if (!skillLanded && u >= 0.84f) {
            skillLanded = true;
            if (activeSkill == Skill.JUMP) {
                for (int i = 0; i < 9; i++) spawnDust(0.5f + (rnd.nextFloat() - 0.5f) * 0.36f, 0.82f + rnd.nextFloat() * 0.03f);
            } else if (activeSkill == Skill.ROLL) {
                for (int i = 0; i < 5; i++) spawnDust(0.5f + (rnd.nextFloat() - 0.5f) * 0.3f, 0.82f);
            }
        }
        if (elapsed - lastSkillSpawnMs < 42) return;
        lastSkillSpawnMs = elapsed;
        switch (activeSkill) {
            case HEARTS:
                spawnHeart(0.5f + (rnd.nextFloat() - 0.5f) * 0.12f, 0.54f + (rnd.nextFloat() - 0.5f) * 0.08f);
                if (rnd.nextBoolean()) spawnHeart(0.5f + (rnd.nextFloat() - 0.5f) * 0.2f, 0.52f);
                break;
            case STARS: {
                float ang = (elapsed % 700) / 700f * (float) (Math.PI * 2);
                spawnStarOrbit(ang, 0);
                if (rnd.nextInt(3) == 0) spawnSparkAround();
                break;
            }
            case SPIN:
                spawnSparkAround();
                break;
            case JUMP:
                if (rnd.nextInt(3) == 0) spawnSparkAround();
                break;
            case ROLL:
                spawnDust(0.5f + (rnd.nextFloat() - 0.5f) * 0.28f, 0.83f);
                break;
            default:
                break;
        }
    }

    private void tickAmbientSpawn() {
        if (state == PetState.SLEEP && clockMs - lastZzzMs > 1050) {
            lastZzzMs = clockMs;
            Particle p = addParticle(P_ZZZ, 0.67f + rnd.nextFloat() * 0.03f, 0.33f + rnd.nextFloat() * 0.03f,
                    0.055f, -0.085f, 0f, 0.1f, 2.2f, 0x8792BC, 0f);
            p.size = 15f;
        }
        if (!typingActive || state != PetState.TYPE || typingTier <= 1) return;
        long elapsed = clockMs - lastAmbientMs;
        switch (typingTier) {
            case 2:
                if (elapsed > 470) {
                    lastAmbientMs = clockMs;
                    Particle p = addParticle(P_NOTE, 0.68f + rnd.nextFloat() * 0.08f, 0.42f, 0.035f, -0.15f, 0f, 0.12f, 1.25f,
                            new int[]{0x4A9BF0, 0x7C6CF5, 0x39B6C9}[rnd.nextInt(3)], 0f);
                    p.size = 14f;
                }
                break;
            case 3:
                if (elapsed > 155) {
                    lastAmbientMs = clockMs;
                    if (rnd.nextInt(4) == 0) {
                        Particle p = addParticle(P_NOTE, 0.68f + rnd.nextFloat() * 0.08f, 0.42f, 0.03f, -0.15f, 0f, 0.12f, 1.1f,
                                0x39B6C9, 0f);
                        p.size = 13f;
                    } else {
                        addParticle(P_STAR4, 0.28f + rnd.nextFloat() * 0.46f, 0.36f + rnd.nextFloat() * 0.38f,
                                (rnd.nextFloat() - 0.5f) * 0.12f, -0.10f - rnd.nextFloat() * 0.08f, 0f, 0.08f, 0.85f,
                                new int[]{0x2BB89A, 0x4A9BF0, 0x72E0D1}[rnd.nextInt(3)], 2f);
                    }
                }
                break;
            case 4:
                if (elapsed > 62) {
                    lastAmbientMs = clockMs;
                    float fx = 0.5f + (rnd.nextFloat() - 0.5f) * 0.34f;
                    Particle fl = addParticle(P_FLAME, fx, 0.80f + rnd.nextFloat() * 0.04f, (rnd.nextFloat() - 0.5f) * 0.07f,
                            -0.34f - rnd.nextFloat() * 0.16f, -0.25f, 0.25f, 0.48f,
                            new int[]{0xFF8A3D, 0xFFB23E, 0xFF6A3D, 0xFFD24A}[rnd.nextInt(4)], 0f);
                    fl.size = 13f + rnd.nextFloat() * 6f;
                    if (rnd.nextInt(6) == 0) {
                        Particle b = addParticle(P_BOLT, 0.24f + rnd.nextFloat() * 0.52f, 0.45f + rnd.nextFloat() * 0.25f,
                                (rnd.nextFloat() - 0.5f) * 0.1f, -0.1f, 0f, 0.1f, 0.38f, 0xFFC93C, 0f);
                        b.size = 15f;
                    }
                }
                break;
            case 5:
                if (elapsed > 58) {
                    lastAmbientMs = clockMs;
                    int r = rnd.nextInt(6);
                    int[] cols = {0xFFD24A, 0xFF6F9C, 0x4AC8FF, 0x8A7CFF, 0xFF9F43, 0x4ADEB0};
                    if (r == 0 || r == 1) {
                        spawnHeart(0.5f + (rnd.nextFloat() - 0.5f) * 0.35f, 0.5f + (rnd.nextFloat() - 0.5f) * 0.25f);
                    } else if (r == 2) {
                        Particle c = addParticle(P_CONFETTI, 0.5f + (rnd.nextFloat() - 0.5f) * 0.5f, 0.22f,
                                (rnd.nextFloat() - 0.5f) * 0.1f, 0.08f + rnd.nextFloat() * 0.12f, 0.04f, 0.2f, 1.3f,
                                cols[rnd.nextInt(cols.length)], 3f + rnd.nextFloat() * 3f);
                        c.size = 10f + rnd.nextFloat() * 5f;
                    } else if (r == 3) {
                        Particle fl = addParticle(P_FLAME, 0.5f + (rnd.nextFloat() - 0.5f) * 0.34f, 0.82f,
                                (rnd.nextFloat() - 0.5f) * 0.06f, -0.34f, -0.2f, 0.2f, 0.42f,
                                cols[rnd.nextInt(4)], 0f);
                        fl.size = 12f + rnd.nextFloat() * 5f;
                    } else {
                        Particle st = addParticle(P_STAR, 0.25f + rnd.nextFloat() * 0.5f, 0.3f + rnd.nextFloat() * 0.38f,
                                (rnd.nextFloat() - 0.5f) * 0.14f, -0.16f - rnd.nextFloat() * 0.1f, 0f, 0.08f, 0.9f,
                                cols[rnd.nextInt(cols.length)], 2f + rnd.nextFloat() * 2f);
                        st.size = 11f + rnd.nextFloat() * 6f;
                    }
                }
                break;
            default:
                break;
        }
    }

    // ---------------- 粒子工厂 ----------------

    private Particle addParticle(int type, float x, float y, float vx, float vy, float g, float drag,
                                 float life, int color, float vr) {
        Particle p = new Particle();
        p.type = type;
        p.x = x; p.y = y; p.vx = vx; p.vy = vy; p.g = g; p.drag = drag;
        p.life = life; p.color = color; p.size = 12f; p.vr = vr;
        p.rot = rnd.nextFloat() * 0.6f - 0.3f;
        if (fxEnabled) particles.add(p);
        return p;
    }

    private void spawnHeart(float x, float y) {
        int[] cols = {0xFF6F9C, 0xFF4F7D, 0xFF93B4, 0xFF8A6B, 0xFF5C8D};
        Particle p = addParticle(P_HEART, x, y, (rnd.nextFloat() - 0.5f) * 0.42f, -0.24f - rnd.nextFloat() * 0.22f,
                0.04f, 0.35f, 1.15f, cols[rnd.nextInt(cols.length)], (rnd.nextFloat() - 0.5f) * 3f);
        p.size = 13f + rnd.nextFloat() * 8f;
    }

    private void spawnStarOrbit(float ang, int unused) {
        float rad = 0.26f + rnd.nextFloat() * 0.06f;
        float cx = 0.5f + (float) Math.cos(ang) * rad;
        float cy = 0.52f + (float) Math.sin(ang) * rad * 0.82f;
        float vx = (float) -Math.sin(ang) * 0.25f + (rnd.nextFloat() - 0.5f) * 0.08f;
        float vy = (float) Math.cos(ang) * 0.2f - 0.1f + (rnd.nextFloat() - 0.5f) * 0.08f;
        int[] cols = {0xFFD54F, 0xFFE58A, 0xFFFFFF, 0xFFB3E6, 0x9FE8FF};
        Particle p = addParticle(rnd.nextInt(3) == 0 ? P_STAR4 : P_STAR, cx, cy, vx, vy, 0f, 0.3f, 0.95f,
                cols[rnd.nextInt(cols.length)], 3f + rnd.nextFloat() * 3f);
        p.size = 12f + rnd.nextFloat() * 8f;
    }

    private void spawnSparkAround() {
        float x = 0.28f + rnd.nextFloat() * 0.44f;
        float y = 0.3f + rnd.nextFloat() * 0.42f;
        int[] cols = {0xFFD54F, 0xFFFFFF, 0xFFB3E6, 0x9FE8FF, skin.accent.getRGB() & 0xFFFFFF};
        Particle p = addParticle(P_STAR4, x, y, (rnd.nextFloat() - 0.5f) * 0.16f, -0.08f - rnd.nextFloat() * 0.12f,
                0f, 0.1f, 0.6f, cols[rnd.nextInt(cols.length)], 4f);
        p.size = 11f + rnd.nextFloat() * 7f;
    }

    private void spawnDust(float x, float y) {
        Particle p = addParticle(P_DUST, x, y, (rnd.nextFloat() - 0.5f) * 0.24f, -0.05f - rnd.nextFloat() * 0.08f,
                0.02f, 0.6f, 0.5f, 0xFFF3E0, 0f);
        p.size = 12f + rnd.nextFloat() * 8f;
    }

    private void spawnTapSpark() {
        if (clockMs - lastTapFxMs < 28) return;
        lastTapFxMs = clockMs;
        float x = 0.5f + (tapSide == 0 ? -0.10f : 0.10f);
        int col = typingTier >= 4 ? 0xFFD24A : skin.accent.getRGB() & 0xFFFFFF;
        Particle p = addParticle(P_STAR4, x + (rnd.nextFloat() - 0.5f) * 0.05f, 0.67f + rnd.nextFloat() * 0.04f,
                (rnd.nextFloat() - 0.5f) * 0.1f, -0.2f - rnd.nextFloat() * 0.08f, 0f, 0.15f, 0.42f, col, 3f);
        p.size = 9f + rnd.nextFloat() * 5f;
    }

    // ---------------- 渲染主入口 ----------------

    BufferedImage render() {
        long t = clockMs;
        float sec = t / 1000f;
        float yaw = autoYaw + userYaw;
        float pitch = userPitch;
        float roll = 0f;
        float sx = 1f, sy = 1f, sz = 1f, tx = 0f, ty = 0f;
        float armLiftL = 0f, armLiftR = 0f, armWave = 0f, armSwing = 0f, browUp = 0f;
        float legTuck = 0f, legFlail = 0f, earWiggle = 0f;
        float mouthOpen = 0f;
        boolean tongue = false;
        int eyes = Pet3DModel.EYES_OPEN;
        float blink = 1f;
        long cyc = t % 4200L;
        if (cyc > 3740 && cyc < 3880) blink = 0.06f;
        float breath = (float) Math.sin(sec * 2.2f);
        sy *= 1f + 0.018f * breath;
        sx *= 1f - 0.008f * breath;
        earWiggle = 1.6f * (float) Math.sin(sec * 0.9f);

        Pet3DModel.BuildPose bp = new Pet3DModel.BuildPose();
        bp.timeMs = t;
        bp.blink = blink;

        switch (state) {
            case WALK: {
                eyes = Pet3DModel.EYES_OPEN;
                roll = 4.2f * (float) Math.sin(walkPhase);
                bp.legPhase = walkPhase;
                ty += 0.04f * Math.abs((float) Math.sin(walkPhase));
                bp.headTilt = 2.4f * (float) Math.sin(walkPhase * 0.5f);
                bp.headBob = 0.016f * Math.abs((float) Math.sin(walkPhase));
                armSwing = (float) Math.sin(walkPhase);
                earWiggle = 7f * (float) Math.sin(walkPhase * 2f);
                browUp = 0.2f;
                mouthOpen = 0.12f;
                break;
            }
            case DRAG: {
                eyes = Pet3DModel.EYES_WIDE;
                mouthOpen = 0.46f;
                sy *= 1.07f; sx *= 0.94f;
                roll = 5.5f * (float) Math.sin(sec * 9f);
                bp.headTilt = 4.5f * (float) Math.sin(sec * 9f + 0.7f);
                armLiftL = 0.72f + 0.12f * (float) Math.sin(sec * 13f);
                armLiftR = 0.72f + 0.12f * (float) Math.sin(sec * 13f + 2f);
                armWave = 0.7f;
                legFlail = 1f;
                browUp = 0.85f;
                earWiggle = 5f * (float) Math.sin(sec * 13f);
                break;
            }
            case FALL: {
                eyes = Pet3DModel.EYES_WIDE;
                mouthOpen = 0.58f;
                sy *= 1.09f; sx *= 0.92f;
                armLiftL = 0.86f + 0.1f * (float) Math.sin(sec * 15f);
                armLiftR = 0.86f + 0.1f * (float) Math.sin(sec * 15f + 1.6f);
                armWave = 0.8f;
                legFlail = 1f;
                browUp = 0.9f;
                bp.headTilt = -3f;
                earWiggle = 6f * (float) Math.sin(sec * 15f);
                break;
            }
            case SLEEP: {
                eyes = Pet3DModel.EYES_CLOSED;
                sy *= 0.95f; sx *= 1.04f;
                bp.headPitch = 6f;
                bp.headTilt = 6f * (float) Math.sin(sec * 0.55f);
                bp.headBob = -0.022f + 0.008f * breath;
                mouthOpen = 0.17f;
                browUp = -0.45f;
                armLiftL = 0.02f; armLiftR = 0.02f;
                break;
            }
            case TYPE: {
                if (typingTier >= 4) eyes = Pet3DModel.EYES_STAR;
                else if (typingTier >= 2) eyes = Pet3DModel.EYES_HAPPY;
                else eyes = Pet3DModel.EYES_OPEN;
                bp.showKeyboard = true;
                bp.armType = 1f;
                bp.tapSide = tapSide;
                bp.tapLeft = tapSide == 0;
                bp.tapRight = tapSide == 1;
                sy *= 0.985f + 0.006f * (float) Math.sin(sec * 16f);
                sx *= 1.012f;
                ty += 0.014f * Math.abs((float) Math.sin(sec * 14f));
                roll = tapSide == 0 ? -1.8f : 1.8f;
                bp.headTilt = tapSide == 0 ? 2.6f : -2.6f;
                bp.headBob = 0.014f * (float) Math.sin(sec * 14f);
                earWiggle = 3f * (float) Math.sin(sec * 1.9f) + (tapSide == 0 ? 2f : -2f);
                if (typingTier == 1) {
                    mouthOpen = 0f; browUp = 0.05f;
                } else if (typingTier == 2) {
                    mouthOpen = 0.30f; browUp = 0.32f;
                } else if (typingTier == 3) {
                    mouthOpen = 0.48f; browUp = 0.5f;
                } else if (typingTier == 4) {
                    mouthOpen = 0.62f; browUp = 0.66f;
                } else {
                    mouthOpen = 0.82f; browUp = 0.85f; tongue = true;
                }
                break;
            }
            case REACT: {
                float u = clamp01(stateElapsedMs / 360f);
                float wob = (float) (Math.sin(u * 14f) * Math.exp(-3.4f * u));
                sy *= 1f - 0.15f * wob;
                sx *= 1f + 0.12f * wob;
                ty += 0.08f * Math.max(0f, wob);
                eyes = Pet3DModel.EYES_HAPPY;
                mouthOpen = 0.55f;
                browUp = 0.6f;
                tongue = wob > 0.35f;
                armLiftL = 0.38f * Math.max(0f, wob);
                armLiftR = 0.38f * Math.max(0f, wob);
                armWave = 0.5f;
                bp.headTilt = -3f * wob;
                earWiggle = 6f * wob;
                break;
            }
            case IDLE:
            default: {
                eyes = Pet3DModel.EYES_OPEN;
                bp.headTilt = 2.2f * (float) Math.sin(sec * 0.85f);
                bp.headYaw = 4.5f * (float) Math.sin(sec * 0.42f);
                bp.headBob = 0.010f * breath;
                armLiftL = 0.05f + 0.03f * breath;
                armLiftR = 0.05f + 0.03f * breath;
                armWave = 0.35f;
                browUp = 0.18f;
                mouthOpen = 0.06f;
                break;
            }
        }

        // 技能动画覆盖
        if (activeSkill != null) {
            long elapsed = t - skillStartMs;
            if (elapsed >= skillDuration) {
                activeSkill = null;
            } else {
                float u = elapsed / (float) skillDuration;
                float sp = (float) Math.sin(Math.PI * u);
                switch (activeSkill) {
                    case SPIN: {
                        yaw += 720f * easeInOut(u);
                        ty += 0.26f * sp;
                        sy *= 1f + 0.03f * (float) Math.sin(2 * Math.PI * u);
                        eyes = Pet3DModel.EYES_HAPPY;
                        mouthOpen = Math.max(mouthOpen, 0.52f);
                        browUp = 0.55f;
                        armLiftL = 0.60f * sp;
                        armLiftR = 0.60f * sp;
                        armWave = 0.6f;
                        legTuck = 0.30f * sp;
                        earWiggle = 8f * (float) Math.sin(u * 18f);
                        break;
                    }
                    case JUMP: {
                        float jump = 4f * u * (1f - u);
                        ty += 0.76f * jump;
                        float sq = 0f;
                        if (u < 0.16f) sq = -0.14f * (float) Math.sin(Math.PI * u / 0.16f);
                        else if (u > 0.84f) sq = -0.12f * (float) Math.sin(Math.PI * (u - 0.84f) / 0.16f);
                        sy *= 1f + sq;
                        sx *= 1f - sq * 0.7f;
                        eyes = Pet3DModel.EYES_HAPPY;
                        mouthOpen = 0.62f;
                        browUp = 0.8f;
                        tongue = true;
                        armLiftL = 0.92f * sp;
                        armLiftR = 0.92f * sp;
                        armWave = 0.75f;
                        legTuck = 0.88f * sp;
                        earWiggle = -10f * (float) Math.sin(Math.PI * u);
                        break;
                    }
                    case HEARTS: {
                        roll += 5f * (float) Math.sin(4 * Math.PI * u);
                        yaw += 9f * (float) Math.sin(2 * Math.PI * u);
                        sy *= 1f + 0.03f * (float) Math.sin(6 * Math.PI * u);
                        eyes = Pet3DModel.EYES_HAPPY;
                        mouthOpen = 0.86f;
                        tongue = true;
                        browUp = 0.72f;
                        armLiftL = 0.88f;
                        armLiftR = 0.88f;
                        armWave = 1f;
                        bp.headTilt = 4f * (float) Math.sin(4 * Math.PI * u);
                        legTuck = 0.12f * (float) Math.abs(Math.sin(4 * Math.PI * u));
                        break;
                    }
                    case STARS: {
                        yaw += 360f * easeInOut(u);
                        ty += 0.22f * (float) Math.abs(Math.sin(2 * Math.PI * u));
                        eyes = Pet3DModel.EYES_STAR;
                        mouthOpen = 0.65f;
                        browUp = 0.62f;
                        armLiftL = 0.95f;
                        armLiftR = 0.82f;
                        armWave = 0.55f;
                        bp.headTilt = 3f * (float) Math.sin(2 * Math.PI * u);
                        legTuck = 0.22f * sp;
                        break;
                    }
                    case ROLL: {
                        roll += 360f * (float) Math.sin(Math.PI * u);
                        tx += 0.42f * (float) Math.sin(Math.PI * u);
                        ty += 0.05f * sp;
                        eyes = Pet3DModel.EYES_HAPPY;
                        mouthOpen = 0.55f;
                        browUp = 0.5f;
                        armLiftL = 0.16f;
                        armLiftR = 0.16f;
                        legTuck = 0.82f * sp;
                        earWiggle = 10f * sp;
                        break;
                    }
                    default:
                        break;
                }
            }
        }

        bp.eyes = eyes;
        bp.armLiftL = armLiftL;
        bp.armLiftR = armLiftR;
        bp.armWave = armWave;
        bp.armSwing = armSwing;
        bp.browUp = browUp;
        bp.legTuck = legTuck;
        bp.legFlail = legFlail;
        bp.earWiggle = earWiggle;
        bp.mouthOpen = mouthOpen;
        bp.tongue = tongue;

        mesh.clear();
        Pet3DModel.build(mesh, skin, bp);

        int ss = 2;
        int bufSize = canvasW * ss * canvasH * ss;
        ensureWork(bufSize);
        float[] R = MeshBuilder.rotation(pitch, yaw, roll);
        float ppu = 78f * (canvasW / (float) BASE);
        BufferedImage petImg = rasterize(mesh, R, sx, sy, sz, tx, ty, canvasW, canvasH, ppu, ss,
                0.18f, PIVOT_Y, zbuf, cbuf);
        petImg = addOutline(petImg, outlineRgb(skin), Math.max(1.15f, 1.45f * canvasW / (float) BASE));

        // 合成：阴影 → 光环 → 团子 → 粒子
        BufferedImage out = new BufferedImage(canvasW, canvasH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        drawShadow(g, canvasW, canvasH, ppu, 0.18f);
        drawAura(g, canvasW, canvasH, sec);
        g.drawImage(petImg, 0, 0, null);
        drawParticles(g, canvasW, canvasH);
        g.dispose();
        return out;
    }

    private void ensureWork(int n) {
        if (zbuf.length < n) {
            zbuf = new float[n];
            cbuf = new int[n];
        }
    }

    private static float easeInOut(float u) {
        u = clamp01(u);
        return u < 0.5f ? 2f * u * u : 1f - (float) Math.pow(-2f * u + 2f, 2) / 2f;
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    // ---------------- 阴影 / 光环 / 粒子绘制 ----------------

    private static void drawShadow(Graphics2D g, int W, int H, float ppu, float camY) {
        // 根据脚底在地面上的投影位置放阴影（随缩放/预览取景自动对齐）
        float yFrac = 0.5f + (camY + 0.885f) * (ppu * 1.01f) / H;
        double ew = 1.02f * ppu, eh = 0.225f * ppu;
        double ex = W * 0.5 - ew / 2, ey = yFrac * H - eh / 2;
        g.setColor(new Color(20, 14, 10, 46));
        g.fill(new Ellipse2D.Double(ex, ey, ew, eh));
        g.setColor(new Color(20, 14, 10, 22));
        g.fill(new Ellipse2D.Double(ex + ew * 0.16, ey + eh * 0.18, ew * 0.68, eh * 0.62));
    }

    private void drawAura(Graphics2D g, int W, int H, float sec) {
        if (!fxEnabled) return;
        int tier = (typingActive && state == PetState.TYPE) ? typingTier : 1;
        if (tier < 4) {
            if (isSkillActive() && (activeSkill == Skill.STARS || activeSkill == Skill.HEARTS)) {
                drawGlow(g, W, H, new Color(255, 196, 120), 0.24f);
            }
            return;
        }
        if (tier == 4) {
            drawGlow(g, W, H, new Color(255, 128, 48), 0.22f + 0.03f * (float) Math.sin(sec * 14f));
        } else {
            drawGlow(g, W, H, new Color(255, 170, 70), 0.26f + 0.04f * (float) Math.sin(sec * 16f));
            // 金色旋转星环
            float s = W / (float) BASE;
            double rx = 86 * s, ry = 24 * s;
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setStroke(new BasicStroke(2.2f * s, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND,
                    1f, new float[]{9f * s, 8f * s}, sec * 50f));
            g2.setColor(new Color(255, 196, 64, 165));
            g2.draw(new Ellipse2D.Double(W * 0.5 - rx, H * 0.805 - ry, rx * 2, ry * 2));
            g2.setStroke(new BasicStroke(1.2f * s));
            g2.setColor(new Color(255, 255, 255, 120));
            g2.draw(new Ellipse2D.Double(W * 0.5 - rx * 0.82, H * 0.805 - ry * 0.82, rx * 1.64, ry * 1.64));
            g2.dispose();
        }
    }

    private static void drawGlow(Graphics2D g, int W, int H, Color c, float alpha) {
        float cx = W * 0.5f, cy = H * 0.58f;
        float rad = W * 0.44f;
        try {
            RadialGradientPaint p = new RadialGradientPaint(cx, cy, rad, new float[]{0f, 0.55f, 1f},
                    new Color[]{new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) (alpha * 255)),
                            new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) (alpha * 140)),
                            new Color(c.getRed(), c.getGreen(), c.getBlue(), 0)});
            g.setPaint(p);
            g.fill(new Ellipse2D.Float(cx - rad, cy - rad, rad * 2, rad * 2));
        } catch (Exception ignore) {
        }
    }

    private void drawParticles(Graphics2D g, int W, int H) {
        float s = W / (float) BASE;
        Composite oldComp = g.getComposite();
        for (Particle p : particles) {
            float fadeIn = Math.min(1f, p.age / 0.07f);
            float fadeOut = Math.min(1f, (p.life - p.age) / 0.22f);
            float alpha = Math.min(1f, fadeIn) * Math.min(1f, fadeOut);
            if (alpha <= 0.01f) continue;
            float lifeT = p.age / p.life;
            float size = p.size * s * (p.type == P_STAR4 ? (0.7f + 0.5f * (float) Math.sin(Math.PI * lifeT)) : 1f);
            if (p.type == P_ZZZ) size = p.size * s * (0.7f + 0.5f * lifeT);
            float px = p.x * W, py = p.y * H;
            int col = p.color;
            int a = (int) (alpha * 255);
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha * 0.96f));
            switch (p.type) {
                case P_HEART:
                    drawHeart(g, px, py, size, new Color(col), p.rot);
                    break;
                case P_STAR:
                    drawStar(g, px, py, size, size * 0.46f, 5, p.rot, new Color(col));
                    break;
                case P_STAR4:
                    drawStar(g, px, py, size, size * 0.28f, 4, p.rot, new Color(col));
                    break;
                case P_NOTE:
                    drawNote(g, px, py, size, new Color(col), p.rot);
                    break;
                case P_CONFETTI:
                    drawConfetti(g, px, py, size, p.rot, new Color(col));
                    break;
                case P_ZZZ: {
                    g.setColor(new Color(col, true));
                    g.setFont(new Font("Microsoft YaHei", Font.BOLD, Math.max(9, Math.round(size))));
                    g.drawString("Z", px, py);
                    break;
                }
                case P_FLAME:
                    drawFlame(g, px, py, size, new Color(col));
                    break;
                case P_BOLT:
                    drawBolt(g, px, py, size, new Color(col));
                    break;
                case P_DUST:
                default:
                    g.setColor(new Color(255, 243, 224, a));
                    g.fill(new Ellipse2D.Float(px - size, py - size * 0.62f, size * 2, size * 1.24f));
                    break;
            }
        }
        g.setComposite(oldComp);
    }

    private static void drawHeart(Graphics2D g, float x, float y, float size, Color c, float rot) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.translate(x, y);
        g2.rotate(rot);
        Path2D.Float h = new Path2D.Float();
        float r = size;
        h.moveTo(0, r * 0.85f);
        h.curveTo(-r * 1.25f, r * 0.05f, -r * 0.72f, -r * 0.95f, 0, -r * 0.30f);
        h.curveTo(r * 0.72f, -r * 0.95f, r * 1.25f, r * 0.05f, 0, r * 0.85f);
        h.closePath();
        g2.setColor(c);
        g2.fill(h);
        g2.setColor(new Color(255, 255, 255, 115));
        g2.fill(new Ellipse2D.Float(-r * 0.5f, -r * 0.5f, r * 0.34f, r * 0.25f));
        g2.dispose();
    }

    private static void drawStar(Graphics2D g, float x, float y, float outer, float inner, int points, float rot, Color c) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.translate(x, y);
        g2.rotate(rot);
        Path2D.Float p = new Path2D.Float();
        for (int i = 0; i < points * 2; i++) {
            float rr = (i % 2 == 0) ? outer : inner;
            double a = -Math.PI / 2 + i * Math.PI / points;
            float px = (float) Math.cos(a) * rr, py = (float) Math.sin(a) * rr;
            if (i == 0) p.moveTo(px, py); else p.lineTo(px, py);
        }
        p.closePath();
        g2.setColor(c);
        g2.fill(p);
        g2.setColor(new Color(255, 255, 255, 95));
        g2.fill(new Ellipse2D.Float(-outer * 0.22f, -outer * 0.38f, outer * 0.28f, outer * 0.22f));
        g2.dispose();
    }

    private static void drawNote(Graphics2D g, float x, float y, float size, Color c, float rot) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.translate(x, y);
        g2.rotate(rot);
        g2.setColor(c);
        float r = size * 0.42f;
        g2.fill(new Ellipse2D.Float(-r * 1.9f, r * 0.7f, r * 1.5f, r * 1.1f));
        g2.fill(new Ellipse2D.Float(r * 0.45f, r * 0.35f, r * 1.5f, r * 1.1f));
        g2.setStroke(new BasicStroke(Math.max(1.5f, size * 0.16f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.draw(new java.awt.geom.Line2D.Float(-r * 0.55f, r * 1.1f, -r * 0.55f, -r * 1.05f));
        g2.draw(new java.awt.geom.Line2D.Float(r * 1.8f, r * 0.75f, r * 1.8f, -r * 1.45f));
        g2.fill(new java.awt.geom.QuadCurve2D.Float(-r * 0.55f, -r * 1.05f, r * 0.6f, -r * 1.4f, r * 1.8f, -r * 0.75f));
        g2.dispose();
    }

    private static void drawConfetti(Graphics2D g, float x, float y, float size, float rot, Color c) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.translate(x, y);
        g2.rotate(rot);
        g2.setColor(c);
        float w = size * 1.25f, h = size * 0.55f;
        g2.fill(new RoundRectangle2D.Float(-w / 2, -h / 2, w, h, h * 0.5f, h * 0.5f));
        g2.dispose();
    }

    private static void drawFlame(Graphics2D g, float x, float y, float size, Color c) {
        Path2D.Float f = new Path2D.Float();
        float r = size;
        f.moveTo(x, y + r * 0.8f);
        f.curveTo(x - r * 0.95f, y + r * 0.55f, x - r * 0.45f, y - r * 0.1f, x - r * 0.15f, y - r * 0.95f);
        f.curveTo(x + r * 0.05f, y - r * 0.35f, x + r * 0.88f, y - r * 0.2f, x + r * 0.5f, y + r * 0.5f);
        f.curveTo(x + r * 0.38f, y + r * 0.76f, x + r * 0.16f, y + r * 0.84f, x, y + r * 0.8f);
        f.closePath();
        g.setColor(c);
        g.fill(f);
        g.setColor(new Color(255, 248, 205, 185));
        g.fill(new Ellipse2D.Float(x - r * 0.2f, y + r * 0.12f, r * 0.4f, r * 0.52f));
    }

    private static void drawBolt(Graphics2D g, float x, float y, float size, Color c) {
        Path2D.Float b = new Path2D.Float();
        float r = size;
        b.moveTo(x + r * 0.15f, y - r);
        b.lineTo(x - r * 0.55f, y + r * 0.1f);
        b.lineTo(x - r * 0.05f, y + r * 0.1f);
        b.lineTo(x - r * 0.22f, y + r);
        b.lineTo(x + r * 0.62f, y - r * 0.2f);
        b.lineTo(x + r * 0.1f, y - r * 0.2f);
        b.closePath();
        g.setColor(c);
        g.fill(b);
    }

    // ---------------- 软件光栅化 ----------------

    /**
     * 把模型空间网格经刚体变换、透视投影、逐顶点光照后光栅化到 ARGB 图像。
     */
    private static BufferedImage rasterize(MeshBuilder mb, float[] R, float sx, float sy, float sz,
                                           float tx, float ty, int outW, int outH, float ppuOut, int ss,
                                           float camY, float pivotY, float[] zbuf, int[] cbuf) {
        int W = outW * ss, H = outH * ss;
        int n = W * H;
        Arrays.fill(zbuf, 0, n, 0f);
        float ppu = ppuOut * ss;
        float f = ppu * CAM_D;
        float halfW = W * 0.5f, halfH = H * 0.5f;

        float[] px = new float[3], py = new float[3], piz = new float[3];
        float[] cr = new float[3], cg = new float[3], cb = new float[3];

        for (int ti = 0; ti < mb.tris; ti++) {
            int base = ti * 9;
            for (int k = 0; k < 3; k++) {
                int q = base + k * 3;
                float lx = mb.pos[q], ly = mb.pos[q + 1] - pivotY, lz = mb.pos[q + 2];
                float ax = lx * sx, ay = ly * sy, az = lz * sz;
                float vx = R[0] * ax + R[1] * ay + R[2] * az + tx;
                float vy = R[4] * ax + R[5] * ay + R[6] * az + pivotY + ty;
                float vz = R[8] * ax + R[9] * ay + R[10] * az;

                float nx = mb.nrm[q] / sx, ny = mb.nrm[q + 1] / sy, nz = mb.nrm[q + 2] / sz;
                float mx = R[0] * nx + R[1] * ny + R[2] * nz;
                float my = R[4] * nx + R[5] * ny + R[6] * nz;
                float mz = R[8] * nx + R[9] * ny + R[10] * nz;
                float ml = (float) Math.sqrt(mx * mx + my * my + mz * mz);
                if (ml > 1e-8f) { mx /= ml; my /= ml; mz /= ml; }

                float denom = CAM_D - vz;
                if (denom < 0.5f) denom = 0.5f;
                float iz = 1f / denom;
                piz[k] = iz;
                px[k] = halfW + vx * f * iz;
                py[k] = halfH - (vy - camY) * f * iz;

                float diff = Math.max(0f, mx * KEY_X + my * KEY_Y + mz * KEY_Z) * 0.64f
                        + Math.max(0f, mx * FILL_X + my * FILL_Y + mz * FILL_Z) * 0.15f;
                float amb = 0.38f + 0.06f * Math.max(0f, my);
                float oneMinus = 1f - Math.max(0f, Math.min(1f, mz));
                float rim = oneMinus * oneMinus * 0.12f;
                float ndh = Math.max(0f, mx * HALF_X + my * HALF_Y + mz * HALF_Z);
                float sp = (float) Math.pow(ndh, mb.shine[ti]) * mb.spec[ti];
                float light = amb + diff;
                float r = mb.col[q] * 255f * light + 255f * sp + 200f * rim;
                float g = mb.col[q + 1] * 255f * light + 255f * sp + 205f * rim;
                float b = mb.col[q + 2] * 255f * light + 255f * sp + 220f * rim;
                cr[k] = r > 255f ? 255f : r;
                cg[k] = g > 255f ? 255f : g;
                cb[k] = b > 255f ? 255f : b;
            }

            float area = (px[1] - px[0]) * (py[2] - py[0]) - (px[2] - px[0]) * (py[1] - py[0]);
            // 外表面三角形在屏幕坐标（Y 向下）里是顺时针，面积为负；反面向直接剔除
            if (area >= -0.02f) continue;

            float minXf = Math.min(px[0], Math.min(px[1], px[2]));
            float maxXf = Math.max(px[0], Math.max(px[1], px[2]));
            float minYf = Math.min(py[0], Math.min(py[1], py[2]));
            float maxYf = Math.max(py[0], Math.max(py[1], py[2]));
            int minX = (int) Math.floor(minXf);
            int maxX = (int) Math.ceil(maxXf);
            int minY = (int) Math.floor(minYf);
            int maxY = (int) Math.ceil(maxYf);
            if (maxX < 0 || maxY < 0 || minX >= W || minY >= H) continue;
            if (minX < 0) minX = 0;
            if (minY < 0) minY = 0;
            if (maxX > W - 1) maxX = W - 1;
            if (maxY > H - 1) maxY = H - 1;
            if (minX > maxX || minY > maxY) continue;

            float inv = 1f / area;
            float a0 = (py[1] - py[2]) * inv, b0 = (px[2] - px[1]) * inv, c0 = a0 * px[2] + b0 * py[2];
            float a1 = (py[2] - py[0]) * inv, b1 = (px[0] - px[2]) * inv, c1 = a1 * px[2] + b1 * py[2];
            float iz0 = piz[0], iz1 = piz[1], iz2 = piz[2];
            float r0 = cr[0], g0 = cg[0], b0c = cb[0];
            float r1 = cr[1], g1 = cg[1], b1c = cb[1];
            float r2 = cr[2], g2 = cg[2], b2c = cb[2];

            for (int y = minY; y <= maxY; y++) {
                float fy = y + 0.5f;
                float startW0 = a0 * (minX + 0.5f) + b0 * fy - c0;
                float startW1 = a1 * (minX + 0.5f) + b1 * fy - c1;
                int idx = y * W + minX;
                float w0 = startW0, w1 = startW1;
                for (int x = minX; x <= maxX; x++, idx++) {
                    float w2 = 1f - w0 - w1;
                    if (w0 >= -0.0002f && w1 >= -0.0002f && w2 >= -0.0002f) {
                        float iz = w0 * iz0 + w1 * iz1 + w2 * iz2;
                        if (iz > zbuf[idx]) {
                            float rr = w0 * r0 + w1 * r1 + w2 * r2;
                            float gg = w0 * g0 + w1 * g1 + w2 * g2;
                            float bb = w0 * b0c + w1 * b1c + w2 * b2c;
                            int ri = (int) rr, gi = (int) gg, bi = (int) bb;
                            if (ri < 0) ri = 0; else if (ri > 255) ri = 255;
                            if (gi < 0) gi = 0; else if (gi > 255) gi = 255;
                            if (bi < 0) bi = 0; else if (bi > 255) bi = 255;
                            zbuf[idx] = iz;
                            cbuf[idx] = (ri << 16) | (gi << 8) | bi;
                        }
                    }
                    w0 += a0;
                    w1 += a1;
                }
            }
        }

        // 盒式降采样：保留边缘半透明
        int[] out = new int[outW * outH];
        int total = ss * ss;
        for (int oy = 0; oy < outH; oy++) {
            for (int ox = 0; ox < outW; ox++) {
                int sr = 0, sg = 0, sb = 0, cnt = 0;
                int bx = ox * ss, by = oy * ss;
                for (int dy = 0; dy < ss; dy++) {
                    int row = (by + dy) * W + bx;
                    for (int dx = 0; dx < ss; dx++) {
                        int id = row + dx;
                        if (zbuf[id] > 0f) {
                            int c = cbuf[id];
                            sr += (c >> 16) & 255;
                            sg += (c >> 8) & 255;
                            sb += c & 255;
                            cnt++;
                        }
                    }
                }
                if (cnt == 0) {
                    out[oy * outW + ox] = 0;
                } else {
                    int a = (cnt * 255) / total;
                    int rr = sr / cnt, gg = sg / cnt, bb = sb / cnt;
                    out[oy * outW + ox] = (a << 24) | (rr << 16) | (gg << 8) | bb;
                }
            }
        }
        BufferedImage img = new BufferedImage(outW, outH, BufferedImage.TYPE_INT_ARGB);
        img.setRGB(0, 0, outW, outH, out, 0, outW);
        return img;
    }

    // ---------------- 卡通描边 ----------------

    private static int outlineRgb(PetSkin skin) {
        Pet3DModel.Look l = Pet3DModel.look(skin);
        return Pet3DModel.mixColor(0x2E1E1A, l.furDark, 0.22f);
    }

    /**
     * 沿团子 alpha 轮廓向外加一圈暖深色描边，让形象从任何背景里“立”起来。
     * 两遍 chamfer 距离变换，O(W·H)。
     */
    private static BufferedImage addOutline(BufferedImage src, int rgb, float thickness) {
        int W = src.getWidth(), H = src.getHeight();
        int[] px = src.getRGB(0, 0, W, H, null, 0, W);
        float big = 999f;
        float[] dist = new float[W * H];
        for (int i = 0; i < dist.length; i++) dist[i] = (px[i] >>> 24) > 8 ? 0f : big;
        float d1 = 1f, d2 = 1.4142f;
        for (int y = 0; y < H; y++) {
            int row = y * W;
            for (int x = 0; x < W; x++) {
                int i = row + x;
                float v = dist[i];
                if (v == 0f) continue;
                if (x > 0) v = Math.min(v, dist[i - 1] + d1);
                if (y > 0) {
                    v = Math.min(v, dist[i - W] + d1);
                    if (x > 0) v = Math.min(v, dist[i - W - 1] + d2);
                    if (x < W - 1) v = Math.min(v, dist[i - W + 1] + d2);
                }
                dist[i] = v;
            }
        }
        for (int y = H - 1; y >= 0; y--) {
            int row = y * W;
            for (int x = W - 1; x >= 0; x--) {
                int i = row + x;
                float v = dist[i];
                if (v == 0f) continue;
                if (x < W - 1) v = Math.min(v, dist[i + 1] + d1);
                if (y < H - 1) {
                    v = Math.min(v, dist[i + W] + d1);
                    if (x < W - 1) v = Math.min(v, dist[i + W + 1] + d2);
                    if (x > 0) v = Math.min(v, dist[i + W - 1] + d2);
                }
                dist[i] = v;
            }
        }
        int or = (rgb >> 16) & 255, og = (rgb >> 8) & 255, ob = rgb & 255;
        int[] out = new int[W * H];
        for (int i = 0; i < dist.length; i++) {
            int c = px[i];
            int sa = c >>> 24;
            float d = dist[i];
            int oa = 0;
            if (d > 0.01f && d < thickness + 0.6f) {
                float cov = thickness + 0.6f - d;
                if (cov > 1f) cov = 1f;
                if (cov < 0f) cov = 0f;
                oa = (int) (cov * 235f);
            }
            if (oa <= 0 || sa >= 250) {
                out[i] = c;
                continue;
            }
            int oaEff = oa * (255 - sa) / 255;
            int fa = sa + oaEff;
            int sr = (c >> 16) & 255, sg = (c >> 8) & 255, sb = c & 255;
            int rr = (sr * sa + or * oaEff) / fa;
            int gg = (sg * sa + og * oaEff) / fa;
            int bb = (sb * sa + ob * oaEff) / fa;
            out[i] = (fa << 24) | (rr << 16) | (gg << 8) | bb;
        }
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        img.setRGB(0, 0, W, H, out, 0, W);
        return img;
    }

    // ---------------- 静态出图：图鉴预览 / 托盘图标 / GIF 展示 / 安装图标 ----------------

    /**
     * 透明背景的 3D 团子静态图（带地面阴影），用于图鉴卡片、托盘图标与 GIF 帧。
     *
     * @param fill 相对默认相机再放大的倍数；预览约 1.22
     * @param camY 相机注视的 y 高度，让长耳朵兔兔也完整入镜
     */
    static BufferedImage renderPortrait(PetSkin skin, int outW, int outH, float yaw, float pitch, int eyes,
                                        long timeMs, float fill, float camY) {
        Pet3DModel.BuildPose bp = new Pet3DModel.BuildPose();
        bp.timeMs = timeMs;
        bp.eyes = eyes;
        bp.headTilt = 2.6f * (float) Math.sin(timeMs * 0.0021);
        bp.headYaw = -4f;
        bp.headBob = 0.008f * (float) Math.sin(timeMs * 0.0032);
        bp.blink = 1f;
        bp.earWiggle = 3f * (float) Math.sin(timeMs * 0.0024);
        if (eyes == Pet3DModel.EYES_HAPPY) {
            bp.armLiftL = 0.28f;
            bp.armLiftR = 0.62f + 0.12f * (float) Math.sin(timeMs * 0.008);
            bp.armWave = 0.8f;
            bp.browUp = 0.55f;
            bp.mouthOpen = 0.5f;
            bp.tongue = true;
        } else if (eyes == Pet3DModel.EYES_STAR) {
            bp.armLiftL = 0.55f;
            bp.armLiftR = 0.72f;
            bp.armWave = 0.7f;
            bp.browUp = 0.65f;
            bp.mouthOpen = 0.6f;
            bp.tongue = true;
        } else {
            bp.armLiftL = 0.05f;
            bp.armLiftR = 0.08f + 0.04f * (float) Math.sin(timeMs * 0.003);
            bp.armWave = 0.4f;
            bp.browUp = 0.15f;
            bp.mouthOpen = 0.05f;
        }

        MeshBuilder mb = new MeshBuilder();
        Pet3DModel.build(mb, skin, bp);
        int ss = 3;
        int W = outW * ss, H = outH * ss;
        float[] zbuf = new float[W * H];
        int[] cbuf = new int[W * H];
        float[] R = MeshBuilder.rotation(pitch, yaw, 0f);
        float ppu = 78f * (Math.min(outW, outH) / (float) BASE) * fill;
        BufferedImage pet = rasterize(mb, R, 1f, 1f, 1f, 0f, 0f, outW, outH, ppu, ss, camY, PIVOT_Y, zbuf, cbuf);
        pet = addOutline(pet, outlineRgb(skin), Math.max(1.05f, 1.40f * Math.min(outW, outH) / (float) BASE));

        BufferedImage out = new BufferedImage(outW, outH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        drawShadow(g, outW, outH, ppu, camY);
        g.drawImage(pet, 0, 0, null);
        g.dispose();
        return out;
    }

    /** 图鉴卡片与托盘用的小预览。 */
    static BufferedImage preview(PetSkin skin, int size) {
        return renderPortrait(skin, size, size, 14f, 4f, Pet3DModel.EYES_OPEN, 400, 1.16f, 0.26f);
    }

    /** 开心表情的预览（GIF 关键帧 / 安装图标）。 */
    static BufferedImage happyPreview(PetSkin skin, int size) {
        return renderPortrait(skin, size, size, 18f, 5f, Pet3DModel.EYES_HAPPY, 900, 1.16f, 0.26f);
    }

    /** 给 GIF 导出器使用：任意旋转角度的透明帧。 */
    static BufferedImage gifFrame(PetSkin skin, int size, float yawDeg, float pitchDeg, int eyes, long timeMs) {
        return renderPortrait(skin, size, size, yawDeg, pitchDeg, eyes, timeMs, 1.06f, 0.25f);
    }
}
