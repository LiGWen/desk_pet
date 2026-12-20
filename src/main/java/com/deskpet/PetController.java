package com.deskpet;

import java.awt.MouseInfo;
import java.awt.PointerInfo;
import java.awt.Rectangle;
import java.util.List;
import java.util.Random;

/** 桌宠行为状态机：闲逛、跟随鼠标、拖拽、坠落、被戳反应、打瞌睡。 */
public class PetController {

    public interface Host {
        void say(String text);
    }

    private final PetConfig cfg;
    private final Host host;
    private final Random rnd = new Random();

    private Rectangle workArea = new Rectangle(0, 0, 1280, 800);
    private int petW = 128;
    private int petH = 128;
    private double groundY;
    private boolean placed;

    /** 窗口左上角坐标（逻辑坐标，可为小数）。 */
    private double x;
    private double y;
    private double vy;
    /** 闲逛的“家”位置（窗口左上角 x）：拖动或结束跟随后更新，闲逛只在它附近小范围活动。 */
    private double homeX;

    private PetState state = PetState.IDLE;
    private long stateStart = System.currentTimeMillis();
    private long lastInteraction = System.currentTimeMillis();
    private long nextWanderAt;
    private long nextSleepMsgAt;
    private long reactDuration = 340;
    private double targetX;
    private boolean facingLeft;
    private boolean followMode;
    private String lastMessage;
    private long lastKeyAt;
    /** 下一爪用哪只：0 左爪，1 右爪；初始为 1，这样第一下是左爪。 */
    private int tapSide = 1;

    /** 停手多久后从“拍爪”回到待机。 */
    public static final int TYPE_HOLD_MS = 760;

    public PetController(PetConfig cfg, Host host) {
        this.cfg = cfg;
        this.host = host;
    }

    /** 设置活动区域与宠物窗口尺寸；首次调用时会把宠物放到屏幕右下角的地面上。 */
    public void setGeometry(Rectangle workArea, int w, int h, int groundMargin) {
        this.workArea = new Rectangle(workArea);
        this.petW = Math.max(1, w);
        this.petH = Math.max(1, h);
        this.groundY = workArea.y + workArea.height - h - groundMargin;
        if (!placed) {
            placed = true;
            x = workArea.x + workArea.width - w - Math.max(60, workArea.width / 12);
            y = groundY;
            homeX = x;
            long now = System.currentTimeMillis();
            lastInteraction = now;
            nextWanderAt = now + 4500;
        } else {
            x = clamp(x, xmin(), Math.max(xmin(), xmax()));
            homeX = clamp(homeX, xmin(), Math.max(xmin(), xmax()));
            if (state != PetState.DRAG && state != PetState.FALL) {
                y = groundY;
            } else {
                y = clamp(y, workArea.y, Math.max(workArea.y, workArea.y + workArea.height - h));
            }
        }
    }

    /**
     * 缩放（窗口尺寸变化）时以脚底中心为锚点调整窗口位置：
     * 桌宠不会因为放大/缩小而瞬移，仍然站在原来的地面位置。
     */
    public void resize(int w, int h, int groundMargin) {
        int oldW = petW;
        petW = Math.max(1, w);
        petH = Math.max(1, h);
        groundY = workArea.y + workArea.height - petH - groundMargin;
        double shift = (oldW - petW) / 2.0;
        double lo = xmin();
        double hi = Math.max(lo, xmax());
        x = clamp(x + shift, lo, hi);
        homeX = clamp(homeX + shift, lo, hi);
        if (state != PetState.DRAG && state != PetState.FALL) {
            y = groundY;
        } else {
            y = clamp(y, workArea.y, Math.max(workArea.y, workArea.y + workArea.height - petH));
        }
    }

    // ---------------- 状态查询 ----------------

    public PetState state() {
        return state;
    }

    public long stateElapsedMs() {
        return System.currentTimeMillis() - stateStart;
    }

    public int x() {
        return (int) Math.round(x);
    }

    public int y() {
        return (int) Math.round(y);
    }

    public boolean facingLeft() {
        return facingLeft;
    }

    public boolean isFollowMode() {
        return followMode;
    }

    /** 当前该显示拍爪动画的哪一帧：0 左爪、1 右爪。 */
    public int tapFrame() {
        return tapSide;
    }

    private double centerX() {
        return x + petW / 2.0;
    }

    private double xmin() {
        return workArea.x;
    }

    private double xmax() {
        return workArea.x + workArea.width - petW;
    }

    private static double clamp(double v, double lo, double hi) {
        if (v < lo) return lo;
        if (v > hi) return hi;
        return v;
    }

