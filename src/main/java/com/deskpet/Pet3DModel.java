package com.deskpet;

/**
 * 3D 团子模型（Q 版二头身）：大头、圆脸、大眼睛、短手短脚，每个皮肤有原创配色与特征。
 * 全部用 {@link MeshBuilder} 的椭球/胶囊/圆环/星星拼出来，不依赖外部模型文件。
 *
 * <p>坐标约定：+X 向右，+Y 向上，+Z 朝向观众；脚底约在 y=-0.89，猫耳尖约 y=1.12，兔耳尖约 y=1.41。</p>
 */
final class Pet3DModel {

    static final int EYES_OPEN = 0;
    static final int EYES_CLOSED = 1;
    static final int EYES_HAPPY = 2;
    static final int EYES_WIDE = 3;
    static final int EYES_STAR = 4;

    private enum Shape { CAT, BUNNY, BEAR, DINO }

    /** 单帧造型参数，由 {@link Pet3DView} 根据状态机/技能/打字速度填好。 */
    static final class BuildPose {
        float timeMs;
        int eyes = EYES_OPEN;
        float blink = 1f;
        float headPitch, headYaw, headTilt, headBob;
        /** 0 = 手臂自然张开，1 = 放在键盘前拍爪。 */
        float armType;
        boolean tapLeft, tapRight;
        /** 举手幅度 0~1（0 自然张开，1 举过头顶）；&lt;0 表示跟随 armLift。 */
        float armLiftL = -1f, armLiftR = -1f;
        float armLift = 0f;
        /** 举手时挥手摆动幅度 0~1。 */
        float armWave = 0f;
        /** 走路摆臂相位 -1~1。 */
        float armSwing = 0f;
        /** 眉毛：-1 低落，0 自然，1 上扬。 */
        float browUp = 0f;
        boolean showKeyboard;
        int tapSide = -1;
        float legPhase;
        /** 蜷腿 0~1（跳跃/翻滚）。 */
        float legTuck = 0f;
        /** 踢腿乱蹬 0~1（被拎起/下落）。 */
        float legFlail = 0f;
        float earWiggle = 0f;
        float mouthOpen = 0f;
        boolean tongue;
    }

    static final class Look {
        Shape shape = Shape.CAT;
        int fur, furDark, capColor, belly, inner, paw, cheek, accent, accent2, eye, iris, nose, whisk, earColor, muzzleColor;
        boolean cap, backPatch, foldedEar, whiskers, muzzle, bigEars, horns, frills;
        PetSkin.Accessory accessory = PetSkin.Accessory.NONE;
    }

    // 头部椭球与五官定位
    private static final float HEAD_Y = 0.40f, HEAD_Z = 0.04f;
    private static final float HRX = 0.60f, HRY = 0.51f, HRZ = 0.55f;
    private static final float EYE_X = 0.232f, EYE_Y = 0.392f;

    private Pet3DModel() {
    }

