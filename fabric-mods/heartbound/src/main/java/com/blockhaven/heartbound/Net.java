package com.blockhaven.heartbound;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** Пакеты между клиентом и сервером. */
public final class Net {
    private Net() {}

    /** Игрок выбрал действие в окне взаимодействий. entityId = -1, если спутника рядом нет (например, «позвать»). */
    public record ActionPayload(int entityId, String action, String arg) implements CustomPayload {
        public static final Id<ActionPayload> ID = new Id<>(Identifier.of(HeartboundMod.MOD_ID, "action"));
        public static final PacketCodec<RegistryByteBuf, ActionPayload> CODEC = PacketCodec.tuple(
                PacketCodecs.VAR_INT, ActionPayload::entityId,
                PacketCodecs.string(64), ActionPayload::action,
                PacketCodecs.string(512), ActionPayload::arg,
                ActionPayload::new);
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    /** Игрок выбрал спутника: who = lira | kai | both | later; gender = m | f | n. */
    public record ChoosePayload(String who, String gender) implements CustomPayload {
        public static final Id<ChoosePayload> ID = new Id<>(Identifier.of(HeartboundMod.MOD_ID, "choose"));
        public static final PacketCodec<RegistryByteBuf, ChoosePayload> CODEC = PacketCodec.tuple(
                PacketCodecs.string(16), ChoosePayload::who,
                PacketCodecs.string(4), ChoosePayload::gender,
                ChoosePayload::new);
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    /** Сервер просит клиента показать окно выбора спутника. */
    public record OpenChoicePayload(boolean firstTime) implements CustomPayload {
        public static final Id<OpenChoicePayload> ID = new Id<>(Identifier.of(HeartboundMod.MOD_ID, "open_choice"));
        public static final PacketCodec<RegistryByteBuf, OpenChoicePayload> CODEC = PacketCodec.tuple(
                PacketCodecs.BOOL, OpenChoicePayload::firstTime, OpenChoicePayload::new);
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    public static void register() {
        PayloadTypeRegistry.playC2S().register(ActionPayload.ID, ActionPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(ChoosePayload.ID, ChoosePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenChoicePayload.ID, OpenChoicePayload.CODEC);
    }
}
