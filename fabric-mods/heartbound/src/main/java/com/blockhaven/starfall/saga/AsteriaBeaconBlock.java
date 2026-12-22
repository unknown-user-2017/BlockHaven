package com.blockhaven.starfall.saga;

import com.blockhaven.heartbound.Lang;
import com.blockhaven.starfall.ModContent;
import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.IntProperty;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.ItemActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;

/** Ядро маяка Астерии: потухшее — темнеет, со звёздным осколком в руке — загорается навсегда. */
public class AsteriaBeaconBlock extends Block {
    public static final MapCodec<AsteriaBeaconBlock> CODEC = createCodec(AsteriaBeaconBlock::new);
    public static final BooleanProperty LIT = BooleanProperty.of("lit");
    public static final IntProperty INDEX = IntProperty.of("index", 0, 3);

    public AsteriaBeaconBlock(Settings s) {
        super(s);
        setDefaultState(getDefaultState().with(LIT, false).with(INDEX, 0));
    }

    @Override protected MapCodec<? extends Block> getCodec() { return CODEC; }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> b) {
        b.add(LIT, INDEX);
    }

    @Override
    protected ItemActionResult onUseWithItem(ItemStack stack, BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (state.get(LIT)) return ItemActionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!stack.isOf(ModContent.STAR_SHARD)) {
            if (!world.isClient) player.sendMessage(Text.literal(Lang.tr((ServerPlayerEntity) player, "saga.beacon.need")).formatted(Formatting.AQUA), true);
            return ItemActionResult.SUCCESS;
        }
        if (world instanceof ServerWorld sw && player instanceof ServerPlayerEntity p) light(sw, pos, state, p);
        if (!player.isCreative()) stack.decrement(1);
        return ItemActionResult.SUCCESS;
    }

    public static void light(ServerWorld w, BlockPos pos, BlockState state, ServerPlayerEntity p) {
        w.setBlockState(pos, state.with(LIT, true), Block.NOTIFY_ALL);
        Saga.onBeacon(w, p, state.get(INDEX), pos);
    }

    @Override
    public void randomDisplayTick(BlockState state, World world, BlockPos pos, Random random) {
        if (state.get(LIT)) {
            world.addParticle(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 0, 0.12, 0);
        } else if (random.nextInt(3) == 0) {
            world.addParticle(ParticleTypes.SMOKE, pos.getX() + random.nextDouble(), pos.getY() + 1.05, pos.getZ() + random.nextDouble(), 0, 0.02, 0);
        }
    }
}