    static Look look(PetSkin skin) {
        Look l = new Look();
        l.muzzleColor = -1;
        l.accessory = skin.accessory;
        switch (skin) {
            case MINT:
                l.shape = Shape.CAT;
                l.fur = 0xC4EFDD; l.furDark = 0x7FD3B5; l.capColor = 0x93DDBF;
                l.belly = 0xF4FFFA; l.inner = 0xFFB7C5; l.paw = 0xE6FBF1; l.cheek = 0xFFA6B8;
                l.accent = 0x3FBF95; l.accent2 = 0x86DDB5; l.eye = 0x203F38; l.iris = 0x3FA98B; l.nose = 0xE58E93;
                l.whisk = 0x8FBFAE; l.whiskers = true; l.cap = true;
                break;
            case PEACH:
                l.shape = Shape.BUNNY;
                l.fur = 0xFFD6DE; l.furDark = 0xFFA9BE; l.capColor = 0xFFC1D0;
                l.belly = 0xFFF6F8; l.inner = 0xFF8FAB; l.paw = 0xFFE8EC; l.cheek = 0xFF8FA8;
                l.accent = 0xF25C82; l.accent2 = 0xFFC0CF; l.eye = 0x452A34; l.iris = 0xF26D8E; l.nose = 0xE87288;
                l.whisk = 0xD8A9B3;
                break;
            case INK:
                l.shape = Shape.CAT;
                l.fur = 0x5D6472; l.furDark = 0x3B414D; l.capColor = 0x4B5260;
                l.belly = 0xEDE7DF; l.inner = 0xE9A0B1; l.paw = 0x424956; l.cheek = 0xE38E9D;
                l.accent = 0xF2C14E; l.accent2 = 0x8A94A8; l.eye = 0x1B1F27; l.iris = 0xE8C15A; l.nose = 0x22262E;
                l.whisk = 0xD7DCE6; l.whiskers = true;
                break;
            case STAR:
                l.shape = Shape.CAT;
                l.fur = 0xA9B6FA; l.furDark = 0x7078E8; l.capColor = 0x8B96F2;
                l.belly = 0xEEF1FF; l.inner = 0xF9A8D4; l.paw = 0xC7D2FE; l.cheek = 0xF3A6D8;
                l.accent = 0xFFD54F; l.accent2 = 0xF9A8D4; l.eye = 0x20224A; l.iris = 0x8B8CF7; l.nose = 0xB58BE8;
                l.whisk = 0xD5DBFF; l.whiskers = true; l.cap = true;
                break;
            case GOLD:
                l.shape = Shape.CAT;
                l.fur = 0xFFE4AC; l.furDark = 0xF5B84C; l.capColor = 0xFFD27A;
                l.belly = 0xFFFAEC; l.inner = 0xFFB0A2; l.paw = 0xFFEFC6; l.cheek = 0xFFA48E;
                l.accent = 0xF2B632; l.accent2 = 0xE8574A; l.eye = 0x46301D; l.iris = 0xD98A20; l.nose = 0xC77A5B;
                l.whisk = 0xC59D66; l.whiskers = true; l.cap = true;
                break;
            case XIAOBA:
                l.shape = Shape.CAT;
                l.fur = 0xF4F9FF; l.furDark = 0x7DB8F5; l.capColor = 0x8EC4F7;
                l.belly = 0xFFFFFF; l.inner = 0xFFB8C8; l.paw = 0xFFFFFF; l.cheek = 0xFFA6BD;
                l.accent = 0xFFD24A; l.accent2 = 0x5A9DEB; l.eye = 0x213657; l.iris = 0x4E9BF0; l.nose = 0x6E8DB8;
                l.whisk = 0xA9C3E0; l.whiskers = true; l.cap = true; l.backPatch = true; l.foldedEar = true;
                break;
            case TUTU:
                l.shape = Shape.BEAR;
                l.fur = 0xFFE299; l.furDark = 0xF4B95A; l.capColor = 0xFFD87E;
                l.belly = 0xFFF8E3; l.inner = 0xFFA58F; l.paw = 0xFFF1CB; l.cheek = 0xFF9882;
                l.accent = 0xE95745; l.accent2 = 0xFFCC66; l.eye = 0x432D1D; l.iris = 0xB06B2C; l.nose = 0x4A3124;
                l.whisk = 0xC08F58; l.muzzle = true; l.bigEars = true; l.muzzleColor = l.belly;
                break;
            case BUBU:
                l.shape = Shape.BEAR;
                l.fur = 0xC6926A; l.furDark = 0x986544; l.capColor = 0xA87552;
                l.belly = 0xF8E7D2; l.inner = 0xE7A895; l.paw = 0xD8AB86; l.cheek = 0xEE9C8A;
                l.accent = 0x4F8DE8; l.accent2 = 0x7FB0FF; l.eye = 0x33231A; l.iris = 0xA8622F; l.nose = 0x3B2519;
                l.whisk = 0x8A5D40; l.muzzle = true; l.muzzleColor = l.belly;
                break;
            case YIYI:
                l.shape = Shape.BUNNY;
                l.fur = 0xFFFBF8; l.furDark = 0xFFD2DD; l.capColor = 0xFFE1E8;
                l.belly = 0xFFFFFF; l.inner = 0xFF9FB8; l.paw = 0xFFFFFF; l.cheek = 0xFF9DB8;
                l.accent = 0xE84462; l.accent2 = 0x5BBF7A; l.eye = 0x472E3E; l.iris = 0xF0628F; l.nose = 0xE27A94;
                l.whisk = 0xE3C4CC;
                break;
            case LULU:
                l.shape = Shape.DINO;
                l.fur = 0x9FE6BA; l.furDark = 0x64C996; l.capColor = 0x7FD8A8;
                l.belly = 0xFFF3C9; l.inner = 0xFFC4A8; l.paw = 0xCDF4DD; l.cheek = 0xFFA69A;
                l.accent = 0xF2B84B; l.accent2 = 0xFF8A4C; l.eye = 0x1F4436; l.iris = 0x2F9E7A; l.nose = 0x2E5A48;
                l.whisk = 0x8CC4A6; l.muzzle = true; l.muzzleColor = 0xD7F5E3;
                break;
            case LUMEI:
                l.shape = Shape.DINO;
                l.fur = 0xF4CCF2; l.furDark = 0xDE9EE9; l.capColor = 0xE9B5F0;
                l.belly = 0xFFF2FB; l.inner = 0xFFB7D5; l.paw = 0xFCE3F8; l.cheek = 0xFF9FCC;
                l.accent = 0xE477E0; l.accent2 = 0xFFA9F0; l.eye = 0x40294E; l.iris = 0xC75BD8; l.nose = 0xC77FBD;
                l.whisk = 0xCFA7D6; l.muzzle = true; l.muzzleColor = 0xFFF2FB; l.horns = true; l.frills = true;
                break;
            case CREAM:
            default:
                l.shape = Shape.CAT;
                l.fur = 0xFFE2BE; l.furDark = 0xF7B267; l.capColor = 0xF9BE7C;
                l.belly = 0xFFF8EC; l.inner = 0xFFB0AB; l.paw = 0xFFF1DE; l.cheek = 0xFFA8A0;
                l.accent = 0xFF9F43; l.accent2 = 0xFFD27A; l.eye = 0x3A2A22; l.iris = 0xC97A2E; l.nose = 0xD9786E;
                l.whisk = 0xC99A75; l.whiskers = true; l.cap = true;
                break;
        }
        l.earColor = l.furDark;
        if (l.muzzleColor == -1) l.muzzleColor = l.belly;
        return l;
    }

    /** 头部椭球正面的 Z 坐标。 */
    private static float headZ(float x, float y) {
        float dx = x / HRX, dy = (y - HEAD_Y) / HRY;
        float v = 1f - dx * dx - dy * dy;
        if (v < 0f) v = 0f;
        return HEAD_Z + HRZ * (float) Math.sqrt(v);
    }

    /**
     * 在头部椭球表面 (x,y) 处压入一个局部坐标系：+Z 沿表面外法线，+Y 朝上，+X 朝右。
     * 五官、腮红、斑块都借此贴在脸上，转到侧面也不会“浮空”。
     */
    private static void facePush(MeshBuilder mb, float x, float y, float lift) {
        float dx = x / HRX, dy = (y - HEAD_Y) / HRY;
        float v = 1f - dx * dx - dy * dy;
        if (v < 0.04f) v = 0.04f;
        float dz = (float) Math.sqrt(v);
        float px = x, py = y, pz = HEAD_Z + HRZ * dz;
        float nx = dx / HRX, ny = dy / HRY, nz = dz / HRZ;
        float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        nx /= nl; ny /= nl; nz /= nl;
        float rx = -(float) Math.toDegrees(Math.asin(Math.max(-1f, Math.min(1f, ny))));
        float ry = (float) Math.toDegrees(Math.atan2(nx, nz));
        mb.push(px + nx * lift, py + ny * lift, pz + nz * lift, rx, ry, 0f);
    }

    private static void ellipsoid(MeshBuilder mb, float cx, float cy, float cz,
                                  float rx, float ry, float rz, int color, int lon, int lat) {
        mb.ellipsoid(cx, cy, cz, rx, ry, rz, color, 0.12f, 16f, lon, lat);
    }

    static void build(MeshBuilder mb, PetSkin skin, BuildPose p) {
        Look l = look(skin);
        float t = p.timeMs / 1000f;
        buildTail(mb, l, t);
        buildLegs(mb, l, p, t);
        buildBody(mb, l);
        buildArms(mb, l, p, t);
        buildHead(mb, l, p, t);
        if (p.showKeyboard) buildKeyboard(mb, l, p, t);
    }

    // ---------------- 尾巴 ----------------

