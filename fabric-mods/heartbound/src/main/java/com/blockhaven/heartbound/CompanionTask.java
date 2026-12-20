package com.blockhaven.heartbound;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Работа, которую спутник выполняет для игрока: копать, рубить, ставить факелы, строить, приносить вещи.
 * Сначала work() (пока не вернёт true), потом спутник возвращается к хозяину и отдаёт всё, что собрал.
 */
public abstract class CompanionTask {
    protected final CompanionEntity c;
    protected final ServerPlayerEntity owner;
    protected final ServerWorld world;
    protected final List<ItemStack> bag = new ArrayList<>();
    public final String kind;
    protected int ticks;
    private boolean returning;
    private int returnTicks;
    private boolean finished;
    /** Ключ реплики по окончании (task.done, task.danger…). */
    protected String endKey = "task.done";

    // Ломание блока
    private BlockPos breakingPos;
    private int breakProgress;
    private int breakNeed;

    // Ходьба
    private BlockPos walkTarget;
    private int walkTicks;

    protected CompanionTask(CompanionEntity c, ServerPlayerEntity owner, String kind) {
        this.c = c;
        this.owner = owner;
        this.world = (ServerWorld) c.getWorld();
        this.kind = kind;
    }

    /** Инструмент в руке во время работы. */
    protected ItemStack tool() { return ItemStack.EMPTY; }

    /** Спутник «пропадает» (уходит за вещами) — тогда его нельзя трогать. */
    public boolean isAway() { return false; }

    public void start() {
        ItemStack t = tool();
        if (!t.isEmpty()) c.equipStack(EquipmentSlot.MAINHAND, t);
    }

    /** Один шаг работы. true — работа закончена (дальше спутник несёт добычу хозяину). */
    protected abstract boolean work();

    /** Возвращает true, когда задача полностью завершена. */
    public final boolean tick() {
        if (finished) return true;
        ticks++;
        if (owner.isDisconnected() || owner.getWorld() != world || !c.isAlive()) {
            dropBagHere();
            cleanup();
            return true;
        }
        if (!returning) {
            if (work()) {
                returning = true;
                clearBreaking();
                c.getNavigation().stop();
            }
            return false;
        }
        returnTicks++;
        double d = c.squaredDistanceTo(owner);
        if (d > 3.2 * 3.2 && returnTicks < 160) {
            if (returnTicks % 15 == 1) c.getNavigation().startMovingTo(owner, 1.25);
            return false;
        }
        if (d > 6 * 6) c.teleportNear(owner);
        complete();
        return true;
    }

    /** Отдать добычу и сказать фразу. */
    private void complete() {
        finished = true;
        cleanup();
        c.getLookControl().lookAt(owner, 30f, 30f);
        int total = giveBag();
        if (bag.isEmpty() && endKey.equals("task.done")) endKey = "task.nothing";
        c.sayKey(owner, endKey, total);
        if (!bag.isEmpty()) {
            c.playAnim(Anim.GIFT);
            owner.sendMessage(bagSummary(), false);
        }
    }

    /** Остановить работу сейчас (кнопка «Стоп»). */
    public void cancel() {
        if (finished) return;
        finished = true;
        giveBag();
        if (!bag.isEmpty()) owner.sendMessage(bagSummary(), false);
        cleanup();
    }

    protected void cleanup() {
        clearBreaking();
        c.getNavigation().stop();
        c.equipDefaultGear();
        c.setInvisible(false);
    }

    private int giveBag() {
        int total = 0;
        for (ItemStack s : bag) {
            total += s.getCount();
            ItemStack copy = s.copy();
            if (!owner.giveItemStack(copy) && !copy.isEmpty()) owner.dropItem(copy, false);
        }
        return total;
    }

    private void dropBagHere() {
        for (ItemStack s : bag) c.dropStack(s.copy());
    }

    /** «+12 Булыжник, +3 Уголь» — названия предметов переводит сам клиент. */
    private Text bagSummary() {
        Map<net.minecraft.item.Item, Integer> sum = new LinkedHashMap<>();
        for (ItemStack s : bag) sum.merge(s.getItem(), s.getCount(), Integer::sum);
        MutableText t = Text.literal("  ").formatted(Formatting.GRAY);
        int i = 0;
        for (var e : sum.entrySet()) {
            if (i++ > 0) t.append(Text.literal(", ").formatted(Formatting.DARK_GRAY));
            t.append(Text.literal("+" + e.getValue() + " ").formatted(Formatting.GREEN))
                    .append(Text.translatable(e.getKey().getTranslationKey()).formatted(Formatting.WHITE));
            if (i >= 12) { t.append(Text.literal(" …")); break; }
        }
        return t;
    }

    protected void addToBag(ItemStack stack) {
        if (stack.isEmpty()) return;
        for (ItemStack s : bag) {
            if (ItemStack.areItemsAndComponentsEqual(s, stack) && s.getCount() < s.getMaxCount()) {
                int move = Math.min(stack.getCount(), s.getMaxCount() - s.getCount());
                s.increment(move);
                stack.decrement(move);
                if (stack.isEmpty()) return;
            }
        }
        bag.add(stack.copy());
    }

    /** Взять из добычи блок (например, булыжник для заплатки пола). */
    protected boolean takeFromBag(net.minecraft.item.Item item) {
        for (ItemStack s : bag) {
            if (s.isOf(item) && !s.isEmpty()) {
                s.decrement(1);
                bag.removeIf(ItemStack::isEmpty);
                return true;
            }
        }
        return false;
    }

