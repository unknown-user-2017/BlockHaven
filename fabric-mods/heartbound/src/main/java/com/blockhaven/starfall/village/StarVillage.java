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
public class StarVillage extends Kit {
    public static final int R = 64;
    private StarVillage(ServerWorld w, BlockPos c, int y) {
        super(w, c, y, 0x5747L);
    }

    protected StarVillage(ServerWorld w, BlockPos c, int y, long seed) {
        super(w, c, y, seed);
    }

    /** Дальше этого радиуса дома не ставятся. */
    protected int maxRadius() { return R - 5; }

    protected int[] rings() { return new int[]{24, 31, 38, 45, 52}; }

    /** Здание для расстановки: размер (половины, без запаса) и как его строить. */
    protected record Lot(String id, int hw, int hd, double prefAngle, java.util.function.BiConsumer<Integer, Integer> build) {}

    /** Построить вокруг точки (x,z). Возвращает центр площади (уровень пола). */
    public static BlockPos build(ServerWorld w, BlockPos around) {
        int base = groundLevel(w, around);
        BlockPos center = new BlockPos(around.getX(), base, around.getZ());
        StarVillage v = new StarVillage(w, center, base);
        v.terrain();
        v.plaza();
        v.avenues();
        v.hedge();
        // ориентиры: север — обсерватория, юг — таверна, восток — башня чародейки, запад — пруд с причалом
        v.reserve(-15, -15, 15, 15);
        for (int[] a : new int[][]{{-2, -52, 2, -13}, {-2, 13, 2, 49}, {13, -2, 50, 2}, {-46, -2, -13, 2}}) v.reserve(a[0], a[1], a[2], a[3]);
        v.reserve(-6, -61, 6, -50);
        v.observatory(0, -55);
        v.reserve(-8, 49, 8, 62);
        v.tavern(0, 55);
        v.reserve(48, -7, 61, 7);
        v.tower(54, 0);
        v.reserve(-62, -12, -42, 12);
        v.pond(-52, 0);
        v.market();
        for (int[] g : new int[][]{{44, -44}, {44, 44}, {-44, 44}, {-44, -44}}) {
            v.reserve(g[0] - 4, g[1] - 4, g[0] + 4, g[1] + 4);
            v.guardTower(g[0], g[1]);
        }
        v.reserve(30, 26, 46, 38);
        v.pen(38, 32);
        v.reserve(-45, 33, -34, 47);
        v.windmill(-40, 40);
        v.reserve(-44, -42, -28, -26);
        v.orchard(-36, -34);
        v.reserve(28, -46, 40, -34);
        v.spiral(34, -40);
        // дома и мастерские расставляются сами вокруг площади, без наложений
        List<Lot> lots = new ArrayList<>();
        lots.add(new Lot("storehouse", 5, 5, -Math.PI / 2 + 0.4, (x, z) -> v.storehouse(x, z)));
        lots.add(new Lot("herbalist", 4, 4, -Math.PI / 4, (x, z) -> v.house9(x, z, Folk.HERBALIST, 0, Blocks.MOSS_BLOCK, Blocks.GREEN_TERRACOTTA, false, Theme.HERB)));
        lots.add(new Lot("smith", 4, 4, Math.PI / 5, (x, z) -> v.house9(x, z, Folk.SMITH, 0, Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_TILES, false, Theme.FORGE)));
        lots.add(new Lot("baker", 4, 4, -3 * Math.PI / 4, (x, z) -> v.house9(x, z, Folk.BAKER, 0, Blocks.SMOOTH_SANDSTONE, Blocks.ORANGE_TERRACOTTA, true, Theme.KITCHEN)));
        lots.add(new Lot("storyteller", 4, 4, 3 * Math.PI / 4, (x, z) -> v.house9(x, z, Folk.STORYTELLER, 0, Blocks.CALCITE, Blocks.PURPUR_BLOCK, true, Theme.BOOKS)));
        lots.add(new Lot("fisher", 4, 4, Math.PI - 0.5, (x, z) -> v.house9(x, z, Folk.FISHER, 0, Blocks.PRISMARINE_BRICKS, Blocks.DARK_PRISMARINE, false, Theme.FISH)));
        lots.add(new Lot("mason", 4, 4, -0.4, (x, z) -> v.house9(x, z, Folk.MASON, 0, Blocks.STONE_BRICKS, Blocks.DEEPSLATE_TILES, false, Theme.STONE)));
        lots.add(new Lot("shepherd", 4, 4, 0.6, (x, z) -> v.house9(x, z, Folk.SHEPHERD, 0, Blocks.BIRCH_PLANKS, Blocks.SPRUCE_PLANKS, false, Theme.WOOL)));
        lots.add(new Lot("farmer", 4, 4, 2.3, (x, z) -> v.house9(x, z, Folk.FARMER, 0, Blocks.OAK_PLANKS, Blocks.DARK_OAK_PLANKS, false, Theme.FARM)));
        lots.add(new Lot("bard", 4, 4, Math.PI / 2 + 0.5, (x, z) -> v.house9(x, z, Folk.BARD, 0, Blocks.PINK_TERRACOTTA, Blocks.CRIMSON_PLANKS, true, Theme.MUSIC)));
        lots.add(new Lot("library", 4, 4, -Math.PI / 2 - 0.45, (x, z) -> v.house9(x, z, Folk.LIBRARIAN, 0, Blocks.BIRCH_PLANKS, Blocks.DARK_OAK_PLANKS, true, Theme.LIBRARY)));
        lots.add(new Lot("barracks", 4, 4, 0.15, (x, z) -> v.house9(x, z, Folk.GUARD, 0, Blocks.STONE_BRICKS, Blocks.SPRUCE_PLANKS, true, Theme.BARRACKS)));
        lots.add(new Lot("school", 5, 4, -1.1, (x, z) -> v.school(x, z)));
        Block[][] fam = {{Blocks.WHITE_TERRACOTTA, Blocks.CHERRY_PLANKS}, {Blocks.LIGHT_BLUE_TERRACOTTA, Blocks.WARPED_PLANKS}, {Blocks.YELLOW_TERRACOTTA, Blocks.BRICKS}};
        double[] famA = {-1.9, 1.2, 2.8};
        for (int i = 0; i < 3; i++) {
            int fi = i;
            lots.add(new Lot("family" + i, 4, 4, famA[i], (x, z) -> v.house9(x, z, Folk.KID_BOY, fi, fam[fi][0], fam[fi][1], true, Theme.FAMILY)));
        }
        lots.add(new Lot("guest", 4, 4, -2.6, (x, z) -> v.house9(x, z, null, 0, Blocks.CHERRY_PLANKS, Blocks.PINK_TERRACOTTA, true, Theme.GUEST)));
        Block[] crops = {Blocks.WHEAT, Blocks.CARROTS, Blocks.POTATOES, Blocks.BEETROOTS, Blocks.WHEAT, Blocks.CARROTS};
        for (int i = 0; i < crops.length; i++) {
            Block crop = crops[i];
            lots.add(new Lot("garden" + i, 5, 4, 1.9 + i * 0.9, (x, z) -> v.garden(x - 4, z - 2, 9, crop)));
        }
        for (Lot l : lots) v.place(l);
        v.golemsAndPets();
        v.crystal(-12, -10, 14);
        v.crystal(12, 12, 15);
        v.crystal(-27, 0, 12);
        v.crystal(28, 16, 16);
        v.crystal(-8, 28, 13);
        v.crystal(34, -16, 15);
        v.crystal(-30, -48, 17);
        v.crystal(48, 22, 14);
        v.trees();
        v.flowers();
        v.joinFences();
        v.people.forEach(Runnable::run);
        com.blockhaven.starfall.StarfallMod.LOGGER.info("деревня: поставлено зданий {} из {}", v.placed, lots.size());
        return center;
    }

    protected int placed, guardTowers;

    /** Найти свободное место на одном из колец вокруг площади, поближе к желаемому направлению. */
    protected void place(Lot l) {
        int[] rings = rings();
        for (int r : rings) {
            int steps = (int) Math.ceil(2 * Math.PI * r / 3);
            for (int k = 0; k < steps; k++) {
                // 0, +1, −1, +2, −2… шагов от желаемого угла
                int off = (k + 1) / 2 * (k % 2 == 0 ? 1 : -1);
                double a = l.prefAngle() + off * (2 * Math.PI / steps);
                int x = (int) Math.round(Math.cos(a) * r), z = (int) Math.round(Math.sin(a) * r);
                Direction front = doorTowardsCenter(x, z);
                boolean ns = front.getAxis() == Direction.Axis.Z;
                int hx = ns ? l.hw() : l.hd(), hz = ns ? l.hd() : l.hw();
                int m = 2; // запас на клумбы и дорожку
                if (dist(Math.abs(x) + hx + m, Math.abs(z) + hz + m) > maxRadius()) continue;
                if (!reserve(x - hx - m, z - hz - m, x + hx + m, z + hz + m)) continue;
                l.build().accept(x, z);
                placed++;
                return;
            }
        }
        com.blockhaven.starfall.StarfallMod.LOGGER.info("деревня: не нашлось места для {}", l.id());
    }

    /**
     * Где строить: ищем рядом с точкой появления самое ровное место на суше (без гор и воды),
     * чтобы деревня не стояла на холме. Высоту берём из генератора — чанки не грузятся.
     */
    public static BlockPos findSite(ServerWorld w, BlockPos spawn) {
        var gen = w.getChunkManager().getChunkGenerator();
        var noise = w.getChunkManager().getNoiseConfig();
        long t0 = System.currentTimeMillis();
        // высоты считаем один раз на общей сетке с шагом 16, а кандидатов оцениваем по ней:
        // так в 20 раз меньше обращений к генератору (каждое — дорогой расчёт шума)
        final int SPAN = 192, STEP = 16, N = (SPAN + R) / STEP;
        int size = 2 * N + 1;
        int[][] floor = new int[size][size];
        boolean[][] wet = new boolean[size][size];
        for (int i = 0; i < size; i++) {
            for (int j = 0; j < size; j++) {
                int x = spawn.getX() + (i - N) * STEP, z = spawn.getZ() + (j - N) * STEP;
                int f = gen.getHeight(x, z, Heightmap.Type.OCEAN_FLOOR_WG, w, noise);
                floor[i][j] = f;
                wet[i][j] = f <= w.getSeaLevel(); // дно ниже моря — вода
            }
        }
        BlockPos best = spawn;
        double bestScore = Double.MAX_VALUE;
        for (int cx = -SPAN; cx <= SPAN; cx += 32) {
            for (int cz = -SPAN; cz <= SPAN; cz += 32) {
                int x0 = spawn.getX() + cx, z0 = spawn.getZ() + cz;
                List<Integer> hs = new ArrayList<>();
                int water = 0, n = 0;
                for (int dx = -R; dx <= R; dx += STEP) {
                    for (int dz = -R; dz <= R; dz += STEP) {
                        if (dist(dx, dz) > R + 2) continue;
                        int i = (cx + dx) / STEP + N, j = (cz + dz) / STEP + N;
                        if (wet[i][j]) water++;
                        hs.add(floor[i][j]);
                        n++;
                    }
                }
                double mean = hs.stream().mapToInt(Integer::intValue).average().orElse(0);
                double var = hs.stream().mapToDouble(h -> (h - mean) * (h - mean)).sum() / Math.max(1, n);
                double score = Math.sqrt(var) * 3 + water * 6.0 / Math.max(1, n) * 10 + Math.sqrt(cx * cx + cz * cz) * 0.015;
                if (mean > w.getSeaLevel() + 30) score += (mean - w.getSeaLevel() - 30) * 0.5; // не на горе
                if (score < bestScore) {
                    bestScore = score;
                    best = new BlockPos(x0, 0, z0);
                }
            }
        }
        com.blockhaven.starfall.StarfallMod.LOGGER.info("деревня: место {} (оценка {}, {} мс)", best.toShortString(),
                String.format(java.util.Locale.ROOT, "%.1f", bestScore), System.currentTimeMillis() - t0);
        return best;
    }

