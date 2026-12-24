package com.blockhaven.heartbound.mixin;

import com.blockhaven.heartbound.client.StarTitleScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Обычный главный экран подменяем звёздным (если не выключено в настройках). */
@Mixin(MinecraftClient.class)
public class MinecraftClientMixin {
    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen heartbound$starTitle(Screen screen) {
        if (screen != null && screen.getClass() == TitleScreen.class && StarTitleScreen.enabled()) return new StarTitleScreen();
        return screen;
    }
}
