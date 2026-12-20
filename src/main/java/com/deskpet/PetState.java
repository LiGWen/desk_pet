package com.deskpet;

/** 桌宠行为状态。 */
public enum PetState {
    /** 原地待机：呼吸、眨眼。 */
    IDLE,
    /** 走路（闲逛或跟随鼠标）。 */
    WALK,
    /** 被鼠标拖拽中。 */
    DRAG,
    /** 松手后下落。 */
    FALL,
    /** 被戳 / 落地时的 Q 弹反应。 */
    REACT,
    /** 打瞌睡。 */
    SLEEP,
    /** 打字跟随：被按键唤起，左右爪交替拍键盘。 */
    TYPE
}
