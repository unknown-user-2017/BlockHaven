package com.blockhaven.starfall.saga;

import com.blockhaven.heartbound.Lang;
import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

/**
 * Ядро Звёздных врат. Поставь — и, если все семь созвездий горят, вокруг вырастет арка с порталом в Астерию.
 * Если ещё не все — ядро ждёт: нажми на него позже.
 */
public class StarGateBlock extends HorizontalFacingBlock {
    public static final MapCodec<StarGateBlock> CODEC = createCodec(StarGateBlock::new);

    public StarGateBlock(Settings s) {
        super(s);
        setDefaultState(getDefaultState().with(FACING, Direction.NORTH));
    }

    @Override protected MapCodec<? extends HorizontalFacingBlock> getCodec() { return CODEC; }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> b) {
        b.add(FACING);
    }

    @Override
    public BlockState getPlacementState(ItemPlacementContext ctx) {
        return getDefaultState().with(FACING, ctx.getHorizontalPlayerFacing().getOpposite());
    }

    @Override
    public void onPlaced(World world, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (world instanceof ServerWorld sw && placer instanceof ServerPlayerEntity p) tryOpen(sw, pos, state, p);
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (world instanceof ServerWorld sw && player instanceof ServerPlayerEntity p) tryOpen(sw, pos, state, p);
        return ActionResult.SUCCESS;
    }

    /** Открыть врата: построить арку и портал над ядром. */
    public static boolean tryOpen(ServerWorld w, BlockPos pos, BlockState state, ServerPlayerEntity p) {
        if (w.getBlockState(pos.up()).isOf(SagaContent.STAR_PORTAL)) {
            p.sendMessage(Text.literal(Lang.tr(p, "saga.gate.open")).formatted(Formatting.LIGHT_PURPLE), true);
            return true;
        }
        if (!Saga.allLit(p)) {
            p.sendMessage(Text.literal(Lang.tr(p, "saga.gate.locked")).formatted(Formatting.LIGHT_PURPLE), false);
            w.playSound(null, pos, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.BLOCKS, 1f, 0.6f);
            return false;
        }
        if (w.getRegistryKey() == World.END) {
            p.sendMessage(Text.literal(Lang.tr(p, "saga.gate.inend")).formatted(Formatting.LIGHT_PURPLE), false);
            return false;
        }
        buildArch(w, pos, state.get(FACING));
        w.playSound(null, pos, SoundEvents.BLOCK_END_PORTAL_SPAWN, SoundCategory.BLOCKS, 1f, 1.2f);
        w.spawnParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 3, pos.getZ() + 0.5, 150, 1.5, 2.5, 1.5, 0.03);
        Saga.title(p, "saga.gate.title", "saga.gate.sub", Formatting.LIGHT_PURPLE);
        return true;
    }

    /** Арка 5×7: колонны из пурпура, свод из кварца и аметиста, внутри — портал 3×5 над ядром. */
    public static void buildArch(ServerWorld w, BlockPos core, Direction facing) {
        Direction right = facing.rotateYClockwise();
        Direction.Axis axis = right.getAxis();
        BlockState portal = SagaContent.STAR_PORTAL.getDefaultState().with(StarPortalBlock.AXIS, axis);
        for (int a = -2; a <= 2; a++) {
            for (int y = -1; y <= 6; y++) {
                BlockPos q = core.offset(right, a).up(y);
                if (a == 0 && y == 0) continue;
                BlockState s;
                boolean side = Math.abs(a) == 2;
                if (y == -1) s = Blocks.PURPUR_BLOCK.getDefaultState();
                else if (y == 0) s = side ? Blocks.PURPUR_PILLAR.getDefaultState() : Blocks.CRYING_OBSIDIAN.getDefaultState();
                else if (y == 6) s = a == 0 ? Blocks.AMETHYST_BLOCK.getDefaultState() : Blocks.CHISELED_QUARTZ_BLOCK.getDefaultState();
                else if (side) s = y == 3 ? Blocks.AMETHYST_BLOCK.getDefaultState() : Blocks.PURPUR_PILLAR.getDefaultState();
                else s = portal;
                w.setBlockState(q, s, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
            }
        }
        // украшения: стержни и фонари по бокам, ступени перед аркой
        for (int a : new int[]{-2, 2}) {
            w.setBlockState(core.offset(right, a).up(7), Blocks.END_ROD.getDefaultState(), Block.NOTIFY_LISTENERS);
            for (Direction d : new Direction[]{facing, facing.getOpposite()}) {
                BlockPos q = core.offset(right, a).offset(d).up(4);
                if (w.getBlockState(q).isAir()) w.setBlockState(q, Blocks.SOUL_LANTERN.getDefaultState().with(net.minecraft.block.LanternBlock.HANGING, false), Block.NOTIFY_LISTENERS);
            }
        }
        w.setBlockState(core.up(7), Blocks.END_ROD.getDefaultState(), Block.NOTIFY_LISTENERS);
        for (int a = -1; a <= 1; a++) {
            for (Direction d : new Direction[]{facing, facing.getOpposite()}) {
                BlockPos q = core.offset(right, a).offset(d).down();
                if (w.getBlockState(q).isReplaceable() || w.getBlockState(q).isAir()) w.setBlockState(q, Blocks.PURPUR_BLOCK.getDefaultState(), Block.NOTIFY_LISTENERS);
            }
        }
    }
}
