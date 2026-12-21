package com.blockhaven.starfall;

import com.blockhaven.heartbound.Lang;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.ItemActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;

/** Звёздный алтарь: ночью принимает Звёздный осколок и зажигает следующее созвездие. */
public class StarAltarBlock extends Block {
    public StarAltarBlock(Settings settings) {
        super(settings);
    }

    public static boolean isNight(World world) {
        long t = world.getTimeOfDay() % 24000L;
        return t >= 12800 && t <= 23200;
    }

    @Override
    protected ItemActionResult onUseWithItem(ItemStack stack, BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (!stack.isOf(ModContent.STAR_SHARD)) return ItemActionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (world.isClient) return ItemActionResult.SUCCESS;
        ServerPlayerEntity sp = (ServerPlayerEntity) player;
        StarfallState st = StarfallState.get(sp.getServer());
        StarfallState.PlayerData data = st.of(sp.getUuid());

        if (data.constellations >= Constellations.ALL.size()) {
            sp.sendMessage(Text.literal(Lang.tr(sp, "sf.altar.alldone")).formatted(Formatting.GOLD), true);
            return ItemActionResult.SUCCESS;
        }
        if (!isNight(world) || !world.isSkyVisible(pos.up())) {
            sp.sendMessage(Text.literal(Lang.tr(sp, "sf.altar.night")).formatted(Formatting.GRAY), true);
            return ItemActionResult.SUCCESS;
        }

        if (!sp.isCreative()) stack.decrement(1);
        int index = data.constellations;
        Constellations.Constellation c = Constellations.ALL.get(index);
        data.constellations++;
        st.markDirty();

        ServerWorld sw = (ServerWorld) world;
        for (int y = 0; y < 60; y += 2) {
            for (ServerPlayerEntity viewer : sw.getPlayers()) {
                sw.spawnParticles(viewer, ParticleTypes.END_ROD, true, pos.getX() + 0.5, pos.getY() + 1.2 + y, pos.getZ() + 0.5, 3, 0.05, 0.5, 0.05, 0.0);
            }
        }
        sw.spawnParticles(ParticleTypes.FIREWORK, pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5, 60, 0.6, 0.6, 0.6, 0.15);
        world.playSound(null, pos, SoundEvents.BLOCK_BEACON_ACTIVATE, SoundCategory.BLOCKS, 1.0f, 1.4f);
        world.playSound(null, pos, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.BLOCKS, 1.5f, 0.8f);

        String name = Lang.tr(sp, "sf.const." + c.id() + ".name");
        sp.networkHandler.sendPacket(new TitleS2CPacket(Text.literal("✦ " + name + " ✦").formatted(Formatting.GOLD)));
        sp.networkHandler.sendPacket(new SubtitleS2CPacket(Text.literal(Lang.tr(sp, "sf.altar.subtitle", data.constellations)).formatted(Formatting.LIGHT_PURPLE)));
        sp.sendMessage(Text.literal(Lang.tr(sp, "sf.altar.lit", name, data.constellations)).formatted(Formatting.GOLD, Formatting.BOLD), false);
        sp.sendMessage(Text.literal("  " + Lang.tr(sp, "sf.const." + c.id() + ".lore")).formatted(Formatting.LIGHT_PURPLE, Formatting.ITALIC), false);
        sp.sendMessage(Text.literal("  " + Lang.tr(sp, "sf.altar.reward", Lang.tr(sp, "sf.const." + c.id() + ".reward"))).formatted(Formatting.GRAY), false);
        for (ItemStack r : c.reward().get()) {
            if (!sp.giveItemStack(r)) sp.dropItem(r, false);
        }
        SfNet.sync(sp, false);
        boolean last = data.constellations >= Constellations.ALL.size();
        com.blockhaven.heartbound.StarfallBridge.onConstellation(sp, index, last);
        if (last) finale(sp, sw, pos);
        else sp.sendMessage(Text.literal(Lang.tr(sp, "sf.altar.next", Constellations.ALL.size() - data.constellations)).formatted(Formatting.DARK_AQUA), false);
        return ItemActionResult.SUCCESS;
    }

    /** Все семь: открывается Звёздный мост — дуга света от алтаря в небо. */
    private static void finale(ServerPlayerEntity sp, ServerWorld sw, BlockPos pos) {
        sp.networkHandler.sendPacket(new TitleS2CPacket(Text.literal(Lang.tr(sp, "sf.finale.title")).formatted(Formatting.GOLD)));
        sp.networkHandler.sendPacket(new SubtitleS2CPacket(Text.literal(Lang.tr(sp, "sf.finale.subtitle")).formatted(Formatting.LIGHT_PURPLE)));
        float yaw = sp.getYaw();
        double dx = -Math.sin(Math.toRadians(yaw)), dz = Math.cos(Math.toRadians(yaw));
        for (int i = 0; i <= 160; i++) {
            double t = i / 160.0;
            double x = pos.getX() + 0.5 + dx * t * 120, z = pos.getZ() + 0.5 + dz * t * 120;
            double y = pos.getY() + 1.5 + Math.sin(t * Math.PI * 0.5) * 110;
            for (ServerPlayerEntity viewer : sw.getPlayers()) {
                sw.spawnParticles(viewer, ParticleTypes.END_ROD, true, x, y, z, 4, 0.6, 0.2, 0.6, 0.0);
                if (i % 4 == 0) sw.spawnParticles(viewer, ParticleTypes.FIREWORK, true, x, y, z, 2, 0.8, 0.3, 0.8, 0.02);
            }
        }
        sw.spawnParticles(ParticleTypes.TOTEM_OF_UNDYING, pos.getX() + 0.5, pos.getY() + 2, pos.getZ() + 0.5, 200, 2, 2, 2, 0.5);
        sw.playSound(null, pos, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 1.0f, 1.0f);
        sw.playSound(null, pos, SoundEvents.BLOCK_BEACON_POWER_SELECT, SoundCategory.PLAYERS, 1.0f, 0.7f);
        sp.sendMessage(Text.literal(""), false);
        sp.sendMessage(Text.literal(Lang.tr(sp, "sf.finale.elva")).formatted(Formatting.WHITE, Formatting.ITALIC), false);
        sp.sendMessage(Text.literal("                                        " + Lang.tr(sp, "sf.finale.sign")).formatted(Formatting.DARK_GRAY), false);
        sp.sendMessage(Text.literal(Lang.tr(sp, "sf.finale.thanks")).formatted(Formatting.GREEN), false);
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (world.isClient) return ActionResult.SUCCESS;
        ServerPlayerEntity sp = (ServerPlayerEntity) player;
        StarfallCommands.showProgress(sp);
        if (!isNight(world)) sp.sendMessage(Text.literal(Lang.tr(sp, "sf.altar.comeatnight")).formatted(Formatting.GRAY), false);
        return ActionResult.SUCCESS;
    }

    @Override
    public void randomDisplayTick(BlockState state, World world, BlockPos pos, Random random) {
        if (random.nextInt(2) == 0) {
            world.addParticle(ParticleTypes.ENCHANT, pos.getX() + 0.5, pos.getY() + 1.6, pos.getZ() + 0.5,
                    (random.nextDouble() - 0.5) * 1.5, -0.6, (random.nextDouble() - 0.5) * 1.5);
        }
        if (isNight(world) && random.nextInt(4) == 0) {
            world.addParticle(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 0, 0.08, 0);
        }
    }
}
