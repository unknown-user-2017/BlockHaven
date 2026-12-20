package com.blockhaven.heartbound.client;

import com.blockhaven.heartbound.HeartboundMod;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.util.Identifier;

public class HeartboundClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(HeartboundMod.LIRA,
                ctx -> new CompanionRenderer(ctx, true, Identifier.of(HeartboundMod.MOD_ID, "textures/entity/lira.png")));
        EntityRendererRegistry.register(HeartboundMod.KAI,
                ctx -> new CompanionRenderer(ctx, false, Identifier.of(HeartboundMod.MOD_ID, "textures/entity/kai.png")));
    }
}
