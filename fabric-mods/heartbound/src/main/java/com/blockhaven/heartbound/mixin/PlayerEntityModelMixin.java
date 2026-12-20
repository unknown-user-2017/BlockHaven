package com.blockhaven.heartbound.mixin;

import com.blockhaven.heartbound.client.PartnerPoses;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Игрок тоже обнимает, держит за руку и жмёт руку, когда спутник это делает. */
@Mixin(PlayerEntityModel.class)
public abstract class PlayerEntityModelMixin {
    @Inject(method = "setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void heartbound$partnerPose(LivingEntity entity, float limbAngle, float limbDistance, float animationProgress,
                                        float headYaw, float headPitch, CallbackInfo ci) {
        PartnerPoses.apply((PlayerEntityModel<?>) (Object) this, entity, animationProgress);
    }
}
