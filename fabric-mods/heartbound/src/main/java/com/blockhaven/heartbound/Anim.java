package com.blockhaven.heartbound;

import java.util.Locale;

/**
 * Анимации спутника. Сами движения — в assets/heartbound/animations/*.json (клип с тем же id,
 * для игрока-партнёра — «id.partner»).
 */
public enum Anim {
    //          тиков партнёр расстояние  расстановка        камера
    NONE(0, false, 0, Layout.NONE, Cam.NONE),
    HUG(80, true, 0.62, Layout.FACE, Cam.SIDE),
    KISS(90, true, 0.78, Layout.FACE, Cam.SIDE),
    HOLD(0, true, 0, Layout.NONE, Cam.NONE),
    HANDSHAKE(54, true, 0.95, Layout.FACE, Cam.SIDE),
    WAVE(40, false, 0, Layout.NONE, Cam.NONE),
    DANCE(110, false, 0, Layout.NONE, Cam.NONE),
    PAT(70, true, 0.72, Layout.FACE, Cam.SIDE),
    SHY(50, false, 0, Layout.NONE, Cam.NONE),
    CHEER(36, false, 0, Layout.NONE, Cam.NONE),
    STRETCH(56, false, 0, Layout.NONE, Cam.NONE),
    SKY(80, false, 0, Layout.NONE, Cam.NONE),
    GIFT(36, false, 0, Layout.NONE, Cam.NONE),
    THINK(0, false, 0, Layout.NONE, Cam.NONE),
    CHEEK_KISS(64, true, 0.7, Layout.FACE, Cam.SIDE),
    HIGH_FIVE(36, true, 0.92, Layout.FACE, Cam.SIDE),
    TWIRL(76, true, 0.8, Layout.FACE, Cam.ORBIT),
    SLOW_DANCE(220, true, 0.58, Layout.FACE, Cam.ORBIT),
    SLAP(64, true, 0.72, Layout.BEHIND, Cam.SIDE),
    TICKLE(70, true, 0.62, Layout.FACE, Cam.SIDE),
    BOOP(44, true, 0.82, Layout.FACE, Cam.SIDE),
    STARGAZE(260, true, 0.85, Layout.BESIDE, Cam.TOP),
    SIT_TOGETHER(240, true, 0.62, Layout.BESIDE, Cam.FRONT),
    LAUGH(44, false, 0, Layout.NONE, Cam.NONE),
    BOW(36, false, 0, Layout.NONE, Cam.NONE),
    POINT(50, false, 0, Layout.NONE, Cam.NONE),
    HUG_BEHIND(80, true, 0.45, Layout.BACK, Cam.SIDE),
    /** Спутник сам шлёпает игрока (стоит сзади). */
    SLAP_PLAYER(64, true, 0.72, Layout.BACK, Cam.SIDE),
    FOREHEAD_KISS(70, true, 0.62, Layout.FACE, Cam.SIDE),
    /** Голову на плечо — стоят рядом. */
    HEAD_REST(160, true, 0.55, Layout.BESIDE, Cam.FRONT),
    WAIST_HUG(100, true, 0.5, Layout.FACE, Cam.ORBIT),
    /** Спят в обнимку (поза лёжа; длится, пока игрок спит). */
    CUDDLE(0, false, 0, Layout.NONE, Cam.NONE);

    /** Как встать относительно игрока. */
    public enum Layout {
        NONE,
        /** лицом к игроку */
        FACE,
        /** перед игроком, спиной к нему */
        BEHIND,
        /** справа от игрока, смотрят в одну сторону */
        BESIDE,
        /** спутник сзади игрока (обнимает со спины) */
        BACK
    }

    /** Камера кат-сцены. */
    public enum Cam { NONE, SIDE, ORBIT, TOP, FRONT }

    public final int duration;
    public final boolean partner;
    public final double distance;
    public final Layout layout;
    public final Cam cam;

    Anim(int duration, boolean partner, double distance, Layout layout, Cam cam) {
        this.duration = duration;
        this.partner = partner;
        this.distance = distance;
        this.layout = layout;
        this.cam = cam;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public boolean cutscene() {
        return cam != Cam.NONE;
    }

    public static Anim byId(int i) {
        Anim[] v = values();
        return i >= 0 && i < v.length ? v[i] : NONE;
    }

    public static Anim byName(String s) {
        try {
            return valueOf(s.toUpperCase(Locale.ROOT));
        } catch (Exception e) {
            return null;
        }
    }
}
