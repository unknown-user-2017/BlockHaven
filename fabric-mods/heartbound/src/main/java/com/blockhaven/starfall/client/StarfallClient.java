package com.blockhaven.starfall.client;

import com.blockhaven.starfall.ModContent;
import com.blockhaven.starfall.SfNet;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactories;

/** Клиентская часть Звездопада: звезда-звёздочка, созвездия на небе и Звёздный журнал. */
public class StarfallClient implements ClientModInitializer {
    /** Прогресс игрока (приходит с сервера). */
    public static int constellations, starsFound, wishes;
    public static String step = "find";

    @Override
    public void onInitializeClient() {
        BlockEntityRendererFactories.register(ModContent.FALLEN_STAR_ENTITY, FallenStarRenderer::new);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(
                com.blockhaven.starfall.village.VillageContent.STAR_FOLK, StarFolkRenderer::new);
        com.blockhaven.starfall.village.StarFolkEntity.clientSpeechHook = (e, text) ->
                com.blockhaven.heartbound.client.voice.Voice.onFolkSpeech(e, e.getKind().femaleVoice, e.getKind().pitch, text);
        ClientPlayNetworking.registerGlobalReceiver(SfNet.SyncPayload.ID, (p, ctx) -> {
            constellations = p.constellations();
            starsFound = p.starsFound();
            wishes = p.wishes();
            step = p.step();
            if (p.open()) ctx.client().setScreen(new JournalScreen());
        });
        WorldRenderEvents.LAST.register(SkyConstellations::render);
        ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> { constellations = 0; starsFound = 0; wishes = 0; step = "find"; });
    }
}
