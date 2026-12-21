package com.blockhaven.heartbound;

import net.minecraft.block.BedBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.CropBlock;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.FenceGateBlock;
import net.minecraft.block.LadderBlock;
import net.minecraft.block.LanternBlock;
import net.minecraft.block.PillarBlock;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.DoorHinge;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.block.enums.SlabType;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.List;

/**
 * Постройки спутников по чертежам. Строят перед игроком (дверью к нему).
 * Материалы спутники «создают» сами — звёздная магия; то, что мешало, отдают игроку.
 */
public final class Builds {
    private Builds() {}

    /** Что можно попросить построить (house — домик из Tasks). */
    public static final List<String> KINDS = List.of("house", "cottage", "tower", "farm", "gazebo", "well", "garden");
    /** Мелочи, которые спутники строят сами (самостоятельность). */
    public static final List<String> DECOR = List.of("flowerbed", "lamppost", "bench");

    /** С какой привязанности можно попросить. */
    public static int min(String kind) {
        return switch (kind) {
            case "well" -> 15;
            case "farm" -> 20;
            case "garden" -> 30;
            case "house" -> Tasks.HOUSE_MIN;
            case "tower" -> 40;
            case "gazebo" -> 55;
            case "cottage" -> 65;
            default -> 0;
        };
    }

    public static CompanionTask create(String kind, CompanionEntity c, ServerPlayerEntity owner) {
        if (kind.equals("house")) return new Tasks.House(c, owner);
        Direction f = owner.getHorizontalFacing();
        int dist = switch (kind) {
            case "cottage", "farm", "garden" -> 7;
            case "tower", "gazebo" -> 6;
            default -> 5;
        };
        BlockPos center = owner.getBlockPos().offset(f, dist);
        return new Build(c, owner, kind, center, f, owner.getBlockPos().getY() - 1, false);
    }

    /** Маленькая постройка рядом со спутником (сам решил украсить место). null — негде. */
    public static CompanionTask decor(String kind, CompanionEntity c, ServerPlayerEntity owner) {
        Direction f = Direction.fromHorizontal(c.getRandom().nextInt(4));
        BlockPos center = c.getBlockPos().offset(f, 3);
        Build b = new Build(c, owner, kind, center, f, center.getY() - 1, true);
        return b.fits() ? b : null;
    }

    // =====================================================================

    record P(BlockPos pos, BlockState state, int mode) {}

    static final int SET = 0, FILL = 1, CLEAR = 2;

    /** Чертёж в своих координатах: a — вперёд (от игрока), b — вправо, dy — вверх от земли. */
    static final class Plan {
        final Direction f, back, r, l;
        final BlockPos center;
        final int y0;
        final Random random;
        final List<P> list = new ArrayList<>();

        Plan(BlockPos center, Direction f, int y0, Random random) {
            this.center = center;
            this.f = f;
            this.back = f.getOpposite();
            this.r = f.rotateYClockwise();
            this.l = r.getOpposite();
            this.y0 = y0;
            this.random = random;
        }

        BlockPos at(int a, int b, int dy) {
            return new BlockPos(center.getX(), y0 + dy, center.getZ()).offset(f, a).offset(r, b);
        }

        void set(int a, int b, int dy, BlockState s) { list.add(new P(at(a, b, dy), s, SET)); }

        void fill(int a, int b, int dy, BlockState s) { list.add(new P(at(a, b, dy), s, FILL)); }

        void clear(int ra, int rb, int h) {
            for (int dy = h; dy >= 1; dy--) for (int a = -ra; a <= ra; a++) for (int b = -rb; b <= rb; b++) {
                list.add(new P(at(a, b, dy), Blocks.AIR.getDefaultState(), CLEAR));
            }
        }

        /** Фундамент (заполнить пустоты булыжником) и пол. */
        void base(int ra, int rb, BlockState floor) {
            for (int a = -ra; a <= ra; a++) for (int b = -rb; b <= rb; b++) {
                fill(a, b, -1, Blocks.COBBLESTONE.getDefaultState());
                set(a, b, 0, floor);
            }
        }

        static BlockState stairs(Block block, Direction facing) {
            return block.getDefaultState().with(StairsBlock.FACING, facing);
        }

