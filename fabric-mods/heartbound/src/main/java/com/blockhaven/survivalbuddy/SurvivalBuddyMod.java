package com.blockhaven.survivalbuddy;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SurvivalBuddyMod implements ModInitializer {
    public static final String MOD_ID = "survivalbuddy";
    public static final Logger LOGGER = LoggerFactory.getLogger("SurvivalBuddy");

    @Override
    public void onInitialize() {
        BuddyConfig.load();
        PlayerBlockBreakEvents.AFTER.register(Gathering::afterBreak);
        UseBlockCallback.EVENT.register(Gathering::onUseBlock);
        ServerTickEvents.END_SERVER_TICK.register(Warnings::tick);
        CommandRegistrationCallback.EVENT.register((d, r, e) -> BuddyCommands.register(d));

        // Точка смерти
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayerEntity p) {
                BuddyState s = BuddyState.get(p.getServer());
                s.of(p.getUuid()).death = new BuddyState.Point(p.getWorld().getRegistryKey().getValue().toString(), p.getBlockPos());
                s.markDirty();
            }
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            if (alive) return;
            BuddyState.Point d = BuddyState.get(newPlayer.getServer()).of(newPlayer.getUuid()).death;
            if (d == null) return;
            newPlayer.sendMessage(Text.literal("☠ Ты погиб на ").formatted(Formatting.GRAY)
                    .append(Text.literal(d.pos().getX() + " " + d.pos().getY() + " " + d.pos().getZ()).formatted(Formatting.YELLOW))
                    .append(Text.literal(" (" + BuddyCommands.dimName(d.dimension()) + "). Вещи лежат там ~5 минут. ").formatted(Formatting.GRAY))
                    .append(Text.literal("[Куда идти?]").formatted(Formatting.AQUA, Formatting.UNDERLINE)
                            .styled(st -> st.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/sb death")))), false);
        });

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> server.execute(() -> {
            ServerPlayerEntity p = handler.getPlayer();
            BuddyState s = BuddyState.get(server);
            BuddyState.PlayerData d = s.of(p.getUuid());
            if (!d.welcomed) {
                d.welcomed = true;
                s.markDirty();
                p.sendMessage(Text.literal("✧ Survival Buddy с тобой! ").formatted(Formatting.GREEN, Formatting.BOLD)
                        .append(Text.literal("Топор рубит дерево целиком, кирка — всю жилу руды, ПКМ по спелому урожаю — собрать и пересадить. "
                                + "Shift — обычная добыча. Клавиша H — HUD с координатами. ").formatted(Formatting.GRAY))
                        .append(Text.literal("[/sb help]").formatted(Formatting.AQUA, Formatting.UNDERLINE)
                                .styled(st -> st.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/sb help")))), false);
            }
        }));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> Warnings.forget(handler.getPlayer().getUuid()));

        LOGGER.info("Survival Buddy готов помогать!");
    }
}