    private static void buildTail(MeshBuilder mb, Look l, float t) {
        float sway = (float) Math.sin(t * 2.1f) * 0.06f;
        switch (l.shape) {
            case BUNNY: {
                mb.sphere(0.24f, -0.46f, -0.34f, 0.20f, l.belly, 0.08f, 10f, 16, 11);
                mb.sphere(0.33f, -0.40f, -0.27f, 0.125f, l.belly, 0.08f, 10f, 14, 9);
                break;
            }
            case BEAR: {
                mb.sphere(0.23f, -0.45f, -0.34f, 0.155f, l.furDark, 0.12f, 16f, 16, 10);
                mb.sphere(0.27f, -0.42f, -0.29f, 0.09f, l.belly, 0.1f, 14f, 12, 8);
                break;
            }
            case DINO: {
                float[][] pts = {
                        {0.16f, -0.44f, -0.12f}, {0.50f, -0.50f, -0.28f}, {0.82f, -0.36f, -0.30f},
                        {1.00f, -0.12f, -0.24f}, {1.02f + sway, 0.12f, -0.16f}
                };
                float[] rad = {0.26f, 0.215f, 0.16f, 0.10f, 0.058f};
                int[] cols = {l.fur, l.fur, l.furDark, l.furDark};
                for (int i = 0; i < 4; i++) {
                    mb.capsule(pts[i][0], pts[i][1], pts[i][2], pts[i + 1][0], pts[i + 1][1], pts[i + 1][2],
                            rad[i], rad[i + 1], cols[i], 0.12f, 18f, 12);
                }
                if (l.frills) {
                    // 噜妹的尾鳍
                    mb.push(0.90f, -0.26f, -0.27f, 0f, 0f, -32f);
                    mb.ellipsoid(0, 0, 0, 0.105f, 0.28f, 0.075f, l.accent2, 0.2f, 16f, 14, 9);
                    mb.pop();
                    mb.push(0.98f, 0.02f, -0.20f, 0f, 0f, -18f);
                    mb.ellipsoid(0, 0, 0, 0.085f, 0.20f, 0.06f, l.accent, 0.2f, 16f, 12, 8);
                    mb.pop();
                } else {
                    // 噜噜的橙黄背刺
                    float[][] sp = {{0.46f, -0.30f, -0.27f}, {0.72f, -0.20f, -0.25f}, {0.93f, 0.0f, -0.20f}};
                    for (int i = 0; i < sp.length; i++) {
                        mb.capsule(sp[i][0], sp[i][1], sp[i][2], sp[i][0] + 0.03f, sp[i][1] + 0.19f, sp[i][2],
                                0.09f, 0.02f, i % 2 == 0 ? l.accent : l.accent2, 0.2f, 22f, 9);
                    }
                }
                break;
            }
            case CAT:
            default: {
                float[][] pts = {
                        {0.16f, -0.58f, -0.16f}, {0.50f, -0.60f, -0.18f}, {0.78f, -0.49f, -0.14f},
                        {0.91f, -0.25f, -0.08f}, {0.87f + sway, 0.01f, 0.0f}
                };
                float[] rad = {0.135f, 0.125f, 0.108f, 0.09f, 0.072f};
                for (int i = 0; i < 4; i++) {
                    int c = (i % 2 == 0) ? l.furDark : l.fur;
                    mb.capsule(pts[i][0], pts[i][1], pts[i][2], pts[i + 1][0], pts[i + 1][1], pts[i + 1][2],
                            rad[i], rad[i + 1], c, 0.12f, 18f, 11);
                }
                // 白色小尾尖
                mb.sphere(pts[4][0], pts[4][1] + 0.045f, pts[4][2] + 0.005f, 0.084f, l.belly, 0.14f, 20f, 16, 10);
                break;
            }
        }
    }

    // ---------------- 腿与脚 ----------------

    private static void buildLegs(MeshBuilder mb, Look l, BuildPose p, float t) {
        float tuck = clamp01(p.legTuck);
        float flail = clamp01(p.legFlail);
        float sl = (float) Math.sin(p.legPhase);
        int toeCol = mixColor(l.paw, l.furDark, 0.14f);
        for (int s = -1; s <= 1; s += 2) {
            boolean left = s < 0;
            float lift = Math.max(0f, left ? sl : -sl) * 0.085f;
            float zStep = (left ? sl : -sl) * 0.06f;
            float fl = flail * (float) Math.sin(t * 15f + (left ? 0f : 1.9f));
            float hipX = s * 0.205f;
            float footX = s * (0.235f - 0.035f * tuck) + flail * 0.075f * fl;
            float footY = -0.772f + 0.30f * tuck + lift + Math.max(0f, fl) * 0.05f * flail;
            float footZ = 0.135f + 0.04f * tuck + zStep - flail * 0.03f * fl;
            // 短腿
            mb.capsule(hipX, -0.50f, 0.02f, footX, footY + 0.09f, footZ - 0.01f,
                    0.155f, 0.135f, l.fur, 0.10f, 16f, 12);
            // 圆脚丫（浅色小袜子）
            mb.push(footX, footY, footZ, 0f, s * -8f, s * (3f + 2.5f * flail * fl));
            mb.ellipsoid(0, 0, 0, 0.19f, 0.115f, 0.265f, l.paw, 0.12f, 20f, 16, 10);
            // 两个小脚趾
            mb.ellipsoid(-0.062f, 0.042f, 0.182f, 0.048f, 0.042f, 0.052f, toeCol, 0.10f, 14f, 10, 7);
            mb.ellipsoid(0.062f, 0.042f, 0.182f, 0.048f, 0.042f, 0.052f, toeCol, 0.10f, 14f, 10, 7);
            mb.pop();
        }
    }

    // ---------------- 身体 ----------------

    private static void buildBody(MeshBuilder mb, Look l) {
        // 上半身 + 圆滚滚的下半身，叠出梨形小肚腩
        mb.ellipsoid(0, -0.16f, 0.0f, 0.355f, 0.33f, 0.325f, l.fur, 0.10f, 14f, 20, 12);
        mb.ellipsoid(0, -0.385f, 0.01f, 0.435f, 0.345f, 0.39f, l.fur, 0.10f, 14f, 22, 12);
        if (l.backPatch) {
            // 小八后背的蓝色花纹
            mb.ellipsoid(0, -0.10f, -0.22f, 0.365f, 0.36f, 0.26f, l.capColor, 0.12f, 18f, 18, 10);
        }
        // 肚皮
        mb.ellipsoid(0, -0.405f, 0.255f, 0.275f, 0.275f, 0.175f, l.belly, 0.08f, 12f, 18, 11);
    }

