package com.blockhaven.starfall.saga;

import com.blockhaven.heartbound.Lang;
import com.blockhaven.starfall.SfNet;
import com.blockhaven.starfall.StarfallMod;
import com.blockhaven.starfall.StarfallState;
import com.blockhaven.starfall.village.Asteria;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.TeleportTarget;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Вторая глава: Звёздные врата → Астерия в Энде → четыре маяка → Тень Тишины → Сердце-Звезда.
 * Состояние мира — в StarfallState (маяки, Тень), игрока — в PlayerData (встреча, страницы, награда).
 */
public final class Saga {
    private Saga() {}

    public static final int PAGES = 6;
    private static final Map<UUID, Long> portalCd = new HashMap<>();

    static StarfallState state(MinecraftServer s) {
        return StarfallState.get(s);
    }

    public static boolean allLit(ServerPlayerEntity p) {
        return state(p.getServer()).of(p.getUuid()).constellations >= 7;
    }

    /** Этап сюжета для журнала: 0 — созвездия, 1 — построить врата, 2 — найти Хранительницу, 3 — маяки, 4 — Тень, 5 — эпилог, 6 — конец. */
    public static int stage(ServerPlayerEntity p) {
        StarfallState st = state(p.getServer());
        var d = st.of(p.getUuid());
        if (d.constellations < 7) return 0;
        if (!st.asteriaBuilt && d.gate == null) return 1;
        if (!d.metKeeper) return 2;
        if (st.beacons != 15) return 3;
        if (!st.shadowDefeated) return 4;
        if (!d.sagaReward) return 5;
        return 6;
    }

    public static int beaconsLit(MinecraftServer s) {
        return Integer.bitCount(state(s).beacons & 15);
    }

    public static void title(ServerPlayerEntity p, String titleKey, String subKey, Formatting color) {
        p.networkHandler.sendPacket(new TitleFadeS2CPacket(15, 70, 25));
        p.networkHandler.sendPacket(new TitleS2CPacket(Text.literal(Lang.tr(p, titleKey)).formatted(color, Formatting.BOLD)));
        if (subKey != null) p.networkHandler.sendPacket(new SubtitleS2CPacket(Text.literal(Lang.tr(p, subKey)).formatted(Formatting.WHITE)));
    }

    // ------------------------------------------------------------------ врата и переход

    /** Игрок шагнул в портал. */
    public static void portal(ServerPlayerEntity p) {
        long now = p.getServer().getTicks();
        // срабатывает только при входе: пока игрок стоит в портале (касание каждый тик), повторно не переносит
        Long last = portalCd.put(p.getUuid(), now);
        if (last != null && now - last <= 10) return;
        if (p.getWorld().getRegistryKey() == World.END) {
            goHome(p);
        } else {
            if (!allLit(p)) {
                p.sendMessage(Text.literal(Lang.tr(p, "saga.gate.locked")).formatted(Formatting.LIGHT_PURPLE), true);
                return;
            }
            goAsteria(p);
        }
    }

    /** В Астерию: построить город при первом визите, взять с собой Лиру и Кая. */
    public static void goAsteria(ServerPlayerEntity p) {
        MinecraftServer server = p.getServer();
        ServerWorld end = server.getWorld(World.END);
        if (end == null) {
            p.sendMessage(Text.literal(Lang.tr(p, "saga.gate.noend")), false);
            return;
        }
        StarfallState st = state(server);
        // вернёмся на пару шагов перед вратами, а не в сам портал
        Vec3d back = p.getRotationVector().multiply(-2.6, 0, -2.6);
        st.of(p.getUuid()).gate = BlockPos.ofFloored(p.getX() + back.x, p.getY(), p.getZ() + back.z);
        if (!st.asteriaBuilt) {
            long t0 = System.currentTimeMillis();
            Asteria.build(end);
            st.asteriaBuilt = true;
            StarfallMod.LOGGER.info("Астерия построена за {} мс", System.currentTimeMillis() - t0);
        }
        st.markDirty();
        Vec3d to = Vec3d.ofBottomCenter(Asteria.arrival());
        teleportWithFriends(p, end, to, 180f);
        end.playSound(null, BlockPos.ofFloored(to), SoundEvents.BLOCK_PORTAL_TRAVEL, SoundCategory.PLAYERS, 0.3f, 1.4f);
        boolean first = !st.of(p.getUuid()).metKeeper;
        if (first) title(p, "saga.arrive.title", "saga.arrive.sub", Formatting.LIGHT_PURPLE);
        com.blockhaven.heartbound.StarfallBridge.onSaga(p, "arrive");
        SfNet.sync(p, false);
    }

