package com.blockhaven.starfall.village;

import com.blockhaven.heartbound.Director;
import com.blockhaven.starfall.StarfallConfig;
import com.blockhaven.starfall.StarfallMod;
import com.blockhaven.starfall.StarfallState;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/** Звёздная деревня и её жители: регистрация и постройка в новом мире. */
public final class VillageContent {
    private VillageContent() {}

    public static final EntityType<StarFolkEntity> STAR_FOLK = Registry.register(Registries.ENTITY_TYPE,
            Identifier.of(StarfallMod.MOD_ID, "star_folk"),
            EntityType.Builder.<StarFolkEntity>create(StarFolkEntity::new, SpawnGroup.MISC)
                    .dimensions(0.6f, 1.8f).eyeHeight(1.62f).maxTrackingRange(10).build("starfall:star_folk"));

    public static void init() {
        FabricDefaultAttributeRegistry.register(STAR_FOLK, StarFolkEntity.createAttributes());
        ServerLifecycleEvents.SERVER_STARTED.register(VillageContent::onStart);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(VillageContent::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> pending = null);
        Director.wandererHook = StarFolkEntity::spawnWanderer;
        Director.villageCenter = VillageContent::center;
    }

    public static BlockPos center(MinecraftServer server) {
        StarfallState st = StarfallState.get(server);
        return st.village;
    }

    /** Место, где деревня ждёт, пока догрузятся чанки. */
    private static BlockPos pending;
    private static int waited;
    private static BlockPos oldSpawn;

    /** Новый мир: выбираем ровное место рядом с появлением, подгружаем чанки в фоне и строим. */
    private static void onStart(MinecraftServer server) {
        if (!StarfallConfig.get().starVillage) return;
        StarfallState st = StarfallState.get(server);
        if (st.villageTried) return;
        ServerWorld w = server.getOverworld();
        st.villageTried = true;
        st.markDirty();
        if (w.getTime() > 1200) return; // старый мир: только по команде /starfall village
        oldSpawn = w.getSpawnPos();
        pending = StarVillage.findSite(w, oldSpawn);
        waited = 0;
        // чанки генерируются в фоне, а не одним долгим тиком (иначе выделенный сервер решит, что завис)
        forEachChunk(pending, (x, z) -> w.setChunkForced(x, z, true));
    }

    private static void forEachChunk(BlockPos c, java.util.function.BiConsumer<Integer, Integer> f) {
        int r = (StarVillage.R + 20) >> 4;
        int ccx = c.getX() >> 4, ccz = c.getZ() >> 4;
        for (int x = ccx - r; x <= ccx + r; x++) for (int z = ccz - r; z <= ccz + r; z++) f.accept(x, z);
    }

    private static void tick(MinecraftServer server) {
        if (pending == null) return;
        ServerWorld w = server.getOverworld();
        waited++;
        if (waited % 5 != 0) return;
        boolean[] ready = {true};
        forEachChunk(pending, (x, z) -> { if (!w.getChunkManager().isChunkLoaded(x, z)) ready[0] = false; });
        if (!ready[0] && waited < 1200) return;
        BlockPos site = pending;
        pending = null;
        BlockPos c = buildAt(w, site);
        forEachChunk(site, (x, z) -> w.setChunkForced(x, z, false));
        // кто уже успел появиться у старой точки — переносим на площадь
        for (var p : w.getPlayers()) {
            if (oldSpawn != null && p.squaredDistanceTo(oldSpawn.toCenterPos()) < 48 * 48) {
                p.teleport(w, c.getX() + 0.5, c.getY(), c.getZ() + 5.5, java.util.Set.of(), 180f, 0f);
            }
        }
    }

    public static BlockPos buildAt(ServerWorld w, BlockPos around) {
        long t0 = System.currentTimeMillis();
        BlockPos c = StarVillage.build(w, around);
        StarfallState st = StarfallState.get(w.getServer());
        st.village = c;
        st.villageTried = true;
        st.markDirty();
        w.setSpawnPos(c.add(0, 0, 5), 0f);
        StarfallMod.LOGGER.info("Звёздная деревня построена у {} за {} мс", c.toShortString(), System.currentTimeMillis() - t0);
        return c;
    }
}