    // ---------------- 手臂 ----------------

    private static void buildArms(MeshBuilder mb, Look l, BuildPose p, float t) {
        int padCol = mixColor(l.paw, 0xFFFFFF, 0.55f);
        for (int s = -1; s <= 1; s += 2) {
            boolean left = s < 0;
            float lift = left ? (p.armLiftL >= 0 ? p.armLiftL : p.armLift)
                    : (p.armLiftR >= 0 ? p.armLiftR : p.armLift);
            lift = clamp01(lift);
            float fwd = clamp01(p.armType);
            boolean tap = left ? p.tapLeft : p.tapRight;
            float sx = s * 0.335f;
            float sy = lerp(-0.14f, -0.045f, fwd);
            float sz = lerp(0.035f, 0.16f, fwd);
            // 基础张开角（让手臂和身体之间留出缝隙，轮廓更分明）
            float out = 42f + lift * 108f;
            out += (float) Math.sin(t * 1.8f + (left ? 0f : 1.4f)) * 2.6f * (1f - fwd);
            // 举手时挥手
            out += s * p.armWave * lift * 13f * (float) Math.sin(t * 11f + (left ? 0f : 1.1f));
            // 打字姿态：双臂向前伸到键盘上；按下去时再压低一点
            float rx = -fwd * 68f - (tap ? 9f : 0f);
            out = lerp(out, 6f, fwd);
            float ty = sy - (tap ? 0.03f : 0f) - lift * 0.02f;
            // 走路摆臂
            rx += s * p.armSwing * 20f;

            mb.push(sx, ty, sz, rx, 0f, s * out);
            mb.sphere(0f, 0.01f, 0f, 0.145f, l.fur, 0.10f, 16f, 14, 9);
            mb.capsule(0f, 0.02f, 0f, 0f, -0.21f, 0.005f, 0.13f, 0.115f, l.fur, 0.10f, 16f, 12);
            mb.capsule(0f, -0.19f, 0.005f, 0f, -0.305f, 0.02f, 0.115f, 0.105f, l.fur, 0.10f, 16f, 12);
            // 圆手套（浅色小爪子）
            mb.ellipsoid(0f, -0.36f, 0.03f, 0.145f, 0.138f, 0.142f, l.paw, 0.12f, 20f, 16, 10);
            // 掌心肉垫
            mb.ellipsoid(0f, -0.352f, 0.15f, 0.08f, 0.072f, 0.046f, padCol, 0.2f, 26f, 12, 8);
            mb.pop();
        }
    }

    // ---------------- 头部 ----------------

    private static void buildHead(MeshBuilder mb, Look l, BuildPose p, float t) {
        mb.pushPivot(0f, -0.03f, 0.02f, p.headPitch, p.headYaw, p.headTilt, 0f, p.headBob, 0f);

        mb.ellipsoid(0f, HEAD_Y, HEAD_Z, HRX, HRY, HRZ, l.fur, 0.11f, 16f, 26, 16);
        if (l.cap) {
            mb.ellipsoid(0f, 0.535f, -0.005f, 0.606f, 0.38f, 0.556f, l.capColor, 0.12f, 18f, 24, 12);
        }

        buildEars(mb, l, p, t);

        buildFace(mb, l, p);
        buildAccessory(mb, l, p, t, l.accessory);
        mb.pop();
    }

    private static void buildFace(MeshBuilder mb, Look l, BuildPose p) {
        // 腮红
        int cheekHi = mixColor(l.cheek, 0xFFFFFF, 0.55f);
        for (int s = -1; s <= 1; s += 2) {
            facePush(mb, s * 0.405f, 0.268f, 0.004f);
            mb.ellipsoid(0, 0, 0, 0.105f, 0.062f, 0.022f, l.cheek, 0.04f, 10f, 14, 8);
            mb.ellipsoid(-s * 0.03f, 0.02f, 0.014f, 0.03f, 0.018f, 0.01f, cheekHi, 0.1f, 12f, 8, 6);
            mb.pop();
        }

        // 眉毛
        int browCol = mixColor(l.furDark, l.eye, 0.45f);
        float browUp = clamp(p.browUp, -1f, 1f);
        float browY = 0.596f + browUp * 0.028f;
        for (int s = -1; s <= 1; s += 2) {
            facePush(mb, s * EYE_X, browY, 0.006f);
            float innerY = 0.008f - browUp * 0.012f;
            float outerY = 0.004f - browUp * 0.010f;
            mb.capsule(-s * 0.055f, innerY, 0.0f, s * 0.070f, outerY + 0.002f, 0.0f,
                    0.015f, 0.011f, browCol, 0.12f, 16f, 7);
            mb.pop();
        }

        // 眼睛
        for (int s = -1; s <= 1; s += 2) {
            buildEye(mb, l, p, s);
        }

        // 鼻子与嘴
        if (l.muzzle) {
            facePush(mb, 0f, 0.252f, 0.006f);
            mb.ellipsoid(0, 0, 0, 0.245f, 0.172f, 0.085f, l.muzzleColor, 0.10f, 12f, 18, 11);
            mb.pop();
            facePush(mb, 0f, 0.285f, 0.060f);
            mb.ellipsoid(0, 0, 0, 0.074f, 0.052f, 0.046f, l.nose, 0.38f, 30f, 14, 9);
            mb.sphere(-0.024f, 0.018f, 0.036f, 0.014f, 0xFFFFFF, 0.9f, 60f, 8, 6);
            mb.pop();
            facePush(mb, 0f, 0.228f, 0.074f);
            drawMouth(mb, l, p);
            mb.pop();
        } else {
            facePush(mb, 0f, 0.292f, 0.010f);
            float nrx = l.shape == Shape.BUNNY ? 0.038f : 0.048f;
            float nry = l.shape == Shape.BUNNY ? 0.028f : 0.033f;
            mb.ellipsoid(0, 0, 0, nrx, nry, 0.03f, l.nose, 0.36f, 28f, 12, 8);
            mb.sphere(-0.014f, 0.010f, 0.024f, 0.008f, 0xFFFFFF, 0.9f, 60f, 6, 5);
            mb.pop();
            facePush(mb, 0f, 0.238f, 0.008f);
            drawMouth(mb, l, p);
            mb.pop();
        }

        // 胡须
        if (l.whiskers) {
            for (int s = -1; s <= 1; s += 2) {
                for (int k = 0; k < 2; k++) {
                    facePush(mb, s * 0.435f, 0.322f - k * 0.058f, 0.004f);
                    float dy = k == 0 ? 0.028f : -0.024f;
                    mb.capsule(s * 0.04f, 0f, 0f, s * 0.24f, dy, -0.03f, 0.011f, 0.004f, l.whisk, 0.05f, 10f, 6);
                    mb.capsule(s * 0.04f, -0.006f, 0f, s * 0.20f, dy * 0.12f, -0.025f, 0.010f, 0.004f, l.whisk, 0.05f, 10f, 6);
                    mb.pop();
                }
            }
        }
    }

