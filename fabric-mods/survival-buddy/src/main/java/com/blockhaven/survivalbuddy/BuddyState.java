package com.blockhaven.survivalbuddy;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.PersistentState;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Данные игроков, сохраняются в мире (data/survivalbuddy.dat). */
public class BuddyState extends PersistentState {
    public record Point(String dimension, BlockPos pos) {}

    public static class PlayerData {
        public Point death;
        public final Map<String, Point> waypoints = new LinkedHashMap<>();
        public boolean treeFelling = true;
        public boolean veinMining = true;
        public boolean harvest = true;
        public boolean warnings = true;
        public boolean welcomed = false;
    }

    private final Map<UUID, PlayerData> players = new HashMap<>();

    public static final Type<BuddyState> TYPE = new Type<>(BuddyState::new, BuddyState::fromNbt, null);

    public static BuddyState get(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(TYPE, "survivalbuddy");
    }

    public PlayerData of(UUID id) {
        return players.computeIfAbsent(id, k -> new PlayerData());
    }

    private static NbtCompound writePoint(Point p) {
        NbtCompound c = new NbtCompound();
        c.putString("dim", p.dimension());
        c.putInt("x", p.pos().getX());
        c.putInt("y", p.pos().getY());
        c.putInt("z", p.pos().getZ());
        return c;
    }

    private static Point readPoint(NbtCompound c) {
        return new Point(c.getString("dim"), new BlockPos(c.getInt("x"), c.getInt("y"), c.getInt("z")));
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup lookup) {
        NbtList list = new NbtList();
        players.forEach((id, d) -> {
            NbtCompound c = new NbtCompound();
            c.putUuid("id", id);
            if (d.death != null) c.put("death", writePoint(d.death));
            NbtList wps = new NbtList();
            d.waypoints.forEach((name, p) -> {
                NbtCompound w = writePoint(p);
                w.putString("name", name);
                wps.add(w);
            });
            c.put("waypoints", wps);
            c.putBoolean("tree", d.treeFelling);
            c.putBoolean("vein", d.veinMining);
            c.putBoolean("harvest", d.harvest);
            c.putBoolean("warnings", d.warnings);
            c.putBoolean("welcomed", d.welcomed);
            list.add(c);
        });
        nbt.put("players", list);
        return nbt;
    }

    public static BuddyState fromNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup lookup) {
        BuddyState s = new BuddyState();
        for (NbtElement el : nbt.getList("players", NbtElement.COMPOUND_TYPE)) {
            NbtCompound c = (NbtCompound) el;
            PlayerData d = new PlayerData();
            if (c.contains("death")) d.death = readPoint(c.getCompound("death"));
            for (NbtElement w : c.getList("waypoints", NbtElement.COMPOUND_TYPE)) {
                NbtCompound wc = (NbtCompound) w;
                d.waypoints.put(wc.getString("name"), readPoint(wc));
            }
            d.treeFelling = !c.contains("tree") || c.getBoolean("tree");
            d.veinMining = !c.contains("vein") || c.getBoolean("vein");
            d.harvest = !c.contains("harvest") || c.getBoolean("harvest");
            d.warnings = !c.contains("warnings") || c.getBoolean("warnings");
            d.welcomed = c.getBoolean("welcomed");
            s.players.put(c.getUuid("id"), d);
        }
        return s;
    }
}
