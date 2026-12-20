package com.blockhaven.heartbound.mixin;

import com.blockhaven.heartbound.client.Cutscene;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** В кат-сцене не рисуем руку от первого лица. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "renderHand", at = @At("HEAD"), cancellable = true)
    private void heartbound$noHand(Camera camera, float tickDelta, Matrix4f matrix, CallbackInfo ci) {
        if (Cutscene.weight(tickDelta) > 0) ci.cancel();
    }
}
