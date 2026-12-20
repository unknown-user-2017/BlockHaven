package com.blockhaven.starfall;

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
            sp.sendMessage(Text.literal("Все семь созвездий уже горят. Небо целое ✦").formatted(Formatting.GOLD), true);
            return ItemActionResult.SUCCESS;
        }
        if (!isNight(world) || !world.isSkyVisible(pos.up())) {
            sp.sendMessage(Text.literal("Созвездия откликаются только ночью и под открытым небом.").formatted(Formatting.GRAY), true);
            return ItemActionResult.SUCCESS;
        }

        if (!sp.isCreative()) stack.decrement(1);
        Constellations.Constellation c = Constellations.ALL.get(data.constellations);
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

        sp.sendMessage(Text.literal("✦ Созвездие «" + c.name() + "» снова горит! (" + data.constellations + "/7)").formatted(Formatting.GOLD, Formatting.BOLD), false);
        sp.sendMessage(Text.literal("  " + c.lore()).formatted(Formatting.LIGHT_PURPLE, Formatting.ITALIC), false);
        sp.sendMessage(Text.literal("  Награда: " + c.rewardText()).formatted(Formatting.GRAY), false);
        for (ItemStack r : c.reward().get()) {
            if (!sp.giveItemStack(r)) sp.dropItem(r, false);
        }

        if (data.constellations >= Constellations.ALL.size()) finale(sp, sw, pos);
        return ItemActionResult.SUCCESS;
    }

    private static void finale(ServerPlayerEntity sp, ServerWorld sw, BlockPos pos) {
        sp.networkHandler.sendPacket(new TitleS2CPacket(Text.literal("Небо снова целое").formatted(Formatting.GOLD)));
        sp.networkHandler.sendPacket(new SubtitleS2CPacket(Text.literal("Все семь созвездий Астерии горят ✦").formatted(Formatting.LIGHT_PURPLE)));
        sw.spawnParticles(ParticleTypes.TOTEM_OF_UNDYING, pos.getX() + 0.5, pos.getY() + 2, pos.getZ() + 0.5, 200, 2, 2, 2, 0.5);
        sw.playSound(null, pos, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 1.0f, 1.0f);
        sp.sendMessage(Text.literal(""), false);
        sp.sendMessage(Text.literal("«Ты сделал(а) то, чего не смогла я. Астерия не вернётся — города не возвращаются. "
                + "Но её свет снова над миром, и теперь его хранишь ты. Звёздные дети, упавшие вниз, больше не одиноки. "
                + "Посмотри наверх. Они машут тебе.»").formatted(Formatting.WHITE, Formatting.ITALIC), false);
        sp.sendMessage(Text.literal("                                        — последняя запись Эльвы").formatted(Formatting.DARK_GRAY), false);
        sp.sendMessage(Text.literal("Небесный амулет в инвентаре: ночное зрение в темноте и мягкое падение. Спасибо, что играл(а)! ♥").formatted(Formatting.GREEN), false);
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (world.isClient) return ActionResult.SUCCESS;
        StarfallCommands.showProgress((ServerPlayerEntity) player);
        if (!isNight(world)) player.sendMessage(Text.literal("Приходи ночью со Звёздным осколком.").formatted(Formatting.GRAY), false);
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
