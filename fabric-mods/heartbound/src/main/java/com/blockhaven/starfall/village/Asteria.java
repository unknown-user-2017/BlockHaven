package com.blockhaven.starfall.village;

import com.blockhaven.starfall.ModContent;
import com.blockhaven.starfall.StarfallState;
import com.blockhaven.starfall.saga.AsteriaBeaconBlock;
import com.blockhaven.starfall.saga.SagaContent;
import com.blockhaven.starfall.saga.StarGateBlock;
import net.minecraft.block.*;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.block.enums.SlabType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.FireworkExplosionComponent;
import net.minecraft.component.type.FireworksComponent;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.projectile.FireworkRocketEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

import it.unimi.dsi.fastutil.ints.IntList;

import java.util.ArrayList;
import java.util.List;

/**
 * Астерия — небесный город, расколотый в Ночь Тишины, — парит в пустоте Энда, далеко от дракона.
 * Главный остров со Шпилем и домами, четыре островка-маяка на мостах, врата домой, летающие скалы.
 */
public final class Asteria extends StarVillage {
    /** Центр главного острова (уровень мостовой). Там, в кольце пустоты Энда, нет ни островов, ни городов. */
    public static final int CX = 0, CY = 110, CZ = -640;
    public static final int RM = 50;
    /** Островки маяков — по диагоналям. */
    public static final int[][] BEACONS = {{-59, -59}, {59, -59}, {59, 59}, {-59, 59}};
    private static final int SPIRE_H = 46;

    private Asteria(ServerWorld w) {
        super(w, new BlockPos(CX, CY, CZ), CY, 0xA57E7AL);
    }

    public static BlockPos center() { return new BlockPos(CX, CY, CZ); }

    public static BlockPos arrival() { return new BlockPos(CX, CY, CZ + 41); }

    public static BlockPos shadowSpawn() { return new BlockPos(CX, CY, CZ + 16); }

    public static BlockPos keeperHome() { return new BlockPos(CX, CY, CZ + 2); }

    @Override protected int maxRadius() { return RM - 4; }

    @Override protected int[] rings() { return new int[]{23, 30, 37, 43}; }

    @Override protected Block pathBlock() { return Blocks.PURPUR_BLOCK; }

    @Override protected Block foundation() { return Blocks.PURPUR_BLOCK; }

    @Override protected Block baseCourse() { return Blocks.END_STONE_BRICKS; }

    @Override protected Block cornerPost() { return Blocks.PURPUR_PILLAR; }

    /** Построить город (один раз на мир). */
    public static void build(ServerWorld w) {
        Asteria a = new Asteria(w);
        a.island(0, 0, RM, 30, true);
        for (int[] b : BEACONS) a.island(b[0], b[1], 12, 15, false);
        int[][] rocks = {{0, -72}, {-80, 2}, {82, -6}, {12, 84}, {-30, -86}, {44, -84}, {-88, 40}, {90, 34}, {-46, 86}};
        for (int[] r : rocks) a.floatingRock(r[0], r[1], 3 + a.rnd.nextInt(3), -6 + a.rnd.nextInt(18));
        a.paving();
        a.reserve(-15, -15, 15, 15);
        for (int[] q : new int[][]{{-3, -RM, 3, -13}, {-3, 13, 3, RM}, {13, -3, RM, 3}, {-RM, -3, -13, 3}}) a.reserve(q[0], q[1], q[2], q[3]);
        a.reserve(-9, 32, 9, RM);
        for (int[] b : BEACONS) {
            int sx = Integer.signum(b[0]), sz = Integer.signum(b[1]);
            for (int t = 22; t <= 50; t += 3) a.reserve(sx * t - 4, sz * t - 4, sx * t + 4, sz * t + 4);
        }
        a.spire();
        a.arrivalPlaza();
        for (int i = 0; i < 4; i++) {
            a.bridge(BEACONS[i][0], BEACONS[i][1]);
            a.lighthouse(i, BEACONS[i][0], BEACONS[i][1]);
        }
        a.homes();
        a.gardens();
        a.joinFences();
        a.people.forEach(Runnable::run);
    }

