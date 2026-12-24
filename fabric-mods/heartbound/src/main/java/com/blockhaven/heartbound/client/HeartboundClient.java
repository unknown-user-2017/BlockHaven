package com.blockhaven.heartbound.client;

import com.blockhaven.heartbound.CompanionEntity;
import com.blockhaven.heartbound.HeartboundConfig;
import com.blockhaven.heartbound.HeartboundMod;
import com.blockhaven.heartbound.Lang;
import com.blockhaven.heartbound.Net;
import com.blockhaven.heartbound.Persona;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.hit.EntityHitResult;
import org.lwjgl.glfw.GLFW;

import java.util.List;

public class HeartboundClient implements ClientModInitializer {
    /** R (на русской раскладке — К): окно взаимодействий со спутником. */
    public static KeyBinding interactKey;

    @Override
    public void onInitializeClient() {
        Lang.clientLanguage = () -> MinecraftClient.getInstance().getLanguageManager().getLanguage();

        EntityRendererRegistry.register(HeartboundMod.LIRA, ctx -> new CompanionRenderer(ctx, Persona.LIRA));
        EntityRendererRegistry.register(HeartboundMod.KAI, ctx -> new CompanionRenderer(ctx, Persona.KAI));

        // Кнопка на главном экране и в меню паузы
        MenuButton.register(() -> Text.literal("✦ " + Lang.ui("ui.main.button")), () -> Text.literal("✦ " + Lang.ui("ui.main.short")), MainMenuScreen::new);

        StarTitleScreen.registerHooks();
        Waypoints.register();
        // Озвучка реплик
        CompanionEntity.clientSpeechHook = com.blockhaven.heartbound.client.voice.Voice::onSpeech;
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> c.execute(() -> { com.blockhaven.heartbound.client.voice.Voice.stopAll(); Waypoints.clear(); }));
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(c -> com.blockhaven.heartbound.client.voice.Voice.shutdown());

        interactKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.heartbound.interact", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_R, "category.heartbound"));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            PartnerPoses.tick(client);
            Cutscene.tick(client);
            while (interactKey.wasPressed()) {
                if (client.currentScreen == null && client.player != null) client.setScreen(new InteractionScreen(target(client)));
            }
        });

        // Сервер просит показать окно выбора спутника
        ClientPlayNetworking.registerGlobalReceiver(Net.OpenChoicePayload.ID, (payload, ctx) -> {
            MinecraftClient client = ctx.client();
            HeartboundConfig cfg = HeartboundConfig.get();
            String preset = cfg.startCompanion;
            if (payload.firstTime() && !"ask".equals(preset)) {
                ClientPlayNetworking.send(new Net.ChoosePayload(preset, cfg.gender));
            } else if (client.currentScreen == null || !payload.firstTime()) {
                client.setScreen(new SelectionScreen(null, true));
            }
        });
    }

    /** Спутник под прицелом или ближайший. */
    private static CompanionEntity target(MinecraftClient client) {
        if (client.crosshairTarget instanceof EntityHitResult hit && hit.getEntity() instanceof CompanionEntity c
                && client.player.getUuid().equals(c.getOwnerUuid())) return c;
        List<CompanionEntity> near = InteractionScreen.nearby(client, 24);
        return near.isEmpty() ? null : near.get(0);
    }
}
