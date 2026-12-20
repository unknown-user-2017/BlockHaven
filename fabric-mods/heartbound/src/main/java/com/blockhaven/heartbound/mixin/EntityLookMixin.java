package com.blockhaven.heartbound.mixin;

import com.blockhaven.heartbound.client.Cutscene;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Во время кат-сцены мышь не крутит персонажа. */
@Mixin(Entity.class)
public abstract class EntityLookMixin {
    @Inject(method = "changeLookDirection", at = @At("HEAD"), cancellable = true)
    private void heartbound$lockLook(double dx, double dy, CallbackInfo ci) {
        if (Cutscene.locked() && (Object) this == MinecraftClient.getInstance().player) ci.cancel();
    }
}
