package com.blockhaven.heartbound.client;

import com.blockhaven.heartbound.Anim;
import com.blockhaven.heartbound.CompanionEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Какой спутник сейчас обнимает/держит за руку игрока (обновляется каждый тик клиента). */
public final class PartnerPoses {
    private static final Map<UUID, CompanionEntity> ACTIVE = new HashMap<>();

    private PartnerPoses() {}

    public static void tick(MinecraftClient client) {
        ACTIVE.clear();
        if (client.world == null) return;
        for (Entity e : client.world.getEntities()) {
            if (e instanceof CompanionEntity c && c.getAnim().partner && c.getOwnerUuid() != null) {
                ACTIVE.put(c.getOwnerUuid(), c);
            }
        }
    }

    public static void apply(PlayerEntityModel<?> model, LivingEntity entity, float animationProgress) {
        if (!(entity instanceof AbstractClientPlayerEntity player) || ACTIVE.isEmpty()) return;
        CompanionEntity c = ACTIVE.get(player.getUuid());
        if (c == null || c.squaredDistanceTo(player) > 3.0 * 3.0) return;
        Anim a = c.getAnim();
        float t = c.age + (animationProgress - player.age) - c.clientAnimStart;
        Poses.partner(model, a, t);
        Poses.syncLayers(model);
    }
}
