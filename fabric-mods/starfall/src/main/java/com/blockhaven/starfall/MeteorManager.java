package com.blockhaven.starfall;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.LightType;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Падающие звёзды: анимация, место падения, звездопадные ночи и эффекты амулета. */
public final class MeteorManager {
    private static final int FLIGHT_TICKS = 50;
    /** Шанс падения звезды рядом с игроком каждую секунду ночью (1 из N). */
    private static final int CHANCE_NORMAL = 420;
    private static final int CHANCE_SHOWER = 70;

    private record Meteor(ServerWorld world, Vec3d from, BlockPos target, ServerPlayerEntity witness, int[] age) {}

    private static final List<Meteor> ACTIVE = new ArrayList<>();

    private MeteorManager() {}

    public static void clear() {
        ACTIVE.clear();
    }

    public static void tick(MinecraftServer server) {
        // Полёт активных звёзд
        Iterator<Meteor> it = ACTIVE.iterator();
        while (it.hasNext()) {
            Meteor m = it.next();
            int age = ++m.age()[0];
            Vec3d to = Vec3d.ofCenter(m.target());
            double k = Math.min(1.0, age / (double) FLIGHT_TICKS);
            Vec3d pos = m.from().lerp(to, k * k); // ускоряется к земле
            trail(m.world(), pos, ParticleTypes.END_ROD, 6, 0.15);
            trail(m.world(), pos, ParticleTypes.FIREWORK, 3, 0.25);
            if (age % 3 == 0) trail(m.world(), pos, ParticleTypes.FLAME, 2, 0.1);
            if (age >= FLIGHT_TICKS) {
                impact(m);
                it.remove();
            }
        }

        if (server.getTicks() % 20 != 0) return;
        ServerWorld overworld = server.getOverworld();
        StarfallState st = StarfallState.get(server);
        long time = overworld.getTimeOfDay();
        long t = time % 24000L;
        long day = time / 24000L;
        boolean night = t >= 13000 && t <= 23000;

        // Начало ночи: решаем, будет ли звездопад
        if (t >= 13000 && t < 13020 && st.showerDay != day && overworld.getRandom().nextInt(4) == 0) {
            startShower(server, day);
        }
        boolean shower = st.showerDay == day && night;

        for (ServerPlayerEntity p : overworld.getPlayers()) {
            if (night && !overworld.isRaining()) {
                // Красивые «пролётные» звёзды на небе
                if (overworld.getRandom().nextInt(shower ? 1 : 4) == 0) skyStreak(overworld, p);
                // Настоящая падающая звезда
                if (overworld.getRandom().nextInt(shower ? CHANCE_SHOWER : CHANCE_NORMAL) == 0) spawnNear(p);
            }
        }

        // Небесный амулет
        if (server.getTicks() % 40 == 0) {
            List<ServerPlayerEntity> everyone = new ArrayList<>();
            for (ServerWorld w : server.getWorlds()) everyone.addAll(w.getPlayers());
            for (ServerPlayerEntity p : everyone) {
                if (!hasAmulet(p)) continue;
                World w = p.getWorld();
                long tt = w.getTimeOfDay() % 24000L;
                boolean dark = (tt >= 13000 && tt <= 23000) || w.getLightLevel(LightType.SKY, p.getBlockPos()) < 6;
                if (dark) p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 320, 0, true, false, true));
                if (p.fallDistance > 4 && !p.isOnGround()) p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 60, 0, true, false, true));
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.LUCK, 60, 0, true, false, false));
            }
        }
    }

    private static boolean hasAmulet(ServerPlayerEntity p) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.size(); i++) {
            ItemStack s = inv.getStack(i);
            if (s.isOf(ModContent.CELESTIAL_AMULET)) return true;
        }
        return false;
    }

    public static void startShower(MinecraftServer server, long day) {
        StarfallState st = StarfallState.get(server);
        st.showerDay = day;
        st.markDirty();
        for (ServerPlayerEntity p : server.getOverworld().getPlayers()) {
            p.sendMessage(Text.literal("✦ ✦ ✦  Этой ночью — звездопад! Смотри на небо и загадывай желания  ✦ ✦ ✦").formatted(Formatting.GOLD, Formatting.BOLD), false);
            p.playSoundToPlayer(SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.AMBIENT, 1.0f, 0.6f);
        }
    }

    private static void trail(ServerWorld world, Vec3d pos, ParticleEffect particle, int count, double spread) {
        for (ServerPlayerEntity viewer : world.getPlayers()) {
            if (viewer.squaredDistanceTo(pos) < 256 * 256) {
                world.spawnParticles(viewer, particle, true, pos.x, pos.y, pos.z, count, spread, spread, spread, 0.01);
            }
        }
    }

    /** Звезда, которая пролетает по небу и гаснет (просто для красоты). */
    private static void skyStreak(ServerWorld world, ServerPlayerEntity p) {
        Random r = world.getRandom();
        double sx = p.getX() + (r.nextDouble() - 0.5) * 160;
        double sz = p.getZ() + (r.nextDouble() - 0.5) * 160;
        double sy = Math.max(p.getY() + 70, 190) + r.nextDouble() * 30;
        double ang = r.nextDouble() * Math.PI * 2;
        double dx = Math.cos(ang) * 1.4, dz = Math.sin(ang) * 1.4;
        for (int i = 0; i < 14; i++) {
            world.spawnParticles(p, ParticleTypes.END_ROD, true, sx + dx * i, sy - i * 0.6, sz + dz * i, 1, 0, 0, 0, 0);
        }
    }

    /** Создаёт падающую звезду недалеко от игрока. Возвращает true, если место нашлось. */
    public static boolean spawnNear(ServerPlayerEntity p) {
        ServerWorld world = p.getServerWorld();
        Random r = world.getRandom();
        for (int attempt = 0; attempt < 8; attempt++) {
            double ang = r.nextDouble() * Math.PI * 2;
            double dist = 18 + r.nextDouble() * 30;
            int x = (int) Math.floor(p.getX() + Math.cos(ang) * dist);
            int z = (int) Math.floor(p.getZ() + Math.sin(ang) * dist);
            BlockPos column = new BlockPos(x, 0, z);
            if (!world.isChunkLoaded(column)) continue;
            BlockPos top = world.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, column);
            BlockState below = world.getBlockState(top.down());
            if (!below.getFluidState().isEmpty() || below.isAir() || !world.getBlockState(top).isReplaceable()) continue;
            double fromAng = r.nextDouble() * Math.PI * 2;
            Vec3d from = new Vec3d(x + Math.cos(fromAng) * 50, top.getY() + 90, z + Math.sin(fromAng) * 50);
            ACTIVE.add(new Meteor(world, from, top, p, new int[]{0}));
            world.playSound(null, p.getBlockPos(), SoundEvents.ENTITY_FIREWORK_ROCKET_LAUNCH, SoundCategory.AMBIENT, 2.0f, 0.5f);
            return true;
        }
        return false;
    }

    private static void impact(Meteor m) {
        ServerWorld world = m.world();
        BlockPos pos = m.target();
        if (!world.isChunkLoaded(pos)) return;

        // Опалённая земля вокруг
        Random r = world.getRandom();
        for (BlockPos p : BlockPos.iterate(pos.add(-2, -2, -2), pos.add(2, 0, 2))) {
            BlockState s = world.getBlockState(p);
            if (r.nextInt(3) == 0 && world.getBlockState(p.up()).isAir()
                    && (s.isIn(BlockTags.DIRT) || s.isIn(BlockTags.SAND) || s.isOf(Blocks.GRAVEL))) {
                world.setBlockState(p, r.nextInt(4) == 0 ? Blocks.MAGMA_BLOCK.getDefaultState() : Blocks.COARSE_DIRT.getDefaultState());
            }
        }
        world.setBlockState(pos, ModContent.FALLEN_STAR.getDefaultState());

        world.spawnParticles(ParticleTypes.EXPLOSION_EMITTER, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 1, 0, 0, 0, 0);
        world.spawnParticles(ParticleTypes.FIREWORK, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 80, 0.8, 0.8, 0.8, 0.25);
        world.spawnParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 30, 0.6, 0.6, 0.6, 0.02);
        world.playSound(null, pos, SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, SoundCategory.AMBIENT, 4.0f, 0.6f);
        world.playSound(null, pos, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.AMBIENT, 3.0f, 1.0f);

        ServerPlayerEntity w = m.witness();
        if (w != null && !w.isDisconnected() && w.getWorld() == world) {
            double dx = pos.getX() + 0.5 - w.getX(), dz = pos.getZ() + 0.5 - w.getZ();
            StarfallState st = StarfallState.get(world.getServer());
            st.of(w.getUuid()).starsFound++;
            st.markDirty();
            w.sendMessage(Text.literal("✦ Звезда упала! ").formatted(Formatting.GOLD)
                    .append(Text.literal(Math.round(Math.sqrt(dx * dx + dz * dz)) + " блоков, " + compass(dx, dz)
                            + " (" + pos.getX() + " " + pos.getY() + " " + pos.getZ() + ")").formatted(Formatting.YELLOW)), false);
        }
    }

    static String compass(double dx, double dz) {
        String[] names = {"на севере", "на северо-востоке", "на востоке", "на юго-востоке", "на юге", "на юго-западе", "на западе", "на северо-западе"};
        double a = (Math.toDegrees(Math.atan2(dx, -dz)) + 360) % 360;
        return names[(int) Math.round(a / 45.0) % 8];
    }
}