    /** Высота пола деревни: медиана земли (без деревьев и воды), не ниже уровня моря. */
    static int groundLevel(ServerWorld w, BlockPos c) {
        var gen = w.getChunkManager().getChunkGenerator();
        var noise = w.getChunkManager().getNoiseConfig();
        List<Integer> hs = new ArrayList<>();
        for (int dx = -R; dx <= R; dx += 8) {
            for (int dz = -R; dz <= R; dz += 8) {
                if (dist(dx, dz) > R) continue;
                hs.add(gen.getHeight(c.getX() + dx, c.getZ() + dz, Heightmap.Type.OCEAN_FLOOR_WG, w, noise));
            }
        }
        hs.sort(Integer::compare);
        int med = hs.get(hs.size() / 2);
        return Math.max(med, w.getSeaLevel() + 1);
    }

    // ------------------------------------------------------------------ рельеф

    private void terrain() {
        int edge = 14;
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
                int top = Math.max(natural, target) + 30;
                for (int yy = target; yy <= top; yy++) set(dx, yy - y, dz, Blocks.AIR);
                // засыпать ниже пола
                set(dx, target - 1 - y, dz, Blocks.GRASS_BLOCK);
                for (int yy = target - 2; yy >= target - 4; yy--) set(dx, yy - y, dz, Blocks.DIRT);
                for (int yy = target - 5; yy >= target - 30; yy--) {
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
        int pr = 12;
        for (int dx = -pr; dx <= pr; dx++) {
            for (int dz = -pr; dz <= pr; dz++) {
                double d = dist(dx, dz);
                if (d > pr + 0.4) continue;
                Block b;
                if (d > pr - 0.6) b = Blocks.PURPUR_BLOCK;
                else if (d > pr - 1.6) b = Blocks.POLISHED_DEEPSLATE;
                else if (inStar(dx, dz, pr - 1.8, 4.2)) b = Blocks.SMOOTH_QUARTZ;
                else b = (dx * 7 + dz * 13) % 11 == 0 ? Blocks.SEA_LANTERN : Blocks.LAPIS_BLOCK;
                set(dx, -1, dz, b);
            }
        }
        // фонтан: чаша с водой вокруг обелиска
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                double d = dist(dx, dz);
                if (d >= 1.5 && d < 3.5) {
                    set(dx, -2, dz, Blocks.CALCITE);
                    setUpdate(dx, -1, dz, Blocks.WATER.getDefaultState());
                } else if (d >= 3.5 && d < 4.4) {
                    set(dx, -1, dz, Blocks.CALCITE);
                    set(dx, 0, dz, Blocks.QUARTZ_SLAB);
                }
            }
        }
        set(0, -1, 0, Blocks.SEA_LANTERN);
        set(0, 0, 0, Blocks.CHISELED_QUARTZ_BLOCK);
        set(0, 1, 0, Blocks.QUARTZ_PILLAR);
        set(0, 2, 0, Blocks.QUARTZ_PILLAR);
        set(0, 3, 0, Blocks.AMETHYST_BLOCK);
        set(0, 4, 0, Blocks.AMETHYST_BLOCK);
        set(0, 5, 0, Blocks.END_ROD);
        for (Direction d : Direction.Type.HORIZONTAL) {
            set(d.getOffsetX(), 3, d.getOffsetZ(), Blocks.AMETHYST_CLUSTER.getDefaultState().with(AmethystClusterBlock.FACING, d));
            set(d.getOffsetX(), 0, d.getOffsetZ(), Blocks.QUARTZ_STAIRS.getDefaultState().with(StairsBlock.FACING, d.getOpposite()));
            // струи фонтана
            setUpdate(d.getOffsetX() * 2, 1, d.getOffsetZ() * 2, Blocks.WATER.getDefaultState());
            set(d.getOffsetX() * 2, 0, d.getOffsetZ() * 2, Blocks.CALCITE);
        }
        // клумбы с азалией и скамейки
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4 + Math.PI / 8;
            int bx = (int) Math.round(Math.cos(a) * 7.5), bz = (int) Math.round(Math.sin(a) * 7.5);
            if (i % 2 == 0) {
                set(bx, -1, bz, Blocks.MOSS_BLOCK);
                set(bx, 0, bz, Blocks.FLOWERING_AZALEA);
            } else {
                Direction face = Math.abs(bx) > Math.abs(bz) ? (bx > 0 ? Direction.EAST : Direction.WEST) : (bz > 0 ? Direction.SOUTH : Direction.NORTH);
                Direction side = face.rotateYClockwise();
                for (int k = -1; k <= 1; k++) {
                    set(bx + side.getOffsetX() * k, 0, bz + side.getOffsetZ() * k,
                            Blocks.SPRUCE_STAIRS.getDefaultState().with(StairsBlock.FACING, face));
                }
            }
        }
        // фонари вокруг площади
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6 + Math.PI / 12;
            lamp((int) Math.round(Math.cos(a) * (pr + 1.5)), (int) Math.round(Math.sin(a) * (pr + 1.5)), i % 2 == 0);
        }
    }


    // ------------------------------------------------------------------ дорожки

    /** Четыре проспекта от площади: к обсерватории, таверне, башне и пруду. */
    private void avenues() {
        int[][] dirs = {{1, 0, 49}, {-1, 0, 43}, {0, 1, 49}, {0, -1, 51}};
        for (int[] d : dirs) {
            int len = d[2];
            for (int i = 12; i <= len; i++) {
                for (int s = -1; s <= 1; s++) {
                    int x = d[0] * i + (d[0] == 0 ? s : 0), z = d[1] * i + (d[1] == 0 ? s : 0);
                    set(x, -1, z, s == 0 && i % 5 == 0 ? Blocks.SEA_LANTERN : (s == 0 ? Blocks.DIRT_PATH
                            : ((x * 31 + z * 17) & 3) == 0 ? Blocks.COARSE_DIRT : Blocks.DIRT_PATH));
                    set(x, 0, z, Blocks.AIR);
                }
                if (i % 6 == 3 && i < len - 1 && i > 14) {
                    for (int sgn : new int[]{-2, 2}) {
                        int sx = d[0] == 0 ? sgn : 0, sz = d[1] == 0 ? sgn : 0;
                        lampAt(d[0] * i + sx, d[1] * i + sz);
                    }
                }
            }
        }
    }

    /** Дорожка-«г» от точки до точки; кладётся только на траву. */
    private void path(int x1, int z1, int x2, int z2) {
        int x = x1, z = z1;
        while (x != x2) { pathAt(x, z); x += Integer.signum(x2 - x); }
        while (z != z2) { pathAt(x, z); z += Integer.signum(z2 - z); }
        pathAt(x, z);
    }


    /**
     * Ворота: не по осям (там стоят обсерватория, таверна, башня и пруд), а сбоку от них.
     * {направление, сдвиг вбок, глубина, где дорожка сворачивает к проспекту}.
     */
    private static final Object[][] GATES = {
            {Direction.EAST, 11, 44}, {Direction.WEST, 16, 38}, {Direction.SOUTH, 12, 44}, {Direction.NORTH, 10, 46}};

    /** Ворота деревни относительно центра: {x, z, направление внутрь по x, по z} (для проверок). */
    public static List<int[]> gateOffsets() {
        List<int[]> out = new ArrayList<>();
        for (Object[] g : GATES) {
            Direction d = (Direction) g[0];
            int[] p = gatePos(d, (Integer) g[1]);
            out.add(new int[]{p[0], p[1], -d.getOffsetX(), -d.getOffsetZ()});
        }
        return out;
    }

    private static int[] gatePos(Direction d, int lat) {
        double r = R - 1.5;
        Direction side = d.rotateYClockwise();
        double along = Math.sqrt(r * r - lat * lat);
        return new int[]{(int) Math.round(d.getOffsetX() * along + side.getOffsetX() * lat),
                (int) Math.round(d.getOffsetZ() * along + side.getOffsetZ() * lat), (int) Math.round(along)};
    }

    /** Живая изгородь из цветущей азалии по краю деревни, с воротами и дорожками к ним. */
    private void hedge() {
        double r = R - 1.5;
        List<int[]> gates = new ArrayList<>();
        for (Object[] g : GATES) gates.add(gatePos((Direction) g[0], (Integer) g[1]));
        for (int dx = -R; dx <= R; dx++) {
            for (int dz = -R; dz <= R; dz++) {
                double d = dist(dx, dz);
                if (d < r - 0.5 || d > r + 0.5) continue;
                boolean gap = false;
                for (int[] g : gates) if (Math.abs(dx - g[0]) <= 2 && Math.abs(dz - g[1]) <= 2) gap = true;
                if (gap) continue;
                BlockState leaf = ((dx * 13 + dz * 7) % 5 == 0 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES)
                        .getDefaultState().with(LeavesBlock.PERSISTENT, true);
                set(dx, 0, dz, leaf);
                set(dx, 1, dz, leaf);
            }
        }
        for (Object[] g : GATES) {
            Direction d = (Direction) g[0];
            int lat = (Integer) g[1], turn = (Integer) g[2];
            int[] gp = gatePos(d, lat);
            int gx = gp[0], gz = gp[1], along = gp[2];
            Direction side = d.rotateYClockwise();
            // арка
            for (int s = -3; s <= 3; s += 6) {
                int px = gx + side.getOffsetX() * s, pz = gz + side.getOffsetZ() * s;
                for (int yy = 0; yy < 4; yy++) set(px, yy, pz, Blocks.CHISELED_QUARTZ_BLOCK);
                set(px, 4, pz, Blocks.SOUL_LANTERN);
            }
            for (int s = -3; s <= 3; s++) {
                int px = gx + side.getOffsetX() * s, pz = gz + side.getOffsetZ() * s;
                set(px, 4, pz, Math.abs(s) == 3 ? Blocks.SOUL_LANTERN : Blocks.PURPUR_SLAB);
                if (Math.abs(s) <= 2) { set(px, 0, pz, Blocks.AIR); set(px, 1, pz, Blocks.AIR); }
            }
            set(gx, 5, gz, Blocks.AMETHYST_BLOCK);
            set(gx, 6, gz, Blocks.END_ROD);
            // дорожка: от ворот прямо внутрь, потом вбок к проспекту
            for (int i = turn; i <= along + 2; i++) {
                for (int s = -1; s <= 1; s++) {
                    int x = d.getOffsetX() * i + side.getOffsetX() * (lat + s), z = d.getOffsetZ() * i + side.getOffsetZ() * (lat + s);
                    set(x, 0, z, Blocks.AIR);
                    set(x, 1, z, Blocks.AIR);
                    pathAt(x, z);
                }
                if (i % 7 == 3 && i < along - 2) lampAt(d.getOffsetX() * i + side.getOffsetX() * (lat + 2), d.getOffsetZ() * i + side.getOffsetZ() * (lat + 2));
            }
            for (int l = 0; l <= lat + 1; l++) {
                for (int s = -1; s <= 1; s++) {
                    int x = d.getOffsetX() * (turn + s) + side.getOffsetX() * l, z = d.getOffsetZ() * (turn + s) + side.getOffsetZ() * l;
                    set(x, 0, z, Blocks.AIR);
                    pathAt(x, z);
                }
            }
            // полосы закрыты для домов (с запасом в блок)
            int ax = d.getOffsetX() * (turn - 2) + side.getOffsetX() * (lat - 2), az = d.getOffsetZ() * (turn - 2) + side.getOffsetZ() * (lat - 2);
            int bx = d.getOffsetX() * (along + 3) + side.getOffsetX() * (lat + 3), bz = d.getOffsetZ() * (along + 3) + side.getOffsetZ() * (lat + 3);
            claim(ax, az, bx, bz);
            int cx2 = d.getOffsetX() * (turn - 2), cz2 = d.getOffsetZ() * (turn - 2);
            int ex = d.getOffsetX() * (turn + 2) + side.getOffsetX() * lat, ez = d.getOffsetZ() * (turn + 2) + side.getOffsetZ() * lat;
            claim(cx2, cz2, ex, ez);
        }
    }

    // ------------------------------------------------------------------ дома








    /** Дорожка «лесенкой» к площади. */
    protected void pathToPlaza(int x, int z) {
        int guard = 0;
        while (dist(x, z) > 12.5 && guard++ < 80) {
            pathAt(x, z);
            if (Math.abs(x) <= 1 || Math.abs(z) <= 1) break; // вышли на проспект
            if (Math.abs(x) > Math.abs(z)) x -= Integer.signum(x); else z -= Integer.signum(z);
        }
        pathAt(x, z);
    }


    protected BlockState jobBlock(Folk f) {
        return switch (f) {
            case HERBALIST -> Blocks.BREWING_STAND.getDefaultState();
            case SMITH -> Blocks.ANVIL.getDefaultState();
            case BAKER -> Blocks.SMOKER.getDefaultState();
            case STORYTELLER -> Blocks.LECTERN.getDefaultState();
            case FISHER -> Blocks.BARREL.getDefaultState();
            case MASON -> Blocks.STONECUTTER.getDefaultState();
            case SHEPHERD -> Blocks.LOOM.getDefaultState();
            case ENCHANTER -> Blocks.ENCHANTING_TABLE.getDefaultState();
            case KID_BOY, KID_GIRL -> Blocks.NOTE_BLOCK.getDefaultState();
            default -> Blocks.CARTOGRAPHY_TABLE.getDefaultState();
        };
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

    protected List<ItemStack> houseLoot(Folk f) {
        List<ItemStack> l = new ArrayList<>(List.of(s(Items.EMERALD, 4 + rnd.nextInt(5)), s(Items.BREAD, 4)));
        if (f == null) { // гостевой дом: всё для первой ночи
            l.addAll(List.of(s(Items.TORCH, 32), s(Items.COOKED_PORKCHOP, 8), s(Items.STONE_SWORD, 1), s(Items.WHITE_BED, 1)));
            return l;
        }
        switch (f) {
            case MASON -> l.addAll(List.of(s(Items.STONE_BRICKS, 32), s(Items.CHISELED_STONE_BRICKS, 8), s(Items.IRON_PICKAXE, 1)));
            case SHEPHERD -> l.addAll(List.of(s(Items.WHITE_WOOL, 16), s(Items.SHEARS, 1), s(Items.WHEAT, 12)));
            case ENCHANTER -> l.addAll(List.of(s(Items.LAPIS_LAZULI, 24), s(Items.BOOK, 8), s(Items.EXPERIENCE_BOTTLE, 6)));
            case INNKEEPER -> l.addAll(List.of(s(Items.HONEY_BOTTLE, 4), s(Items.CAKE, 1), s(Items.COOKED_BEEF, 8)));
            case GUARD, GUARD_F -> l.addAll(List.of(s(Items.ARROW, 24), s(Items.BOW, 1), s(Items.SHIELD, 1), s(Items.TORCH, 16)));
            case KID_BOY, KID_GIRL -> l.addAll(List.of(s(Items.COOKIE, 8), s(Items.SNOWBALL, 8), s(Items.SPYGLASS, 1), s(Items.MUSIC_DISC_CAT, 1)));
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


    // ------------------------------------------------------------------ таверна «Падающая звезда»

    private void tavern(int tx, int tz) {
        Frame f = new Frame(tx, tz, Direction.NORTH);
        int hw = 6, hd = 5, h = 8;
        for (int lx = -hw; lx <= hw; lx++) {
            for (int lz = -hd; lz <= hd; lz++) {
                boolean edge = Math.abs(lx) == hw || Math.abs(lz) == hd;
                lset(f, lx, -1, lz, edge ? Blocks.STONE_BRICKS : Blocks.DARK_OAK_PLANKS);
                for (int yy = 0; yy < h; yy++) {
                    BlockState s;
                    if (!edge) s = Blocks.AIR.getDefaultState();
                    else if ((Math.abs(lx) == hw && Math.abs(lz) == hd) || (Math.abs(lz) == hd && lx % 4 == 0 && lx != 0) || (Math.abs(lx) == hw && lz == 0))
                        s = Blocks.STRIPPED_DARK_OAK_LOG.getDefaultState();
                    else if (yy == 0) s = Blocks.STONE_BRICKS.getDefaultState();
                    else if (yy == 4) s = Blocks.STRIPPED_DARK_OAK_WOOD.getDefaultState();
                    else if ((yy == 2 || yy == 6) && ((Math.abs(lz) == hd && Math.abs(lx) % 4 == 2) || (Math.abs(lx) == hw && Math.abs(lz) == 2)))
                        s = Blocks.YELLOW_STAINED_GLASS.getDefaultState();
                    else s = Blocks.WHITE_TERRACOTTA.getDefaultState();
                    lset(f, lx, yy, lz, s);
                }
                if (!edge) lset(f, lx, 4, lz, Blocks.DARK_OAK_PLANKS);
            }
        }
        // двускатная крыша вдоль длинной стороны
        for (int k = 0; k <= hd + 1; k++) {
            int r = hd + 1 - k;
            for (int lx = -hw - 1; lx <= hw + 1; lx++) {
                int yy = h + k;
                if (r == 0) { lset(f, lx, yy, 0, Blocks.DARK_OAK_PLANKS); continue; }
                lset(f, lx, yy, -r, Blocks.DARK_OAK_STAIRS.getDefaultState().with(StairsBlock.FACING, f.back()));
                lset(f, lx, yy, r, Blocks.DARK_OAK_STAIRS.getDefaultState().with(StairsBlock.FACING, f.front()));
                if (Math.abs(lx) <= hw) for (int z = -r + 1; z <= r - 1; z++) {
                    lset(f, lx, yy, z, Math.abs(lx) == hw ? Blocks.WHITE_TERRACOTTA : Blocks.AIR);
                }
            }
        }
        lset(f, 0, h + 3, -hd + 1, Blocks.AIR);
        for (int lx = -hw + 1; lx <= hw - 1; lx++) lset(f, lx, h, 0, Blocks.AIR);
        lset(f, 0, h + hd + 2, 0, Blocks.END_ROD);
        // вход с двойной дверью, фонари и скамейки снаружи
        BlockState d1 = Blocks.DARK_OAK_DOOR.getDefaultState().with(DoorBlock.FACING, Direction.SOUTH);
        lset(f, 0, 0, -hd, d1.with(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        lset(f, 0, 1, -hd, d1.with(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        lset(f, 0, 2, -hd, Blocks.WHITE_TERRACOTTA);
        lset(f, 0, 3, -hd - 1, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        lset(f, 0, 3, -hd, Blocks.DARK_OAK_PLANKS);
        for (int lx : new int[]{-3, 3}) {
            lset(f, lx, 0, -hd - 1, Blocks.DARK_OAK_STAIRS.getDefaultState().with(StairsBlock.FACING, f.back()));
            lset(f, lx + Integer.signum(lx), 0, -hd - 1, Blocks.DARK_OAK_STAIRS.getDefaultState().with(StairsBlock.FACING, f.back()));
            lset(f, lx, 0, -hd - 3, Blocks.SPRUCE_FENCE);
            lset(f, lx, 1, -hd - 3, Blocks.SPRUCE_FENCE);
            lset(f, lx, 2, -hd - 3, Blocks.LANTERN);
        }
        // зал: стойка, бочки с едой, очаг, столы
        for (int lx = -4; lx <= 4; lx++) {
            lset(f, lx, 0, 2, lx == 0 ? Blocks.SPRUCE_FENCE_GATE.getDefaultState().with(FenceGateBlock.FACING, Direction.WEST)
                    : Blocks.STRIPPED_SPRUCE_WOOD.getDefaultState());
        }
        lset(f, -3, 1, 2, Blocks.CAKE);
        lset(f, 2, 1, 2, Blocks.BREWING_STAND);
        lset(f, 4, 1, 2, Blocks.LANTERN);
        lset(f, -4, 1, 2, pot(1));
        List<List<ItemStack>> food = List.of(
                List.of(s(Items.BREAD, 16), s(Items.COOKED_CHICKEN, 8), s(Items.APPLE, 8)),
                List.of(s(Items.MUSHROOM_STEW, 1), s(Items.RABBIT_STEW, 1), s(Items.BEETROOT_SOUP, 1), s(Items.HONEY_BOTTLE, 4)),
                List.of(s(Items.COOKIE, 16), s(Items.PUMPKIN_PIE, 4), s(Items.SWEET_BERRIES, 16)),
                List.of(s(Items.MILK_BUCKET, 1), s(Items.GLOW_BERRIES, 8), s(Items.BAKED_POTATO, 12)));
        int[] bx = {-4, -2, 2, 4};
        for (int i = 0; i < bx.length; i++) {
            lset(f, bx[i], 0, 4, Blocks.BARREL.getDefaultState().with(BarrelBlock.FACING, f.front()));
            fill(at(f.x(bx[i], 4), 0, f.z(bx[i], 4)), food.get(i));
            lset(f, bx[i], 1, 4, Blocks.BARREL.getDefaultState().with(BarrelBlock.FACING, f.front()));
        }
        lset(f, 0, 0, 4, Blocks.SMOKER.getDefaultState().with(net.minecraft.block.AbstractFurnaceBlock.FACING, f.front()));
        lset(f, 1, 0, 4, Blocks.WATER_CAULDRON.getDefaultState().with(LeveledCauldronBlock.LEVEL, 3));
        lset(f, -1, 0, 4, Blocks.CRAFTING_TABLE);
        // очаг у западной стены с трубой
        lset(f, -hw + 1, -1, -2, Blocks.BRICKS);
        lset(f, -hw + 1, 0, -2, Blocks.CAMPFIRE);
        lset(f, -hw + 1, 0, -3, Blocks.BRICKS);
        lset(f, -hw + 1, 0, -1, Blocks.BRICKS);
        lset(f, -hw + 1, 1, -3, Blocks.BRICK_WALL);
        lset(f, -hw + 1, 1, -1, Blocks.BRICK_WALL);
        lset(f, -hw + 1, 2, -2, Blocks.BRICKS);
        lset(f, -hw + 1, 3, -2, Blocks.BRICKS);
        for (int yy = 4; yy <= h + 4; yy++) lset(f, -hw, yy, -2, Blocks.BRICKS);
        lset(f, -hw, h + 5, -2, Blocks.CAMPFIRE);
        // столы со стульями
        for (int[] t : new int[][]{{-2, -2}, {3, -2}, {3, 0}, {-2, 0}}) {
            lset(f, t[0], 0, t[1], Blocks.DARK_OAK_SLAB.getDefaultState().with(SlabBlock.TYPE, net.minecraft.block.enums.SlabType.TOP));
            lset(f, t[0], 1, t[1], Blocks.CANDLE.getDefaultState().with(CandleBlock.LIT, true).with(CandleBlock.CANDLES, 2));
            lset(f, t[0] - 1, 0, t[1], Blocks.SPRUCE_STAIRS.getDefaultState().with(StairsBlock.FACING, f.side().getOpposite()));
            lset(f, t[0] + 1, 0, t[1], Blocks.SPRUCE_STAIRS.getDefaultState().with(StairsBlock.FACING, f.side()));
        }
        for (int lx : new int[]{-3, 0, 3}) lset(f, lx, 3, -1, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        // второй этаж — комнаты для гостей
        for (int yy = 0; yy <= 4; yy++) lset(f, hw - 1, yy, -hd + 1, Blocks.LADDER.getDefaultState().with(LadderBlock.FACING, f.side().getOpposite()));
        for (int i = 0; i < 4; i++) {
            int lx = -4 + i * 2 + (i >= 2 ? 1 : 0);
            BlockState bs = (i % 2 == 0 ? Blocks.RED_BED : Blocks.PURPLE_BED).getDefaultState().with(BedBlock.FACING, f.back());
            lset(f, lx, 5, 4, bs.with(BedBlock.PART, BedPart.HEAD));
            lset(f, lx, 5, 3, bs.with(BedBlock.PART, BedPart.FOOT));
        }
        for (int lx = -4; lx <= 4; lx++) lset(f, lx, 5, 0, Blocks.RED_CARPET);
        lset(f, -4, 5, -3, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, f.back()));
        fill(at(f.x(-4, -3), 5, f.z(-4, -3)), houseLoot(Folk.INNKEEPER));
        lset(f, 0, 7, 0, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        lset(f, -3, 7, 3, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        lset(f, 3, 7, 3, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        BlockPos home = at(tx, 0, tz);
        people.add(() -> StarFolkEntity.spawn(w, Folk.INNKEEPER, at(f.x(1, 3), 0, f.z(1, 3)), home));
    }

    // ------------------------------------------------------------------ башня чародейки

    private void tower(int ox, int oz) {
        double rr = 4.4;
        int h = 12;
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                double d = dist(dx, dz);
                if (d > rr) continue;
                set(ox + dx, -1, oz + dz, d > rr - 1 ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.PURPUR_BLOCK);
                for (int yy = 0; yy < h; yy++) {
                    if (d > rr - 1) {
                        boolean win = (yy % 5 == 2 || yy % 5 == 3) && (dx == 0 || dz == 0 || Math.abs(dx) == Math.abs(dz));
                        set(ox + dx, yy, oz + dz, win ? Blocks.PURPLE_STAINED_GLASS : (yy % 5 == 0 ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.DEEPSLATE_BRICKS));
                    } else set(ox + dx, yy, oz + dz, Blocks.AIR);
                }
                if (d <= rr - 1) set(ox + dx, 5, oz + dz, Blocks.DARK_OAK_PLANKS);
                set(ox + dx, h, oz + dz, d > rr - 1 ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.DARK_OAK_PLANKS);
            }
        }
        // конусная крыша
        for (int k = 0; k <= 6; k++) {
            double r = 5.2 - k * 0.85;
            for (int dx = -6; dx <= 6; dx++) for (int dz = -6; dz <= 6; dz++) {
                double d = dist(dx, dz);
                if (d <= r && d > r - 1.3) set(ox + dx, h + 1 + k, oz + dz, k % 2 == 0 ? Blocks.PURPLE_TERRACOTTA : Blocks.MAGENTA_TERRACOTTA);
            }
        }
        set(ox, h + 8, oz, Blocks.AMETHYST_BLOCK);
        set(ox, h + 9, oz, Blocks.END_ROD);
        // лестница по восточной стене
        for (int yy = 0; yy <= 5; yy++) set(ox + 3, yy, oz, Blocks.LADDER.getDefaultState().with(LadderBlock.FACING, Direction.WEST));
        // первый этаж: стол зачарований в кольце книжных полок
        set(ox, 0, oz, Blocks.ENCHANTING_TABLE);
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            if (Math.max(Math.abs(dx), Math.abs(dz)) != 2) continue;
            if (dz == 0 && dx == -2) continue; // проход от двери
            if (dz == 0 && dx == 2) continue;  // к лестнице
            set(ox + dx, 0, oz + dz, Blocks.BOOKSHELF);
            if ((dx + dz) % 2 == 0) set(ox + dx, 1, oz + dz, Blocks.BOOKSHELF);
            else set(ox + dx, 1, oz + dz, Blocks.CANDLE.getDefaultState().with(CandleBlock.LIT, true).with(CandleBlock.CANDLES, 3));
        }
        set(ox, 4, oz, Blocks.SOUL_LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        // второй этаж: спальня и сундук
        BlockState bed = Blocks.PURPLE_BED.getDefaultState().with(BedBlock.FACING, Direction.NORTH);
        set(ox - 1, 6, oz - 2, bed.with(BedBlock.PART, BedPart.HEAD));
        set(ox - 1, 6, oz - 1, bed.with(BedBlock.PART, BedPart.FOOT));
        set(ox + 1, 6, oz + 2, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, Direction.NORTH));
        fill(at(ox + 1, 6, oz + 2), houseLoot(Folk.ENCHANTER));
        set(ox - 2, 6, oz + 1, Blocks.LECTERN);
        set(ox, 6, oz + 2, Blocks.AMETHYST_CLUSTER.getDefaultState().with(AmethystClusterBlock.FACING, Direction.UP));
        set(ox, 11, oz, Blocks.SOUL_LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        // дверь на запад
        BlockState d = Blocks.CRIMSON_DOOR.getDefaultState().with(DoorBlock.FACING, Direction.EAST);
        set(ox - 4, 0, oz, d.with(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        set(ox - 4, 1, oz, d.with(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        set(ox - 4, -1, oz, Blocks.POLISHED_BLACKSTONE_BRICKS);
        // вокруг — светящиеся грибы и аметист
        for (int i = 0; i < 10; i++) {
            double a = i * Math.PI / 5 + 0.3;
            int dx = (int) Math.round(Math.cos(a) * 6), dz = (int) Math.round(Math.sin(a) * 6);
            if (!get(ox + dx, -1, oz + dz).isOf(Blocks.GRASS_BLOCK)) continue;
            set(ox + dx, -1, oz + dz, Blocks.MOSS_BLOCK);
            set(ox + dx, 0, oz + dz, i % 3 == 0 ? Blocks.AMETHYST_CLUSTER.getDefaultState() : (i % 3 == 1 ? Blocks.SHROOMLIGHT.getDefaultState() : Blocks.FLOWERING_AZALEA.getDefaultState()));
        }
        BlockPos home = at(ox, 0, oz);
        people.add(() -> StarFolkEntity.spawn(w, Folk.ENCHANTER, home.add(-1, 0, 1), home));
    }

    // ------------------------------------------------------------------ пруд с причалом и лодками

    private void pond(int px, int pz) {
        double rx = 7, rz = 9;
        for (int dx = -10; dx <= 10; dx++) {
            for (int dz = -12; dz <= 12; dz++) {
                double n = Math.sqrt((dx / rx) * (dx / rx) + (dz / rz) * (dz / rz));
                if (n > 1.22) continue;
                if (n > 1.0) {
                    set(px + dx, -1, pz + dz, Blocks.SAND);
                    if (n < 1.1 && rnd.nextInt(5) == 0) {
                        for (int yy = 0; yy < 2 + rnd.nextInt(2); yy++) set(px + dx, yy, pz + dz, Blocks.SUGAR_CANE);
                    }
                    continue;
                }
                int depth = n < 0.5 ? 4 : n < 0.8 ? 3 : 2;
                for (int yy = -1; yy >= -depth; yy--) set(px + dx, yy, pz + dz, Blocks.WATER);
                set(px + dx, -depth - 1, pz + dz, rnd.nextInt(4) == 0 ? Blocks.CLAY : Blocks.SAND);
                if (depth >= 3 && rnd.nextInt(5) == 0) set(px + dx, -depth, pz + dz, Blocks.SEAGRASS);
                for (int yy = 0; yy < 3; yy++) set(px + dx, yy, pz + dz, Blocks.AIR);
                if (n > 0.6 && rnd.nextInt(9) == 0 && Math.abs(dz) > 1) set(px + dx, 0, pz + dz, Blocks.LILY_PAD);
            }
        }
        // причал с востока
        for (int dx = 0; dx <= 8; dx++) {
            int x = px + (int) rx + 1 - dx;
            for (int s = -1; s <= 1; s++) set(x, -1, pz + s, Blocks.SPRUCE_PLANKS);
            set(x, -2, pz, Blocks.SPRUCE_LOG);
            if (dx % 3 == 0) {
                set(x, 0, pz - 2, Blocks.SPRUCE_FENCE);
                set(x, 0, pz + 2, Blocks.SPRUCE_FENCE);
                set(x, -1, pz - 2, Blocks.SPRUCE_LOG);
                set(x, -1, pz + 2, Blocks.SPRUCE_LOG);
                if (dx % 6 == 0) {
                    set(x, 1, pz - 2, Blocks.LANTERN);
                    set(x, 1, pz + 2, Blocks.LANTERN);
                }
            }
        }
        set(px - 1, 0, pz, Blocks.BARREL);
        fill(at(px - 1, 0, pz), List.of(s(Items.COD, 8), s(Items.SALMON, 6), s(Items.FISHING_ROD, 1)));
        set(px, 0, pz + 1, Blocks.SPRUCE_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.EAST));
        // лодки у причала
        int[][] boats = {{px + 3, pz - 3}, {px + 1, pz + 3}};
        for (int[] b : boats) {
            BlockPos bp = at(b[0], -1, b[1]);
            people.add(() -> {
                var boat = net.minecraft.entity.EntityType.BOAT.create(w);
                if (boat == null) return;
                boat.refreshPositionAndAngles(bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5, rnd.nextInt(360), 0);
                boat.setVariant(rnd.nextBoolean() ? net.minecraft.entity.vehicle.BoatEntity.Type.CHERRY : net.minecraft.entity.vehicle.BoatEntity.Type.SPRUCE);
                w.spawnEntity(boat);
            });
        }
    }

    // ------------------------------------------------------------------ рынок

    private void market() {
        int[][] at = {{11, -11}, {11, 11}, {-11, 11}, {-11, -11}};
        Block[] colors = {Blocks.RED_WOOL, Blocks.LIGHT_BLUE_WOOL, Blocks.YELLOW_WOOL, Blocks.PURPLE_WOOL};
        for (int i = 0; i < at.length; i++) {
            Frame f = new Frame(at[i][0], at[i][1], doorTowardsCenter(at[i][0], at[i][1]));
            for (int lx = -2; lx <= 2; lx++) for (int lz = -1; lz <= 1; lz++) lset(f, lx, -1, lz, Blocks.SPRUCE_PLANKS);
            for (int lx : new int[]{-2, 2}) for (int lz : new int[]{-1, 1}) for (int yy = 0; yy < 3; yy++) lset(f, lx, yy, lz, Blocks.SPRUCE_FENCE);
            for (int lx = -2; lx <= 2; lx++) for (int lz = -2; lz <= 1; lz++) {
                lset(f, lx, 3, lz, (lx & 1) == 0 ? colors[i] : Blocks.WHITE_WOOL);
            }
            // прилавок
            for (int lx = -1; lx <= 1; lx++) lset(f, lx, 0, -1, Blocks.SPRUCE_SLAB.getDefaultState().with(SlabBlock.TYPE, net.minecraft.block.enums.SlabType.TOP));
            lset(f, 0, 2, -1, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
            lset(f, -1, 0, 1, Blocks.BARREL.getDefaultState().with(BarrelBlock.FACING, Direction.UP));
            lset(f, 1, 0, 1, Blocks.BARREL.getDefaultState().with(BarrelBlock.FACING, Direction.UP));
            switch (i) {
                case 0 -> { // фрукты
                    lset(f, -1, 1, -1, Blocks.MELON);
                    lset(f, 1, 1, -1, Blocks.PUMPKIN);
                    fill(at(f.x(-1, 1), 0, f.z(-1, 1)), List.of(s(Items.APPLE, 10), s(Items.MELON_SLICE, 16), s(Items.SWEET_BERRIES, 12)));
                }
                case 1 -> { // рыба и сети
                    lset(f, -1, 1, -1, Blocks.SPRUCE_TRAPDOOR);
                    lset(f, 1, 1, -1, Blocks.SEA_PICKLE);
                    fill(at(f.x(-1, 1), 0, f.z(-1, 1)), List.of(s(Items.COOKED_COD, 8), s(Items.COOKED_SALMON, 8), s(Items.KELP, 16)));
                }
                case 2 -> { // цветы
                    lset(f, -1, 1, -1, pot(0));
                    lset(f, 0, 1, -1, pot(1));
                    lset(f, 1, 1, -1, pot(2));
                    fill(at(f.x(-1, 1), 0, f.z(-1, 1)), List.of(s(Items.CORNFLOWER, 8), s(Items.PINK_TULIP, 8), s(Items.BONE_MEAL, 16)));
                }
                default -> { // кристаллы
                    lset(f, -1, 1, -1, Blocks.AMETHYST_CLUSTER);
                    lset(f, 1, 1, -1, Blocks.LARGE_AMETHYST_BUD);
                    fill(at(f.x(-1, 1), 0, f.z(-1, 1)), List.of(s(Items.AMETHYST_SHARD, 12), s(ModContent.STAR_DUST, 4), s(Items.GLOWSTONE_DUST, 8)));
                }
            }
        }
    }

    // ------------------------------------------------------------------ загон, мельница, башни, сад

    private void pen(int px, int pz) {
        int hw = 5, hd = 4;
        for (int dx = -hw; dx <= hw; dx++) for (int dz = -hd; dz <= hd; dz++) {
            boolean edge = Math.abs(dx) == hw || Math.abs(dz) == hd;
            set(px + dx, -1, pz + dz, Blocks.GRASS_BLOCK);
            set(px + dx, 0, pz + dz, edge ? Blocks.OAK_FENCE.getDefaultState() : Blocks.AIR.getDefaultState());
            set(px + dx, 1, pz + dz, Blocks.AIR);
        }
        set(px - hw, 0, pz, Blocks.OAK_FENCE_GATE.getDefaultState().with(FenceGateBlock.FACING, Direction.WEST));
        set(px - hw - 1, -1, pz, Blocks.DIRT_PATH);
        set(px + hw - 1, 0, pz - hd + 1, Blocks.HAY_BLOCK);
        set(px + hw - 1, 0, pz - hd + 2, Blocks.HAY_BLOCK);
        set(px + hw - 1, 1, pz - hd + 1, Blocks.HAY_BLOCK);
        set(px + hw - 1, 0, pz + hd - 1, Blocks.WATER_CAULDRON.getDefaultState().with(LeveledCauldronBlock.LEVEL, 3));
        for (int[] l : new int[][]{{-hw, -hd}, {hw, -hd}, {-hw, hd}, {hw, hd}}) set(px + l[0], 1, pz + l[1], Blocks.LANTERN);
        net.minecraft.util.DyeColor[] cols = {net.minecraft.util.DyeColor.WHITE, net.minecraft.util.DyeColor.PINK, net.minecraft.util.DyeColor.LIGHT_BLUE,
                net.minecraft.util.DyeColor.WHITE, net.minecraft.util.DyeColor.PURPLE};
        for (int i = 0; i < cols.length; i++) {
            BlockPos sp = at(px - 2 + i, 0, pz + (i % 2 == 0 ? -1 : 1));
            net.minecraft.util.DyeColor col = cols[i];
            people.add(() -> {
                var sheep = net.minecraft.entity.EntityType.SHEEP.create(w);
                if (sheep == null) return;
                sheep.refreshPositionAndAngles(sp.getX() + 0.5, sp.getY(), sp.getZ() + 0.5, rnd.nextInt(360), 0);
                sheep.setColor(col);
                sheep.setPersistent();
                w.spawnEntity(sheep);
            });
        }
    }

    private void windmill(int mx, int mz) {
        int h = 9;
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
            boolean corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
            set(mx + dx, -1, mz + dz, Blocks.COBBLESTONE);
            for (int yy = 0; yy < h; yy++) {
                Block b = !edge ? Blocks.AIR : corner ? Blocks.STRIPPED_OAK_LOG : yy < 3 ? Blocks.COBBLESTONE
                        : (yy == 5 && (dx == 0 || dz == 0)) ? Blocks.GLASS_PANE : Blocks.WHITE_TERRACOTTA;
                set(mx + dx, yy, mz + dz, b);
            }
        }
        roof(mx, mz, 3, h, Blocks.SPRUCE_PLANKS);
        BlockState d = Blocks.SPRUCE_DOOR.getDefaultState().with(DoorBlock.FACING, Direction.NORTH);
        set(mx, 0, mz - 2, d.with(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        set(mx, 1, mz - 2, d.with(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        set(mx, -1, mz - 3, Blocks.DIRT_PATH);
        set(mx - 1, 0, mz + 1, Blocks.HAY_BLOCK);
        set(mx + 1, 0, mz + 1, Blocks.BARREL);
        fill(at(mx + 1, 0, mz + 1), List.of(s(Items.WHEAT, 24), s(Items.BREAD, 8), s(Items.SUGAR, 8)));
        set(mx, 0, mz, Blocks.GRINDSTONE);
        set(mx, h - 1, mz, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        // крылья мельницы на восточной стене
        int hx = mx + 3, hy = 6;
        set(hx, hy, mz, Blocks.STRIPPED_SPRUCE_LOG.getDefaultState().with(PillarBlock.AXIS, Direction.Axis.X));
        for (int k = 1; k <= 5; k++) {
            set(hx, hy + k, mz, Blocks.SPRUCE_FENCE);
            set(hx, hy - k, mz, Blocks.SPRUCE_FENCE);
            set(hx, hy, mz + k, Blocks.SPRUCE_FENCE);
            set(hx, hy, mz - k, Blocks.SPRUCE_FENCE);
            if (k >= 2) {
                set(hx, hy + k, mz + 1, Blocks.WHITE_WOOL);
                set(hx, hy - k, mz - 1, Blocks.WHITE_WOOL);
                set(hx, hy - 1, mz + k, Blocks.WHITE_WOOL);
                set(hx, hy + 1, mz - k, Blocks.WHITE_WOOL);
            }
        }
    }

    private void guardTower(int gx, int gz) {
        // в каждой башне — свой страж
        int ti = guardTowers++;
        BlockPos gpos = at(gx, 0, gz + (gz > 0 ? -4 : 4));
        Folk gk = ti % 2 == 0 ? Folk.GUARD : Folk.GUARD_F;
        people.add(() -> { var g = StarFolkEntity.spawn(w, gk, 2, gpos, gpos); if (g != null) g.patrolCenter = c; });
        int h = 9;
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
            set(gx + dx, -1, gz + dz, Blocks.STONE_BRICKS);
            for (int yy = 0; yy < h; yy++) {
                Block b = !edge ? Blocks.AIR : (Math.abs(dx) == 2 && Math.abs(dz) == 2) ? Blocks.CHISELED_STONE_BRICKS
                        : (yy == 4 && (dx == 0 || dz == 0)) ? Blocks.IRON_BARS : ((gx + dx + gz + dz + yy) % 5 == 0 ? Blocks.MOSSY_STONE_BRICKS : Blocks.STONE_BRICKS);
                set(gx + dx, yy, gz + dz, b);
            }
            set(gx + dx, h, gz + dz, Blocks.SMOOTH_STONE);
            if (edge && (dx + dz) % 2 == 0) set(gx + dx, h + 1, gz + dz, Blocks.STONE_BRICK_WALL);
        }
        // вход со стороны деревни
        Direction door = Math.abs(gx) >= Math.abs(gz) ? (gx > 0 ? Direction.WEST : Direction.EAST) : (gz > 0 ? Direction.NORTH : Direction.SOUTH);
        int ex = gx + door.getOffsetX() * 2, ez = gz + door.getOffsetZ() * 2;
        set(ex, 0, ez, Blocks.AIR);
        set(ex, 1, ez, Blocks.AIR);
        pathAt(ex + door.getOffsetX(), ez + door.getOffsetZ());
        Direction ladderWall = door.getOpposite();
        int lx = gx + ladderWall.getOffsetX(), lz = gz + ladderWall.getOffsetZ();
        for (int yy = 0; yy <= h; yy++) set(lx, yy, lz, Blocks.LADDER.getDefaultState().with(LadderBlock.FACING, door));
        set(gx, h + 1, gz, Blocks.LANTERN);
        set(gx, h + 2, gz, Blocks.AIR);
        set(gx, 3, gz, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
    }


    /** Сад из вишен. */
    private void orchard(int ox, int oz) {
        int[][] t = {{0, 0}, {5, -2}, {-5, 2}, {2, 5}, {-2, -5}, {6, 4}, {-6, -3}};
        for (int[] p : t) cherry(ox + p[0], oz + p[1], 4 + rnd.nextInt(2), true);
        set(ox + 2, 0, oz - 1, Blocks.BEE_NEST);
        set(ox - 1, 0, oz + 2, Blocks.SPRUCE_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.EAST));
    }


    /** Деревья на свободных местах. */
    private void trees() {
        int placed = 0;
        for (int i = 0; i < 400 && placed < 26; i++) {
            int dx = rnd.nextInt(2 * R + 1) - R, dz = rnd.nextInt(2 * R + 1) - R;
            double d = dist(dx, dz);
            if (d < 15 || d > R - 4) continue;
            if (Math.abs(dx) <= 3 || Math.abs(dz) <= 3) continue;
            if (cherry(dx, dz, 4 + rnd.nextInt(2), false)) placed++;
        }
    }

    private void flowers() {
        // в основном обычная трава, иногда простые полевые цветы
        Block[] fl = {Blocks.SHORT_GRASS, Blocks.SHORT_GRASS, Blocks.SHORT_GRASS, Blocks.SHORT_GRASS, Blocks.SHORT_GRASS, Blocks.SHORT_GRASS,
                Blocks.SHORT_GRASS, Blocks.FERN, Blocks.DANDELION, Blocks.POPPY, Blocks.OXEYE_DAISY, Blocks.PINK_TULIP};
        for (int i = 0; i < 900; i++) {
            int dx = rnd.nextInt(2 * R + 1) - R, dz = rnd.nextInt(2 * R + 1) - R;
            if (dist(dx, dz) > R - 3 || dist(dx, dz) < 14) continue;
            if (!get(dx, -1, dz).isOf(Blocks.GRASS_BLOCK) || !get(dx, 0, dz).isAir()) continue;
            set(dx, 0, dz, fl[rnd.nextInt(fl.length)]);
        }
        // светящиеся «звёзды» в траве — морские огурцы-фонарики вдоль изгороди
        for (int i = 0; i < 32; i++) {
            double a = i * Math.PI / 16;
            int dx = (int) Math.round(Math.cos(a) * (R - 3)), dz = (int) Math.round(Math.sin(a) * (R - 3));
            if (!get(dx, -1, dz).isOf(Blocks.GRASS_BLOCK) || !get(dx, 0, dz).isReplaceable()) continue;
            set(dx, 0, dz, i % 2 == 0 ? Blocks.SOUL_LANTERN.getDefaultState() : Blocks.FLOWERING_AZALEA.getDefaultState());
        }
    }

    // ------------------------------------------------------------------ дома 9×9 с обстановкой

    protected enum Theme { HOME, FAMILY, GUEST, FORGE, KITCHEN, HERB, BOOKS, FISH, STONE, WOOL, FARM, MUSIC, LIBRARY, BARRACKS }

    protected BlockState facing(Block b, Direction d) {
        BlockState s = b.getDefaultState();
        if (s.contains(net.minecraft.state.property.Properties.HORIZONTAL_FACING)) s = s.with(net.minecraft.state.property.Properties.HORIZONTAL_FACING, d);
        else if (s.contains(net.minecraft.state.property.Properties.FACING)) s = s.with(net.minecraft.state.property.Properties.FACING, d);
        return s;
    }

    protected BlockState hanging() {
        return Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true);
    }

    protected BlockState candle(int n) {
        return Blocks.CANDLE.getDefaultState().with(CandleBlock.LIT, true).with(CandleBlock.CANDLES, Math.max(1, Math.min(4, n)));
    }

    /** Предмет в рамке на стене (рамка смотрит в комнату). */
    protected void frame(Frame f, int lx, int yy, int lz, Direction out, ItemStack item) {
        BlockPos p = at(f.x(lx, lz), yy, f.z(lx, lz));
        people.add(() -> {
            var fr = new net.minecraft.entity.decoration.ItemFrameEntity(w, p, out);
            if (!fr.canStayAttached()) return;
            fr.setHeldItemStack(item.copy(), false);
            w.spawnEntity(fr);
        });
    }

    /** Стойка с бронёй. */
    protected void armorStand(Frame f, int lx, int yy, int lz, net.minecraft.item.Item... armor) {
        BlockPos p = at(f.x(lx, lz), yy, f.z(lx, lz));
        float yaw = f.back().asRotation() + 180f;
        people.add(() -> {
            var st = net.minecraft.entity.EntityType.ARMOR_STAND.create(w);
            if (st == null) return;
            st.refreshPositionAndAngles(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, yaw, 0);
            for (net.minecraft.item.Item it : armor) {
                ItemStack s = new ItemStack(it);
                st.equipStack(st.getPreferredEquipmentSlot(s), s);
            }
            w.spawnEntity(st);
        });
    }

    protected ItemStack frameItem(Theme t) {
        return new ItemStack(switch (t) {
            case FORGE -> Items.IRON_SWORD;
            case KITCHEN -> Items.BREAD;
            case HERB -> Items.GLOW_BERRIES;
            case BOOKS, LIBRARY -> Items.WRITABLE_BOOK;
            case FISH -> Items.TROPICAL_FISH;
            case STONE -> Items.IRON_PICKAXE;
            case WOOL -> Items.SHEARS;
            case FARM -> Items.GOLDEN_CARROT;
            case MUSIC -> Items.MUSIC_DISC_CAT;
            case BARRACKS -> Items.SHIELD;
            case FAMILY -> Items.CAKE;
            case GUEST -> Items.FILLED_MAP;
            default -> Items.CLOCK;
        });
    }

    /**
     * Дом 9×9 (комната 7×7): кухонный уголок, стол со стульями, ковёр, кресло, полки, растения в горшках,
     * знамя, рамка с вещью хозяина и обстановка по ремеслу. Двухэтажный — спальня наверху и балкон.
     * folk == null — гостевой дом для игрока.
     */
    protected void house9(int hx, int hz, Folk folk, int variant, Block wall, Block roofB, boolean two, Theme theme) {
        Frame f = new Frame(hx, hz, doorTowardsCenter(hx, hz));
        int h = two ? 8 : 5, fl = 4; // fl — пол второго этажа
        for (int lx = -4; lx <= 4; lx++) {
            for (int lz = -4; lz <= 4; lz++) {
                boolean edge = Math.abs(lx) == 4 || Math.abs(lz) == 4;
                boolean corner = Math.abs(lx) == 4 && Math.abs(lz) == 4;
                lset(f, lx, -1, lz, edge ? foundation() : (theme == Theme.FORGE || theme == Theme.STONE ? Blocks.POLISHED_ANDESITE : Blocks.SPRUCE_PLANKS));
                for (int yy = 0; yy < h; yy++) {
                    BlockState s;
                    if (corner) s = cornerPost().getDefaultState();
                    else if (edge) {
                        boolean winCol = Math.abs(lx) == 2 && Math.abs(lz) == 4 || Math.abs(lz) == 2 && Math.abs(lx) == 4;
                        boolean winRow = yy == 1 || yy == 2 || (two && (yy == 5 || yy == 6));
                        if (yy == 0) s = baseCourse().getDefaultState();
                        else if (two && yy == fl) s = Blocks.STRIPPED_SPRUCE_WOOD.getDefaultState();
                        else if (winCol && winRow) s = Blocks.GLASS_PANE.getDefaultState();
                        else s = wall.getDefaultState();
                    } else s = Blocks.AIR.getDefaultState();
                    lset(f, lx, yy, lz, s);
                }
                lset(f, lx, h, lz, Blocks.SPRUCE_PLANKS);
                if (two && !edge) lset(f, lx, fl, lz, Blocks.SPRUCE_PLANKS);
            }
        }
        connectPanes(f, h);
        roof(hx, hz, 5, h + 1, roofB);
        // ставни-ящики с цветами под окнами снаружи
        for (int side = 0; side < 4; side++) {
            for (int s = -2; s <= 2; s += 4) {
                int lx, lz;
                Direction out;
                switch (side) {
                    case 0 -> { lx = s; lz = 4; out = f.back(); }
                    case 1 -> { lx = 4; lz = s; out = f.side(); }
                    case 2 -> { lx = -4; lz = s; out = f.side().getOpposite(); }
                    default -> { lx = s; lz = -4; out = f.front(); }
                }
                int ox = f.x(lx, lz) + out.getOffsetX(), oz = f.z(lx, lz) + out.getOffsetZ();
                set(ox, 0, oz, Blocks.SPRUCE_TRAPDOOR.getDefaultState().with(TrapdoorBlock.FACING, out).with(TrapdoorBlock.HALF, BlockHalf.TOP));
                set(ox, 1, oz, pot(rnd.nextInt(4)));
            }
        }
        // дверь, козырёк, фонарь, дорожка
        BlockState door = Blocks.SPRUCE_DOOR.getDefaultState().with(DoorBlock.FACING, f.front().getOpposite());
        lset(f, 0, 0, -4, door.with(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        lset(f, 0, 1, -4, door.with(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        lset(f, 0, -1, -5, pathBlock());
        lset(f, 0, 0, -5, Blocks.AIR);
        lset(f, 0, 1, -5, Blocks.AIR);
        if (!two) lset(f, 0, 2, -5, Blocks.SPRUCE_TRAPDOOR.getDefaultState().with(TrapdoorBlock.HALF, BlockHalf.TOP).with(TrapdoorBlock.FACING, f.front()));
        lampAt(f.x(2, -6), f.z(2, -6));
        pathToPlaza(f.x(0, -6), f.z(0, -6));
        // клумбы вдоль стен
        Block[] fl2 = {Blocks.ALLIUM, Blocks.PINK_TULIP, Blocks.POPPY, Blocks.DANDELION, Blocks.OXEYE_DAISY, Blocks.RED_TULIP};
        for (int lx = -6; lx <= 6; lx++) for (int lz = -6; lz <= 6; lz++) {
            int m = Math.max(Math.abs(lx), Math.abs(lz));
            if (m != 6 || (lz == -6 && Math.abs(lx) <= 1)) continue;
            int x = f.x(lx, lz), z = f.z(lx, lz);
            if (!get(x, -1, z).isOf(Blocks.GRASS_BLOCK) || !get(x, 0, z).isAir()) continue;
            if (Math.abs(lx) == 6 && Math.abs(lz) == 6) set(x, 0, z, Blocks.FLOWERING_AZALEA);
            else if (rnd.nextInt(3) > 0) set(x, 0, z, fl2[rnd.nextInt(fl2.length)]);
        }

        // ---------- первый этаж ----------
        // кухонный уголок
        lset(f, -3, 0, 3, facing(theme == Theme.FORGE ? Blocks.BLAST_FURNACE : Blocks.SMOKER, f.front()));
        lset(f, -2, 0, 3, Blocks.WATER_CAULDRON.getDefaultState().with(LeveledCauldronBlock.LEVEL, 3));
        lset(f, -1, 0, 3, facing(Blocks.BARREL, f.front()));
        fill(at(f.x(-1, 3), 0, f.z(-1, 3)), List.of(s(Items.BREAD, 4), s(Items.APPLE, 3), s(Items.BAKED_POTATO, 4)));
        lset(f, -3, 0, 2, facing(Blocks.BARREL, f.side()));
        lset(f, -3, 1, 2, pot(rnd.nextInt(4)));
        lset(f, -1, 1, 3, Blocks.DECORATED_POT.getDefaultState());
        // знамя на задней стене
        Block banner = folk == null ? Blocks.PINK_WALL_BANNER : switch (theme) {
            case FORGE, STONE, BARRACKS -> Blocks.GRAY_WALL_BANNER;
            case HERB, FARM -> Blocks.LIME_WALL_BANNER;
            case FISH -> Blocks.CYAN_WALL_BANNER;
            case BOOKS, LIBRARY -> Blocks.PURPLE_WALL_BANNER;
            case MUSIC -> Blocks.MAGENTA_WALL_BANNER;
            default -> Blocks.LIGHT_BLUE_WALL_BANNER;
        };
        lset(f, 0, 2, 3, banner.getDefaultState().with(WallBannerBlock.FACING, f.front()));
        // стол со стульями: столешница из досок, на ней угощение и свечи
        for (int lx = -2; lx <= -1; lx++) {
            lset(f, lx, 0, 0, Blocks.SPRUCE_SLAB.getDefaultState().with(SlabBlock.TYPE, net.minecraft.block.enums.SlabType.TOP));
            lset(f, lx, 0, -1, Blocks.SPRUCE_STAIRS.getDefaultState().with(StairsBlock.FACING, f.front()));
            lset(f, lx, 0, 1, Blocks.SPRUCE_STAIRS.getDefaultState().with(StairsBlock.FACING, f.back()));
        }
        lset(f, -2, 1, 0, theme == Theme.KITCHEN || theme == Theme.FAMILY ? Blocks.CAKE.getDefaultState() : candle(3));
        lset(f, -1, 1, 0, theme == Theme.HERB ? Blocks.BREWING_STAND.getDefaultState()
                : theme == Theme.KITCHEN || theme == Theme.FAMILY ? candle(2) : Blocks.AIR.getDefaultState());
        // уголок отдыха: ковёр, кресло, полка, растения
        Block rug = theme == Theme.WOOL ? Blocks.MAGENTA_CARPET : theme == Theme.FISH ? Blocks.CYAN_CARPET : Blocks.RED_CARPET;
        for (int lx = 1; lx <= 2; lx++) for (int lz = -2; lz <= 0; lz++) lset(f, lx, 0, lz, rug);
        lset(f, 3, 0, -1, Blocks.SPRUCE_STAIRS.getDefaultState().with(StairsBlock.FACING, f.side()));
        lset(f, 3, 0, -2, Blocks.SPRUCE_SLAB);
        lset(f, -3, 0, -3, Blocks.BOOKSHELF);
        lset(f, -3, 1, -3, pot(rnd.nextInt(4)));
        lset(f, 2, 0, -3, Blocks.POTTED_FLOWERING_AZALEA_BUSH);
        lset(f, -2, 0, -3, Blocks.POTTED_FERN);
        lset(f, 0, h - 1, 0, hanging());
        lset(f, 0, two ? fl - 1 : h - 1, -2, hanging());
        frame(f, -3, 2, 0, f.side(), frameItem(theme));

        // ---------- по ремеслу ----------
        switch (theme) {
            case FORGE -> {
                lset(f, -2, 0, 3, Blocks.ANVIL.getDefaultState().with(AnvilBlock.FACING, f.side()));
                lset(f, -3, 0, 1, Blocks.SMITHING_TABLE);
                lset(f, -3, 0, 0, Blocks.GRINDSTONE.getDefaultState().with(GrindstoneBlock.FACING, f.side()));
                armorStand(f, 2, 0, 2, Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS);
                lset(f, 3, 0, 2, Blocks.LAVA_CAULDRON);
            }
            case KITCHEN -> {
                lset(f, -3, 0, 1, facing(Blocks.FURNACE, f.side()));
                lset(f, -3, 0, 0, facing(Blocks.SMOKER, f.side()));
                lset(f, 3, 0, 1, facing(Blocks.BARREL, f.side().getOpposite()));
                fill(at(f.x(3, 1), 0, f.z(3, 1)), List.of(s(Items.BREAD, 16), s(Items.COOKIE, 12), s(Items.WHEAT, 16)));
                lset(f, 3, 1, 1, Blocks.CAKE);
            }
            case HERB -> {
                lset(f, -3, 0, 1, Blocks.BREWING_STAND);
                lset(f, -3, 0, 0, Blocks.POTTED_RED_MUSHROOM.getDefaultState());
                lset(f, 3, 0, 1, Blocks.POTTED_CACTUS);
                lset(f, 3, 0, 2, Blocks.POTTED_BAMBOO);
                lset(f, 2, 0, 2, Blocks.POTTED_BLUE_ORCHID);
            }
            case BOOKS, LIBRARY -> {
                for (int lz = -1; lz <= 2; lz++) for (int yy = 0; yy <= (two ? 2 : 3); yy++) lset(f, -3, yy, lz, Blocks.BOOKSHELF);
                lset(f, 3, 0, 1, facing(Blocks.LECTERN, f.side()));
                lset(f, 3, 0, 2, facing(Blocks.CHISELED_BOOKSHELF, f.side().getOpposite()));
            }
            case FISH -> {
                lset(f, -3, 0, 1, facing(Blocks.BARREL, f.side()));
                fill(at(f.x(-3, 1), 0, f.z(-3, 1)), List.of(s(Items.COD, 8), s(Items.SALMON, 6)));
                lset(f, -3, 0, 0, facing(Blocks.BARREL, f.side()));
                lset(f, 3, 0, 1, Blocks.WATER_CAULDRON.getDefaultState().with(LeveledCauldronBlock.LEVEL, 3));
                lset(f, 3, 1, 2, Blocks.SEA_PICKLE);
            }
            case STONE -> {
                lset(f, -3, 0, 1, facing(Blocks.STONECUTTER, f.side()));
                lset(f, -3, 0, 0, Blocks.CHISELED_STONE_BRICKS);
                lset(f, 3, 0, 1, Blocks.POLISHED_GRANITE);
                lset(f, 3, 1, 1, Blocks.AMETHYST_CLUSTER);
            }
            case WOOL -> {
                lset(f, -3, 0, 1, facing(Blocks.LOOM, f.side()));
                lset(f, -3, 0, 0, Blocks.WHITE_WOOL);
                lset(f, -3, 1, 0, Blocks.PINK_WOOL);
                lset(f, 3, 0, 1, Blocks.LIGHT_BLUE_WOOL);
            }
            case FARM -> {
                lset(f, -3, 0, 1, Blocks.COMPOSTER);
                lset(f, -3, 0, 0, Blocks.HAY_BLOCK);
                lset(f, 3, 0, 1, facing(Blocks.BARREL, f.side().getOpposite()));
                fill(at(f.x(3, 1), 0, f.z(3, 1)), List.of(s(Items.WHEAT_SEEDS, 16), s(Items.CARROT, 8), s(Items.POTATO, 8)));
                lset(f, 3, 1, 1, Blocks.CARVED_PUMPKIN.getDefaultState().with(CarvedPumpkinBlock.FACING, f.side().getOpposite()));
            }
            case MUSIC -> {
                lset(f, -3, 0, 1, Blocks.JUKEBOX);
                lset(f, -3, 0, 0, Blocks.NOTE_BLOCK);
                lset(f, 3, 0, 1, Blocks.NOTE_BLOCK);
                lset(f, 3, 1, 1, candle(4));
            }
            case BARRACKS -> {
                armorStand(f, -3, 0, 0, Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE);
                armorStand(f, 3, 0, 1, Items.IRON_HELMET, Items.IRON_CHESTPLATE);
                lset(f, -3, 0, 1, Blocks.TARGET);
                lset(f, 3, 0, 2, facing(Blocks.BARREL, f.side().getOpposite()));
                fill(at(f.x(3, 2), 0, f.z(3, 2)), List.of(s(Items.ARROW, 32), s(Items.BREAD, 8)));
            }
            default -> { }
        }

        // ---------- сундук и спальное место ----------
        lset(f, 1, 0, 3, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, f.front()));
        fill(at(f.x(1, 3), 0, f.z(1, 3)), houseLoot(folk));
        if (folk != null && theme != Theme.BARRACKS && theme != Theme.FAMILY) lset(f, 3, 0, 0, jobBlock(folk));
        Block bedC = folk == null ? Blocks.PINK_BED : folk.kid() ? Blocks.YELLOW_BED : Blocks.LIGHT_BLUE_BED;
        if (!two) {
            bedLocal(f, 3, 0, 3, bedC);
            lset(f, 2, 0, 3, facing(Blocks.BARREL, Direction.UP));
            lset(f, 2, 1, 3, candle(1));
        } else {
            // лестница у двери, проём в полу
            Direction ladder = f.side().getOpposite();
            for (int yy = 0; yy <= fl; yy++) lset(f, 3, yy, -3, Blocks.LADDER.getDefaultState().with(LadderBlock.FACING, ladder));
            // спальня
            int sy = fl + 1;
            for (int lx = -1; lx <= 1; lx++) for (int lz = -1; lz <= 1; lz++) lset(f, lx, sy, lz, Blocks.LIGHT_BLUE_CARPET);
            switch (theme) {
                case FAMILY -> {
                    bedLocal(f, -3, sy, 3, Blocks.LIGHT_BLUE_BED);
                    bedLocal(f, -1, sy, 3, Blocks.YELLOW_BED);
                    bedLocal(f, 1, sy, 3, Blocks.LIME_BED);
                    lset(f, 3, sy, 3, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, f.front()));
                    fill(at(f.x(3, 3), sy, f.z(3, 3)), List.of(s(Items.COOKIE, 8), s(Items.SNOWBALL, 8), s(Items.BOOK, 2)));
                    lset(f, 3, sy, 1, Blocks.NOTE_BLOCK);
                    lset(f, -3, sy, -1, Blocks.WHITE_WOOL);
                    lset(f, -3, sy + 1, -1, pot(0));
                }
                case BARRACKS, GUEST -> {
                    bedLocal(f, -3, sy, 3, theme == Theme.GUEST ? Blocks.PINK_BED : Blocks.GRAY_BED);
                    bedLocal(f, -1, sy, 3, theme == Theme.GUEST ? Blocks.PINK_BED : Blocks.GRAY_BED);
                    bedLocal(f, 1, sy, 3, theme == Theme.GUEST ? Blocks.WHITE_BED : Blocks.GRAY_BED);
                    if (theme == Theme.BARRACKS) bedLocal(f, -3, sy, 0, Blocks.GRAY_BED);
                    lset(f, 3, sy, 3, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, f.front()));
                    fill(at(f.x(3, 3), sy, f.z(3, 3)), houseLoot(theme == Theme.GUEST ? null : Folk.GUARD));
                }
                default -> {
                    bedLocal(f, -2, sy, 3, bedC);
                    lset(f, -3, sy, 3, facing(Blocks.BARREL, Direction.UP));
                    lset(f, -3, sy + 1, 3, candle(2));
                    lset(f, 2, sy, 3, Blocks.BOOKSHELF);
                    lset(f, 3, sy, 3, Blocks.BOOKSHELF);
                    lset(f, 3, sy + 1, 3, pot(2));
                    if (theme == Theme.LIBRARY) {
                        for (int lz = -2; lz <= 1; lz++) for (int yy = sy; yy <= sy + 1; yy++) lset(f, -3, yy, lz, Blocks.BOOKSHELF);
                        lset(f, 0, sy, 2, facing(Blocks.LECTERN, f.front()));
                    }
                }
            }
            lset(f, 0, h - 1, 2, hanging());
            // балкон над дверью
            // пол в два ряда, перила по краю (заборчик соединяется в сплошную ограду)
            for (int lx = -2; lx <= 2; lx++) {
                for (int lz = -6; lz <= -5; lz++)
                    lset(f, lx, fl, lz, Blocks.SPRUCE_SLAB.getDefaultState().with(SlabBlock.TYPE, net.minecraft.block.enums.SlabType.TOP));
                lset(f, lx, sy, -6, Blocks.SPRUCE_FENCE);
            }
            lset(f, -2, sy, -5, Blocks.SPRUCE_FENCE);
            lset(f, 2, sy, -5, Blocks.SPRUCE_FENCE);
            // цветы в горшках стоят на полу балкона, а не на столбиках
            lset(f, -1, sy, -5, Blocks.POTTED_FLOWERING_AZALEA_BUSH);
            lset(f, 1, sy, -5, Blocks.POTTED_PINK_TULIP);
            BlockState bd = Blocks.SPRUCE_DOOR.getDefaultState().with(DoorBlock.FACING, f.front().getOpposite());
            lset(f, 0, sy, -4, bd.with(DoorBlock.HALF, DoubleBlockHalf.LOWER));
            lset(f, 0, sy + 1, -4, bd.with(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        }
        // труба с дымком
        if (theme == Theme.FORGE || theme == Theme.KITCHEN) {
            for (int yy = h + 1; yy <= h + 6; yy++) lset(f, -3, yy, 3, Blocks.BRICKS);
            lset(f, -3, h + 7, 3, Blocks.CAMPFIRE);
        }
        // жители
        BlockPos home = at(hx, 0, hz);
        BlockPos in = at(f.x(1, 1), 0, f.z(1, 1));
        if (theme == Theme.FAMILY) {
            people.add(() -> StarFolkEntity.spawn(w, Folk.KID_BOY, variant, in, home));
            people.add(() -> StarFolkEntity.spawn(w, Folk.KID_GIRL, variant, in, home));
        } else if (theme == Theme.BARRACKS) {
            for (int i = 0; i < 2; i++) {
                int vi = i;
                people.add(() -> { var g = StarFolkEntity.spawn(w, Folk.GUARD, vi, in, home); if (g != null) g.patrolCenter = c; });
                people.add(() -> { var g = StarFolkEntity.spawn(w, Folk.GUARD_F, vi, in, home); if (g != null) g.patrolCenter = c; });
            }
        } else if (folk != null) {
            people.add(() -> StarFolkEntity.spawn(w, folk, variant, in, home));
        }
    }

    /** Стёкла соединяются со стенами только при обновлении соседей. */
    protected void connectPanes(Frame f, int h) {
        for (int lx = -4; lx <= 4; lx++) for (int lz = -4; lz <= 4; lz++) for (int yy = 1; yy < h; yy++) {
            BlockPos p = at(f.x(lx, lz), yy, f.z(lx, lz));
            BlockState s = w.getBlockState(p);
            if (s.getBlock() instanceof PaneBlock) {
                BlockState ns = s;
                for (Direction d : Direction.Type.HORIZONTAL) ns = ns.getStateForNeighborUpdate(d, w.getBlockState(p.offset(d)), w, p, p.offset(d));
                w.setBlockState(p, ns, Block.NOTIFY_LISTENERS);
            }
        }
    }

    /** Школа: парты, доска, учительский стол, глобус-кристалл. */
    private void school(int sx, int sz) {
        Frame f = new Frame(sx, sz, doorTowardsCenter(sx, sz));
        int hw = 5, hd = 4, h = 5;
        for (int lx = -hw; lx <= hw; lx++) for (int lz = -hd; lz <= hd; lz++) {
            boolean edge = Math.abs(lx) == hw || Math.abs(lz) == hd;
            boolean corner = Math.abs(lx) == hw && Math.abs(lz) == hd;
            lset(f, lx, -1, lz, edge ? Blocks.STONE_BRICKS : Blocks.OAK_PLANKS);
            for (int yy = 0; yy < h; yy++) {
                BlockState s;
                if (corner) s = Blocks.STRIPPED_OAK_LOG.getDefaultState();
                else if (edge) {
                    boolean win = (yy == 1 || yy == 2) && (Math.abs(lx) == hw ? Math.abs(lz) == 2 : Math.abs(lx) % 3 == 2);
                    s = yy == 0 ? Blocks.BRICKS.getDefaultState() : win ? Blocks.YELLOW_STAINED_GLASS.getDefaultState() : Blocks.WHITE_TERRACOTTA.getDefaultState();
                } else s = Blocks.AIR.getDefaultState();
                lset(f, lx, yy, lz, s);
            }
            lset(f, lx, h, lz, Blocks.OAK_PLANKS);
        }
        // двускатная крыша
        for (int k = 0; k <= hd + 1; k++) {
            int r = hd + 1 - k;
            for (int lx = -hw - 1; lx <= hw + 1; lx++) {
                int yy = h + 1 + k;
                if (r == 0) { lset(f, lx, yy, 0, Blocks.RED_NETHER_BRICKS); continue; }
                lset(f, lx, yy, -r, Blocks.RED_NETHER_BRICK_STAIRS.getDefaultState().with(StairsBlock.FACING, f.back()));
                lset(f, lx, yy, r, Blocks.RED_NETHER_BRICK_STAIRS.getDefaultState().with(StairsBlock.FACING, f.front()));
                if (Math.abs(lx) <= hw) for (int z = -r + 1; z <= r - 1; z++) lset(f, lx, yy, z, Math.abs(lx) == hw ? Blocks.WHITE_TERRACOTTA : Blocks.AIR);
            }
        }
        // колокол над входом
        lset(f, 0, h + 1, -hd - 1, Blocks.AIR);
        lset(f, 0, h, -hd - 1, Blocks.OAK_FENCE);
        lset(f, 0, h - 1, -hd - 1, Blocks.BELL.getDefaultState().with(BellBlock.ATTACHMENT, net.minecraft.block.enums.Attachment.CEILING).with(BellBlock.FACING, f.front()));
        BlockState door = Blocks.OAK_DOOR.getDefaultState().with(DoorBlock.FACING, f.front().getOpposite());
        lset(f, 0, 0, -hd, door.with(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        lset(f, 0, 1, -hd, door.with(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        lset(f, 0, -1, -hd - 1, Blocks.DIRT_PATH);
        lampAt(f.x(3, -hd - 2), f.z(3, -hd - 2));
        lampAt(f.x(-3, -hd - 2), f.z(-3, -hd - 2));
        pathToPlaza(f.x(0, -hd - 2), f.z(0, -hd - 2));
        // доска на задней стене
        for (int lx = -3; lx <= 3; lx++) for (int yy = 1; yy <= 2; yy++) lset(f, lx, yy, hd, Blocks.BLACK_CONCRETE);
        lset(f, -3, 1, hd - 1, Blocks.SPRUCE_TRAPDOOR.getDefaultState().with(TrapdoorBlock.FACING, f.front()).with(TrapdoorBlock.HALF, BlockHalf.TOP).with(TrapdoorBlock.OPEN, true));
        // учительский стол
        lset(f, -1, 0, 2, Blocks.SPRUCE_PLANKS);
        lset(f, 0, 0, 2, Blocks.SPRUCE_PLANKS);
        lset(f, 1, 0, 2, facing(Blocks.LECTERN, f.front()));
        lset(f, -1, 1, 2, candle(2));
        lset(f, 0, 1, 2, Blocks.AMETHYST_CLUSTER);
        // парты в два ряда
        for (int lz = -2; lz <= 0; lz += 2) {
            for (int lx : new int[]{-3, -2, 2, 3}) {
                lset(f, lx, 0, lz, Blocks.SPRUCE_TRAPDOOR.getDefaultState().with(TrapdoorBlock.HALF, BlockHalf.TOP));
                lset(f, lx, 0, lz - 1, Blocks.OAK_STAIRS.getDefaultState().with(StairsBlock.FACING, f.front()));
            }
        }
        lset(f, 4, 0, 3, Blocks.BOOKSHELF);
        lset(f, -4, 0, 3, Blocks.BOOKSHELF);
        lset(f, 4, 1, 3, pot(1));
        lset(f, -4, 0, -3, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, f.side()));
        fill(at(f.x(-4, -3), 0, f.z(-4, -3)), List.of(s(Items.PAPER, 16), s(Items.BOOK, 4), s(Items.FEATHER, 4), s(Items.INK_SAC, 4), s(Items.MAP, 2)));
        lset(f, 0, h - 1, 0, hanging());
        lset(f, -3, h - 1, -2, hanging());
        lset(f, 3, h - 1, -2, hanging());
        frame(f, 4, 2, 0, f.side().getOpposite(), new ItemStack(Items.COMPASS));
        frame(f, -4, 2, 0, f.side(), new ItemStack(Items.CLOCK));
        // площадка для игр перед школой
        for (int lx = -2; lx <= 2; lx++) {
            int x = f.x(lx, -hd - 3), z = f.z(lx, -hd - 3);
            if (get(x, -1, z).isOf(Blocks.GRASS_BLOCK)) set(x, -1, z, lx % 2 == 0 ? Blocks.WHITE_CONCRETE : Blocks.LIGHT_BLUE_CONCRETE);
        }
    }

    /** Железные големы охраняют площадь, кошки и куры гуляют по деревне. */
    protected void golemsAndPets() {
        BlockPos[] gp = {at(0, 0, 14), at(14, 0, 0), at(-14, 0, 0)};
        BlockPos cen = at(0, 0, 0);
        for (BlockPos p : gp) {
            people.add(() -> {
                var g = net.minecraft.entity.EntityType.IRON_GOLEM.create(w);
                if (g == null) return;
                g.refreshPositionAndAngles(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, rnd.nextInt(360), 0);
                g.setPositionTarget(cen, 45);
                g.setPersistent();
                w.spawnEntity(g);
            });
        }
        BlockPos[] pets = {at(5, 0, 9), at(-9, 0, -5), at(20, 0, 15), at(-18, 0, 22), at(9, 0, -24)};
        for (int i = 0; i < pets.length; i++) {
            BlockPos p = pets[i];
            boolean cat = i < 4;
            people.add(() -> {
                var e = cat ? net.minecraft.entity.EntityType.CAT.create(w) : null;
                net.minecraft.entity.mob.MobEntity m = e;
                if (m == null) m = net.minecraft.entity.EntityType.CHICKEN.create(w);
                if (m == null) return;
                m.refreshPositionAndAngles(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, rnd.nextInt(360), 0);
                m.setPersistent();
                w.spawnEntity(m);
            });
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
