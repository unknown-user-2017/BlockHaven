package com.blockhaven.heartbound.client;

import com.blockhaven.heartbound.Anim;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.util.math.MathHelper;

/**
 * Позы для анимаций: обнять, поцеловать, держать за руку, пожать руку, помахать, танцевать…
 * Плавно «входят» и «выходят» (первые и последние 6 тиков).
 */
public final class Poses {
    private Poses() {}

    private static float w; // сила позы 0..1

    private static void set(ModelPart p, float pitch, float yaw, float roll) {
        p.pitch = MathHelper.lerp(w, p.pitch, pitch);
        p.yaw = MathHelper.lerp(w, p.yaw, yaw);
        p.roll = MathHelper.lerp(w, p.roll, roll);
    }

    private static void pitch(ModelPart p, float pitch) {
        p.pitch = MathHelper.lerp(w, p.pitch, pitch);
    }

    private static float weight(Anim a, float t) {
        float in = MathHelper.clamp(t / 6f, 0f, 1f);
        if (a.duration <= 0) return in;
        float out = MathHelper.clamp((a.duration - t) / 6f, 0f, 1f);
        return Math.min(in, out);
    }

    /** Поза спутника. t — тиков с начала анимации. */
    public static void companion(BipedEntityModel<?> m, Anim a, float t) {
        if (a == Anim.NONE) return;
        w = weight(a, t);
        if (w <= 0) return;
        float s = MathHelper.sin(t * 0.6f), c = MathHelper.cos(t * 0.6f);
        switch (a) {
            case HUG -> {
                set(m.rightArm, -1.35f, -0.6f, 0f);
                set(m.leftArm, -1.35f, 0.6f, 0f);
                set(m.head, 0.15f, m.head.yaw, 0.25f);
            }
            case KISS -> {
                set(m.rightArm, -1.75f, -0.35f, 0f);
                set(m.leftArm, -0.35f, 0f, -0.15f);
                set(m.head, 0.12f, 0f, -0.3f);
                set(m.rightLeg, 0.25f, 0f, 0f);
            }
            case HOLD -> {
                set(m.leftArm, m.leftArm.pitch * 0.3f - 0.1f, 0f, -0.45f);
            }
            case HANDSHAKE -> {
                set(m.rightArm, -1.0f + s * 0.18f, -0.1f, 0f);
                set(m.head, 0.1f, 0f, 0f);
            }
            case WAVE -> {
                set(m.rightArm, -2.9f, 0f, 0.25f + s * 0.45f);
                set(m.head, m.head.pitch, m.head.yaw, 0.12f);
            }
            case DANCE -> {
                float d = t * 0.45f;
                set(m.rightArm, -2.5f + MathHelper.sin(d) * 0.45f, 0f, 0.35f);
                set(m.leftArm, -2.5f + MathHelper.cos(d) * 0.45f, 0f, -0.35f);
                set(m.rightLeg, MathHelper.sin(d) * 0.55f, 0f, 0.05f);
                set(m.leftLeg, -MathHelper.sin(d) * 0.55f, 0f, -0.05f);
                set(m.head, -0.1f, m.head.yaw, MathHelper.sin(d * 0.5f) * 0.3f);
            }
            case PAT -> {
                set(m.head, 0.35f, m.head.yaw, MathHelper.sin(t * 0.3f) * 0.15f);
                set(m.rightArm, 0.4f, 0f, 0.2f);
                set(m.leftArm, 0.4f, 0f, -0.2f);
            }
            case SHY -> {
                set(m.rightArm, -2.1f, -0.65f, 0f);
                set(m.leftArm, -2.1f, 0.65f, 0f);
                set(m.head, 0.45f, m.head.yaw * 0.3f, s * 0.08f);
                set(m.rightLeg, 0f, 0.25f, 0f);
                set(m.leftLeg, 0f, -0.25f, 0f);
            }
            case CHEER -> {
                set(m.rightArm, -2.8f, 0f, 0.35f + s * 0.1f);
                set(m.leftArm, -2.8f, 0f, -0.35f - s * 0.1f);
                set(m.head, -0.3f, m.head.yaw, 0f);
            }
            case STRETCH -> {
                set(m.rightArm, -3.0f, 0f, 0.1f + c * 0.08f);
                set(m.leftArm, -3.0f, 0f, -0.1f - c * 0.08f);
                set(m.head, -0.45f, 0f, s * 0.1f);
            }
            case SKY -> {
                set(m.head, -0.9f, m.head.yaw, 0f);
                set(m.rightArm, -2.5f, -0.2f, 0f);
            }
            case GIFT -> {
                set(m.rightArm, -1.1f, -0.2f, 0f);
                set(m.leftArm, -1.1f, 0.2f, 0f);
                set(m.head, 0.2f, m.head.yaw, 0f);
            }
            case THINK -> {
                set(m.rightArm, -1.9f, -0.9f, 0f);
                set(m.leftArm, -0.45f, 0.6f, 0f);
                set(m.head, 0.1f, m.head.yaw, 0.15f + s * 0.03f);
            }
            default -> { }
        }
    }

    /** Поза игрока-партнёра (обнимает в ответ, держит за руку…). */
    public static void partner(BipedEntityModel<?> m, Anim a, float t) {
        w = weight(a, t);
        if (w <= 0) return;
        switch (a) {
            case HUG -> {
                set(m.rightArm, -1.35f, -0.6f, 0f);
                set(m.leftArm, -1.35f, 0.6f, 0f);
                set(m.head, 0.15f, m.head.yaw, -0.25f);
            }
            case KISS -> {
                set(m.rightArm, -1.2f, -0.5f, 0f);
                set(m.leftArm, -1.2f, 0.5f, 0f);
                set(m.head, 0.12f, m.head.yaw, 0.3f);
            }
            case HOLD -> set(m.rightArm, m.rightArm.pitch * 0.3f - 0.1f, 0f, 0.45f);
            case HANDSHAKE -> set(m.rightArm, -1.0f + MathHelper.sin(t * 0.6f) * 0.18f, 0.1f, 0f);
            case PAT -> {
                set(m.rightArm, -2.35f + MathHelper.sin(t * 0.7f) * 0.18f, -0.3f, 0f);
                pitch(m.head, 0.25f);
            }
            default -> { }
        }
    }

    /** После изменения рук/ног — обновить «второй слой» скина. */
    public static void syncLayers(PlayerEntityModel<?> m) {
        m.leftSleeve.copyTransform(m.leftArm);
        m.rightSleeve.copyTransform(m.rightArm);
        m.leftPants.copyTransform(m.leftLeg);
        m.rightPants.copyTransform(m.rightLeg);
        m.jacket.copyTransform(m.body);
        m.hat.copyTransform(m.head);
    }
}