    private static void buildEye(MeshBuilder mb, Look l, BuildPose p, int s) {
        facePush(mb, s * EYE_X, EYE_Y, 0.006f);
        float blink = clamp01(p.blink);
        if (p.eyes == EYES_CLOSED || (p.eyes == EYES_OPEN && blink < 0.24f)) {
            // 闭眼：柔和的向下弧线 + 小睫毛
            int c = l.eye;
            mb.capsule(-0.082f, 0.020f, 0.008f, 0f, -0.020f, 0.012f, 0.018f, 0.021f, c, 0.3f, 25f, 8);
            mb.capsule(0f, -0.020f, 0.012f, 0.082f, 0.020f, 0.008f, 0.021f, 0.018f, c, 0.3f, 25f, 8);
            mb.capsule(s * 0.085f, 0.022f, 0.006f, s * 0.122f, 0.040f, 0.0f, 0.016f, 0.007f, c, 0.3f, 20f, 6);
        } else if (p.eyes == EYES_HAPPY) {
            // 笑眼 “^ ^”
            int c = l.eye;
            mb.capsule(-0.086f, -0.020f, 0.012f, 0f, 0.044f, 0.014f, 0.020f, 0.025f, c, 0.45f, 30f, 8);
            mb.capsule(0f, 0.044f, 0.014f, 0.086f, -0.020f, 0.012f, 0.025f, 0.020f, c, 0.45f, 30f, 8);
            mb.capsule(s * 0.086f, 0.0f, 0.010f, s * 0.125f, 0.022f, 0.002f, 0.016f, 0.006f, c, 0.35f, 22f, 6);
        } else if (p.eyes == EYES_WIDE) {
            // 惊讶大眼
            mb.ellipsoid(0, 0, 0, 0.104f, 0.130f, 0.028f, l.eye, 0.5f, 30f, 16, 10);
            mb.ellipsoid(0, 0, 0.012f, 0.093f, 0.118f, 0.036f, 0xFFFFFF, 0.55f, 36f, 16, 10);
            mb.ellipsoid(s * -0.008f, -0.006f, 0.042f, 0.042f, 0.052f, 0.026f, l.eye, 0.8f, 50f, 12, 8);
            mb.sphere(-0.030f, 0.050f, 0.058f, 0.022f, 0xFFFFFF, 0.95f, 60f, 8, 6);
            mb.sphere(0.030f, -0.045f, 0.058f, 0.010f, 0x9FE8FF, 0.95f, 60f, 6, 5);
        } else if (p.eyes == EYES_STAR) {
            // 星星眼
            mb.ellipsoid(0, 0, 0, 0.108f, 0.134f, 0.026f, l.eye, 0.5f, 30f, 16, 10);
            mb.ellipsoid(0, 0, 0.010f, 0.096f, 0.121f, 0.042f, l.iris, 0.5f, 34f, 16, 10);
            mb.star(0f, 0.002f, 0.052f, 0.090f, 0.040f, 0.022f, 5, 0f, 0f, 0f, 0xFFE45C, 0.85f, 55f);
            mb.star(0f, 0.004f, 0.060f, 0.048f, 0.022f, 0.014f, 5, 0f, 0f, 0f, 0xFFF7C2, 0.9f, 60f);
            mb.sphere(-0.036f, 0.056f, 0.062f, 0.022f, 0xFFFFFF, 0.98f, 65f, 8, 6);
            mb.sphere(0.040f, -0.050f, 0.062f, 0.011f, 0xFFFFFF, 0.95f, 60f, 6, 5);
        } else {
            // 明亮的圆眼睛：深色眼眶 + 彩色虹膜 + 瞳孔 + 双高光 + 上睫毛
            mb.ellipsoid(0, 0, 0, 0.108f, 0.134f, 0.026f, l.eye, 0.45f, 26f, 18, 11);
            mb.ellipsoid(0, -0.004f, 0.010f, 0.094f, 0.118f, 0.046f, l.iris, 0.55f, 36f, 18, 11);
            mb.ellipsoid(0f, -0.064f, 0.044f, 0.052f, 0.034f, 0.022f, mixColor(l.iris, 0xFFFFFF, 0.55f), 0.6f, 40f, 12, 7);
            mb.ellipsoid(0f, 0.002f, 0.040f, 0.060f, 0.082f, 0.032f, l.eye, 0.7f, 46f, 14, 9);
            mb.sphere(-0.034f, 0.048f, 0.060f, 0.032f, 0xFFFFFF, 0.96f, 62f, 10, 7);
            mb.sphere(0.034f, -0.046f, 0.064f, 0.015f, 0xFFFFFF, 0.94f, 58f, 8, 6);
            mb.sphere(0.026f, 0.018f, 0.066f, 0.008f, 0xFFFFFF, 0.9f, 55f, 6, 5);
            mb.push(0f, 0.086f, 0.012f, 0f, 0f, s * 9f);
            mb.ellipsoid(0f, 0f, 0f, 0.114f, 0.042f, 0.032f, l.eye, 0.45f, 24f, 16, 8);
            mb.pop();
            mb.capsule(s * 0.098f, 0.080f, 0.014f, s * 0.146f, 0.106f, 0.0f, 0.019f, 0.006f, l.eye, 0.3f, 20f, 6);
        }
        mb.pop();
    }