    // ------------------------------------------------------------------ острова

    /** Парящий остров: ровная макушка, книзу — неровный конус с прожилками аметиста и висящими кристаллами. */
    private void island(int ox, int oz, int r, int depth, boolean main) {
        for (int dx = -r - 1; dx <= r + 1; dx++) {
            for (int dz = -r - 1; dz <= r + 1; dz++) {
                double d = dist(dx, dz);
                double edgeNoise = Math.sin((dx + ox) * 0.31) * 1.2 + Math.cos((dz + oz) * 0.27) * 1.2;
                if (d > r + edgeNoise * 0.6) continue;
                double t = d / r;
                int deep = (int) Math.round((1 - Math.pow(t, 1.4)) * depth + 2 + edgeNoise);
                int x = ox + dx, z = oz + dz;
                set(x, -1, z, Blocks.END_STONE);
                for (int yy = 2; yy <= deep; yy++) {
                    double vein = Math.sin(x * 0.7 + yy * 0.9) * Math.cos(z * 0.6 - yy * 0.5);
                    Block b = vein > 0.93 ? Blocks.AMETHYST_BLOCK : vein < -0.96 ? Blocks.CRYING_OBSIDIAN
                            : (yy > deep - 2 && rnd.nextInt(4) == 0) ? Blocks.OBSIDIAN : Blocks.END_STONE;
                    set(x, -yy, z, b);
                }
                // висящие кристаллы и световые стержни под островом
                if (deep > 4 && rnd.nextInt(main ? 45 : 25) == 0) {
                    set(x, -deep - 1, z, rnd.nextBoolean()
                            ? Blocks.AMETHYST_CLUSTER.getDefaultState().with(AmethystClusterBlock.FACING, Direction.DOWN)
                            : Blocks.END_ROD.getDefaultState().with(EndRodBlock.FACING, Direction.DOWN));
                }
            }
        }
    }

