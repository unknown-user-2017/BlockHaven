package com.blockhaven.heartbound.mixin;

import com.blockhaven.heartbound.client.Cutscene;
import net.minecraft.client.input.Input;
import net.minecraft.client.input.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Во время кат-сцены игрок стоит на месте. */
@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin extends Input {
    @Inject(method = "tick", at = @At("TAIL"))
    private void heartbound$freeze(boolean slowDown, float slowDownFactor, CallbackInfo ci) {
        if (!Cutscene.locked()) return;
        this.movementForward = 0;
        this.movementSideways = 0;
        this.pressingForward = this.pressingBack = this.pressingLeft = this.pressingRight = false;
        this.jumping = false;
        this.sneaking = false;
    }
}
