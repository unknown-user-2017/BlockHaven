package com.blockhaven.heartbound.client;

import com.blockhaven.heartbound.Anim;
import com.blockhaven.heartbound.CompanionEntity;
import com.blockhaven.heartbound.client.anim.Clips;
import com.blockhaven.heartbound.client.anim.CompanionAnimator;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Какой спутник сейчас в парной анимации с игроком (обновляется каждый тик клиента). */
public final class PartnerPoses {
    private static final Map<UUID, CompanionEntity> ACTIVE = new HashMap<>();
    /** Сколько тиков ещё сбрасывать «смещения» костей модели игрока после анимации. */
    private static int dirty;

    private PartnerPoses() {}

    public static void tick(MinecraftClient client) {
        ACTIVE.clear();
        if (dirty > 0) dirty--;
        if (client.world == null) return;
        for (Entity e : client.world.getEntities()) {
            if (e instanceof CompanionEntity c && c.getOwnerUuid() != null
                    && (c.getAnim().partner || (c.clientPrevAnim != null && c.clientPrevAnim.partner && c.age - c.clientAnimSwitch < 10))) {
                ACTIVE.put(c.getOwnerUuid(), c);
                dirty = 40;
            }
        }
    }

    static CompanionEntity partnerOf(LivingEntity entity) {
        if (!(entity instanceof AbstractClientPlayerEntity player) || ACTIVE.isEmpty()) return null;
        CompanionEntity c = ACTIVE.get(player.getUuid());
        if (c == null || c.squaredDistanceTo(player) > 3.5 * 3.5) return null;
        return c;
    }

    /** Перед ванильной позой: вернуть кости на место (модель игрока общая для всех). */
    public static void reset(PlayerEntityModel<?> model) {
        if (dirty > 0) Clips.resetPivots(model);
    }

    public static void apply(PlayerEntityModel<?> model, LivingEntity entity, float animationProgress) {
        CompanionEntity c = partnerOf(entity);
        if (c == null) return;
        float tickDelta = animationProgress - entity.age;
        CompanionAnimator.partnerPose(model, c, c.age + tickDelta);
    }

    public static void applyRoot(MatrixStack ms, LivingEntity entity, float tickDelta) {
        CompanionEntity c = partnerOf(entity);
        if (c == null) return;
        CompanionAnimator.partnerRoot(ms, c, c.age + tickDelta);
    }

    /** Для тестов: какая анимация у партнёра. */
    public static Anim animOf(LivingEntity entity) {
        CompanionEntity c = partnerOf(entity);
        return c == null ? Anim.NONE : c.getAnim();
    }
}