        static BlockState slab(Block block) {
            return block.getDefaultState().with(SlabBlock.TYPE, SlabType.BOTTOM);
        }

        void door(int a, int b, Block block) {
            BlockState d = block.getDefaultState().with(DoorBlock.FACING, f).with(DoorBlock.HINGE, DoorHinge.LEFT);
            set(a, b, 1, d.with(DoorBlock.HALF, DoubleBlockHalf.LOWER));
            set(a, b, 2, d.with(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        }

        void bed(int a, int b, int dy, Block bed) {
            BlockState s = bed.getDefaultState().with(BedBlock.FACING, f);
            set(a, b, dy, s.with(BedBlock.PART, BedPart.FOOT));
            set(a + 1, b, dy, s.with(BedBlock.PART, BedPart.HEAD));
        }

        void lampPost(int a, int b, Block fence) {
            set(a, b, 1, fence.getDefaultState());
            set(a, b, 2, fence.getDefaultState());
            set(a, b, 3, Blocks.LANTERN.getDefaultState());
        }

        BlockState flower() {
            Block[] fl = {Blocks.POPPY, Blocks.DANDELION, Blocks.CORNFLOWER, Blocks.ALLIUM, Blocks.OXEYE_DAISY,
                    Blocks.AZURE_BLUET, Blocks.PINK_TULIP, Blocks.LILY_OF_THE_VALLEY, Blocks.BLUE_ORCHID, Blocks.RED_TULIP};
            return fl[random.nextInt(fl.length)].getDefaultState();
        }
    }

    // ------------------------------------------------------------- чертежи

    static void make(String kind, Plan p) {
        switch (kind) {
            case "cottage" -> cottage(p);
            case "tower" -> tower(p);
            case "farm" -> farm(p);
            case "gazebo" -> gazebo(p);
            case "well" -> well(p);
            case "garden" -> garden(p);
            case "flowerbed" -> flowerbed(p);
            case "lamppost" -> p.lampPost(0, 0, Blocks.OAK_FENCE);
            case "bench" -> bench(p);
            default -> { }
        }
    }

    /** Уютный домик 9×7 с двускатной крышей и двумя кроватями (розовая и голубая). */
    static void cottage(Plan p) {
        p.clear(5, 5, 8);
        p.base(4, 3, Blocks.SPRUCE_PLANKS.getDefaultState());
        // стены
        List<P> windows = new ArrayList<>();
        for (int dy = 1; dy <= 3; dy++) for (int a = -4; a <= 4; a++) for (int b = -3; b <= 3; b++) {
            boolean ea = Math.abs(a) == 4, eb = Math.abs(b) == 3;
            if (!ea && !eb) continue;
            if (ea && eb) { p.set(a, b, dy, Blocks.SPRUCE_LOG.getDefaultState().with(PillarBlock.AXIS, Direction.Axis.Y)); continue; }
            if (a == -4 && b == 0 && dy <= 2) continue; // дверь
            boolean window = dy == 2 && (eb ? (a == -2 || a == 0 || a == 2) : Math.abs(b) == 2);
            if (window) { windows.add(new P(p.at(a, b, dy), Blocks.GLASS_PANE.getDefaultState(), SET)); continue; }
            p.set(a, b, dy, dy == 1 ? Blocks.STONE_BRICKS.getDefaultState() : Blocks.BIRCH_PLANKS.getDefaultState());
        }
        // фронтоны
        for (int k = 0; k <= 2; k++) for (int b = -(2 - k); b <= 2 - k; b++) {
            p.set(-4, b, 4 + k, Blocks.BIRCH_PLANKS.getDefaultState());
            p.set(4, b, 4 + k, Blocks.BIRCH_PLANKS.getDefaultState());
        }
        // крыша из ступенек: карниз на 3-м ряду, конёк на 7-м
        for (int k = 0; k <= 3; k++) for (int a = -5; a <= 5; a++) {
            p.set(a, -(4 - k), 3 + k, Plan.stairs(Blocks.DARK_OAK_STAIRS, p.r));
            p.set(a, 4 - k, 3 + k, Plan.stairs(Blocks.DARK_OAK_STAIRS, p.l));
        }
        for (int a = -5; a <= 5; a++) p.set(a, 0, 7, Blocks.DARK_OAK_PLANKS.getDefaultState());
        p.list.addAll(windows);
        p.door(-4, 0, Blocks.SPRUCE_DOOR);
        // внутри
        p.bed(2, -2, 1, Blocks.PINK_BED);
        p.bed(2, -1, 1, Blocks.LIGHT_BLUE_BED);
        p.set(3, 2, 1, Blocks.CRAFTING_TABLE.getDefaultState());
        p.set(2, 2, 1, Blocks.FURNACE.getDefaultState().with(Properties.HORIZONTAL_FACING, p.l));
        p.set(1, 2, 1, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, p.l));
        p.set(-3, 2, 1, Blocks.BOOKSHELF.getDefaultState());
        p.set(-3, -2, 1, Blocks.BARREL.getDefaultState());
        p.set(0, 0, 1, Blocks.PINK_CARPET.getDefaultState());
        p.set(1, 0, 1, Blocks.PINK_CARPET.getDefaultState());
        p.set(-1, 0, 1, Blocks.PINK_CARPET.getDefaultState());
        p.set(-3, 2, 2, Blocks.POTTED_ALLIUM.getDefaultState());
        p.set(0, 0, 6, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        p.set(-2, 0, 6, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        // снаружи: фонари у двери и клумбы под окнами
        p.set(-5, -1, 1, Blocks.LANTERN.getDefaultState());
        p.set(-5, 1, 1, Blocks.LANTERN.getDefaultState());
        for (int b : new int[]{-2, 2}) {
            p.fill(-5, b, 0, Blocks.GRASS_BLOCK.getDefaultState());
            p.set(-5, b, 1, p.flower());
        }
    }

    /** Сторожевая башня 5×5, высота 10, площадка с перилами. */
    static void tower(Plan p) {
        p.clear(3, 3, 13);
        p.base(2, 2, Blocks.STONE_BRICKS.getDefaultState());
        List<P> windows = new ArrayList<>();
        for (int dy = 1; dy <= 9; dy++) for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
            boolean ea = Math.abs(a) == 2, eb = Math.abs(b) == 2;
            if (!ea && !eb) continue;
            if (a == -2 && b == 0 && dy <= 2) continue;
            if (ea && eb) { p.set(a, b, dy, Blocks.SPRUCE_LOG.getDefaultState().with(PillarBlock.AXIS, Direction.Axis.Y)); continue; }
            if ((dy == 4 || dy == 7) && (a == 0 || b == 0) && !(a == 2 && b == 0)) {
                windows.add(new P(p.at(a, b, dy), Blocks.GLASS_PANE.getDefaultState(), SET));
                continue;
            }
            p.set(a, b, dy, (dy + a + b) % 5 == 0 ? Blocks.MOSSY_STONE_BRICKS.getDefaultState() : Blocks.STONE_BRICKS.getDefaultState());
        }
        // площадка 7×7 и перила
        for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) {
            if (a == 1 && b == 0) continue; // люк для лестницы
            p.set(a, b, 10, Blocks.SPRUCE_PLANKS.getDefaultState());
            if (Math.abs(a) == 3 || Math.abs(b) == 3) p.set(a, b, 11, Blocks.SPRUCE_FENCE.getDefaultState());
        }
        for (int a : new int[]{-3, 3}) for (int b : new int[]{-3, 3}) p.set(a, b, 12, Blocks.LANTERN.getDefaultState());
        p.list.addAll(windows);
        p.door(-2, 0, Blocks.SPRUCE_DOOR);
        for (int dy = 1; dy <= 10; dy++) p.set(1, 0, dy, Blocks.LADDER.getDefaultState().with(LadderBlock.FACING, p.back));
        p.set(0, 0, 9, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        p.set(-1, 1, 1, Blocks.BARREL.getDefaultState());
        p.set(-3, -1, 1, Blocks.TORCH.getDefaultState());
        p.set(-3, 1, 1, Blocks.TORCH.getDefaultState());
    }

    /** Огород 9×9: забор, калитка, вода посередине, пшеница, морковь, картошка, фонари. */
    static void farm(Plan p) {
        p.clear(4, 4, 3);
        for (int a = -4; a <= 4; a++) for (int b = -4; b <= 4; b++) {
            p.fill(a, b, -1, Blocks.DIRT.getDefaultState());
            boolean edge = Math.abs(a) == 4 || Math.abs(b) == 4;
            if (edge) {
                p.set(a, b, 0, Blocks.GRASS_BLOCK.getDefaultState());
                if (a == -4 && b == 0) {
                    p.set(a, b, 1, Blocks.OAK_FENCE_GATE.getDefaultState().with(FenceGateBlock.FACING, p.f));
                } else {
                    p.set(a, b, 1, Blocks.OAK_FENCE.getDefaultState());
                }
                continue;
            }
            if (a == 0 && b == 0) {
                p.set(a, b, -1, Blocks.DIRT.getDefaultState());
                p.set(a, b, 0, Blocks.WATER.getDefaultState());
                p.set(a, b, 1, Blocks.LILY_PAD.getDefaultState());
                continue;
            }
            p.set(a, b, 0, Blocks.FARMLAND.getDefaultState().with(Properties.MOISTURE, 7));
            Block crop = b < 0 ? Blocks.WHEAT : a < 0 ? Blocks.CARROTS : Blocks.POTATOES;
            p.set(a, b, 1, crop.getDefaultState().with(CropBlock.AGE, p.random.nextInt(4)));
        }
        for (int a : new int[]{-4, 4}) for (int b : new int[]{-4, 4}) p.set(a, b, 2, Blocks.LANTERN.getDefaultState());
        p.fill(-5, 1, 0, Blocks.GRASS_BLOCK.getDefaultState());
        p.set(-5, 1, 1, Blocks.COMPOSTER.getDefaultState());
        p.set(-5, -1, 1, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, p.back));
    }

