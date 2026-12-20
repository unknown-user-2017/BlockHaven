package com.blockhaven.starfall.client;

import net.fabricmc.api.ClientModInitializer;
import net.minecraft.text.Text;

public class StarfallClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        MenuButton.register(Text.literal("✦ Звездопад"), Text.literal("✦ Звёзды"), StarfallScreen::new);
    }
}