    /** Домой — к вратам, из которых пришёл (или на точку появления). */
    public static void goHome(ServerPlayerEntity p) {
        MinecraftServer server = p.getServer();
        ServerWorld ow = server.getOverworld();
        BlockPos gate = state(server).of(p.getUuid()).gate;
        BlockPos to = gate != null ? gate : ow.getSpawnPos();
        teleportWithFriends(p, ow, Vec3d.ofBottomCenter(to).add(0, 0.1, 0), p.getYaw());
    }

    private static void teleportWithFriends(ServerPlayerEntity p, ServerWorld to, Vec3d pos, float yaw) {
        var friends = com.blockhaven.heartbound.CompanionTalk.allOwned(p).stream()
                .filter(c -> c.getWorld() == p.getWorld() && c.squaredDistanceTo(p) < 24 * 24 && !c.hasVehicle()).toList();
        if (p.hasVehicle()) p.stopRiding();
        p.teleportTo(new TeleportTarget(to, pos, Vec3d.ZERO, yaw, 0f, TeleportTarget.NO_OP));
        int i = 0;
        for (Entity c : friends) {
            double a = Math.PI * (0.25 + 0.5 * i++);
            Vec3d cp = pos.add(Math.cos(a) * 1.6, 0, Math.sin(a) * 1.6);
            c.teleportTo(new TeleportTarget(to, cp, Vec3d.ZERO, yaw, 0f, TeleportTarget.NO_OP));
        }
    }

    // ------------------------------------------------------------------ маяки и Тень

