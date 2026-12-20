package com.blockhaven.heartbound;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class HeartboundMod implements ModInitializer {
    public static final String MOD_ID = "heartbound";
    public static final Logger LOGGER = LoggerFactory.getLogger("Heartbound");

    public static final EntityType<CompanionEntity> LIRA = register(Persona.LIRA);
    public static final EntityType<CompanionEntity> KAI = register(Persona.KAI);

    private static EntityType<CompanionEntity> register(Persona persona) {
        Identifier id = Identifier.of(MOD_ID, persona.id);
        return Registry.register(Registries.ENTITY_TYPE, id,
                EntityType.Builder.<CompanionEntity>create((type, world) -> new CompanionEntity(type, world, persona), SpawnGroup.CREATURE)
                        .dimensions(0.6f, 1.8f)
                        .eyeHeight(1.62f)
                        .maxTrackingRange(10)
                        .build(id.toString()));
    }

    public static EntityType<CompanionEntity> typeOf(Persona p) {
        return p == Persona.LIRA ? LIRA : KAI;
    }

    @Override
    public void onInitialize() {
        HeartboundConfig.load();
        FabricDefaultAttributeRegistry.register(LIRA, CompanionEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(KAI, CompanionEntity.createAttributes());

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, env) -> CompanionCommands.register(dispatcher));

        // Разговор через обычный чат: «@Лира привет» или «Кай, пойдём в шахту?»
        ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) ->
                CompanionTalk.onChat(sender, message.getSignedContent()));

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            var player = handler.getPlayer();
            server.execute(() -> {
                if (CompanionTalk.findOwned(player, null, Double.MAX_VALUE).isEmpty()) {
                    player.sendMessage(Text.literal("✦ Этой ночью с неба упали две звезды… ✦").formatted(Formatting.GOLD, Formatting.ITALIC), false);
                    player.sendMessage(Text.literal("Позови спутника: ").formatted(Formatting.GRAY)
                            .append(Text.literal("/companion summon lira").formatted(Formatting.LIGHT_PURPLE))
                            .append(Text.literal(" или ").formatted(Formatting.GRAY))
                            .append(Text.literal("/companion summon kai").formatted(Formatting.AQUA))
                            .append(Text.literal("   (все команды: /companion help)").formatted(Formatting.DARK_GRAY)), false);
                }
            });
        });
        LOGGER.info("Heartbound загружен: Лира и Кай ждут тебя ✦");
    }
}
