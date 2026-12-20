package com.blockhaven.heartbound;

/** Анимации спутника. duration в тиках (0 — пока не отменят). partner — игрок тоже принимает позу. */
public enum Anim {
    NONE(0, false, 0.0),
    HUG(70, true, 0.62),
    KISS(60, true, 0.5),
    HOLD(0, true, 0.0),
    HANDSHAKE(45, true, 0.95),
    WAVE(40, false, 0.0),
    DANCE(110, false, 0.0),
    PAT(55, true, 0.8),
    SHY(45, false, 0.0),
    CHEER(35, false, 0.0),
    STRETCH(50, false, 0.0),
    SKY(80, false, 0.0),
    GIFT(35, false, 0.0),
    THINK(0, false, 0.0);

    public final int duration;
    /** Игрок-хозяин тоже встаёт в позу (обнимает, жмёт руку…). */
    public final boolean partner;
    /** На каком расстоянии от игрока встать лицом к нему (0 — не подходить вплотную). */
    public final double distance;

    Anim(int duration, boolean partner, double distance) {
        this.duration = duration;
        this.partner = partner;
        this.distance = distance;
    }

    public static Anim byId(int i) {
        Anim[] v = values();
        return i >= 0 && i < v.length ? v[i] : NONE;
    }
}
