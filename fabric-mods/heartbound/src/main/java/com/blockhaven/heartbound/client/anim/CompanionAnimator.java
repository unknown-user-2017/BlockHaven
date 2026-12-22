package com.blockhaven.heartbound.client.anim;

import com.blockhaven.heartbound.Anim;
import com.blockhaven.heartbound.CompanionEntity;
import com.blockhaven.heartbound.Persona;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;

/** Собирает позу спутника (и игрока-партнёра) из клипов: текущий, затухающий прошлый, жесты и «дыхание». */
public final class CompanionAnimator {
    private static final String[] LIRA_IDLE = {"idle_hair", "idle_look", "idle_behind", "idle_tap", "idle_hair"};
    private static final String[] KAI_IDLE = {"idle_armscross", "idle_look", "idle_neck", "idle_tap", "idle_armscross"};
    private static final float SWITCH_TICKS = 8f;

    private CompanionAnimator() {}

    /** Слой анимации: клип, время в нём и сила. */
    public record Layer(Clip clip, float t, float w) {
        static final Layer NONE = new Layer(null, 0, 0);
    }

    private static String clipName(Anim a, boolean partner) {
        return partner ? a.id() + ".partner" : a.id();
    }

    /** Текущая анимация. ageF = возраст спутника + tickDelta. */
    public static Layer main(CompanionEntity e, float ageF, boolean partner) {
        Anim a = e.getAnim();
        if (a == Anim.NONE) return Layer.NONE;
        Clip c = Clips.get(clipName(a, partner));
        if (c == null) return Layer.NONE;
        float t = (ageF - e.clientAnimStart) / 20f;
        float w = c.weight(t);
        return w <= 0 ? Layer.NONE : new Layer(c, t, w);
    }

    /** Прошлая анимация, плавно исчезающая после смены. */
    public static Layer prev(CompanionEntity e, float ageF, boolean partner) {
        if (e.clientPrevAnim == null || e.clientPrevAnim == Anim.NONE) return Layer.NONE;
        float since = ageF - e.clientAnimSwitch;
        if (since < 0 || since > SWITCH_TICKS) return Layer.NONE;
        Clip c = Clips.get(clipName(e.clientPrevAnim, partner));
        if (c == null) return Layer.NONE;
        float t = (e.clientAnimSwitch - e.clientPrevAnimStart) / 20f;
        float w = c.weight(t) * (1f - since / SWITCH_TICKS);
        return w <= 0 ? Layer.NONE : new Layer(c, t, w);
    }

    /** Мелкие жесты в покое (поправить волосы, скрестить руки, оглядеться) и жестикуляция во время речи. */
    public static Layer gesture(CompanionEntity e, float ageF, float limbDistance) {
        boolean calm = e.getAnim() == Anim.NONE && !e.isInSittingPose() && !e.hasVehicle() && limbDistance < 0.08f && !e.isInvisible();
        if (e.clientGesture == null) {
            if (!calm) return Layer.NONE;
            boolean talking = ageF - e.clientSpeechStart < 6 && !"…".equals(e.getSpeech());
            if (talking) {
                start(e, ageF, (e.getId() + e.clientSpeechStart) % 2 == 0 ? "talk_a" : "talk_b");
            } else if (ageF >= e.clientNextGesture) {
                String[] pool = e.getPersona() == Persona.LIRA ? LIRA_IDLE : KAI_IDLE;
                start(e, ageF, pool[(int) ((ageF * 7 + e.getId() * 13) % pool.length)]);
            } else {
                return Layer.NONE;
            }
        }
        Clip c = Clips.get(e.clientGesture);
        float t = (ageF - e.clientGestureStart) / 20f;
        if (c == null || c.finished(t) || !calm) {
            e.clientGesture = null;
            e.clientNextGesture = ageF + 160 + (Math.abs(e.getId() * 31 + (int) ageF) % 260);
            return Layer.NONE;
        }
        return new Layer(c, t, c.weight(t));
    }

    private static void start(CompanionEntity e, float ageF, String name) {
        e.clientGesture = name;
        e.clientGestureStart = ageF;
    }

    /** Поза спутника. Вызывается после ванильного setAngles. */
    public static void pose(PlayerEntityModel<?> m, CompanionEntity e, float ageF, float limbDistance) {
        calmHead(m);
        Layer prev = prev(e, ageF, false);
        Layer main = main(e, ageF, false);
        Layer g = gesture(e, ageF, limbDistance);
        float busy = Math.max(main.w, prev.w);
        Clips.idle(m, ageF, limbDistance, e.getId(), 1f - busy);
        if (g.clip != null) Clips.apply(m, g.clip, g.t, g.w * (1f - busy));
        if (prev.clip != null) Clips.apply(m, prev.clip, prev.t, prev.w);
        if (main.clip != null) Clips.apply(m, main.clip, main.t, main.w);
        Clips.syncLayers(m);
    }

    /**
     * Поворот головы относительно тела бывает «лишними оборотами» (725° вместо 5°): при плавном переходе
     * в анимацию голова прокручивалась бы целиком. Сводим к −180…180 и ограничиваем, как у человека.
     */
    private static void calmHead(PlayerEntityModel<?> m) {
        float y = net.minecraft.util.math.MathHelper.wrapDegrees(m.head.yaw * net.minecraft.util.math.MathHelper.DEGREES_PER_RADIAN);
        y = net.minecraft.util.math.MathHelper.clamp(y, -75f, 75f);
        m.head.yaw = y * net.minecraft.util.math.MathHelper.RADIANS_PER_DEGREE;
        m.head.pitch = net.minecraft.util.math.MathHelper.clamp(m.head.pitch, -1.4f, 1.4f);
        m.hat.copyTransform(m.head);
    }

    /** Наклоны всего тела спутника. */
    public static void root(MatrixStack ms, CompanionEntity e, float ageF, float limbDistance) {
        Layer prev = prev(e, ageF, false);
        Layer main = main(e, ageF, false);
        float busy = Math.max(main.w, prev.w);
        if (!e.isInSittingPose()) Clips.idleRoot(ms, ageF, limbDistance, e.getId(), 1f - busy);
        if (e.clientGesture != null) {
            Clip g = Clips.get(e.clientGesture);
            if (g != null) {
                float t = (ageF - e.clientGestureStart) / 20f;
                Clips.applyRoot(ms, g, t, g.weight(t) * (1f - busy));
            }
        }
        if (prev.clip != null) Clips.applyRoot(ms, prev.clip, prev.t, prev.w);
        if (main.clip != null) Clips.applyRoot(ms, main.clip, main.t, main.w);
    }

    /** Поза игрока-партнёра. ageF — время спутника. */
    public static void partnerPose(PlayerEntityModel<?> m, CompanionEntity e, float ageF) {
        calmHead(m);
        Layer prev = prev(e, ageF, true);
        Layer main = main(e, ageF, true);
        if (prev.clip != null) Clips.apply(m, prev.clip, prev.t, prev.w);
        if (main.clip != null) Clips.apply(m, main.clip, main.t, main.w);
        Clips.syncLayers(m);
    }

    public static void partnerRoot(MatrixStack ms, CompanionEntity e, float ageF) {
        Layer prev = prev(e, ageF, true);
        Layer main = main(e, ageF, true);
        if (prev.clip != null) Clips.applyRoot(ms, prev.clip, prev.t, prev.w);
        if (main.clip != null) Clips.applyRoot(ms, main.clip, main.t, main.w);
    }
}