    /** Беседка из вишнёвого дерева: скамейки, фонарик, цветы вокруг. Для свиданий. */
    static void gazebo(Plan p) {
        p.clear(4, 4, 6);
        for (int a = -4; a <= 4; a++) for (int b = -4; b <= 4; b++) {
            p.fill(a, b, -1, Blocks.DIRT.getDefaultState());
            int m = Math.max(Math.abs(a), Math.abs(b));
            if (m <= 2) p.set(a, b, 0, Blocks.CHERRY_PLANKS.getDefaultState());
            else if (a < -2 && b == 0) p.set(a, b, 0, Blocks.DIRT_PATH.getDefaultState());
            else {
                p.set(a, b, 0, Blocks.GRASS_BLOCK.getDefaultState());
                if (m == 3 && p.random.nextInt(3) > 0) p.set(a, b, 1, p.flower());
                else if (m == 4 && p.random.nextInt(2) == 0) p.set(a, b, 1, Blocks.PINK_PETALS.getDefaultState()
                        .with(Properties.FLOWER_AMOUNT, 1 + p.random.nextInt(4)).with(Properties.HORIZONTAL_FACING, p.f));
            }
        }
        for (int a : new int[]{-2, 2}) for (int b : new int[]{-2, 2}) for (int dy = 1; dy <= 3; dy++) {
            p.set(a, b, dy, Blocks.CHERRY_FENCE.getDefaultState());
        }
        // крыша
        for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) {
            int m = Math.max(Math.abs(a), Math.abs(b));
            if (m == 3) {
                Direction in = Math.abs(a) == 3 && Math.abs(b) != 3 ? (a < 0 ? p.f : p.back)
                        : Math.abs(b) == 3 && Math.abs(a) != 3 ? (b < 0 ? p.r : p.l) : null;
                p.set(a, b, 4, in == null ? Plan.slab(Blocks.CHERRY_SLAB) : Plan.stairs(Blocks.CHERRY_STAIRS, in));
            } else {
                p.set(a, b, 4, Blocks.CHERRY_PLANKS.getDefaultState());
            }
            if (m <= 1) p.set(a, b, 5, Plan.slab(Blocks.CHERRY_SLAB));
        }
        p.set(0, 0, 5, Blocks.CHERRY_PLANKS.getDefaultState());
        p.set(0, 0, 6, Blocks.LANTERN.getDefaultState());
        p.set(0, 0, 3, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        // скамейки друг напротив друга
        for (int a = -1; a <= 1; a++) {
            p.set(a, -2, 1, Plan.stairs(Blocks.CHERRY_STAIRS, p.l));
            p.set(a, 2, 1, Plan.stairs(Blocks.CHERRY_STAIRS, p.r));
        }
        p.set(2, 0, 1, Blocks.POTTED_PINK_TULIP.getDefaultState());
    }