    // ---------------- 外部动作 ----------------

    public void greet() {
        sayInternal(randomMessage());
    }

    /** 左键单击：戳一下，Q 弹并冒泡说话；如果在睡觉会被叫醒。 */
    public void poke() {
        long now = System.currentTimeMillis();
        lastInteraction = now;
        if (state == PetState.DRAG || state == PetState.FALL) return;
        wake(now);
        state = PetState.REACT;
        stateStart = now;
        reactDuration = 340;
        nextWanderAt = now + 2500 + rnd.nextInt(4000);
        sayInternal(randomMessage());
    }

    /**
     * 收到一次有效按键：唤醒打盹的桌宠，切换到拍爪状态并左右爪交替；
     * 打字期间不再自己乱逛，停手 {@link #TYPE_HOLD_MS} 毫秒后回到待机。
     */
    public void onTypingActivity(long now) {
        lastInteraction = now;
        lastKeyAt = now;
        if (state == PetState.DRAG || state == PetState.FALL) return;
        tapSide = 1 - tapSide;
        if (state != PetState.TYPE) {
            state = PetState.TYPE;
            stateStart = now;
        }
        nextWanderAt = now + TYPE_HOLD_MS + 2200 + rnd.nextInt(2500);
    }

    public void speakRandom() {
        long now = System.currentTimeMillis();
        lastInteraction = now;
        wake(now);
        sayInternal(randomMessage());
    }

    public void sleepNow() {
        long now = System.currentTimeMillis();
        lastInteraction = now;
        if (followMode) {
            sayInternal(randomMessage());
            return;
        }
        if (state == PetState.IDLE || state == PetState.WALK || state == PetState.REACT || state == PetState.TYPE) {
            sleep(now, 7000 + rnd.nextInt(2000));
            sayInternal("Zzz…");
        }
    }

    public void setFollowMode(boolean on) {
        if (this.followMode == on) return;
        this.followMode = on;
        long now = System.currentTimeMillis();
        if (on) {
            wake(now);
            lastInteraction = now;
            sayInternal("我跟着你啦~");
        } else {
            // 跟着鼠标走远后取消跟随：把当前位置当成新家，别再大老远跑回屏幕角落
            homeX = clamp(x, xmin(), Math.max(xmin(), xmax()));
            nextWanderAt = now + 1200 + rnd.nextInt(2500);
            sayInternal("那我先自己逛逛~");
        }
    }

    public void dragStart() {
        long now = System.currentTimeMillis();
        lastInteraction = now;
        vy = 0;
        state = PetState.DRAG;
        stateStart = now;
    }

    public void dragMove(int nx, int ny) {
        x = clamp(nx, workArea.x, Math.max(workArea.x, workArea.x + workArea.width - petW));
        y = clamp(ny, workArea.y, Math.max(workArea.y, workArea.y + workArea.height - petH));
    }

    public void dragEnd() {
        long now = System.currentTimeMillis();
        lastInteraction = now;
        vy = 0;
        // 松手落地的位置成为新的“家”
        homeX = clamp(x, xmin(), Math.max(xmin(), xmax()));
        state = PetState.FALL;
        stateStart = now;
    }

    // ---------------- 每帧推进 ----------------

    public void tick(int dtMs) {
        long now = System.currentTimeMillis();
        switch (state) {
            case IDLE:
                updateIdle(now);
                break;
            case WALK:
                updateWalk(now, dtMs);
                break;
            case FALL:
                updateFall(now, dtMs);
                break;
            case REACT:
                if (now - stateStart >= reactDuration) {
                    state = PetState.IDLE;
                    stateStart = now;
                    if (nextWanderAt < now + 800) {
                        nextWanderAt = now + 1200 + rnd.nextInt(3500);
                    }
                }
                break;
            case SLEEP:
                updateSleep(now);
                break;
            case TYPE:
                if (now - lastKeyAt >= TYPE_HOLD_MS) {
                    state = PetState.IDLE;
                    stateStart = now;
                    if (nextWanderAt < now + 800) {
                        nextWanderAt = now + 1800 + rnd.nextInt(3000);
                    }
                }
                break;
            case DRAG:
            default:
                break;
        }
    }

    private void updateIdle(long now) {
        if (followMode) {
            int[] mx = new int[1];
            if (readMouseX(mx) && Math.abs(mx[0] - centerX()) > cfg.followDistance) {
                state = PetState.WALK;
                stateStart = now;
                return;
            }
        }
        if (!followMode && now - lastInteraction >= cfg.sleepAfterSeconds * 1000L) {
            sleep(now, 700);
            return;
        }
        if (!followMode && now >= nextWanderAt) {
            startRandomWalk(now);
        }
    }

