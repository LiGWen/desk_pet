package com.deskpet;

import java.awt.Color;

/**
 * 可解锁的团子造型，共 12 款。等级达到 unlockLevel 即自动解锁；
 * 3D 模式由 {@link Pet3DModel} 现场建模渲染，2D 回退模式由 {@link ProceduralPet} 绘制。
 *
 * <p>「小八 / 图图 / 布布 / 一二 / 噜噜 / 噜妹」均为原创设计的 3D 团子形象，
 * 只沿用这些可爱的昵称，不复刻任何已有动漫或表情包角色。</p>
 */
public enum PetSkin {

    CREAM("奶油团子", 1, "软乎乎的初始搭档，橘白小猫",
            Accessory.NONE, new Color(0xFF, 0x9F, 0x43),
            0xFFEFD6, 0xFFCF8A, 0xF6A553, 0xFFC27E, 0xFFAEB8, 0xF29E4F, 0xF3A456,
            0x3F2E28, 0xFF8B94, 0x82604A),

    MINT("薄荷团子", 2, "头顶小嫩芽，清爽提神",
            Accessory.LEAF, new Color(0x3F, 0xBF, 0x95),
            0xE8FFF4, 0xA8E6CF, 0x6CC7A5, 0x8FDCC0, 0xFFB7C5, 0x5BBF9A, 0x7BD3B4,
            0x23433A, 0xFF8FA3, 0x4E7E6E),

    PEACH("蜜桃团子", 3, "戴着蝴蝶结的长耳兔兔",
            Accessory.BOW, new Color(0xFF, 0x7A, 0x9A),
            0xFFF0F3, 0xFFB7C5, 0xF58EA5, 0xFFA8BA, 0xFFE0E6, 0xF58EA5, 0xFFA8BA,
            0x4A2C33, 0xFF6B8A, 0x8A5A66),

    INK("墨墨团子", 4, "戴着圆眼镜的夜猫子",
            Accessory.GLASSES, new Color(0x4B, 0x55, 0x63),
            0x5C6370, 0x3F4652, 0x272C35, 0x454C59, 0xF0A6B5, 0x343A45, 0x4A5260,
            0xF5EFE6, 0xFF8B94, 0xB9C2CF),

    STAR("星夜团子", 5, "头顶星星，灵感闪闪发光",
            Accessory.STAR, new Color(0x63, 0x66, 0xF1),
            0xA5B4FC, 0x6366F1, 0x3B3A8C, 0x818CF8, 0xF9A8D4, 0x4F46E5, 0x7C83F5,
            0xFFF7E6, 0xF0ABFC, 0xC7D2FE),

    GOLD("金桂团子", 6, "挂着金铃铛的招财团子",
            Accessory.BELL, new Color(0xE8, 0xA0, 0x2C),
            0xFFF6D6, 0xFFD166, 0xE8A02C, 0xFFC857, 0xFFB3A7, 0xD9921F, 0xF2B544,
            0x4B3520, 0xFF8F7A, 0x8B6A43),

    XIAOBA("小八", 7, "原创 · 蓝白折耳小猫，云朵发卡",
            Accessory.CLOUD, new Color(0x4A, 0x9B, 0xF0),
            0xF4FAFF, 0xBBDDFB, 0x7DB8F5, 0x7DB8F5, 0xFFB8C8, 0xFFFFFF, 0x7DB8F5,
            0x2B3A55, 0xFF9BB5, 0x7E9DC2),

    TUTU("图图", 8, "原创 · 大耳朵阳光小熊，红围巾",
            Accessory.SCARF, new Color(0xF0, 0x8A, 0x24),
            0xFFF7DD, 0xFFE08A, 0xF6BA55, 0xF2B24E, 0xFFA48F, 0xFFF3CF, 0xF2B24E,
            0x4A3325, 0xFF9B8A, 0xB58B52),

    BUBU("布布", 9, "原创 · 可可色小熊，蓝领结",
            Accessory.BOWTIE, new Color(0x4F, 0x8D, 0xE8),
            0xE3B68F, 0xC28A63, 0x9A6847, 0x9A6847, 0xE9A999, 0xD9AA82, 0x8E5B3B,
            0x3D2A1E, 0xF2A08E, 0x7E563B),

    YIYI("一二", 10, "原创 · 奶白兔兔，草莓发夹",
            Accessory.BERRY, new Color(0xFF, 0x6F, 0x9C),
            0xFFFBF8, 0xFFEFF0, 0xFFD7E0, 0xFFF5F3, 0xFFA3BC, 0xFFFFFF, 0xFFE4EA,
            0x4B3040, 0xFF9BB5, 0xD9B8C0),

    LULU("噜噜", 11, "原创 · 薄荷小恐龙，小黄帽",
            Accessory.CAP, new Color(0xF2, 0xB8, 0x4B),
            0xCFF7DD, 0xA2E6B9, 0x6ED09A, 0xF2B84B, 0xFFC4A8, 0xDDF9E8, 0x6ED09A,
            0x244437, 0xFFA59B, 0x5D9E7D),

    LUMEI("噜妹", 12, "原创 · 香芋粉六角恐龙，蝴蝶结",
            Accessory.RIBBON, new Color(0xD8, 0x6B, 0xD8),
            0xFBE3F7, 0xF0C2EE, 0xD99BE0, 0xE39BE8, 0xFFB7D5, 0xFFEFFB, 0xE39BE8,
            0x46304F, 0xFF9BC6, 0xB68EC0);

    public enum Accessory {
        NONE, LEAF, BOW, GLASSES, STAR, BELL, CLOUD, SCARF, BOWTIE, BERRY, CAP, RIBBON
    }

    public final String displayName;
    public final int unlockLevel;
    public final String hint;
    public final Accessory accessory;
    public final Color accent;
    public final int bodyTop;
    public final int bodyMid;
    public final int bodyBottom;
    public final int earOut;
    public final int earIn;
    public final int paw;
    public final int tail;
    public final int face;
    public final int blush;
    public final int whisker;

    PetSkin(String displayName, int unlockLevel, String hint, Accessory accessory, Color accent,
            int bodyTop, int bodyMid, int bodyBottom, int earOut, int earIn, int paw, int tail,
            int face, int blush, int whisker) {
        this.displayName = displayName;
        this.unlockLevel = unlockLevel;
        this.hint = hint;
        this.accessory = accessory;
        this.accent = accent;
        this.bodyTop = bodyTop;
        this.bodyMid = bodyMid;
        this.bodyBottom = bodyBottom;
        this.earOut = earOut;
        this.earIn = earIn;
        this.paw = paw;
        this.tail = tail;
        this.face = face;
        this.blush = blush;
        this.whisker = whisker;
    }

    public static PetSkin byIndex(int index) {
        PetSkin[] all = values();
        if (index < 0 || index >= all.length) return CREAM;
        return all[index];
    }

    /** 用作文件名 / 资源名的短标识，例如 CREAM -> cream。 */
    public String slug() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    /** 3D 图鉴预览缓存使用的 key，避免依赖枚举下标。 */
    public int id() {
        return ordinal() + 1;
    }
}
