package com.blockhaven.starfall;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

/** Прогресс Звездопада для клиента: журнал и созвездия на небе. */
public final class SfNet {
    private SfNet() {}

    public record SyncPayload(int constellations, int starsFound, int wishes, String step, boolean open, String extra) implements CustomPayload {
        public static final Id<SyncPayload> ID = new Id<>(Identifier.of(StarfallMod.MOD_ID, "sync"));
        public static final PacketCodec<RegistryByteBuf, SyncPayload> CODEC = PacketCodec.tuple(
                PacketCodecs.VAR_INT, SyncPayload::constellations,
                PacketCodecs.VAR_INT, SyncPayload::starsFound,
                PacketCodecs.VAR_INT, SyncPayload::wishes,
                PacketCodecs.STRING, SyncPayload::step,
                PacketCodecs.BOOL, SyncPayload::open,
                PacketCodecs.STRING, SyncPayload::extra,
                SyncPayload::new);
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(SyncPayload.ID, SyncPayload.CODEC);
    }

    /** Отправить игроку его прогресс. open — заодно открыть журнал. */
    public static void sync(ServerPlayerEntity p, boolean open) {
        if (!ServerPlayNetworking.canSend(p, SyncPayload.ID)) return;
        StarfallState.PlayerData d = StarfallState.get(p.getServer()).of(p.getUuid());
        ServerPlayNetworking.send(p, new SyncPayload(d.constellations, d.starsFound, d.wishes, StarfallCommands.step(p, d), open,
                com.blockhaven.starfall.saga.Saga.encode(p) + "\u0001" + com.blockhaven.starfall.saga.Quests.encode(p) + "\u0001" + com.blockhaven.starfall.saga.Quests.marks(p)));
    }
}
