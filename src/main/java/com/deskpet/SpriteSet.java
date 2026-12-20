package com.deskpet;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 所有状态对应的精灵集合。
 * 某个状态没有专属素材时，自动回退到 idle（或任意已有素材 / 根目录公共素材），
 * 所以哪怕只丢一张图进来也能跑。
 */
public final class SpriteSet {

    public final int canvasW;
    public final int canvasH;
    private final EnumMap<PetState, Sprite> sprites = new EnumMap<PetState, Sprite>(PetState.class);
    private Sprite fallback;

    public SpriteSet(int canvasW, int canvasH, Map<PetState, List<Frame>> provided, List<Frame> shared) {
        this.canvasW = Math.max(1, canvasW);
        this.canvasH = Math.max(1, canvasH);

        layoutAll(provided, shared);

        // 选一个兜底精灵：idle 优先，其次 walk，再其次任意已提供的
        Sprite base = null;
        PetState[] order = new PetState[PetState.values().length];
        order[0] = PetState.IDLE;
        order[1] = PetState.WALK;
        int k = 2;
        for (PetState s : PetState.values()) {
            if (s != PetState.IDLE && s != PetState.WALK) order[k++] = s;
        }
        for (PetState s : order) {
            List<Frame> fs = provided.get(s);
            if (fs != null && !fs.isEmpty()) {
                base = new Sprite(s.name().toLowerCase(), fs, true);
                break;
            }
        }
        if (base == null && shared != null && !shared.isEmpty()) {
            base = new Sprite("shared", shared, true);
        }
        if (base == null) {
            throw new IllegalStateException("没有任何可用的精灵素材");
        }

        fallback = base;
        for (PetState s : PetState.values()) {
            List<Frame> fs = provided.get(s);
            if (fs != null && !fs.isEmpty()) {
                boolean nonLoop = (s == PetState.REACT || s == PetState.FALL || s == PetState.TYPE);
                sprites.put(s, new Sprite(s.name().toLowerCase(), fs, !nonLoop));
            } else {
                sprites.put(s, base);
            }
        }
    }

    private void layoutAll(Map<PetState, List<Frame>> provided, List<Frame> shared) {
        for (List<Frame> list : provided.values()) layoutFrames(list);
        if (shared != null) layoutFrames(shared);
    }

    private void layoutFrames(List<Frame> frames) {
        for (Frame f : frames) {
            f.layout((canvasW - f.image.getWidth()) / 2, canvasH - f.image.getHeight());
        }
    }

    public Sprite get(PetState state) {
        return sprites.get(state);
    }

    /** 该状态是否有自己的素材（否则回退到了公共兜底精灵）。 */
    public boolean isDedicated(PetState state) {
        return sprites.get(state) != fallback;
    }

    public Sprite idle() {
        return sprites.get(PetState.IDLE);
    }
}