    private void startRandomWalk(long now) {
        if (cfg.wanderRadius <= 0) {
            nextWanderAt = now + 4000 + rnd.nextInt(4000);
            return;
        }
        double fullLo = xmin();
        double fullHi = Math.max(fullLo, xmax());
        // 只在“家”附近 wanderRadius 像素内小范围溜达，不会满屏乱跑挡住工作窗口
        double lo = clamp(homeX - cfg.wanderRadius, fullLo, fullHi);
        double hi = clamp(homeX + cfg.wanderRadius, fullLo, fullHi);
        if (hi - lo < 8) {
            lo = fullLo;
            hi = fullHi;
        }
        double span = hi - lo;
        double tx = x;
        double minMove = Math.min(70, span * 0.35);
        if (minMove < 4) minMove = 4;
        for (int i = 0; i < 8; i++) {
            tx = lo + rnd.nextDouble() * span;
            if (Math.abs(tx - x) >= minMove) break;
        }
        if (Math.abs(tx - x) < 4) {
            nextWanderAt = now + 1500 + rnd.nextInt(3000);
            return;
        }
        targetX = tx;
        state = PetState.WALK;
        stateStart = now;
    }

    private void updateWalk(long now, int dtMs) {
        if (followMode) {
            int[] mx = new int[1];
            if (!readMouseX(mx)) {
                arrive(now);
                return;
            }
            double diff = mx[0] - centerX();
            if (Math.abs(diff) <= cfg.followDistance) {
                arrive(now);
                return;
            }
            int dir = diff > 0 ? 1 : -1;
            // 停在距离鼠标 followDistance 的位置，而不是压到鼠标上
            double targetCenter = mx[0] - dir * cfg.followDistance;
            targetX = targetCenter - petW / 2.0;
        }
        double dx = targetX - x;
        if (Math.abs(dx) < 3) {
            arrive(now);
            return;
        }
        int dir = dx > 0 ? 1 : -1;
        double lo = xmin();
        double hi = Math.max(lo, xmax());
        if ((dir < 0 && x <= lo) || (dir > 0 && x >= hi)) {
            arrive(now);
            return;
        }
        double step = cfg.walkSpeed * dtMs / 1000.0;
        if (step > Math.abs(dx)) step = Math.abs(dx);
        facingLeft = dir < 0;
        x = clamp(x + dir * step, lo, hi);
    }

    private void arrive(long now) {
        state = PetState.IDLE;
        stateStart = now;
        nextWanderAt = now + 1800 + rnd.nextInt(4500);
    }

    private void updateFall(long now, int dtMs) {
        double s = dtMs / 1000.0;
        vy += cfg.gravity * s;
        y += vy * s;
        if (y >= groundY) {
            y = groundY;
            vy = 0;
            // 落地：Q 弹一下（不冒泡）
            state = PetState.REACT;
            stateStart = now;
            reactDuration = 300;
            nextWanderAt = now + 1500 + rnd.nextInt(3000);
        }
    }

    private void updateSleep(long now) {
        if (now >= nextSleepMsgAt) {
            sayInternal(rnd.nextBoolean() ? "Zzz…" : "呼…呼…");
            nextSleepMsgAt = now + 6000 + rnd.nextInt(3000);
        }
    }

    private void sleep(long now, long firstMsgDelay) {
        state = PetState.SLEEP;
        stateStart = now;
        nextSleepMsgAt = now + firstMsgDelay;
    }

    private void wake(long now) {
        if (state == PetState.SLEEP) {
            state = PetState.IDLE;
            stateStart = now;
            nextWanderAt = now + 1800 + rnd.nextInt(3000);
        }
    }

    private String randomMessage() {
        List<String> msgs = cfg.messages;
        if (msgs == null || msgs.isEmpty()) return "喵？";
        if (msgs.size() == 1) return msgs.get(0);
        String pick = lastMessage;
        for (int i = 0; i < 8 && (pick == null || pick.equals(lastMessage)); i++) {
            pick = msgs.get(rnd.nextInt(msgs.size()));
        }
        lastMessage = pick;
        return pick;
    }

    private void sayInternal(String text) {
        host.say(text);
    }

    private boolean readMouseX(int[] out) {
        try {
            PointerInfo pi = MouseInfo.getPointerInfo();
            if (pi != null) {
                out[0] = pi.getLocation().x;
                return true;
            }
        } catch (Exception ignore) {
        }
        return false;
    }
}
