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
    /** Вторая глава и задания (приходят с сервера). */
    public static int sagaStage, beacons, pages, fame, questsDone, questsTotal;
    public static java.util.List<String[]> quests = new java.util.ArrayList<>();
    public static java.util.Map<String, Character> marks = new java.util.HashMap<>();

    static void parseExtra(String extra) {
        String[] parts = extra.split("\u0001", -1);
        for (String kv : parts[0].split(";")) {
            int i = kv.indexOf('=');
            if (i < 0) continue;
            int v;
            try { v = Integer.parseInt(kv.substring(i + 1)); } catch (NumberFormatException e) { continue; }
            switch (kv.substring(0, i)) {
                case "stage" -> sagaStage = v;
                case "beacons" -> beacons = v;
                case "pages" -> pages = v;
                case "fame" -> fame = v;
                case "done" -> questsDone = v;
                case "total" -> questsTotal = v;
                default -> { }
            }
        }
        java.util.List<String[]> q = new java.util.ArrayList<>();
        if (parts.length > 1 && !parts[1].isEmpty()) for (String e : parts[1].split(";")) q.add(e.split("\\|", -1));
        quests = q;
        java.util.Map<String, Character> m = new java.util.HashMap<>();
        if (parts.length > 2 && !parts[2].isEmpty()) for (String e : parts[2].split(",")) {
            int i = e.indexOf(':');
            if (i > 0 && i + 1 < e.length()) m.put(e.substring(0, i), e.charAt(i + 1));
        }
        marks = m;
    }

    @Override
    public void onInitializeClient() {
        // житель, у которого взято задание, светится контуром сквозь стены: золотым — собираешь, зелёным — можно сдавать
        com.blockhaven.starfall.village.StarFolkEntity.clientGlow = e -> {
            if (!com.blockhaven.heartbound.HeartboundConfig.get().questGlow) return 0;
            Character m = marks.get(e.getKind().id());
            if (m == null) return 0;
            return m == '?' ? 0x55FF55 : m == '*' ? 0xFFC83C : 0;
        };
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
            parseExtra(p.extra());
            if (p.open()) ctx.client().setScreen(new JournalScreen());
        });
        WorldRenderEvents.LAST.register(SkyConstellations::render);
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(com.blockhaven.starfall.saga.SagaContent.SHADOW, ShadowRenderer::new);
        net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap.INSTANCE.putBlock(com.blockhaven.starfall.saga.SagaContent.STAR_PORTAL,
                net.minecraft.client.render.RenderLayer.getTranslucent());
        ClientPlayNetworking.registerGlobalReceiver(com.blockhaven.starfall.saga.Dialogue.Show.ID, (p, ctx) -> DialogueScreen.receive(ctx.client(), p));
        ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> { constellations = 0; starsFound = 0; wishes = 0; step = "find"; parseExtra(""); });
    }
}