    // ---------------- Помощники ----------------

    /** Идти к точке. true — уже рядом. Если застрял — телепортируется (спутник ведь звёздный). */
    protected boolean walkTo(BlockPos target, double reach) {
        Vec3d center = Vec3d.ofBottomCenter(target);
        double d = c.getPos().squaredDistanceTo(center);
        if (d <= reach * reach) {
            walkTarget = null;
            return true;
        }
        if (!target.equals(walkTarget)) {
            walkTarget = target;
            walkTicks = 0;
        }
        walkTicks++;
        if (d < 2.5 * 2.5 && Math.abs(c.getY() - center.y) < 1.2) {
            // последние шаги — напрямую, без поиска пути (он останавливается за блок до цели)
            c.getNavigation().stop();
            c.getMoveControl().moveTo(center.x, center.y, center.z, 1.0);
        } else if (walkTicks % 20 == 1 || c.getNavigation().isIdle()) {
            c.getNavigation().startMovingTo(center.x, center.y, center.z, 1.1);
        }
        if (walkTicks > 60) {
            c.refreshPositionAndAngles(center.x, center.y, center.z, c.getYaw(), c.getPitch());
            c.getNavigation().stop();
            walkTarget = null;
            return true;
        }
        return false;
    }

    protected void lookAtBlock(BlockPos pos) {
        c.getLookControl().lookAt(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
    }

    /** Блок не мешает пройти (воздух, трава, цветы, факелы). */
    protected boolean passable(BlockPos pos) {
        BlockState s = world.getBlockState(pos);
        return s.getCollisionShape(world, pos).isEmpty() && s.getFluidState().isEmpty();
    }

    /** Рядом с блоком вода или лава? */
    protected boolean fluidNear(BlockPos pos) {
        if (!world.getFluidState(pos).isEmpty()) return true;
        for (Direction d : Direction.values()) {
            if (!world.getFluidState(pos.offset(d)).isEmpty()) return true;
        }
        return false;
    }

    /** Можно ли сломать блок: не бедрок, не сундук, не слишком твёрдый. */
    protected boolean breakable(BlockPos pos, float maxHardness) {
        BlockState s = world.getBlockState(pos);
        float h = s.getHardness(world, pos);
        return h >= 0 && h <= maxHardness && world.getBlockEntity(pos) == null;
    }

    /**
     * Ломает блок постепенно (с анимацией трещин). true — блок сломан.
     * speed: тиков на единицу твёрдости.
     */
    protected boolean mine(BlockPos pos, float speed) {
        BlockState state = world.getBlockState(pos);
        if (state.isAir()) {
            clearBreaking();
            return true;
        }
        if (!pos.equals(breakingPos)) {
            clearBreaking();
            breakingPos = pos.toImmutable();
            breakProgress = 0;
            breakNeed = Math.max(2, Math.min(40, Math.round(state.getHardness(world, pos) * speed)));
        }
        lookAtBlock(pos);
        breakProgress++;
        if (breakProgress % 5 == 1) {
            c.swingHand(Hand.MAIN_HAND);
            BlockSoundGroup g = state.getSoundGroup();
            world.playSound(null, pos, g.getHitSound(), SoundCategory.BLOCKS, 0.4f, g.getPitch() * 0.5f);
        }
        world.setBlockBreakingInfo(c.getId(), pos, Math.min(9, breakProgress * 10 / breakNeed));
        if (breakProgress < breakNeed) return false;
        for (ItemStack drop : net.minecraft.block.Block.getDroppedStacks(state, world, pos, world.getBlockEntity(pos), c, c.getMainHandStack())) {
            addToBag(drop);
        }
        world.breakBlock(pos, false, c);
        clearBreaking();
        return true;
    }

    protected void clearBreaking() {
        if (breakingPos != null) world.setBlockBreakingInfo(c.getId(), breakingPos, -1);
        breakingPos = null;
    }

    protected void place(BlockPos pos, BlockState state, boolean sound) {
        world.setBlockState(pos, net.minecraft.block.Block.postProcessState(state, world, pos), 3);
        if (sound) {
            BlockSoundGroup g = state.getSoundGroup();
            world.playSound(null, pos, g.getPlaceSound(), SoundCategory.BLOCKS, 0.7f, g.getPitch() * 0.9f);
        }
    }

    /** Поставить пол под ногами, если там пусто/жидкость. */
    protected void patchFloor(BlockPos below) {
        BlockState s = world.getBlockState(below);
        if (s.isSideSolidFullSquare(world, below, Direction.UP)) return;
        if (!s.isAir() && !s.isReplaceable() && s.getFluidState().isEmpty()) return;
        takeFromBag(net.minecraft.item.Items.COBBLESTONE);
        place(below, Blocks.COBBLESTONE.getDefaultState(), true);
    }

    protected boolean canStandOn(BlockPos floor) {
        return world.getBlockState(floor).isSideSolidFullSquare(world, floor, Direction.UP);
    }

    protected void sparkle(BlockPos pos) {
        world.spawnParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 2, 0.3, 0.3, 0.3, 0.01);
    }

    protected static double horizontalDistSq(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX(), dz = a.getZ() - b.getZ();
        return dx * dx + dz * dz;
    }

    protected float randomPitch() {
        return 0.9f + MathHelper.nextFloat(c.getRandom(), 0f, 0.2f);
    }
}