    private static void drawMouth(MeshBuilder mb, Look l, BuildPose p) {
        float open = clamp01(p.mouthOpen);
        int lineCol = mixColor(l.eye, l.furDark, 0.30f);
        if (open > 0.14f) {
            // 张开的笑嘴：深色口腔 + 粉舌头
            float rx = 0.060f + 0.072f * open;
            float ry = 0.040f + 0.088f * open;
            mb.ellipsoid(0f, -ry * 0.20f + 0.004f, 0f, rx, ry, 0.032f, 0x7A3141, 0.10f, 12f, 16, 10);
            mb.ellipsoid(0f, -ry * 0.48f + 0.004f, 0.020f, rx * 0.66f, ry * 0.50f, 0.026f, 0xFF8FA3, 0.25f, 20f, 14, 8);
            if (p.tongue) {
                mb.ellipsoid(0f, -ry * 0.92f + 0.002f, 0.032f, rx * 0.42f, ry * 0.50f, 0.028f, 0xFF7896, 0.32f, 24f, 12, 7);
            }
        } else if (open > 0.02f) {
            // 微微张开的小嘴
            float rx = 0.050f + 0.048f * open, ry = 0.034f + 0.055f * open;
            mb.ellipsoid(0f, 0f, 0.004f, rx, ry, 0.026f, 0x7A3141, 0.10f, 12f, 14, 8);
            mb.ellipsoid(0f, -ry * 0.42f, 0.016f, rx * 0.62f, ry * 0.44f, 0.02f, 0xFF8FA3, 0.2f, 18f, 10, 6);
        } else {
            // 微笑猫嘴：“ω” 形，中缝 + 两侧弧线 + 上翘嘴角
            float w = l.shape == Shape.BEAR || l.shape == Shape.DINO ? 0.090f : 0.082f;
            float dep = 0.044f;
            mb.capsule(0f, 0.036f, 0.006f, 0f, 0.012f, 0.012f, 0.012f, 0.012f, lineCol, 0.1f, 14f, 6);
            mb.capsule(0f, 0.014f, 0.012f, -w * 0.5f, -0.012f, 0.012f, 0.0145f, 0.014f, lineCol, 0.14f, 16f, 7);
            mb.capsule(0f, 0.014f, 0.012f, w * 0.5f, -0.012f, 0.012f, 0.014f, 0.0145f, lineCol, 0.14f, 16f, 7);
            mb.capsule(-w * 0.5f, -0.012f, 0.012f, -w, -dep * 0.62f, 0.004f, 0.014f, 0.0125f, lineCol, 0.12f, 14f, 6);
            mb.capsule(w * 0.5f, -0.012f, 0.012f, w, -dep * 0.62f, 0.004f, 0.0125f, 0.014f, lineCol, 0.12f, 14f, 6);
            mb.capsule(-w, -dep * 0.62f, 0.004f, -w * 1.16f, -dep * 0.28f, 0.002f, 0.0115f, 0.007f, lineCol, 0.1f, 12f, 5);
            mb.capsule(w, -dep * 0.62f, 0.004f, w * 1.16f, -dep * 0.28f, 0.002f, 0.007f, 0.0115f, lineCol, 0.1f, 12f, 5);
        }
    }

    private static void buildEars(MeshBuilder mb, Look l, BuildPose p, float t) {
        float wig = (float) Math.sin(t * 2.0f) * 2.4f + p.earWiggle;
        if (l.shape == Shape.CAT) {
            for (int s = -1; s <= 1; s += 2) {
                if (l.foldedEar && s > 0) {
                    // 小八的折耳：向外耷拉
                    mb.push(0.345f, 0.785f, 0.03f, 6f, 0f, 18f + wig * 0.5f);
                    mb.capsule(0f, 0f, 0f, 0.275f, -0.095f, 0f, 0.17f, 0.055f, l.earColor, 0.10f, 16f, 12);
                    mb.capsule(0.02f, 0.02f, 0.075f, 0.215f, -0.065f, 0.055f, 0.085f, 0.02f, l.inner, 0.08f, 14f, 10);
                    mb.pop();
                } else {
                    mb.push(s * 0.33f, 0.75f, 0.005f, 0f, 0f, s * (6f + wig * 0.8f));
                    mb.capsule(0f, 0f, 0f, s * 0.235f, 0.37f, -0.015f, 0.265f, 0.052f, l.earColor, 0.10f, 16f, 12);
                    mb.capsule(s * -0.005f, 0.025f, 0.085f, s * 0.185f, 0.30f, 0.05f, 0.132f, 0.02f, l.inner, 0.08f, 14f, 10);
                    mb.pop();
                }
            }
        } else if (l.shape == Shape.BUNNY) {
            for (int s = -1; s <= 1; s += 2) {
                mb.push(s * 0.20f, 0.78f, -0.01f, 0f, 0f, s * (7f + wig));
                mb.capsule(0f, 0f, 0f, s * 0.06f, 0.60f, -0.035f, 0.165f, 0.115f, l.fur, 0.10f, 16f, 14);
                mb.capsule(s * 0.005f, 0.075f, 0.108f, s * 0.06f, 0.53f, 0.032f, 0.092f, 0.052f, l.inner, 0.08f, 14f, 12);
                mb.ellipsoid(s * 0.06f, 0.565f, -0.04f, 0.105f, 0.10f, 0.085f, l.furDark, 0.10f, 14f, 14, 9);
                mb.pop();
            }
        } else if (l.shape == Shape.BEAR) {
            float outer = l.bigEars ? 0.255f : 0.20f;
            float inner = l.bigEars ? 0.155f : 0.12f;
            float ex = l.bigEars ? 0.545f : 0.49f;
            for (int s = -1; s <= 1; s += 2) {
                mb.push(s * ex, 0.795f, -0.02f, 0f, 0f, s * (-10f + wig * 0.7f));
                mb.ellipsoid(0, 0, 0, outer, outer * 1.02f, 0.14f, l.earColor, 0.10f, 16f, 18, 11);
                mb.ellipsoid(0, 0, outer * 0.34f, inner, inner, 0.085f, l.inner, 0.08f, 14f, 15, 9);
                mb.pop();
            }
        } else if (l.shape == Shape.DINO) {
            if (l.horns) {
                for (int s = -1; s <= 1; s += 2) {
                    mb.capsule(s * 0.20f, 0.83f, 0f, s * 0.30f, 1.10f, -0.02f, 0.075f, 0.052f, l.accent, 0.22f, 26f, 11);
                    mb.sphere(s * 0.305f, 1.115f, -0.02f, 0.078f, l.accent2, 0.32f, 28f, 12, 8);
                }
            }
            if (l.frills) {
                // 六角恐龙的三对外鳃
                float[] y1 = {0.60f, 0.47f, 0.33f};
                float[] sx = {0.50f, 0.53f, 0.48f};
                float[] ex = {0.83f, 0.92f, 0.81f};
                float[] ey = {0.70f, 0.48f, 0.21f};
                for (int s = -1; s <= 1; s += 2) {
                    for (int i = 0; i < 3; i++) {
                        int c = (i % 2 == 0) ? l.accent2 : l.furDark;
                        mb.capsule(s * sx[i], y1[i], 0.02f, s * ex[i], ey[i] + wig * 0.002f, -0.01f, 0.072f, 0.038f, c, 0.16f, 20f, 10);
                        mb.sphere(s * ex[i], ey[i] + wig * 0.002f, -0.01f, 0.062f, l.accent, 0.26f, 26f, 11, 8);
                    }
                }
            }
        }
    }

