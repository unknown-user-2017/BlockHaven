package com.blockhaven.heartbound.mixin;

import com.blockhaven.heartbound.client.Cutscene;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Во время кат-сцены — только кинематографичные полосы, без интерфейса. */
@Mixin(InGameHud.class)
public abstract class InGameHudMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void heartbound$letterbox(DrawContext ctx, RenderTickCounter counter, CallbackInfo ci) {
        float td = counter.getTickDelta(false);
        if (Cutscene.weight(td) > 0) {
            Cutscene.renderBars(ctx, td);
            ci.cancel();
        }
    }
}