    /** Колодец с крышей. */
    static void well(Plan p) {
        p.clear(2, 2, 5);
        for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
            boolean in = Math.abs(a) <= 1 && Math.abs(b) <= 1;
            if (in) {
                p.set(a, b, -3, Blocks.STONE_BRICKS.getDefaultState());
                p.set(a, b, -2, Blocks.WATER.getDefaultState());
                p.set(a, b, -1, Blocks.WATER.getDefaultState());
                p.set(a, b, 0, Blocks.WATER.getDefaultState());
            } else {
                p.fill(a, b, -1, Blocks.COBBLESTONE.getDefaultState());
                p.set(a, b, 0, Blocks.COBBLESTONE.getDefaultState());
                p.set(a, b, 1, Blocks.COBBLESTONE_WALL.getDefaultState());
            }
        }
        for (int a : new int[]{-2, 2}) for (int b : new int[]{-2, 2}) {
            p.set(a, b, 2, Blocks.OAK_FENCE.getDefaultState());
            p.set(a, b, 3, Blocks.OAK_FENCE.getDefaultState());
        }
        for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) p.set(a, b, 4, Plan.slab(Blocks.SPRUCE_SLAB));
        p.set(0, 0, 4, Blocks.SPRUCE_PLANKS.getDefaultState());
        p.set(0, 0, 3, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
    }