    // ---------------- 配饰 ----------------

    private static void buildAccessory(MeshBuilder mb, Look l, BuildPose p, float t, PetSkin.Accessory acc) {
        switch (acc) {
            case LEAF: {
                mb.capsule(0f, 0.895f, 0f, 0.012f, 1.045f, 0f, 0.03f, 0.022f, 0x3E9B6B, 0.1f, 12f, 8);
                mb.push(-0.115f, 1.065f, 0f, 0f, 0f, 30f);
                mb.ellipsoid(0, 0, 0, 0.175f, 0.085f, 0.058f, 0x58C998, 0.22f, 22f, 16, 9);
                mb.pop();
                mb.push(0.125f, 1.095f, 0f, 0f, 0f, -28f);
                mb.ellipsoid(0, 0, 0, 0.165f, 0.08f, 0.052f, 0x7DDCB0, 0.22f, 22f, 16, 9);
                mb.pop();
                break;
            }
            case BOW: {
                addBow(mb, -0.29f, 0.845f, 0.215f, 0.92f, 0f, 0f, 12f, l.accent, l.accent2, true);
                break;
            }
            case GLASSES: {
                float y = EYE_Y + 0.012f, z = 0.585f, R = 0.168f;
                for (int s = -1; s <= 1; s += 2) {
                    mb.torus(s * EYE_X, y, z, R, 0.017f, 0f, 0f, 0f, l.accent, 0.7f, 52f, 20, 8);
                    mb.capsule(s * (EYE_X + R - 0.005f), y + 0.012f, z - 0.03f, s * 0.575f, y + 0.06f, 0.33f, 0.014f, 0.013f, l.accent, 0.6f, 44f, 8);
                    mb.capsule(s * 0.575f, y + 0.06f, 0.33f, s * 0.60f, y + 0.075f, 0.04f, 0.013f, 0.012f, l.accent, 0.6f, 44f, 8);
                }
                mb.capsule(-0.068f, y + 0.02f, z, 0.068f, y + 0.02f, z, 0.014f, 0.014f, l.accent, 0.6f, 44f, 8);
                break;
            }
            case STAR: {
                mb.star(-0.42f, 0.86f, 0.16f, 0.20f, 0.085f, 0.05f, 5, 0f, -8f, 14f, l.accent, 0.5f, 36f);
                mb.star(0.48f, 0.83f, 0.10f, 0.09f, 0.038f, 0.03f, 5, 0f, 10f, -12f, l.accent, 0.5f, 36f);
                mb.star(0.56f, 0.65f, 0.06f, 0.058f, 0.025f, 0.022f, 5, 0f, 15f, 20f, l.accent, 0.45f, 32f);
                mb.star(-0.60f, 0.61f, 0.06f, 0.062f, 0.027f, 0.024f, 5, 0f, -18f, -10f, l.accent, 0.45f, 32f);
                break;
            }
            case BELL: {
                mb.torus(0f, -0.03f, 0.01f, 0.385f, 0.05f, 96f, 0f, 0f, l.accent2, 0.3f, 24f, 30, 8);
                float bob = (float) Math.sin(t * 2.2f) * 0.01f;
                mb.sphere(0f, -0.105f + bob, 0.395f, 0.108f, l.accent, 0.65f, 48f, 18, 12);
                mb.capsule(0f, -0.15f + bob, 0.46f, 0f, -0.185f + bob, 0.445f, 0.012f, 0.010f, 0x8A5E18, 0.2f, 20f, 6);
                mb.sphere(-0.03f, -0.075f + bob, 0.475f, 0.026f, 0xFFF3C4, 0.85f, 50f, 8, 6);
                break;
            }
            case CLOUD: {
                mb.sphere(0.30f, 0.815f, 0.21f, 0.105f, 0xFFFFFF, 0.28f, 22f, 16, 10);
                mb.sphere(0.39f, 0.835f, 0.17f, 0.082f, 0xFFFFFF, 0.28f, 22f, 14, 9);
                mb.sphere(0.22f, 0.80f, 0.225f, 0.078f, 0xFFFFFF, 0.28f, 22f, 14, 9);
                mb.star(0.47f, 0.90f, 0.19f, 0.08f, 0.034f, 0.03f, 5, 0f, 8f, 18f, l.accent, 0.55f, 38f);
                break;
            }
            case SCARF: {
                mb.torus(0f, -0.03f, 0.01f, 0.385f, 0.085f, 96f, 0f, 0f, l.accent, 0.2f, 16f, 30, 9);
                float sw = (float) Math.sin(t * 2.4f) * 0.022f;
                mb.capsule(0.22f, -0.10f, 0.35f, 0.30f + sw, -0.38f, 0.43f, 0.085f, 0.07f, l.accent, 0.2f, 16f, 12);
                mb.capsule(0.30f, -0.12f, 0.39f, 0.40f + sw * 1.4f, -0.30f, 0.45f, 0.075f, 0.058f, 0xC74232, 0.2f, 16f, 10);
                break;
            }
            case BOWTIE: {
                mb.push(-0.155f, -0.072f, 0.375f, 0f, 0f, 16f);
                mb.ellipsoid(0, 0, 0, 0.172f, 0.112f, 0.075f, l.accent, 0.3f, 24f, 16, 9);
                mb.pop();
                mb.push(0.155f, -0.072f, 0.375f, 0f, 0f, -16f);
                mb.ellipsoid(0, 0, 0, 0.172f, 0.112f, 0.075f, l.accent, 0.3f, 24f, 16, 9);
                mb.pop();
                mb.sphere(0f, -0.072f, 0.432f, 0.068f, l.accent2, 0.35f, 28f, 12, 8);
                break;
            }
            case BERRY: {
                mb.push(-0.30f, 0.86f, 0.245f, 0f, -12f, 10f);
                // 绿叶
                mb.push(0f, 0.13f, 0f, 0f, 0f, 22f);
                mb.ellipsoid(-0.05f, 0f, 0f, 0.08f, 0.032f, 0.038f, l.accent2, 0.2f, 16f, 10, 6);
                mb.pop();
                mb.push(0f, 0.13f, 0f, 0f, 0f, -26f);
                mb.ellipsoid(0.055f, 0f, 0f, 0.075f, 0.03f, 0.036f, l.accent2, 0.2f, 16f, 10, 6);
                mb.pop();
                mb.capsule(0f, 0.125f, 0f, 0.01f, 0.185f, 0f, 0.026f, 0.012f, l.accent2, 0.2f, 16f, 6);
                // 草莓
                mb.ellipsoid(0f, 0f, 0f, 0.112f, 0.135f, 0.095f, l.accent, 0.68f, 44f, 16, 11);
                mb.sphere(-0.022f, 0.038f, 0.086f, 0.026f, 0xFFFFFF, 0.95f, 60f, 8, 6);
                int seed = 0xFFE27A;
                mb.sphere(-0.045f, -0.045f, 0.085f, 0.013f, seed, 0.5f, 34f, 6, 5);
                mb.sphere(0.045f, -0.035f, 0.085f, 0.013f, seed, 0.5f, 34f, 6, 5);
                mb.sphere(0f, -0.085f, 0.082f, 0.013f, seed, 0.5f, 34f, 6, 5);
                mb.sphere(-0.005f, 0f, 0.095f, 0.013f, seed, 0.5f, 34f, 6, 5);
                mb.pop();
                break;
            }
            case CAP: {
                mb.ellipsoid(0f, 0.755f, -0.01f, 0.505f, 0.235f, 0.505f, l.accent, 0.25f, 20f, 22, 11);
                mb.ellipsoid(0f, 0.735f, -0.01f, 0.512f, 0.062f, 0.512f, 0xE0A532, 0.2f, 18f, 22, 8);
                mb.push(0f, 0.722f, 0.40f, -10f, 0f, 0f);
                mb.ellipsoid(0f, 0f, 0f, 0.365f, 0.042f, 0.245f, 0xE8AE3E, 0.3f, 20f, 18, 7);
                mb.pop();
                mb.sphere(0f, 0.985f, -0.01f, 0.055f, 0xFFD766, 0.42f, 30f, 10, 7);
                break;
            }
            case RIBBON: {
                addBow(mb, -0.265f, 0.875f, 0.185f, 1.0f, 0f, 0f, 14f, l.accent, l.accent2, true);
                break;
            }
            case NONE:
            default:
                break;
        }
    }

