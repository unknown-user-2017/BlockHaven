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
        /** Взятые задания: id → прогресс (для заданий «победить»). */
        public final Map<String, Integer> quests = new java.util.LinkedHashMap<>();
        /** Выполненные задания. */
        public final java.util.Set<String> done = new java.util.LinkedHashSet<>();
        /** Слава в звёздной деревне. */
        public int fame;
        /** Говорил ли с Хранительницей в Астерии. */
        public boolean metKeeper;
        /** Сколько страниц летописи отдано Хранительнице. */
        public int pages;
        /** Получена ли награда за спасение Астерии. */
        public boolean sagaReward;
        /** Откуда игрок ушёл во Врата (куда вернуться). */
        public net.minecraft.util.math.BlockPos gate;
    }

    private final Map<UUID, PlayerData> players = new HashMap<>();
    /** Номер игрового дня, в который идёт звездопад (-1 — нет). */
    public long showerDay = -1;
    /** Центр звёздной деревни (null — нет). */
    public net.minecraft.util.math.BlockPos village;
    /** Пробовали ли строить деревню в этом мире. */
    public boolean villageTried;
    /** Астерия в Энде: построена ли, зажжённые маяки (биты 0..3), пробуждена и побеждена ли Тень. */
    public boolean asteriaBuilt;
    public int beacons;
    public boolean shadowAwake, shadowDefeated;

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
            NbtCompound q = new NbtCompound();
            d.quests.forEach(q::putInt);
            c.put("quests", q);
            NbtList dn = new NbtList();
            d.done.forEach(x -> dn.add(net.minecraft.nbt.NbtString.of(x)));
            c.put("done", dn);
            c.putInt("fame", d.fame);
            c.putBoolean("metKeeper", d.metKeeper);
            c.putInt("pages", d.pages);
            c.putBoolean("sagaReward", d.sagaReward);
            if (d.gate != null) c.putLong("gate", d.gate.asLong());
            list.add(c);
        });
        nbt.put("players", list);
        nbt.putLong("showerDay", showerDay);
        if (village != null) nbt.putLong("village", village.asLong());
        nbt.putBoolean("villageTried", villageTried);
        nbt.putBoolean("asteriaBuilt", asteriaBuilt);
        nbt.putInt("beacons", beacons);
        nbt.putBoolean("shadowAwake", shadowAwake);
        nbt.putBoolean("shadowDefeated", shadowDefeated);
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
            NbtCompound q = c.getCompound("quests");
            for (String k : q.getKeys()) d.quests.put(k, q.getInt(k));
            for (NbtElement x : c.getList("done", NbtElement.STRING_TYPE)) d.done.add(x.asString());
            d.fame = c.getInt("fame");
            d.metKeeper = c.getBoolean("metKeeper");
            d.pages = c.getInt("pages");
            d.sagaReward = c.getBoolean("sagaReward");
            if (c.contains("gate")) d.gate = net.minecraft.util.math.BlockPos.fromLong(c.getLong("gate"));
            s.players.put(c.getUuid("id"), d);
        }
        s.showerDay = nbt.contains("showerDay") ? nbt.getLong("showerDay") : -1;
        if (nbt.contains("village")) s.village = net.minecraft.util.math.BlockPos.fromLong(nbt.getLong("village"));
        s.villageTried = nbt.getBoolean("villageTried");
        s.asteriaBuilt = nbt.getBoolean("asteriaBuilt");
        s.beacons = nbt.getInt("beacons");
        s.shadowAwake = nbt.getBoolean("shadowAwake");
        s.shadowDefeated = nbt.getBoolean("shadowDefeated");
        return s;
    }
}