    /** Сад 9×9: дорожки крестом, цветы, фонари, скамейка, деревце в центре. */
    static void garden(Plan p) {
        p.clear(4, 4, 4);
        for (int a = -4; a <= 4; a++) for (int b = -4; b <= 4; b++) {
            p.fill(a, b, -1, Blocks.DIRT.getDefaultState());
            boolean path = a == 0 || b == 0;
            p.set(a, b, 0, path ? Blocks.DIRT_PATH.getDefaultState() : Blocks.GRASS_BLOCK.getDefaultState());
            if (!path && !(Math.abs(a) == 4 && Math.abs(b) == 4)) {
                if (p.random.nextInt(5) > 0) p.set(a, b, 1, p.flower());
            }
        }
        p.set(0, 0, 0, Blocks.MOSS_BLOCK.getDefaultState());
        p.set(0, 0, 1, Blocks.FLOWERING_AZALEA.getDefaultState());
        for (int a : new int[]{-4, 4}) for (int b : new int[]{-4, 4}) p.lampPost(a, b, Blocks.DARK_OAK_FENCE);
        p.set(4, -1, 1, Plan.stairs(Blocks.SPRUCE_STAIRS, p.f));
        p.set(4, 1, 1, Plan.stairs(Blocks.SPRUCE_STAIRS, p.f));
        p.set(4, 0, 1, Blocks.SPRUCE_PLANKS.getDefaultState());
        p.set(4, 0, 2, Blocks.POTTED_BLUE_ORCHID.getDefaultState());
    }

    static void flowerbed(Plan p) {
        for (int b = -1; b <= 1; b++) {
            p.set(0, b, 0, Blocks.GRASS_BLOCK.getDefaultState());
            p.set(0, b, 1, p.flower());
        }
        p.set(-1, -2, 1, Plan.slab(Blocks.SPRUCE_SLAB));
        p.set(-1, 2, 1, Plan.slab(Blocks.SPRUCE_SLAB));
    }

    static void bench(Plan p) {
        p.set(0, -1, 1, Plan.stairs(Blocks.OAK_STAIRS, p.f));
        p.set(0, 0, 1, Plan.stairs(Blocks.OAK_STAIRS, p.f));
        p.set(0, 1, 1, Plan.stairs(Blocks.OAK_STAIRS, p.f));
        p.set(0, -2, 1, Blocks.OAK_LEAVES.getDefaultState().with(Properties.PERSISTENT, true));
        p.set(0, 2, 1, Blocks.OAK_LEAVES.getDefaultState().with(Properties.PERSISTENT, true));
        p.set(1, 2, 1, Blocks.LANTERN.getDefaultState());
    }

