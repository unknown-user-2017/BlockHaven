package com.blockhaven.heartbound.mixin;

import com.blockhaven.heartbound.client.PartnerPoses;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Наклоны и движения всего тела игрока в парных анимациях (наклониться к поцелую, лечь смотреть на звёзды…). */
@Mixin(PlayerEntityRenderer.class)
public abstract class PlayerEntityRendererMixin {
    @Inject(method = "setupTransforms(Lnet/minecraft/client/network/AbstractClientPlayerEntity;Lnet/minecraft/client/util/math/MatrixStack;FFFF)V", at = @At("TAIL"))
    private void heartbound$partnerRoot(AbstractClientPlayerEntity player, MatrixStack matrices, float animationProgress,
                                        float bodyYaw, float tickDelta, float scale, CallbackInfo ci) {
        PartnerPoses.applyRoot(matrices, player, tickDelta);
    }
}