    /** Маяк зажжён (index 0..3). */
    public static void onBeacon(ServerWorld w, ServerPlayerEntity p, int index, BlockPos pos) {
        StarfallState st = state(w.getServer());
        if ((st.beacons & (1 << index)) != 0) return;
        st.beacons |= 1 << index;
        st.markDirty();
        int lit = beaconsLit(w.getServer());
        w.playSound(null, pos, SoundEvents.BLOCK_BEACON_ACTIVATE, SoundCategory.BLOCKS, 2f, 1.2f);
        w.spawnParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 120, 0.6, 3, 0.6, 0.05);
        Asteria.lightBeacon(w, pos);
        for (ServerPlayerEntity o : w.getPlayers()) {
            o.sendMessage(Text.literal("✦ " + Lang.tr(o, "saga.beacon.lit", Lang.tr(o, "saga.beacon." + index), lit)).formatted(Formatting.AQUA), false);
            SfNet.sync(o, false);
        }
        com.blockhaven.heartbound.StarfallBridge.onSaga(p, lit == 4 ? "shadow" : "beacon");
        if (lit == 4) awakenShadow(w);
    }

    public static void awakenShadow(ServerWorld w) {
        StarfallState st = state(w.getServer());
        if (st.shadowDefeated) return;
        st.shadowAwake = true;
        st.markDirty();
        if (!w.getEntitiesByClass(ShadowEntity.class, new net.minecraft.util.math.Box(Asteria.center()).expand(160), e -> true).isEmpty()) return;
        ShadowEntity s = SagaContent.SHADOW.create(w);
        if (s == null) return;
        BlockPos at = Asteria.shadowSpawn();
        s.refreshPositionAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        s.home = at;
        s.setPersistent();
        w.spawnEntity(s);
        w.playSound(null, at, SoundEvents.ENTITY_WITHER_SPAWN, SoundCategory.HOSTILE, 3f, 0.6f);
        w.spawnParticles(ParticleTypes.SQUID_INK, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 200, 2, 2, 2, 0.05);
        for (ServerPlayerEntity o : w.getPlayers()) title(o, "saga.shadow.title", "saga.shadow.sub", Formatting.DARK_PURPLE);
    }

    public static void onShadowDefeated(ServerWorld w) {
        StarfallState st = state(w.getServer());
        if (st.shadowDefeated) return;
        st.shadowDefeated = true;
        st.shadowAwake = false;
        st.markDirty();
        Asteria.restore(w);
        for (ServerPlayerEntity o : w.getPlayers()) {
            title(o, "saga.saved.title", "saga.saved.sub", Formatting.GOLD);
            o.playSoundToPlayer(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 1f, 1f);
            com.blockhaven.heartbound.StarfallBridge.onSaga(o, "saved");
            SfNet.sync(o, false);
        }
    }

    // ------------------------------------------------------------------ Хранительница

    public static String keeperGreeting(ServerPlayerEntity p) {
        var d = state(p.getServer()).of(p.getUuid());
        if (!d.metKeeper) return Lang.tr(p, "saga.keeper.hello");
        return Lang.line(p, p.getRandom(), "folk.keeper.greet");
    }

    public static String keeperStory(ServerPlayerEntity p) {
        StarfallState st = state(p.getServer());
        var d = st.of(p.getUuid());
        if (!d.metKeeper) {
            d.metKeeper = true;
            st.markDirty();
            ItemStack shards = new ItemStack(com.blockhaven.starfall.ModContent.STAR_SHARD, 4);
            if (!p.giveItemStack(shards)) p.dropItem(shards, false);
            p.sendMessage(Text.literal("✦ " + Lang.tr(p, "saga.quest.beacons")).formatted(Formatting.GOLD), false);
            SfNet.sync(p, false);
            return Lang.tr(p, "saga.keeper.intro");
        }
        int lit = beaconsLit(p.getServer());
        if (lit < 4) return Lang.tr(p, "saga.keeper.beacons", lit);
        if (!st.shadowDefeated) return Lang.tr(p, "saga.keeper.shadow");
        if (!d.sagaReward) {
            d.sagaReward = true;
            st.markDirty();
            for (ItemStack s : new ItemStack[]{new ItemStack(Items.ELYTRA), new ItemStack(com.blockhaven.starfall.ModContent.WISHING_STAR, 3),
                    new ItemStack(Items.NETHERITE_INGOT, 1), new ItemStack(Items.FIREWORK_ROCKET, 32)}) {
                if (!p.giveItemStack(s)) p.dropItem(s, false);
            }
            d.fame += 50;
            p.sendMessage(Text.literal("★ " + Lang.tr(p, "saga.reward")).formatted(Formatting.GOLD, Formatting.BOLD), false);
            SfNet.sync(p, false);
            return Lang.tr(p, "saga.keeper.epilogue");
        }
        return Lang.tr(p, "saga.keeper.after");
    }

    public static int pagesInInventory(ServerPlayerEntity p) {
        return p.getInventory().count(SagaContent.CHRONICLE_PAGE);
    }

    public static String givePages(ServerPlayerEntity p) {
        StarfallState st = state(p.getServer());
        var d = st.of(p.getUuid());
        int have = pagesInInventory(p);
        int take = Math.min(have, PAGES - d.pages);
        if (take <= 0) return Lang.tr(p, "saga.pages.none");
        int left = take;
        var inv = p.getInventory();
        for (int i = 0; i < inv.size() && left > 0; i++) {
            ItemStack s = inv.getStack(i);
            if (!s.isOf(SagaContent.CHRONICLE_PAGE)) continue;
            int n = Math.min(left, s.getCount());
            s.decrement(n);
            left -= n;
        }
        int first = d.pages;
        d.pages += take;
        st.markDirty();
        p.addExperience(20 * take);
        StringBuilder sb = new StringBuilder(Lang.tr(p, "saga.pages.thanks", d.pages, PAGES)).append("\n\n");
        sb.append(Lang.tr(p, "chron." + (first + 1) + ".title")).append(": ").append(Lang.tr(p, "chron." + (first + 1)).split("\n")[0]);
        if (d.pages >= PAGES) {
            ItemStack s = new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 1);
            if (!p.giveItemStack(s)) p.dropItem(s, false);
            ItemStack b = new ItemStack(com.blockhaven.starfall.ModContent.WISHING_STAR, 2);
            if (!p.giveItemStack(b)) p.dropItem(b, false);
            d.fame += 30;
            sb.append("\n\n").append(Lang.tr(p, "saga.pages.all"));
        }
        p.sendMessage(Text.literal("📜 " + Lang.tr(p, "saga.pages.journal")).formatted(Formatting.GOLD), false);
        SfNet.sync(p, false);
        return sb.toString();
    }

    /** Для синхронизации с журналом. */
    public static String encode(ServerPlayerEntity p) {
        StarfallState st = state(p.getServer());
        var d = st.of(p.getUuid());
        return "stage=" + stage(p) + ";beacons=" + beaconsLit(p.getServer()) + ";pages=" + d.pages + ";fame=" + d.fame
                + ";done=" + d.done.size() + ";total=" + Quests.ALL.size();
    }
}
