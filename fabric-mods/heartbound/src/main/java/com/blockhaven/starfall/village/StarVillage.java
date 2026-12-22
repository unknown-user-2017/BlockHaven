package com.blockhaven.starfall.village;

import com.blockhaven.starfall.ModContent;
import net.minecraft.block.*;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;

import java.util.ArrayList;
import java.util.List;

/**
 * Звёздная деревня: площадь-звезда с фонтаном, домики жителей, обсерватория, кладовая с сундуками,
 * огороды, фонари, парящие кристаллы и винтовая лестница из звёзд к летающему острову.
 */
public final class StarVillage {
    public static final int R = 30;
    private final ServerWorld w;
    private final BlockPos c;
    private final int y;
    private final Random rnd;
    private final List<Runnable> people = new ArrayList<>();

    private StarVillage(ServerWorld w, BlockPos c, int y) {
        this.w = w;
        this.c = c;
        this.y = y;
        this.rnd = Random.create(c.asLong() ^ 0x5747L);
    }

    /** Построить вокруг точки (x,z). Возвращает центр площади (уровень пола). */
    public static BlockPos build(ServerWorld w, BlockPos around) {
        int base = groundLevel(w, around);
        BlockPos center = new BlockPos(around.getX(), base, around.getZ());
        StarVillage v = new StarVillage(w, center, base);
        v.terrain();
        v.plaza();
        v.paths();
        v.observatory(0, -21);
        v.house(16, -15, Folk.HERBALIST, Blocks.MOSS_BLOCK, Blocks.GREEN_TERRACOTTA);
        v.house(20, 7, Folk.SMITH, Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_TILES);
        v.house(12, 19, Folk.BAKER, Blocks.SMOOTH_SANDSTONE, Blocks.ORANGE_TERRACOTTA);
        v.house(-12, 19, Folk.STORYTELLER, Blocks.CALCITE, Blocks.PURPUR_BLOCK);
        v.house(-20, 7, Folk.FISHER, Blocks.PRISMARINE_BRICKS, Blocks.DARK_PRISMARINE);
        v.storehouse(-17, -15);
        v.garden(11, -7, 11, Blocks.WHEAT);
        v.garden(-23, -7, 12, Blocks.CARROTS);
        v.garden(24, -7, 5, Blocks.POTATOES);
        v.spiral(5, 12);
        v.crystal(-11, -9, 13);
        v.crystal(9, -27, 16);
        v.crystal(-26, -2, 11);
        v.crystal(25, 18, 14);
        v.flowers();
        v.people.forEach(Runnable::run);
        return center;
    }

    /** Средняя высота земли (без деревьев и воды), не ниже уровня моря. */
    static int groundLevel(ServerWorld w, BlockPos c) {
        List<Integer> hs = new ArrayList<>();
        for (int dx = -R; dx <= R; dx += 6) {
            for (int dz = -R; dz <= R; dz += 6) {
                BlockPos col = c.add(dx, 0, dz);
                w.getChunk(col);
                hs.add(w.getTopPosition(Heightmap.Type.OCEAN_FLOOR, col).getY());
            }
        }
        hs.sort(Integer::compare);
        int med = hs.get(hs.size() / 2);
        return Math.max(med, w.getSeaLevel() + 1);
    }

    // ------------------------------------------------------------------ помощники

    private BlockPos at(int dx, int dy, int dz) {
        return c.add(dx, dy, dz);
    }

