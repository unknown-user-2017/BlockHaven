package com.blockhaven.heartbound;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.PersistentState;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Сохраняется вместе с миром: выбрал ли игрок спутника и как к нему обращаться. */
public class HeartboundState extends PersistentState {
    private static final Type<HeartboundState> TYPE = new Type<>(HeartboundState::new, HeartboundState::fromNbt, null);

    private final Map<UUID, Boolean> chosen = new HashMap<>();
    private final Map<UUID, Character> genders = new HashMap<>();

    public static HeartboundState get(MinecraftServer server) {
        if (server == null) return new HeartboundState();
        return server.getWorld(World.OVERWORLD).getPersistentStateManager().getOrCreate(TYPE, "heartbound");
    }

    public boolean hasChosen(UUID id) { return chosen.getOrDefault(id, false); }

    public void setChosen(UUID id, boolean v) { chosen.put(id, v); markDirty(); }

    /** 'm', 'f' или 'n' (не указано). */
    public char gender(UUID id) { return genders.getOrDefault(id, 'n'); }

    public void setGender(UUID id, char g) { genders.put(id, g == 'm' || g == 'f' ? g : 'n'); markDirty(); }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup lookup) {
        NbtCompound players = new NbtCompound();
        for (UUID id : union()) {
            NbtCompound p = new NbtCompound();
            p.putBoolean("chosen", hasChosen(id));
            p.putString("gender", String.valueOf(gender(id)));
            players.put(id.toString(), p);
        }
        nbt.put("players", players);
        return nbt;
    }

    private java.util.Set<UUID> union() {
        java.util.Set<UUID> s = new java.util.HashSet<>(chosen.keySet());
        s.addAll(genders.keySet());
        return s;
    }

    private static HeartboundState fromNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup lookup) {
        HeartboundState s = new HeartboundState();
        NbtCompound players = nbt.getCompound("players");
        for (String key : players.getKeys()) {
            try {
                UUID id = UUID.fromString(key);
                NbtCompound p = players.getCompound(key);
                s.chosen.put(id, p.getBoolean("chosen"));
                String g = p.getString("gender");
                s.genders.put(id, g.isEmpty() ? 'n' : g.charAt(0));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return s;
    }
}
