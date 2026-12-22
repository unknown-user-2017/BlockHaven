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
        Director.wandererHook = StarFolkEntity::spawnWanderer;
        Director.villageCenter = VillageContent::center;
    }

    public static BlockPos center(MinecraftServer server) {
        StarfallState st = StarfallState.get(server);
        return st.village;
    }

    /** Новый мир: строим деревню на месте появления и ставим туда точку возрождения. */
    private static void onStart(MinecraftServer server) {
        if (!StarfallConfig.get().starVillage) return;
        StarfallState st = StarfallState.get(server);
        if (st.villageTried) return;
        ServerWorld w = server.getOverworld();
        st.villageTried = true;
        st.markDirty();
        if (w.getTime() > 1200) return; // старый мир: только по команде /starfall village
        buildAt(w, w.getSpawnPos());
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