    private void set(int dx, int dy, int dz, BlockState s) {
        w.setBlockState(at(dx, dy, dz), s, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
    }

    private void set(int dx, int dy, int dz, Block b) {
        set(dx, dy, dz, b.getDefaultState());
    }

    private void setUpdate(int dx, int dy, int dz, BlockState s) {
        w.setBlockState(at(dx, dy, dz), s, Block.NOTIFY_ALL);
    }

    private BlockState get(int dx, int dy, int dz) {
        return w.getBlockState(at(dx, dy, dz));
    }

    private static double dist(int dx, int dz) {
        return Math.sqrt(dx * dx + dz * dz);
    }

    // ------------------------------------------------------------------ рельеф

    private void terrain() {
        int edge = 6;
        for (int dx = -R - edge; dx <= R + edge; dx++) {
            for (int dz = -R - edge; dz <= R + edge; dz++) {
                double d = dist(dx, dz);
                if (d > R + edge) continue;
                BlockPos col = at(dx, 0, dz);
                int natural = w.getTopPosition(Heightmap.Type.OCEAN_FLOOR, col).getY();
                int target = y;
                if (d > R) {
                    double t = (d - R) / edge;
                    target = (int) Math.round(MathHelper.lerp(t * t * (3 - 2 * t), y, natural));
                }
                // убрать всё выше пола (деревья, холмы, воду)
                int top = Math.max(natural, target) + 24;
                for (int yy = target; yy <= top; yy++) set(dx, yy - y, dz, Blocks.AIR);
                // засыпать ниже пола
                set(dx, target - 1 - y, dz, Blocks.GRASS_BLOCK);
                for (int yy = target - 2; yy >= target - 4; yy--) set(dx, yy - y, dz, Blocks.DIRT);
                for (int yy = target - 5; yy >= target - 24; yy--) {
                    BlockState s = get(dx, yy - y, dz);
                    if (!(s.isAir() || s.isReplaceable() || s.isIn(BlockTags.LEAVES) || !s.getFluidState().isEmpty() || s.isIn(BlockTags.LOGS))) break;
                    set(dx, yy - y, dz, Blocks.STONE);
                }
            }
        }
    }

    // ------------------------------------------------------------------ площадь

    private static boolean inStar(double x, double z, double outer, double inner) {
        double ang = Math.atan2(z, x) + Math.PI / 2;
        double r = Math.sqrt(x * x + z * z);
        double seg = Math.PI / 5;
        double a = ((ang % (2 * seg)) + 2 * seg) % (2 * seg);
        double t = Math.abs(a - seg) / seg; // 0 — у острия, 1 — во впадине
        double lim = inner + (outer - inner) * t;
        return r <= lim;
    }

    private void plaza() {
        for (int dx = -8; dx <= 8; dx++) {
            for (int dz = -8; dz <= 8; dz++) {
                double d = dist(dx, dz);
                if (d > 8.4) continue;
                Block b;
                if (d > 7.5) b = Blocks.PURPUR_BLOCK;
                else if (inStar(dx, dz, 7.2, 2.9)) b = Blocks.SMOOTH_QUARTZ;
                else b = (dx * 7 + dz * 13) % 11 == 0 ? Blocks.SEA_LANTERN : Blocks.LAPIS_BLOCK;
                set(dx, -1, dz, b);
            }
        }
        // фонтан: кольцо воды вокруг колонны
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                double d = dist(dx, dz);
                if (d >= 1.5 && d < 2.6) {
                    set(dx, -2, dz, Blocks.CALCITE);
                    setUpdate(dx, -1, dz, Blocks.WATER.getDefaultState());
                }
            }
        }
        set(0, -1, 0, Blocks.SEA_LANTERN);
        set(0, 0, 0, Blocks.CHISELED_QUARTZ_BLOCK);
        set(0, 1, 0, Blocks.QUARTZ_PILLAR);
        set(0, 2, 0, Blocks.AMETHYST_BLOCK);
        set(0, 3, 0, Blocks.END_ROD);
        for (Direction d : Direction.Type.HORIZONTAL) {
            set(d.getOffsetX(), 2, d.getOffsetZ(), Blocks.AMETHYST_CLUSTER.getDefaultState().with(AmethystClusterBlock.FACING, d));
        }
        // скамейки по краю площади
        int[][] benches = {{5, 5}, {-5, 5}, {5, -5}, {-5, -5}};
        for (int[] b : benches) {
            Direction face = Math.abs(b[0]) > 0 ? (b[0] > 0 ? Direction.WEST : Direction.EAST) : Direction.NORTH;
            set(b[0], 0, b[1], Blocks.SPRUCE_STAIRS.getDefaultState().with(StairsBlock.FACING, face.getOpposite()));
        }
        // фонари вокруг площади
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4 + Math.PI / 8;
            lamp((int) Math.round(Math.cos(a) * 9.5), (int) Math.round(Math.sin(a) * 9.5), i % 2 == 0);
        }
    }

    private void lamp(int dx, int dz, boolean soul) {
        set(dx, 0, dz, Blocks.POLISHED_DEEPSLATE_WALL);
        set(dx, 1, dz, Blocks.POLISHED_DEEPSLATE_WALL);
        set(dx, 2, dz, (soul ? Blocks.SOUL_LANTERN : Blocks.LANTERN).getDefaultState());
    }

    // ------------------------------------------------------------------ дорожки

    private void paths() {
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] d : dirs) {
            int len = d[1] == -1 ? 17 : R - 1;
            for (int i = 9; i <= len; i++) {
                for (int s = -1; s <= 1; s++) {
                    int x = d[0] * i + (d[0] == 0 ? s : 0), z = d[1] * i + (d[1] == 0 ? s : 0);
                    set(x, -1, z, s == 0 && i % 5 == 0 ? Blocks.SEA_LANTERN : Blocks.DIRT_PATH);
                }
                if (i % 7 == 0 && i < len - 1) {
                    int sx = d[0] == 0 ? 2 : 0, sz = d[1] == 0 ? 2 : 0;
                    lamp(d[0] * i + sx, d[1] * i + sz, i % 14 == 0);
                }
            }
        }
    }

    // ------------------------------------------------------------------ дома

    private Direction doorTowardsCenter(int hx, int hz) {
        if (Math.abs(hx) >= Math.abs(hz)) return hx > 0 ? Direction.WEST : Direction.EAST;
        return hz > 0 ? Direction.NORTH : Direction.SOUTH;
    }

    /** Дом 7×7 со стенами, окнами, крышей-пирамидой, кроватью, сундуком и жителем. */
    private void house(int hx, int hz, Folk folk, Block wall, Block roof) {
        Direction door = doorTowardsCenter(hx, hz);
        int h = 4;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                set(hx + dx, -1, hz + dz, Blocks.SPRUCE_PLANKS);
                boolean edge = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                boolean corner = Math.abs(dx) == 3 && Math.abs(dz) == 3;
                for (int yy = 0; yy < h; yy++) {
                    if (corner) set(hx + dx, yy, hz + dz, Blocks.STRIPPED_BIRCH_LOG);
                    else if (edge) {
                        boolean window = (yy == 1 || yy == 2) && (Math.abs(dx) == 1 || Math.abs(dz) == 1 || dx == 0 || dz == 0)
                                && !(Math.abs(dx) == 3 && Math.abs(dz) == 3);
                        boolean mid = (Math.abs(dx) == 3 && Math.abs(dz) <= 1) || (Math.abs(dz) == 3 && Math.abs(dx) <= 1);
                        set(hx + dx, yy, hz + dz, window && mid ? Blocks.LIGHT_BLUE_STAINED_GLASS.getDefaultState() : wall.getDefaultState());
                    } else set(hx + dx, yy, hz + dz, Blocks.AIR);
                }
                set(hx + dx, h, hz + dz, Blocks.SPRUCE_PLANKS); // потолок
            }
        }
        roof(hx, hz, 4, h + 1, roof);
        // дверь
        int ddx = door.getOffsetX() * 3, ddz = door.getOffsetZ() * 3;
        BlockState d = Blocks.SPRUCE_DOOR.getDefaultState().with(DoorBlock.FACING, door.getOpposite());
        set(hx + ddx, 0, hz + ddz, d.with(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        set(hx + ddx, 1, hz + ddz, d.with(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        set(hx + ddx + door.getOffsetX(), -1, hz + ddz + door.getOffsetZ(), Blocks.DIRT_PATH);
        set(hx + ddx + door.getOffsetX(), 0, hz + ddz + door.getOffsetZ(), Blocks.AIR);
        set(hx + ddx + door.getOffsetX(), 1, hz + ddz + door.getOffsetZ(), Blocks.AIR);
        Direction side = door.rotateYClockwise();
        lampAt(hx + ddx + door.getOffsetX() + side.getOffsetX() * 2, hz + ddz + door.getOffsetZ() + side.getOffsetZ() * 2);
        // внутри: кровать у дальней стены, сундук, рабочий блок, свет, ковёр
        Direction back = door.getOpposite();
        int bx = hx + back.getOffsetX() * 2 + side.getOffsetX() * 2, bz = hz + back.getOffsetZ() * 2 + side.getOffsetZ() * 2;
        bed(bx, bz, back, Blocks.LIGHT_BLUE_BED);
        int chx = hx + back.getOffsetX() * 2 - side.getOffsetX() * 2, chz = hz + back.getOffsetZ() * 2 - side.getOffsetZ() * 2;
        set(chx, 0, chz, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, door));
        fill(at(chx, 0, chz), houseLoot(folk));
        int jx = hx - side.getOffsetX() * 2, jz = hz - side.getOffsetZ() * 2;
        set(jx, 0, jz, jobBlock(folk));
        set(hx, h - 1, hz, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) set(hx + dx, 0, hz + dz, Blocks.PURPLE_CARPET);
        BlockPos home = at(hx, 0, hz);
        people.add(() -> StarFolkEntity.spawn(w, folk, home, home));
    }

    private void lampAt(int dx, int dz) {
        set(dx, -1, dz, Blocks.DIRT_PATH);
        set(dx, 0, dz, Blocks.SPRUCE_FENCE);
        set(dx, 1, dz, Blocks.SPRUCE_FENCE);
        set(dx, 2, dz, Blocks.LANTERN);
    }

    private BlockState jobBlock(Folk f) {
        return switch (f) {
            case HERBALIST -> Blocks.BREWING_STAND.getDefaultState();
            case SMITH -> Blocks.ANVIL.getDefaultState();
            case BAKER -> Blocks.SMOKER.getDefaultState();
            case STORYTELLER -> Blocks.LECTERN.getDefaultState();
            case FISHER -> Blocks.BARREL.getDefaultState();
            default -> Blocks.CARTOGRAPHY_TABLE.getDefaultState();
        };
    }

    /** Крыша-пирамида: ступеньки по краям, блоки внутри, наверху — звёздный фонарь. */
    private void roof(int hx, int hz, int half, int from, Block b) {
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

    private static Block stairsFor(Block b) {
        if (b == Blocks.PURPUR_BLOCK) return Blocks.PURPUR_STAIRS;
        if (b == Blocks.DEEPSLATE_TILES) return Blocks.DEEPSLATE_TILE_STAIRS;
        if (b == Blocks.DARK_PRISMARINE) return Blocks.DARK_PRISMARINE_STAIRS;
        if (b == Blocks.CALCITE) return Blocks.POLISHED_DIORITE_STAIRS;
        if (b == Blocks.GREEN_TERRACOTTA) return Blocks.MOSSY_COBBLESTONE_STAIRS;
        if (b == Blocks.ORANGE_TERRACOTTA) return Blocks.CUT_COPPER_STAIRS;
        return null;
    }

    private void bed(int dx, int dz, Direction headDir, Block bed) {
        BlockState s = bed.getDefaultState().with(BedBlock.FACING, headDir);
        set(dx, 0, dz, s.with(BedBlock.PART, BedPart.HEAD));
        set(dx - headDir.getOffsetX(), 0, dz - headDir.getOffsetZ(), s.with(BedBlock.PART, BedPart.FOOT));
    }

    // ------------------------------------------------------------------ обсерватория (дом звездочёта)

    private void observatory(int ox, int oz) {
        int h = 11;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                double d = dist(dx, dz);
                if (d > 3.3) continue;
                set(ox + dx, -1, oz + dz, Blocks.POLISHED_DEEPSLATE);
                for (int yy = 0; yy < h; yy++) {
                    boolean wallB = d > 2.3;
                    if (wallB) {
                        boolean win = yy % 4 == 2 && (dx == 0 || dz == 0);
                        set(ox + dx, yy, oz + dz, win ? Blocks.LIGHT_BLUE_STAINED_GLASS : (yy % 4 == 0 ? Blocks.DEEPSLATE_TILES : Blocks.CALCITE));
                    } else set(ox + dx, yy, oz + dz, Blocks.AIR);
                }
                if (d <= 2.3 && !(dx == 2 && dz == 0) && !(dx == 1 && dz == 0)) {
                    set(ox + dx, 5, oz + dz, Blocks.SPRUCE_PLANKS); // второй этаж
                }
                set(ox + dx, h, oz + dz, d > 2.3 ? Blocks.AMETHYST_BLOCK : Blocks.SPRUCE_PLANKS);
            }
        }
        // лестница на 2-й этаж и на крышу
        for (int yy = 0; yy < h; yy++) set(ox + 2, yy, oz, Blocks.LADDER.getDefaultState().with(LadderBlock.FACING, Direction.WEST));
        set(ox + 2, h, oz, Blocks.AIR);
        set(ox + 1, h, oz, Blocks.AIR);
        set(ox + 1, 5, oz, Blocks.AIR);
        // стеклянный купол
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int yy = 0; yy <= 3; yy++) {
                    double d = Math.sqrt(dx * dx + dz * dz + yy * yy * 1.4);
                    if (d > 2.6 && d < 3.5 && !(dx == 0 && dz == 0)) set(ox + dx, h + 1 + yy, oz + dz, Blocks.LIGHT_BLUE_STAINED_GLASS);
                }
            }
        }
        set(ox, h + 1, oz, Blocks.LECTERN);
        set(ox - 1, h + 1, oz + 1, Blocks.CARTOGRAPHY_TABLE);
        set(ox, h + 4, oz, Blocks.SEA_LANTERN);
        set(ox, h + 5, oz, Blocks.LIGHTNING_ROD);
        // дверь на юг (к площади)
        BlockState d = Blocks.SPRUCE_DOOR.getDefaultState().with(DoorBlock.FACING, Direction.NORTH);
        set(ox, 0, oz + 3, d.with(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        set(ox, 1, oz + 3, d.with(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        set(ox, -1, oz + 4, Blocks.DIRT_PATH);
        // внутри
        bed(ox - 2, oz - 1, Direction.NORTH, Blocks.BLUE_BED);
        set(ox + 1, 0, oz - 2, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, Direction.SOUTH));
        fill(at(ox + 1, 0, oz - 2), houseLoot(Folk.ASTRONOMER));
        set(ox, 4, oz, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        set(ox - 1, 6, oz - 1, Blocks.BOOKSHELF);
        set(ox - 2, 6, oz, Blocks.BOOKSHELF);
        set(ox, 9, oz, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        BlockPos home = at(ox, 0, oz);
        people.add(() -> StarFolkEntity.spawn(w, Folk.ASTRONOMER, home.add(0, 0, 1), home));
    }

    // ------------------------------------------------------------------ кладовая с сундуками

    private void storehouse(int sx, int sz) {
        int hw = 4, hd = 3, h = 4;
        for (int dx = -hw; dx <= hw; dx++) {
            for (int dz = -hd; dz <= hd; dz++) {
                set(sx + dx, -1, sz + dz, Blocks.STONE_BRICKS);
                boolean edge = Math.abs(dx) == hw || Math.abs(dz) == hd;
                for (int yy = 0; yy < h; yy++) {
                    Block b = !edge ? Blocks.AIR : (Math.abs(dx) == hw && Math.abs(dz) == hd) ? Blocks.STRIPPED_DARK_OAK_LOG
                            : (yy == 2 && Math.abs(dx) < hw - 1 && Math.abs(dx) % 2 == 0) ? Blocks.LIGHT_BLUE_STAINED_GLASS : Blocks.WHITE_TERRACOTTA;
                    set(sx + dx, yy, sz + dz, b);
                }
                set(sx + dx, h, sz + dz, Blocks.SPRUCE_PLANKS);
            }
        }
        // двускатная крыша
        for (int k = 0; k <= hd + 1; k++) {
            for (int dx = -hw - 1; dx <= hw + 1; dx++) {
                int r = hd + 1 - k;
                if (r == 0) { set(sx + dx, h + 1 + k, sz, Blocks.BLUE_TERRACOTTA); continue; }
                set(sx + dx, h + 1 + k, sz - r, Blocks.DEEPSLATE_TILE_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.SOUTH));
                set(sx + dx, h + 1 + k, sz + r, Blocks.DEEPSLATE_TILE_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.NORTH));
                if (Math.abs(dx) <= hw) for (int z = -r + 1; z <= r - 1; z++) set(sx + dx, h + 1 + k, sz + z, Blocks.BLUE_TERRACOTTA);
            }
        }
        // дверь к площади (на восток)
        BlockState d = Blocks.SPRUCE_DOOR.getDefaultState().with(DoorBlock.FACING, Direction.WEST);
        set(sx + hw, 0, sz, d.with(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        set(sx + hw, 1, sz, d.with(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        set(sx + hw + 1, -1, sz, Blocks.DIRT_PATH);
        lampAt(sx + hw + 1, sz + 2);
        // сундуки вдоль стен
        List<List<ItemStack>> kits = storeKits();
        int i = 0;
        for (int dx = -hw + 1; dx <= hw - 1 && i < kits.size(); dx++) {
            for (int side : new int[]{-1, 1}) {
                if (i >= kits.size()) break;
                int z = sz + side * (hd - 1);
                set(sx + dx, 0, z, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, side < 0 ? Direction.SOUTH : Direction.NORTH));
                fill(at(sx + dx, 0, z), kits.get(i++));
            }
        }
        while (i < kits.size()) { // остальное — в бочки у дальней стены
            int z = sz - 1 + (i % 3);
            set(sx - hw + 1, 1, z, Blocks.BARREL);
            set(sx - hw + 1, 0, z, Blocks.BARREL);
            fill(at(sx - hw + 1, 0, z), kits.get(i++));
        }
        set(sx, h - 1, sz, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        set(sx - hw + 1, 0, sz + 1, Blocks.CRAFTING_TABLE);
        set(sx - hw + 1, 0, sz - 1, Blocks.FURNACE);
    }

    private static ItemStack s(net.minecraft.item.ItemConvertible i, int n) {
        return new ItemStack(i, n);
    }

    private List<List<ItemStack>> storeKits() {
        return List.of(
                List.of(s(Items.STONE_PICKAXE, 1), s(Items.STONE_PICKAXE, 1), s(Items.STONE_AXE, 1), s(Items.STONE_SHOVEL, 1),
                        s(Items.IRON_PICKAXE, 1), s(Items.IRON_AXE, 1), s(Items.IRON_SWORD, 1), s(Items.SHIELD, 1), s(Items.BOW, 1),
                        s(Items.ARROW, 32), s(Items.SHEARS, 1), s(Items.FISHING_ROD, 1)),
                List.of(s(Items.BREAD, 32), s(Items.COOKED_BEEF, 16), s(Items.BAKED_POTATO, 16), s(Items.APPLE, 12),
                        s(Items.COOKIE, 16), s(Items.GOLDEN_CARROT, 8), s(Items.COOKED_SALMON, 12), s(Items.PUMPKIN_PIE, 6)),
                List.of(s(Items.OAK_LOG, 64), s(Items.BIRCH_LOG, 32), s(Items.SPRUCE_LOG, 32), s(Items.OAK_PLANKS, 64),
                        s(Items.STICK, 32), s(Items.CHERRY_LOG, 16)),
                List.of(s(Items.COBBLESTONE, 64), s(Items.COBBLESTONE, 64), s(Items.STONE_BRICKS, 64), s(Items.GLASS, 32),
                        s(Items.CALCITE, 32), s(Items.AMETHYST_BLOCK, 8)),
                List.of(s(Items.TORCH, 64), s(Items.LANTERN, 8), s(Items.CRAFTING_TABLE, 1), s(Items.FURNACE, 2), s(Items.CHEST, 4),
                        s(Items.WHITE_BED, 1), s(Items.PINK_BED, 1), s(Items.BUCKET, 2), s(Items.WATER_BUCKET, 1)),
                List.of(s(Items.COAL, 32), s(Items.IRON_INGOT, 24), s(Items.GOLD_INGOT, 8), s(Items.COPPER_INGOT, 16),
                        s(Items.REDSTONE, 16), s(Items.LAPIS_LAZULI, 16), s(Items.DIAMOND, 3), s(Items.EMERALD, 16)),
                List.of(s(Items.LEATHER_HELMET, 1), s(Items.LEATHER_LEGGINGS, 1), s(Items.IRON_CHESTPLATE, 1), s(Items.IRON_HELMET, 1),
                        s(Items.IRON_BOOTS, 1), s(Items.LEATHER_CHESTPLATE, 1)),
                List.of(s(Items.WHEAT_SEEDS, 32), s(Items.CARROT, 16), s(Items.POTATO, 16), s(Items.BONE_MEAL, 32),
                        s(Items.IRON_HOE, 1), s(Items.OAK_SAPLING, 8), s(Items.CHERRY_SAPLING, 4), s(Items.SUGAR_CANE, 8), s(Items.BEETROOT_SEEDS, 16)),
                List.of(s(ModContent.STAR_DUST, 8), s(Items.AMETHYST_SHARD, 16), s(Items.ENDER_PEARL, 2), s(Items.SPYGLASS, 1),
                        s(Items.NAME_TAG, 1), s(Items.COMPASS, 1), s(Items.MAP, 2), s(Items.CLOCK, 1), s(Items.BOOK, 4), s(Items.EMERALD, 8)),
                List.of(s(Items.WHITE_WOOL, 32), s(Items.LIGHT_BLUE_WOOL, 16), s(Items.PURPLE_WOOL, 16), s(Items.CORNFLOWER, 8),
                        s(Items.ALLIUM, 8), s(Items.LILY_OF_THE_VALLEY, 8), s(Items.FLOWER_POT, 4), s(Items.PAINTING, 2)),
                List.of(s(Items.OAK_BOAT, 1), s(Items.CHERRY_BOAT, 1), s(Items.SADDLE, 1), s(Items.LEAD, 2), s(Items.HAY_BLOCK, 4),
                        s(Items.GOLDEN_APPLE, 2), s(Items.CAKE, 1)),
                List.of(s(Items.IRON_INGOT, 16), s(Items.STRING, 16), s(Items.LEATHER, 12), s(Items.FEATHER, 16), s(Items.PAPER, 24),
                        s(Items.GUNPOWDER, 8), s(Items.SLIME_BALL, 4), s(Items.GLOWSTONE_DUST, 16)));
    }

    private List<ItemStack> houseLoot(Folk f) {
        List<ItemStack> l = new ArrayList<>(List.of(s(Items.EMERALD, 4 + rnd.nextInt(5)), s(Items.BREAD, 4)));
        switch (f) {
            case ASTRONOMER -> l.addAll(List.of(s(ModContent.STAR_DUST, 6), s(Items.SPYGLASS, 1), s(Items.MAP, 1)));
            case HERBALIST -> l.addAll(List.of(s(Items.GLOW_BERRIES, 12), s(Items.BONE_MEAL, 16), s(Items.SWEET_BERRIES, 12)));
            case SMITH -> l.addAll(List.of(s(Items.IRON_INGOT, 8), s(Items.COAL, 16), s(Items.IRON_SHOVEL, 1)));
            case BAKER -> l.addAll(List.of(s(Items.CAKE, 1), s(Items.COOKIE, 12), s(Items.WHEAT, 16)));
            case STORYTELLER -> l.addAll(List.of(s(Items.BOOK, 6), s(Items.WRITABLE_BOOK, 1), s(Items.CANDLE, 4)));
            case FISHER -> l.addAll(List.of(s(Items.COD, 12), s(Items.FISHING_ROD, 1), s(Items.CHERRY_BOAT, 1)));
            default -> {}
        }
        return l;
    }

    private void fill(BlockPos pos, List<ItemStack> items) {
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

    // ------------------------------------------------------------------ огород

    private void garden(int gx, int gz, int len, Block crop) {
        for (int dx = 0; dx < len; dx++) {
            for (int dz = 0; dz < 5; dz++) {
                if (dz == 2) {
                    setUpdate(gx + dx, -1, gz + dz, Blocks.WATER.getDefaultState());
                    set(gx + dx, 0, gz + dz, Blocks.AIR);
                    continue;
                }
                set(gx + dx, -1, gz + dz, Blocks.FARMLAND.getDefaultState().with(FarmlandBlock.MOISTURE, 7));
                BlockState cs = crop.getDefaultState();
                if (crop instanceof CropBlock cb) cs = cb.withAge(cb.getMaxAge());
                set(gx + dx, 0, gz + dz, cs);
            }
        }
        set(gx - 1, 0, gz + 2, Blocks.COMPOSTER);
        set(gx + len, 0, gz + 2, Blocks.HAY_BLOCK);
        set(gx + len, 1, gz + 2, Blocks.CARVED_PUMPKIN.getDefaultState().with(CarvedPumpkinBlock.FACING, Direction.NORTH));
    }

    // ------------------------------------------------------------------ необычное

    /** Винтовая лестница из звёздных ступеней к летающему острову с сундуком. */
    private void spiral(int sx, int sz) {
        int steps = 18;
        for (int i = 0; i < steps; i++) {
            double a = i * (2 * Math.PI / 16);
            int dx = (int) Math.round(Math.cos(a) * 3), dz = (int) Math.round(Math.sin(a) * 3);
            set(sx + dx, i, sz + dz, i % 4 == 3 ? Blocks.AMETHYST_BLOCK : Blocks.CALCITE);
            if (i % 4 == 1) set(sx + dx, i + 1, sz + dz, Blocks.END_ROD);
        }
        // остров
        int iy = steps;
        int icx = sx, icz = sz;
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                double d = dist(dx, dz);
                if (d > 4.3) continue;
                set(icx + dx, iy, icz + dz, Blocks.GRASS_BLOCK);
                int depth = (int) Math.round((4.3 - d) * 1.2);
                for (int k = 1; k <= depth; k++) set(icx + dx, iy - k, icz + dz, k > depth - 1 ? Blocks.AMETHYST_BLOCK : Blocks.DIRT);
            }
        }
        // ступенька-вход: последняя ступень должна касаться края острова
        set(sx + 3, iy, sz, Blocks.CALCITE);
        set(icx, iy + 1, icz, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, Direction.SOUTH));
        fill(at(icx, iy + 1, icz), List.of(s(Items.DIAMOND, 2), s(ModContent.STAR_SHARD, 1), s(ModContent.STAR_DUST, 12),
                s(Items.GOLDEN_APPLE, 1), s(Items.ENDER_PEARL, 3), s(Items.EMERALD, 10), s(Items.AMETHYST_SHARD, 12)));
        set(icx + 2, iy + 1, icz - 1, Blocks.CHERRY_SAPLING);
        set(icx - 2, iy + 1, icz + 1, Blocks.FLOWERING_AZALEA);
        set(icx - 1, iy + 1, icz - 2, Blocks.LANTERN);
        set(icx + 1, iy + 1, icz + 2, Blocks.ALLIUM);
        set(icx - 2, iy + 1, icz - 1, Blocks.CORNFLOWER);
        // свисающие кристаллы
        set(icx, iy - 6, icz, Blocks.AMETHYST_CLUSTER.getDefaultState().with(AmethystClusterBlock.FACING, Direction.DOWN));
    }

    /** Парящий кристалл. */
    private void crystal(int dx, int dz, int up) {
        set(dx, up, dz, Blocks.AMETHYST_BLOCK);
        set(dx, up + 1, dz, Blocks.AMETHYST_BLOCK);
        set(dx, up - 1, dz, Blocks.AMETHYST_BLOCK);
        for (Direction d : Direction.Type.HORIZONTAL) {
            set(dx + d.getOffsetX(), up, dz + d.getOffsetZ(), Blocks.AMETHYST_CLUSTER.getDefaultState().with(AmethystClusterBlock.FACING, d));
        }
        set(dx, up + 2, dz, Blocks.END_ROD);
        set(dx, up - 2, dz, Blocks.AMETHYST_CLUSTER.getDefaultState().with(AmethystClusterBlock.FACING, Direction.DOWN));
    }

    private void flowers() {
        Block[] fl = {Blocks.CORNFLOWER, Blocks.ALLIUM, Blocks.LILY_OF_THE_VALLEY, Blocks.BLUE_ORCHID, Blocks.AZURE_BLUET, Blocks.OXEYE_DAISY};
        for (int i = 0; i < 220; i++) {
            int dx = rnd.nextInt(2 * R + 1) - R, dz = rnd.nextInt(2 * R + 1) - R;
            if (dist(dx, dz) > R - 1 || dist(dx, dz) < 10) continue;
            if (!get(dx, -1, dz).isOf(Blocks.GRASS_BLOCK) || !get(dx, 0, dz).isAir()) continue;
            set(dx, 0, dz, fl[rnd.nextInt(fl.length)]);
        }
        // кольцо из кустов-светлячков по границе
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI / 12;
            int dx = (int) Math.round(Math.cos(a) * (R - 1)), dz = (int) Math.round(Math.sin(a) * (R - 1));
            if (!get(dx, -1, dz).isOf(Blocks.GRASS_BLOCK) || !get(dx, 0, dz).isAir()) continue;
            set(dx, 0, dz, i % 3 == 0 ? Blocks.SOUL_LANTERN.getDefaultState() : Blocks.AZALEA.getDefaultState());
        }
    }

    /** Для тестов: сколько сундуков/бочек с вещами в радиусе. */
    public static int countFilledContainers(ServerWorld w, BlockPos c) {
        int n = 0;
        for (BlockPos p : BlockPos.iterate(c.add(-R, -2, -R), c.add(R, 24, R))) {
            if (w.getBlockEntity(p) instanceof Inventory inv && !inv.isEmpty()) n++;
        }
        return n;
    }

}
