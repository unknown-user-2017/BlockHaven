package com.blockhaven.starfall;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.PersistentState;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Прогресс игроков: зажжённые созвездия, найденные звёзды, выдан ли дневник. */
public class StarfallState extends PersistentState {
    public static class PlayerData {
        public int constellations; // сколько созвездий зажжено (0..7)
        public int starsFound;
        public int wishes;
        public boolean gotBook;
    }

    private final Map<UUID, PlayerData> players = new HashMap<>();
    /** Номер игрового дня, в который идёт звездопад (-1 — нет). */
    public long showerDay = -1;
    /** Центр звёздной деревни (null — нет). */
    public net.minecraft.util.math.BlockPos village;
    /** Пробовали ли строить деревню в этом мире. */
    public boolean villageTried;

    public static final Type<StarfallState> TYPE = new Type<>(StarfallState::new, StarfallState::fromNbt, null);

    public static StarfallState get(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(TYPE, "starfall");
    }

    public PlayerData of(UUID id) {
        return players.computeIfAbsent(id, k -> new PlayerData());
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup lookup) {
        NbtList list = new NbtList();
        players.forEach((id, d) -> {
            NbtCompound c = new NbtCompound();
            c.putUuid("id", id);
            c.putInt("constellations", d.constellations);
            c.putInt("stars", d.starsFound);
            c.putInt("wishes", d.wishes);
            c.putBoolean("book", d.gotBook);
            list.add(c);
        });
        nbt.put("players", list);
        nbt.putLong("showerDay", showerDay);
        if (village != null) nbt.putLong("village", village.asLong());
        nbt.putBoolean("villageTried", villageTried);
        return nbt;
    }

    public static StarfallState fromNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup lookup) {
        StarfallState s = new StarfallState();
        for (NbtElement el : nbt.getList("players", NbtElement.COMPOUND_TYPE)) {
            NbtCompound c = (NbtCompound) el;
            PlayerData d = new PlayerData();
            d.constellations = c.getInt("constellations");
            d.starsFound = c.getInt("stars");
            d.wishes = c.getInt("wishes");
            d.gotBook = c.getBoolean("book");
            s.players.put(c.getUuid("id"), d);
        }
        s.showerDay = nbt.contains("showerDay") ? nbt.getLong("showerDay") : -1;
        if (nbt.contains("village")) s.village = net.minecraft.util.math.BlockPos.fromLong(nbt.getLong("village"));
        s.villageTried = nbt.getBoolean("villageTried");
        return s;
    }
}
