package com.blockhaven.survivalbuddy;

import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.block.*;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.*;

/** Рубка дерева целиком, добыча жилы руды и сбор урожая с пересадкой. */
public final class Gathering {

    private Gathering() {}

    // ---------------- Деревья и руда ----------------

    public static void afterBreak(World world, PlayerEntity player, BlockPos pos, BlockState state, BlockEntity be) {
        if (world.isClient || player.isCreative() || player.isSneaking()) return;
        ItemStack tool = player.getMainHandStack();
        BuddyState.PlayerData data = BuddyState.get(world.getServer()).of(player.getUuid());

        BuddyConfig cfg = BuddyConfig.get();
        if (cfg.treeFelling && data.treeFelling && state.isIn(BlockTags.LOGS) && tool.isIn(ItemTags.AXES)) {
            List<BlockPos> logs = collect(world, pos, state.getBlock(), Math.max(1, cfg.maxTreeLogs), true);
            if (looksLikeTree(world, logs, pos)) breakAll((ServerWorld) world, player, logs);
        } else if (cfg.veinMining && data.veinMining && state.isIn(ConventionalBlockTags.ORES) && tool.isIn(ItemTags.PICKAXES)) {
            List<BlockPos> ores = collect(world, pos, state.getBlock(), Math.max(1, cfg.maxVeinOres), false);
            breakAll((ServerWorld) world, player, ores);
        }
    }

    /** Поиск соединённых блоков того же типа (включая диагонали). */
    private static List<BlockPos> collect(World world, BlockPos origin, Block block, int max, boolean onlyUp) {
        List<BlockPos> result = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        queue.add(origin);
        seen.add(origin);
        while (!queue.isEmpty() && result.size() < max) {
            BlockPos cur = queue.poll();
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dy == 0 && dz == 0) continue;
                BlockPos n = cur.add(dx, dy, dz);
                if (onlyUp && n.getY() < origin.getY()) continue;
                if (!seen.add(n)) continue;
                if (world.getBlockState(n).isOf(block)) {
                    result.add(n);
                    queue.add(n);
                    if (result.size() >= max) break;
                }
            }
        }
        return result;
    }

    /** Защита построек: рубим целиком, только если рядом есть природная листва. */
    private static boolean looksLikeTree(World world, List<BlockPos> logs, BlockPos origin) {
        List<BlockPos> check = new ArrayList<>(logs);
        check.add(origin);
        for (BlockPos p : check) {
            for (BlockPos n : BlockPos.iterate(p.add(-1, -1, -1), p.add(1, 1, 1))) {
                BlockState s = world.getBlockState(n);
                if (s.isIn(BlockTags.LEAVES) && s.contains(LeavesBlock.PERSISTENT) && !s.get(LeavesBlock.PERSISTENT)) return true;
                if (s.isIn(BlockTags.WART_BLOCKS)) return true; // огромные грибы Нижнего мира
            }
        }
        return false;
    }

    private static void breakAll(ServerWorld world, PlayerEntity player, List<BlockPos> positions) {
        ItemStack tool = player.getMainHandStack();
        int broken = 0;
        for (BlockPos p : positions) {
            if (tool.isEmpty()) break;
            // Не ломаем инструмент игрока до конца — оставляем 1 прочности.
            if (tool.isDamageable() && tool.getMaxDamage() - tool.getDamage() <= 2) {
                player.sendMessage(net.minecraft.text.Text.literal("⚠ Инструмент почти сломан — остановился, чтобы его сохранить.")
                        .formatted(net.minecraft.util.Formatting.GOLD), true);
                break;
            }
            BlockState s = world.getBlockState(p);
            if (s.isAir() || !player.canHarvest(s)) continue;
            BlockEntity be = world.getBlockEntity(p);
            Block.dropStacks(s, world, p, be, player, tool);
            s.onStacksDropped(world, p, tool, true);
            world.breakBlock(p, false, player);
            tool.damage(1, player, EquipmentSlot.MAINHAND);
            player.addExhaustion(0.005f);
            broken++;
        }
        if (broken > 0) {
            world.playSound(null, player.getBlockPos(), SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.4f, 0.8f);
        }
    }

    // ---------------- Урожай ----------------

    public static ActionResult onUseBlock(PlayerEntity player, World world, Hand hand, BlockHitResult hit) {
        if (hand != Hand.MAIN_HAND || player.isSneaking() || player.isSpectator()) return ActionResult.PASS;
        BlockPos pos = hit.getBlockPos();
        BlockState state = world.getBlockState(pos);
        BlockState replanted = null;
        if (state.getBlock() instanceof CropBlock crop && crop.isMature(state)) {
            replanted = crop.withAge(0);
        } else if (state.isOf(Blocks.NETHER_WART) && state.get(NetherWartBlock.AGE) >= 3) {
            replanted = state.with(NetherWartBlock.AGE, 0);
        }
        if (replanted == null) return ActionResult.PASS;
        if (world.isClient) return ActionResult.SUCCESS;

        if (!BuddyConfig.get().harvest || !BuddyState.get(world.getServer()).of(player.getUuid()).harvest) return ActionResult.PASS;
        ServerWorld sw = (ServerWorld) world;
        ItemStack seed = state.getBlock().getPickStack(world, pos, state);
        boolean seedTaken = false;
        for (ItemStack drop : Block.getDroppedStacks(state, sw, pos, null, player, player.getMainHandStack())) {
            if (!seedTaken && !seed.isEmpty() && drop.isOf(seed.getItem())) {
                drop.decrement(1);
                seedTaken = true;
            }
            if (!drop.isEmpty()) Block.dropStack(world, pos, drop);
        }
        world.setBlockState(pos, replanted, Block.NOTIFY_ALL);
        world.playSound(null, pos, SoundEvents.ITEM_CROP_PLANT, SoundCategory.BLOCKS, 1.0f, 1.0f);
        player.swingHand(hand, true);
        return ActionResult.SUCCESS;
    }
}
