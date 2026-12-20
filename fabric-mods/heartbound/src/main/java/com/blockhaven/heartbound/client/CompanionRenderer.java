package com.blockhaven.heartbound.client;

import com.blockhaven.heartbound.CompanionEntity;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

/** Спутники рисуются моделью игрока со своим скином. */
public class CompanionRenderer extends BipedEntityRenderer<CompanionEntity, PlayerEntityModel<CompanionEntity>> {
    private final Identifier texture;

    public CompanionRenderer(EntityRendererFactory.Context ctx, boolean slim, Identifier texture) {
        super(ctx, new SittingModel(ctx.getPart(slim ? EntityModelLayers.PLAYER_SLIM : EntityModelLayers.PLAYER), slim), 0.5f);
        this.texture = texture;
    }

    @Override
    public Identifier getTexture(CompanionEntity entity) {
        return texture;
    }

    @Override
    public void render(CompanionEntity entity, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider vcp, int light) {
        // Когда спутник ждёт — он садится.
        if (entity.isInSittingPose()) {
            matrices.push();
            matrices.translate(0.0, -0.55, 0.0);
            super.render(entity, yaw, tickDelta, matrices, vcp, light);
            matrices.pop();
        } else {
            super.render(entity, yaw, tickDelta, matrices, vcp, light);
        }
    }

    /** Модель игрока, которая умеет сидеть, когда спутник ждёт. */
    static class SittingModel extends PlayerEntityModel<CompanionEntity> {
        SittingModel(net.minecraft.client.model.ModelPart root, boolean slim) {
            super(root, slim);
        }

        @Override
        public void setAngles(CompanionEntity entity, float limbAngle, float limbDistance, float animationProgress, float headYaw, float headPitch) {
            this.riding = entity.isInSittingPose();
            super.setAngles(entity, limbAngle, limbDistance, animationProgress, headYaw, headPitch);
        }
    }
}