    // =====================================================================

    /** Стройка по чертежу. decor — ничего не ломать (только в пустых местах). */
    public static class Build extends CompanionTask {
        private final Plan plan;
        private final BlockPos standPos;
        private final boolean decor;
        private int index;
        private int cooldown;

        Build(CompanionEntity c, ServerPlayerEntity owner, String kind, BlockPos center, Direction f, int y0, boolean decor) {
            super(c, owner, kind.equals("house") ? "house" : "build_" + kind);
            this.decor = decor;
            this.plan = new Plan(center, f, y0, c.getRandom());
            make(kind, plan);
            int back = switch (kind) {
                case "cottage", "farm", "garden" -> 5;
                case "tower", "gazebo" -> 4;
                case "well" -> 3;
                default -> 2;
            };
            this.standPos = center.offset(f, -back - (decor ? 0 : 1));
        }

        /** Для мелочей: всё ставится в пустоту на твёрдую землю. */
        boolean fits() {
            for (P p : plan.list) {
                BlockState cur = world.getBlockState(p.pos());
                if (p.pos().getY() == plan.y0) {
                    if (!cur.isSideSolidFullSquare(world, p.pos(), Direction.UP) && !cur.isReplaceable()) return false;
                } else if (!(cur.isAir() || cur.isReplaceable()) || !cur.getFluidState().isEmpty()) {
                    return false;
                }
            }
            for (P p : plan.list) {
                if (p.pos().getY() == plan.y0 + 1) {
                    BlockPos below = p.pos().down();
                    if (!world.getBlockState(below).isSideSolidFullSquare(world, below, Direction.UP)) return false;
                }
            }
            return true;
        }

        public int size() { return plan.list.size(); }

        @Override
        protected ItemStack tool() { return new ItemStack(Items.OAK_PLANKS); }

        @Override
        protected boolean work() {
            if (index >= plan.list.size()) return true;
            if (ticks < 5) return false;
            if (c.squaredDistanceTo(standPos.getX() + 0.5, standPos.getY(), standPos.getZ() + 0.5) > 4 * 4 && ticks < 120) {
                walkTo(standPos, 1.5);
                return false;
            }
            if (cooldown-- > 0) return false;
            int budget = 6;
            while (budget-- > 0 && index < plan.list.size()) {
                P pl = plan.list.get(index++);
                BlockPos p = pl.pos();
                BlockState cur = world.getBlockState(p);
                if (cur.getHardness(world, p) < 0 || world.getBlockEntity(p) != null) continue;
                if (decor && !(cur.isAir() || cur.isReplaceable()) && p.getY() > plan.y0) continue;
                if (pl.mode() == FILL) {
                    if (cur.isAir() || cur.isReplaceable() || !cur.getFluidState().isEmpty()) {
                        place(p, pl.state(), false);
                        return false;
                    }
                    continue;
                }
                if (pl.mode() == CLEAR) {
                    if (cur.isAir()) continue;
                    if (cur.getFluidState().isEmpty() && !cur.isReplaceable()) {
                        for (ItemStack d : Block.getDroppedStacks(cur, world, p, null)) addToBag(d);
                    }
                    world.setBlockState(p, Blocks.AIR.getDefaultState(), 3);
                    continue;
                }
                if (cur.equals(pl.state())) continue;
                lookAtBlock(p);
                c.swingHand(net.minecraft.util.Hand.MAIN_HAND);
                Block b = pl.state().getBlock();
                boolean special = b instanceof BedBlock || b instanceof DoorBlock || b == Blocks.WATER || b == Blocks.FARMLAND;
                if (special) world.setBlockState(p, pl.state(), 2 | 16);
                else place(p, pl.state(), index % 2 == 0);
                if (index % 3 == 0) sparkle(p);
                cooldown = 1;
                return false;
            }
            return false;
        }
    }
}
