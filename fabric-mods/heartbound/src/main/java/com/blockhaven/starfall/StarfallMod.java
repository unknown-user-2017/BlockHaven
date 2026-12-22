package com.blockhaven.starfall;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class StarfallMod implements ModInitializer {
    public static final String MOD_ID = "starfall";
    public static final Logger LOGGER = LoggerFactory.getLogger("Starfall");

    @Override
    public void onInitialize() {
        StarfallConfig.load();
        ModContent.init();
        com.blockhaven.starfall.village.VillageContent.init();
        SfNet.register();
        com.blockhaven.starfall.saga.SagaContent.init();
        ServerTickEvents.END_SERVER_TICK.register(MeteorManager::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> MeteorManager.clear());
        CommandRegistrationCallback.EVENT.register((d, r, e) -> StarfallCommands.register(d));

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> server.execute(() -> {
            var p = handler.getPlayer();
            StarfallState st = StarfallState.get(server);
            StarfallState.PlayerData d = st.of(p.getUuid());
            if (!d.gotBook && StarfallConfig.get().giveBookOnJoin) {
                d.gotBook = true;
                st.markDirty();
                var book = new net.minecraft.item.ItemStack(ModContent.STAR_JOURNAL);
                if (!p.giveItemStack(book)) p.dropItem(book, false);
                p.sendMessage(Text.literal(com.blockhaven.heartbound.Lang.tr(p, "sf.join.journal")).formatted(Formatting.LIGHT_PURPLE, Formatting.ITALIC), false);
            }
            SfNet.sync(p, false);
        }));
        LOGGER.info("Starfall: звёзды готовы падать ✦");
    }
}
