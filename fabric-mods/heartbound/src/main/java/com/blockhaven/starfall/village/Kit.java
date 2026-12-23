package com.blockhaven.starfall.village;

import com.blockhaven.starfall.ModContent;
import net.minecraft.block.*;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.List;

/** Общие инструменты постройки: блоки относительно центра, «локальные» координаты домов, крыши, фонари, сундуки. */
public abstract class Kit {
    protected final ServerWorld w;
    protected final BlockPos c;
    protected final int y;
    protected final Random rnd;
    /** Что сделать после постройки (появление жителей и животных). */
    protected final List<Runnable> people = new ArrayList<>();
    /** Занятые участки (для расстановки домов без наложений), от −S до S. */
    private static final int S = 110;
    private final boolean[][] used = new boolean[2 * S + 1][2 * S + 1];

    protected Kit(ServerWorld w, BlockPos c, int y, long seed) {
        this.w = w;
        this.c = c;
        this.y = y;
        this.rnd = Random.create(c.asLong() ^ seed);
    }

    /** Занять прямоугольник; false — если там уже что-то стоит или он за краем. */
    protected boolean reserve(int x0, int z0, int x1, int z1) {
        if (!free(x0, z0, x1, z1)) return false;
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++)
            for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) used[x + S][z + S] = true;
        return true;
    }

    protected boolean free(int x0, int z0, int x1, int z1) {
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++)
            for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) {
                if (Math.abs(x) > S || Math.abs(z) > S || used[x + S][z + S]) return false;
            }
        return true;
    }

    protected boolean isUsed(int x, int z) {
        return Math.abs(x) > S || Math.abs(z) > S || used[x + S][z + S];
    }

    protected BlockPos at(int dx, int dy, int dz) {
        return c.add(dx, dy, dz);
    }
    protected void set(int dx, int dy, int dz, BlockState s) {
        BlockPos p = at(dx, dy, dz);
        w.setBlockState(p, s, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
        Block b = s.getBlock();
        if (b instanceof FenceBlock || b instanceof PaneBlock || b instanceof WallBlock) joins.add(p.asLong());
    }

    /** Заборы, стёкла и стены, которые надо соединить с соседями, когда всё построено. */
    private final it.unimi.dsi.fastutil.longs.LongArrayList joins = new it.unimi.dsi.fastutil.longs.LongArrayList();

    /** Соединить заборы, перила и стёкла: при быстрой постройке они стоят отдельными столбиками. */
    protected void joinFences() {
        for (int i = 0; i < joins.size(); i++) {
            BlockPos p = BlockPos.fromLong(joins.getLong(i));
            BlockState st = w.getBlockState(p);
            Block b = st.getBlock();
            if (!(b instanceof FenceBlock || b instanceof PaneBlock || b instanceof WallBlock)) continue;
            BlockState ns = st;
            for (Direction d : Direction.values()) {
                if (d == Direction.DOWN) continue;
                ns = ns.getStateForNeighborUpdate(d, w.getBlockState(p.offset(d)), w, p, p.offset(d));
            }
            if (ns != st) w.setBlockState(p, ns, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
        }
        joins.clear();
    }

    /** Занять полосу (дорожку к воротам) даже поверх занятого: дома на неё не встанут. */
    protected void claim(int x0, int z0, int x1, int z1) {
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++)
            for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++)
                if (Math.abs(x) <= S && Math.abs(z) <= S) used[x + S][z + S] = true;
    }
    protected void set(int dx, int dy, int dz, Block b) {
        set(dx, dy, dz, b.getDefaultState());
    }
    protected void setUpdate(int dx, int dy, int dz, BlockState s) {
        w.setBlockState(at(dx, dy, dz), s, Block.NOTIFY_ALL);
    }
    protected BlockState get(int dx, int dy, int dz) {
        return w.getBlockState(at(dx, dy, dz));
    }
    protected static double dist(int dx, int dz) {
        return Math.sqrt(dx * dx + dz * dz);
    }
    protected void lamp(int dx, int dz, boolean soul) {
        set(dx, 0, dz, Blocks.POLISHED_DEEPSLATE_WALL);
        set(dx, 1, dz, Blocks.POLISHED_DEEPSLATE_WALL);
        set(dx, 2, dz, Blocks.POLISHED_DEEPSLATE_WALL);
        set(dx, 3, dz, (soul ? Blocks.SOUL_LANTERN : Blocks.LANTERN).getDefaultState());
    }
    protected void pathAt(int x, int z) {
        BlockState s = get(x, -1, z);
        if (s.isOf(Blocks.GRASS_BLOCK) || s.isOf(Blocks.DIRT)) {
            set(x, -1, z, Blocks.DIRT_PATH);
            if (get(x, 0, z).isReplaceable()) set(x, 0, z, Blocks.AIR);
        }
    }
    protected Direction doorTowardsCenter(int hx, int hz) {
        if (Math.abs(hx) >= Math.abs(hz)) return hx > 0 ? Direction.WEST : Direction.EAST;
        return hz > 0 ? Direction.NORTH : Direction.SOUTH;
    }
    /** Перевод «локальных» координат дома (x — вправо от двери, z — вглубь) в мировые. */
    protected record Frame(int hx, int hz, Direction front) {
        Direction side() { return front.rotateYClockwise(); }
        Direction back() { return front.getOpposite(); }
        int x(int lx, int lz) { return hx + side().getOffsetX() * lx + back().getOffsetX() * lz; }
        int z(int lx, int lz) { return hz + side().getOffsetZ() * lx + back().getOffsetZ() * lz; }
    }
    protected void lset(Frame f, int lx, int yy, int lz, BlockState s) {
        set(f.x(lx, lz), yy, f.z(lx, lz), s);
    }
    protected void lset(Frame f, int lx, int yy, int lz, Block b) {
        lset(f, lx, yy, lz, b.getDefaultState());
    }
    protected void bedLocal(Frame f, int lx, int yy, int lz, Block bed) {
        BlockState s = bed.getDefaultState().with(BedBlock.FACING, f.back());
        lset(f, lx, yy, lz, s.with(BedBlock.PART, BedPart.HEAD));
        lset(f, lx, yy, lz - 1, s.with(BedBlock.PART, BedPart.FOOT));
    }
    protected static BlockState pot(int i) {
        return switch (i) {
            case 0 -> Blocks.POTTED_ALLIUM.getDefaultState();
            case 1 -> Blocks.POTTED_CORNFLOWER.getDefaultState();
            case 2 -> Blocks.POTTED_AZURE_BLUET.getDefaultState();
            default -> Blocks.POTTED_LILY_OF_THE_VALLEY.getDefaultState();
        };
    }
    /** Материалы, которые меняет Астерия: дорожки, фундамент, нижний ряд стен, угловые столбы. */
    protected Block pathBlock() { return Blocks.DIRT_PATH; }
    protected Block foundation() { return Blocks.STONE_BRICKS; }
    protected Block baseCourse() { return Blocks.COBBLESTONE; }
    protected Block cornerPost() { return Blocks.STRIPPED_SPRUCE_LOG; }

    protected void lampAt(int dx, int dz) {
        set(dx, -1, dz, pathBlock());
        set(dx, 0, dz, Blocks.SPRUCE_FENCE);
        set(dx, 1, dz, Blocks.SPRUCE_FENCE);
        set(dx, 2, dz, Blocks.LANTERN);
    }
    /** Крыша-пирамида: ступеньки по краям, блоки внутри, наверху — звёздный фонарь. */
    protected void roof(int hx, int hz, int half, int from, Block b) {
        Block stairs = stairsFor(b);
        for (int k = 0; k <= half; k++) {
            int r = half - k;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    boolean edge = Math.abs(dx) == r || Math.abs(dz) == r;
                    if (r == 0) { set(hx, from + k, hz, Blocks.SEA_LANTERN); continue; }
                    if (edge && stairs != null) {
                        Direction f = Math.abs(dx) == r ? (dx > 0 ? Direction.WEST : Direction.EAST) : (dz > 0 ? Direction.NORTH : Direction.SOUTH);
                        set(hx + dx, from + k, hz + dz, stairs.getDefaultState().with(StairsBlock.FACING, f).with(StairsBlock.HALF, BlockHalf.BOTTOM));
                    } else set(hx + dx, from + k, hz + dz, b);
                }
            }
        }
        set(hx, from + half + 1, hz, Blocks.END_ROD);
    }
    protected static Block stairsFor(Block b) {
        if (b == Blocks.PURPUR_BLOCK) return Blocks.PURPUR_STAIRS;
        if (b == Blocks.DEEPSLATE_TILES) return Blocks.DEEPSLATE_TILE_STAIRS;
        if (b == Blocks.DARK_PRISMARINE) return Blocks.DARK_PRISMARINE_STAIRS;
        if (b == Blocks.CALCITE) return Blocks.POLISHED_DIORITE_STAIRS;
        if (b == Blocks.GREEN_TERRACOTTA) return Blocks.MOSSY_COBBLESTONE_STAIRS;
        if (b == Blocks.ORANGE_TERRACOTTA) return Blocks.CUT_COPPER_STAIRS;
        return null;
    }
    protected void bed(int dx, int dz, Direction headDir, Block bed) {
        BlockState s = bed.getDefaultState().with(BedBlock.FACING, headDir);
        set(dx, 0, dz, s.with(BedBlock.PART, BedPart.HEAD));
        set(dx - headDir.getOffsetX(), 0, dz - headDir.getOffsetZ(), s.with(BedBlock.PART, BedPart.FOOT));
    }
    protected static ItemStack s(net.minecraft.item.ItemConvertible i, int n) {
        return new ItemStack(i, n);
    }
    protected void fill(BlockPos pos, List<ItemStack> items) {
        if (!(w.getBlockEntity(pos) instanceof Inventory inv)) return;
        int n = inv.size();
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < n; i++) slots.add(i);
        for (int i = n - 1; i > 0; i--) {
            int j = rnd.nextInt(i + 1);
            Integer t = slots.get(i);
            slots.set(i, slots.get(j));
            slots.set(j, t);
        }
        for (int i = 0; i < items.size() && i < n; i++) inv.setStack(slots.get(i), items.get(i).copy());
    }
    /** Парящий кристалл. */
    protected void crystal(int dx, int dz, int up) {
        set(dx, up, dz, Blocks.AMETHYST_BLOCK);
        set(dx, up + 1, dz, Blocks.AMETHYST_BLOCK);
        set(dx, up - 1, dz, Blocks.AMETHYST_BLOCK);
        for (Direction d : Direction.Type.HORIZONTAL) {
            set(dx + d.getOffsetX(), up, dz + d.getOffsetZ(), Blocks.AMETHYST_CLUSTER.getDefaultState().with(AmethystClusterBlock.FACING, d));
        }
        set(dx, up + 2, dz, Blocks.END_ROD);
        set(dx, up - 2, dz, Blocks.AMETHYST_CLUSTER.getDefaultState().with(AmethystClusterBlock.FACING, Direction.DOWN));
    }
    /** Вишня или азалия (листья не опадают). Возвращает false, если места нет. */
    protected boolean cherry(int x, int z, int h, boolean force) {
        if (!force) {
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                if (!get(x + dx, -1, z + dz).isOf(Blocks.GRASS_BLOCK)) return false;
                for (int yy = 0; yy <= h + 2; yy++) {
                    BlockState s = get(x + dx, yy, z + dz);
                    if (!(s.isAir() || s.isReplaceable())) return false;
                }
            }
        }
        boolean isCherry = force || rnd.nextInt(3) > 0;
        Block log = isCherry ? Blocks.CHERRY_LOG : Blocks.OAK_LOG;
        for (int yy = 0; yy < h; yy++) set(x, yy, z, log);
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) for (int dy = -1; dy <= 2; dy++) {
            double d = Math.sqrt(dx * dx + dz * dz + dy * dy * 2.2);
            if (d > 2.9 || (d > 2.4 && rnd.nextInt(3) == 0)) continue;
            if (!get(x + dx, h + dy, z + dz).isAir()) continue;
            Block leaf = isCherry ? Blocks.CHERRY_LEAVES : (rnd.nextInt(3) == 0 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES);
            set(x + dx, h + dy, z + dz, leaf.getDefaultState().with(LeavesBlock.PERSISTENT, true));
        }
        if (isCherry) {
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                if (rnd.nextInt(3) == 0 && get(x + dx, -1, z + dz).isOf(Blocks.GRASS_BLOCK) && get(x + dx, 0, z + dz).isAir()) {
                    set(x + dx, 0, z + dz, Blocks.PINK_PETALS.getDefaultState().with(FlowerbedBlock.FLOWER_AMOUNT, 1 + rnd.nextInt(4)));
                }
            }
        }
        return true;
    }
}