    private static void addBow(MeshBuilder mb, float cx, float cy, float cz, float s,
                               float rx, float ry, float rz, int col, int centerCol, boolean tails) {
        mb.push(cx, cy, cz, rx, ry, rz);
        if (tails) {
            mb.capsule(-0.025f * s, -0.045f * s, 0f, -0.145f * s, -0.27f * s, -0.01f * s, 0.046f * s, 0.028f * s, col, 0.22f, 20f, 8);
            mb.capsule(0.025f * s, -0.045f * s, 0f, 0.135f * s, -0.27f * s, -0.01f * s, 0.046f * s, 0.028f * s, col, 0.22f, 20f, 8);
        }
        mb.push(-0.145f * s, 0.02f * s, 0f, 0f, 0f, 23f);
        mb.ellipsoid(0, 0, 0, 0.155f * s, 0.10f * s, 0.066f * s, col, 0.26f, 22f, 14, 8);
        mb.pop();
        mb.push(0.145f * s, 0.02f * s, 0f, 0f, 0f, -23f);
        mb.ellipsoid(0, 0, 0, 0.155f * s, 0.10f * s, 0.066f * s, col, 0.26f, 22f, 14, 8);
        mb.pop();
        mb.sphere(0, 0.02f * s, 0.038f * s, 0.066f * s, centerCol, 0.32f, 28f, 12, 8);
        mb.pop();
    }

    // ---------------- 键盘道具 ----------------

    private static void buildKeyboard(MeshBuilder mb, Look l, BuildPose p, float t) {
        float bounce = p.tapSide >= 0 ? -0.005f : 0f;
        // 可可色托盘小键盘：悬在团子胸前，朝观众倾斜让彩色键帽看得清
        // 注意 push 的局部坐标以肩/键盘中心 (0,-0.385,0.60) 为原点
        mb.push(0f, -0.385f, 0.60f, -20f, 0f, 0f);
        mb.ellipsoid(0f, -0.024f + bounce, 0f, 0.46f, 0.058f, 0.185f, 0x7C6458, 0.16f, 24f, 20, 10);
        mb.ellipsoid(0f, 0.002f + bounce, 0f, 0.425f, 0.032f, 0.162f, 0x5A463E, 0.12f, 20f, 18, 8);
        int[] palette = {0xFF9FB4, 0xFFD166, 0x7FE3B8, 0x7FC4FF, 0xC7A8FF, 0xFFB08A};
        for (int row = 0; row < 2; row++) {
            for (int i = 0; i < 6; i++) {
                float kx = -0.345f + i * 0.138f;
                float kz = row == 0 ? -0.066f : 0.066f;
                boolean pressed = (p.tapSide == 0 && row == 0 && i == 0) || (p.tapSide == 1 && row == 1 && i == 5);
                int col = pressed ? 0xFF8A3D : palette[(i + row * 2) % palette.length];
                mb.ellipsoid(kx, (pressed ? 0.036f : 0.048f) + bounce, kz, 0.060f, pressed ? 0.028f : 0.044f, 0.055f,
                        col, pressed ? 0.45f : 0.32f, 26f, 10, 7);
            }
        }
        mb.pop();
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float clamp01(float v) {
        return v < 0 ? 0 : (v > 1 ? 1 : v);
    }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    static int mixColor(int a, int b, float t) {
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        int r = Math.round(ar + (br - ar) * t);
        int g = Math.round(ag + (bg - ag) * t);
        int bl = Math.round(ab + (bb - ab) * t);
        return (r << 16) | (g << 8) | bl;
    }
}