    private void floatingRock(int x, int z, int r, int up) {
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) for (int dy = -r; dy <= 1; dy++) {
            double d = Math.sqrt(dx * dx + dz * dz + dy * dy * 2.5);
            if (d > r + 0.3) continue;
            set(x + dx, up + dy, z + dz, dy == 1 ? Blocks.MOSS_BLOCK : rnd.nextInt(9) == 0 ? Blocks.AMETHYST_BLOCK : Blocks.END_STONE);
        }
        set(x, up + 2, z, rnd.nextBoolean() ? Blocks.FLOWERING_AZALEA : Blocks.END_ROD);
        set(x, up - r - 1, z, Blocks.END_ROD.getDefaultState().with(EndRodBlock.FACING, Direction.DOWN));
    }

    /** Мостовая: кольца и звезда на площади, проспекты к вратам, Шпилю и маякам. */
    private void paving() {
        for (int dx = -RM; dx <= RM; dx++) for (int dz = -RM; dz <= RM; dz++) {
            double d = dist(dx, dz);
            if (d > RM - 1 || !get(dx, -1, dz).isOf(Blocks.END_STONE)) continue;
            Block b;
            boolean avenue = Math.abs(dx) <= 2 || Math.abs(dz) <= 2;
            boolean diag = Math.abs(Math.abs(dx) - Math.abs(dz)) <= 2 && d > 14;
            if (d <= 14) {
                double ang = Math.atan2(dz, dx);
                double star = 9 + 4 * Math.cos(ang * 7);
                b = d < 1.5 ? Blocks.AMETHYST_BLOCK : d <= star && d > star - 1.4 ? Blocks.PURPUR_PILLAR : d > 13 ? Blocks.PURPUR_BLOCK : Blocks.CALCITE;
            } else if (avenue || diag) {
                b = (Math.abs(dx) == 2 || Math.abs(dz) == 2) && !diag ? Blocks.CALCITE : Blocks.PURPUR_BLOCK;
            } else if (Math.abs(d - 22) < 0.7 || Math.abs(d - 36) < 0.7) {
                b = Blocks.QUARTZ_BRICKS;
            } else {
                b = rnd.nextInt(10) == 0 ? Blocks.END_STONE : Blocks.END_STONE_BRICKS;
            }
            set(dx, -1, dz, b);
        }
        // фонари вдоль проспектов и край острова
        for (int t = 18; t < RM - 2; t += 7) {
            for (int[] q : new int[][]{{3, t}, {-3, t}, {3, -t}, {-3, -t}, {t, 3}, {t, -3}, {-t, 3}, {-t, -3}}) {
                if (q[1] > 31 && Math.abs(q[0]) < 10) continue;
                if (!isUsed(q[0], q[1]) || get(q[0], 0, q[1]).isAir()) lamp(q[0], q[1], true);
            }
        }
        for (int a = 0; a < 48; a++) {
            double ang = a * Math.PI * 2 / 48;
            int x = (int) Math.round(Math.cos(ang) * (RM - 1.5)), z = (int) Math.round(Math.sin(ang) * (RM - 1.5));
            if (Math.abs(x) <= 3 || Math.abs(z) <= 3 || Math.abs(Math.abs(x) - Math.abs(z)) <= 3) continue;
            set(x, 0, z, a % 4 == 0 ? Blocks.PURPUR_PILLAR : Blocks.END_STONE_BRICK_WALL);
            if (a % 4 == 0) set(x, 1, z, Blocks.END_ROD);
        }
        // фонтан света перед Шпилем
        for (int dx = -2; dx <= 2; dx++) for (int dz = 9; dz <= 13; dz++) {
            boolean rim = Math.abs(dx) == 2 || dz == 9 || dz == 13;
            set(dx, 0, dz, rim ? Blocks.PURPUR_SLAB.getDefaultState() : Blocks.WATER.getDefaultState());
        }
        set(0, 0, 11, Blocks.PURPUR_PILLAR);
        set(0, 1, 11, Blocks.PURPUR_PILLAR);
        set(0, 2, 11, Blocks.AMETHYST_BLOCK);
        set(0, 3, 11, Blocks.END_ROD);
    }

    // ------------------------------------------------------------------ Шпиль

    private void spire() {
        for (int yy = 0; yy <= SPIRE_H; yy++) {
            double r = yy < 22 ? 6.4 : yy < 34 ? 4.4 : yy < 42 ? 2.6 : 1.4;
            for (int dx = -7; dx <= 7; dx++) for (int dz = -7; dz <= 7; dz++) {
                double d = dist(dx, dz);
                if (d > r) continue;
                boolean wall = d > r - 1;
                BlockState s;
                if (!wall) {
                    boolean floor = yy == 9 || yy == 22 || yy == 34;
                    s = floor ? Blocks.PURPUR_BLOCK.getDefaultState() : Blocks.AIR.getDefaultState();
                } else {
                    boolean column = (dx == 0 || dz == 0 || Math.abs(dx) == Math.abs(dz));
                    boolean window = !column && (yy % 11 >= 3 && yy % 11 <= 7) && yy > 9;
                    if (yy == 21 || yy == 33 || yy == 41) s = Blocks.CHISELED_QUARTZ_BLOCK.getDefaultState();
                    else if (window) s = Blocks.MAGENTA_STAINED_GLASS.getDefaultState();
                    else s = column ? Blocks.PURPUR_PILLAR.getDefaultState() : Blocks.QUARTZ_BRICKS.getDefaultState();
                }
                set(dx, yy, dz, s);
            }
        }
        // ярусы-балконы
        for (int[] lv : new int[][]{{21, 8}, {33, 6}}) {
            for (int dx = -lv[1]; dx <= lv[1]; dx++) for (int dz = -lv[1]; dz <= lv[1]; dz++) {
                double d = dist(dx, dz);
                if (d > lv[1] || d <= lv[1] - 2.2) continue;
                set(dx, lv[0], dz, Blocks.PURPUR_SLAB.getDefaultState().with(SlabBlock.TYPE, SlabType.TOP));
                if (d > lv[1] - 1) set(dx, lv[0] + 1, dz, rnd.nextInt(5) == 0 ? Blocks.END_ROD.getDefaultState() : Blocks.END_STONE_BRICK_WALL.getDefaultState());
            }
        }
        // мёртвая Сердце-Звезда на вершине
        heart(false);
        // зал Хранительницы: вход с юга
        for (int dx = -1; dx <= 1; dx++) for (int yy = 0; yy <= 3; yy++) set(dx, yy, 6, Blocks.AIR);
        set(-2, 3, 7, Blocks.SOUL_LANTERN);
        set(2, 3, 7, Blocks.SOUL_LANTERN);
        for (int dx = -1; dx <= 1; dx++) set(dx, 4, 6, Blocks.CHISELED_QUARTZ_BLOCK);
        // внутри: книжные полки по кругу, звёздная карта на полу, кафедра, сундук летописи
        for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) {
            double d = dist(dx, dz);
            if (d > 5.4) continue;
            if (d > 4.4 && dz < 4) for (int yy = 0; yy <= 2; yy++) set(dx, yy, dz, yy == 2 && (dx + dz) % 3 == 0 ? Blocks.CHISELED_BOOKSHELF.getDefaultState() : Blocks.BOOKSHELF.getDefaultState());
            else if (d < 3.2) set(dx, -1, dz, (dx * dx + dz * dz) % 5 == 0 ? Blocks.AMETHYST_BLOCK : Blocks.BLACK_CONCRETE);
        }
        set(0, 0, -2, Blocks.LECTERN.getDefaultState().with(LecternBlock.FACING, Direction.SOUTH));
        set(-2, 0, -3, Blocks.ENCHANTING_TABLE);
        set(2, 0, -3, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, Direction.SOUTH));
        fill(at(2, 0, -3), List.of(s(SagaContent.CHRONICLE_PAGE, 1), s(ModContent.STAR_DUST, 8), s(Items.ENDER_PEARL, 4), s(Items.BOOK, 3)));
        for (int[] q : new int[][]{{-3, 2}, {3, 2}, {0, -4}}) set(q[0], 0, q[1], Blocks.POTTED_FLOWERING_AZALEA_BUSH);
        for (int[] q : new int[][]{{0, 0}, {-3, -1}, {3, -1}}) set(q[0], 8, q[1], Blocks.SOUL_LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        set(0, 1, -2, Blocks.AIR);
        BlockPos kh = keeperHome();
        people.add(() -> StarFolkEntity.spawn(w, Folk.KEEPER, 0, kh, kh));
    }

    /** Сердце-Звезда: потухшая (обсидиан) или живая (свет, маяк с лучом). */
    private void heart(boolean alive) {
        int top = SPIRE_H + 2;
        for (int dx = -2; dx <= 2; dx++) for (int dy = -2; dy <= 2; dy++) for (int dz = -2; dz <= 2; dz++) {
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d > 2.3) continue;
            Block b = alive ? (d < 1.2 ? Blocks.GLOWSTONE : (dx + dy + dz) % 2 == 0 ? Blocks.SEA_LANTERN : Blocks.AMETHYST_BLOCK)
                    : (d < 1.2 ? Blocks.OBSIDIAN : Blocks.CRYING_OBSIDIAN);
            set(dx, top + dy, dz, b);
        }
        for (Direction d : Direction.Type.HORIZONTAL) {
            set(d.getOffsetX() * 3, top, d.getOffsetZ() * 3, alive ? Blocks.END_ROD.getDefaultState().with(EndRodBlock.FACING, d) : Blocks.AIR.getDefaultState());
        }
        if (alive) {
            // луч: маяк на железной подложке, над ним — пурпурное стекло
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) set(dx, top + 2, dz, Blocks.IRON_BLOCK);
            set(0, top + 3, 0, Blocks.BEACON);
            set(0, top + 4, 0, Blocks.MAGENTA_STAINED_GLASS);
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (dx != 0 || dz != 0) set(dx, top + 3, dz, Blocks.AMETHYST_CLUSTER);
        }
    }

    // ------------------------------------------------------------------ врата домой

    private void arrivalPlaza() {
        for (int dx = -8; dx <= 8; dx++) for (int dz = 34; dz <= RM - 2; dz++) {
            double d = Math.sqrt(dx * dx + (dz - 42) * (dz - 42));
            if (d > 8) continue;
            set(dx, -1, dz, d > 7 ? Blocks.PURPUR_PILLAR.getDefaultState() : ((dx + dz) % 2 == 0 ? Blocks.CALCITE : Blocks.QUARTZ_BRICKS).getDefaultState());
        }
        BlockPos core = at(0, 0, 46);
        w.setBlockState(core, SagaContent.STAR_GATE.getDefaultState().with(StarGateBlock.FACING, Direction.SOUTH), Block.NOTIFY_LISTENERS);
        StarGateBlock.buildArch(w, core, Direction.SOUTH);
        lamp(-6, 40, true);
        lamp(6, 40, true);
        set(-4, 0, 37, Blocks.POTTED_FLOWERING_AZALEA_BUSH);
        set(4, 0, 37, Blocks.POTTED_FLOWERING_AZALEA_BUSH);
        crystal(-7, 46, 6);
        crystal(7, 46, 6);
    }

    // ------------------------------------------------------------------ маяки

    private void bridge(int bx, int bz) {
        int sx = Integer.signum(bx), sz = Integer.signum(bz);
        int from = 34, to = Math.abs(bx) - 9; // от края главного острова до островка
        for (int t = from; t <= to; t++) {
            for (int o = -2; o <= 2; o++) {
                // диагональ шириной 3: (t+o, t) и (t, t+o)
                int x = sx * t, z = sz * (t + o);
                if (Math.abs(o) <= 1) {
                    set(x, -1, z, Blocks.PURPUR_BLOCK);
                    set(sx * (t + o), -1, sz * t, Blocks.PURPUR_BLOCK);
                    if (get(x, 0, z).isOf(Blocks.END_STONE_BRICK_WALL) || get(x, 0, z).isOf(Blocks.PURPUR_PILLAR)) set(x, 0, z, Blocks.AIR);
                    if (get(sx * (t + o), 0, sz * t).isOf(Blocks.END_STONE_BRICK_WALL) || get(sx * (t + o), 0, sz * t).isOf(Blocks.PURPUR_PILLAR)) set(sx * (t + o), 0, sz * t, Blocks.AIR);
                    if (get(x, 1, z).isOf(Blocks.END_ROD)) set(x, 1, z, Blocks.AIR);
                }
            }
            if (t % 5 == 0) {
                set(sx * (t + 2), 0, sz * (t - 1), Blocks.END_ROD);
                set(sx * (t - 1), 0, sz * (t + 2), Blocks.END_ROD);
            }
            if (t > RM - 6 && t % 3 == 0) {
                set(sx * t, -2, sz * t, Blocks.PURPUR_SLAB.getDefaultState().with(SlabBlock.TYPE, SlabType.TOP));
                set(sx * t, -3, sz * t, Blocks.CHAIN);
                set(sx * t, -4, sz * t, Blocks.SOUL_LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
            }
        }
    }

    private void lighthouse(int index, int lx, int lz) {
        int h = 18;
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
            boolean corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
            for (int yy = 0; yy < h; yy++) {
                Block b = !edge ? Blocks.AIR : corner ? Blocks.PURPUR_PILLAR
                        : (yy % 6 == 3 && (dx == 0 || dz == 0)) ? Blocks.LIGHT_BLUE_STAINED_GLASS : Blocks.END_STONE_BRICKS;
                set(lx + dx, yy, lz + dz, b);
            }
            set(lx + dx, -1, lz + dz, Blocks.PURPUR_BLOCK);
        }
        // дверь к центру города, лестница внутри
        int ddx = -Integer.signum(lx), ddz = -Integer.signum(lz);
        int doorX = lx + ddx * 2, doorZ = lz;
        Direction toCenter = ddx > 0 ? Direction.EAST : Direction.WEST;
        BlockState door = Blocks.WARPED_DOOR.getDefaultState().with(DoorBlock.FACING, toCenter.getOpposite());
        set(doorX, 0, doorZ, door.with(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        set(doorX, 1, doorZ, door.with(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        int ladderZ = lz - ddz;
        for (int yy = 0; yy <= h; yy++) set(lx - ddx, yy, ladderZ, Blocks.LADDER.getDefaultState().with(LadderBlock.FACING, toCenter));
        set(lx - ddx * 2, 0, ladderZ, Blocks.END_STONE_BRICKS);
        // сундук со страницей летописи
        // сундук в дальнем углу, не у входа и не у лестницы
        set(lx - ddx, 0, lz + ddz, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, toCenter));
        fill(at(lx - ddx, 0, lz + ddz), List.of(s(SagaContent.CHRONICLE_PAGE, 1), s(ModContent.STAR_DUST, 4 + rnd.nextInt(4)),
                s(Items.ENDER_PEARL, 2), s(Items.GOLDEN_APPLE, 1)));
        set(lx, h - 1, lz, Blocks.SOUL_LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        // площадка наверху
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
            boolean rim = Math.abs(dx) == 4 || Math.abs(dz) == 4;
            if (Math.abs(dx) <= 2 && Math.abs(dz) <= 2 && !(dx == -ddx && dz == -ddz)) set(lx + dx, h, lz + dz, Blocks.PURPUR_BLOCK);
            else if (!(Math.abs(dx) <= 2 && Math.abs(dz) <= 2)) set(lx + dx, h, lz + dz, Blocks.PURPUR_SLAB.getDefaultState().with(SlabBlock.TYPE, SlabType.TOP));
            if (rim) set(lx + dx, h + 1, lz + dz, (dx + dz) % 4 == 0 ? Blocks.END_ROD : Blocks.END_STONE_BRICK_WALL);
        }
        set(lx - ddx, h + 1, ladderZ, Blocks.AIR);
        // фонарная: ядро маяка, стеклянные углы, крыша
        set(lx, h + 1, lz, SagaContent.ASTERIA_BEACON.getDefaultState().with(AsteriaBeaconBlock.INDEX, index));
        for (int[] q : new int[][]{{-2, -2}, {2, -2}, {2, 2}, {-2, 2}}) for (int yy = h + 1; yy <= h + 3; yy++) set(lx + q[0], yy, lz + q[1], Blocks.LIGHT_BLUE_STAINED_GLASS);
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) set(lx + dx, h + 4, lz + dz, Math.abs(dx) <= 1 && Math.abs(dz) <= 1 ? Blocks.PURPUR_BLOCK : Blocks.PURPUR_SLAB);
        set(lx, h + 5, lz, Blocks.END_ROD);
        crystal(lx - 9 * ddx, lz - 9 * ddz, 6);
    }

    /** Маяк зажжён: подложка из железа и настоящий луч, кольцо огней на площадке. */
    public static void lightBeacon(ServerWorld w, BlockPos core) {
        BlockPos roof = core.up(3);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) w.setBlockState(roof.add(dx, 0, dz), Blocks.IRON_BLOCK.getDefaultState());
        w.setBlockState(roof.up(), Blocks.BEACON.getDefaultState());
        w.setBlockState(roof.up(2), Blocks.LIGHT_BLUE_STAINED_GLASS.getDefaultState());
        for (int[] q : new int[][]{{-3, 0}, {3, 0}, {0, -3}, {0, 3}}) w.setBlockState(core.add(q[0], -1, q[1]), Blocks.SEA_LANTERN.getDefaultState());
    }

    // ------------------------------------------------------------------ дома и сады

    private void homes() {
        Block[][] mat = {
                {Blocks.CALCITE, Blocks.PURPUR_BLOCK}, {Blocks.END_STONE_BRICKS, Blocks.AMETHYST_BLOCK}, {Blocks.QUARTZ_BRICKS, Blocks.PURPUR_BLOCK},
                {Blocks.CALCITE, Blocks.WARPED_PLANKS}, {Blocks.SMOOTH_QUARTZ, Blocks.AMETHYST_BLOCK}, {Blocks.END_STONE_BRICKS, Blocks.PURPUR_BLOCK},
                {Blocks.CALCITE, Blocks.CRIMSON_PLANKS}, {Blocks.QUARTZ_BRICKS, Blocks.WARPED_PLANKS}, {Blocks.SMOOTH_QUARTZ, Blocks.PURPUR_BLOCK},
                {Blocks.END_STONE_BRICKS, Blocks.WARPED_PLANKS}};
        Theme[] th = {Theme.BOOKS, Theme.MUSIC, Theme.LIBRARY, Theme.HERB, Theme.KITCHEN, Theme.FAMILY, Theme.WOOL, Theme.HOME, Theme.FISH, Theme.BARRACKS};
        double[] ang = {-2.0, -1.1, -0.4, 0.4, 1.1, 2.0, 2.7, -2.7, 0.0, Math.PI};
        for (int i = 0; i < th.length; i++) {
            int fi = i;
            Folk folk = th[i] == Theme.FAMILY ? Folk.KID_GIRL : th[i] == Theme.BARRACKS ? Folk.GUARD_F : (i % 2 == 0 ? Folk.ASTERIAN : Folk.ASTERIAN_F);
            int variant = th[i] == Theme.FAMILY || th[i] == Theme.BARRACKS ? 2 : (i / 2) % 3;
            place(new Lot("asteria" + i, 4, 4, ang[i], (x, z) -> {
                house9(x, z, folk, variant, mat[fi][0], mat[fi][1], fi % 3 != 1, th[fi]);
                if (th[fi] == Theme.LIBRARY) {
                    Frame f = new Frame(x, z, doorTowardsCenter(x, z));
                    BlockPos chest = at(f.x(1, 3), 0, f.z(1, 3));
                    if (w.getBlockEntity(chest) instanceof net.minecraft.inventory.Inventory inv) inv.setStack(0, new ItemStack(SagaContent.CHRONICLE_PAGE));
                }
            }));
        }
        // жители-астерийцы в домах-«семьях» и казарме ставятся темой; на площади — ещё двое
        BlockPos p1 = at(-6, 0, 16), p2 = at(6, 0, 18);
        people.add(() -> StarFolkEntity.spawn(w, Folk.ASTERIAN, 1, p1, p1));
        people.add(() -> StarFolkEntity.spawn(w, Folk.ASTERIAN_F, 0, p2, p2));
        BlockPos g = at(0, 0, 20);
        people.add(() -> {
            var golem = EntityType.IRON_GOLEM.create(w);
            if (golem == null) return;
            golem.refreshPositionAndAngles(g.getX() + 0.5, g.getY(), g.getZ() + 0.5, 0, 0);
            golem.setPositionTarget(c, 30);
            golem.setPersistent();
            w.spawnEntity(golem);
        });
    }

    private void gardens() {
        int planted = 0;
        for (int tries = 0; tries < 400 && planted < 22; tries++) {
            int x = rnd.nextInt(2 * RM) - RM, z = rnd.nextInt(2 * RM) - RM;
            double d = dist(x, z);
            if (d < 16 || d > RM - 4 || isUsed(x, z)) continue;
            if (!get(x, -1, z).isOf(Blocks.END_STONE_BRICKS) && !get(x, -1, z).isOf(Blocks.END_STONE)) continue;
            if (!get(x, 0, z).isAir()) continue;
            // клумба из мха с азалией или вишней
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                if (dx * dx + dz * dz > 5 || isUsed(x + dx, z + dz) || !get(x + dx, 0, z + dz).isAir()) continue;
                set(x + dx, -1, z + dz, Blocks.MOSS_BLOCK);
                if (rnd.nextInt(3) == 0) set(x + dx, 0, z + dz, rnd.nextBoolean() ? Blocks.MOSS_CARPET : Blocks.PINK_PETALS);
            }
            if (planted % 3 == 0) cherry(x, z, 4 + rnd.nextInt(2), true);
            else if (planted % 3 == 1) set(x, 0, z, Blocks.FLOWERING_AZALEA);
            else {
                set(x, -1, z, Blocks.END_STONE);
                set(x, 0, z, Blocks.CHORUS_FLOWER);
            }
            reserve(x - 2, z - 2, x + 2, z + 2);
            planted++;
        }
        crystal(-20, -20, 14);
        crystal(22, -18, 16);
        crystal(-24, 18, 15);
        crystal(20, 24, 13);
        crystal(0, -30, 18);
    }

    // ------------------------------------------------------------------ спасение

    /** Тень побеждена: Сердце-Звезда горит, на площади праздник, жителей становится больше. */
    public static void restore(ServerWorld w) {
        Asteria a = new Asteria(w);
        a.heart(true);
        BlockPos[] spots = {a.at(-8, 0, 8), a.at(8, 0, 8), a.at(-10, 0, -6), a.at(10, 0, -6), a.at(-4, 0, 26), a.at(4, 0, 28)};
        Folk[] kinds = {Folk.ASTERIAN, Folk.ASTERIAN_F, Folk.KID_BOY, Folk.KID_GIRL, Folk.ASTERIAN_F, Folk.ASTERIAN};
        for (int i = 0; i < spots.length; i++) StarFolkEntity.spawn(w, kinds[i], (i + 1) % 3, spots[i], spots[i]);
        celebrate = 240;
    }

    private static int celebrate;

    /** Салют над городом после спасения. */
    public static void tick(MinecraftServer server) {
        // Тень пробуждена, но её нет (убрали командой, мир перезагрузили без неё) — возвращаем, когда игрок рядом
        if (server.getTicks() % 200 == 0) {
            StarfallState st = StarfallState.get(server);
            ServerWorld end = server.getWorld(World.END);
            if (end != null && st.shadowAwake && !st.shadowDefeated
                    && !end.getPlayers(p -> p.squaredDistanceTo(CX, CY, CZ) < 120 * 120).isEmpty()) {
                com.blockhaven.starfall.saga.Saga.awakenShadow(end);
            }
        }
        if (celebrate <= 0) return;
        celebrate--;
        if (celebrate % 12 != 0) return;
        ServerWorld w = server.getWorld(World.END);
        if (w == null) return;
        var r = w.getRandom();
        ItemStack fw = new ItemStack(Items.FIREWORK_ROCKET);
        int[] colors = {0xB07BFF, 0x7FA8FF, 0xFFE27A, 0xFF9AD5, 0x9AF0FF};
        fw.set(DataComponentTypes.FIREWORKS, new FireworksComponent(1 + r.nextInt(2), List.of(new FireworkExplosionComponent(
                FireworkExplosionComponent.Type.values()[r.nextInt(5)], IntList.of(colors[r.nextInt(colors.length)], colors[r.nextInt(colors.length)]),
                IntList.of(0xFFFFFF), true, true))));
        double x = CX + r.nextInt(60) - 30, z = CZ + r.nextInt(60) - 30;
        w.spawnEntity(new FireworkRocketEntity(w, x, CY + 2, z, fw));
    }

    /** Для тестов: сколько жителей в городе. */
    public static int countFolk(ServerWorld w) {
        return w.getEntitiesByClass(StarFolkEntity.class, new net.minecraft.util.math.Box(center()).expand(110), e -> true).size();
    }

    /** Для журнала/команд: зажжён ли маяк i. */
    public static boolean beaconLit(MinecraftServer s, int i) {
        return (StarfallState.get(s).beacons & (1 << i)) != 0;
    }

}
