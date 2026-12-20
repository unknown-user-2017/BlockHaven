package com.blockhaven.heartbound;

import net.minecraft.block.BedBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.LanternBlock;
import net.minecraft.block.LeavesBlock;
import net.minecraft.block.PillarBlock;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.DoorHinge;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.LightType;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Конкретные задания спутника. */
public final class Tasks {
    private Tasks() {}

    public static final float MAX_HARDNESS = 30f;

    // =====================================================================
    // Туннель вперёд и лестница вниз
    // =====================================================================
    public static class Dig extends CompanionTask {
        private final Direction dir;
        private final BlockPos start;
        private final boolean stairs;
        private final int length;
        private final int height;
        private int step;
        private boolean cleared;

        public Dig(CompanionEntity c, ServerPlayerEntity owner, boolean stairs) {
            super(c, owner, stairs ? "stairs" : "tunnel");
            this.stairs = stairs;
            this.dir = owner.getHorizontalFacing();
            this.start = owner.getBlockPos().offset(dir);
            this.length = stairs ? 24 : 16;
            this.height = stairs ? 3 : 2;
        }

        @Override
        protected ItemStack tool() { return new ItemStack(Items.IRON_PICKAXE); }

        private BlockPos feet(int i) {
            BlockPos p = start.offset(dir, i);
            return stairs ? p.down(i) : p;
        }

        @Override
        protected boolean work() {
            if (step >= length) return true;
            BlockPos feet = feet(step);
            // подойти к месту работы (на шаг позади)
            BlockPos stand = step == 0 ? owner.getBlockPos() : feet(step - 1);
            if (!cleared && c.getBlockPos().getManhattanDistance(stand) > 2) {
                walkTo(stand, 1.6);
                return false;
            }
            if (!cleared) {
                for (int h = 0; h < height; h++) {
                    BlockPos b = feet.up(h);
                    if (passable(b)) continue;
                    if (fluidNear(b)) { endKey = "task.danger"; return true; }
                    if (!breakable(b, MAX_HARDNESS)) { endKey = "task.hard"; return true; }
                    mine(b, 5f);
                    return false;
                }
                // проверка жидкости над головой и по бокам
                if (fluidNear(feet.up(height - 1)) || fluidNear(feet)) { endKey = "task.danger"; return true; }
                patchFloor(feet.down());
                if (step % 6 == 3 && passable(feet) && world.getBlockState(feet).isAir()) {
                    place(feet, Blocks.TORCH.getDefaultState(), true);
                }
                cleared = true;
            }
            if (walkTo(feet, 0.7)) {
                step++;
                cleared = false;
            }
            return false;
        }
    }

    // =====================================================================
    // Рубка деревьев
    // =====================================================================
    public static class Chop extends CompanionTask {
        private final List<BlockPos> trees = new ArrayList<>();
        private final ArrayDeque<BlockPos> logs = new ArrayDeque<>();
        private BlockPos currentBase;
        private BlockState baseLog;
        private int treesDone;

        public Chop(CompanionEntity c, ServerPlayerEntity owner) {
            super(c, owner, "chop");
            findTrees();
        }

        public boolean hasTrees() { return !trees.isEmpty(); }

        @Override
        protected ItemStack tool() { return new ItemStack(Items.IRON_AXE); }

        private void findTrees() {
            BlockPos o = c.getBlockPos();
            List<BlockPos> bases = new ArrayList<>();
            for (BlockPos p : BlockPos.iterate(o.add(-16, -5, -16), o.add(16, 8, 16))) {
                BlockState s = world.getBlockState(p);
                if (s.isIn(BlockTags.LOGS) && world.getBlockState(p.down()).isIn(BlockTags.DIRT)) bases.add(p.toImmutable());
            }
            bases.sort(Comparator.comparingDouble(b -> b.getSquaredDistance(o)));
            Set<BlockPos> used = new HashSet<>();
            for (BlockPos b : bases) {
                if (trees.size() >= 3) break;
                if (used.contains(b)) continue;
                List<BlockPos> tree = collect(b);
                used.addAll(tree);
                if (natural(tree)) trees.add(b);
            }
        }

        /** Все брёвна дерева (не дальше 4 блоков в сторону от ствола). */
        private List<BlockPos> collect(BlockPos base) {
            List<BlockPos> out = new ArrayList<>();
            Set<BlockPos> seen = new HashSet<>();
            ArrayDeque<BlockPos> q = new ArrayDeque<>();
            q.add(base);
            seen.add(base);
            while (!q.isEmpty() && out.size() < 80) {
                BlockPos p = q.poll();
                out.add(p);
                for (int dx = -1; dx <= 1; dx++) for (int dy = 0; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                    BlockPos n = p.add(dx, dy, dz);
                    if (seen.contains(n) || Math.abs(n.getX() - base.getX()) > 4 || Math.abs(n.getZ() - base.getZ()) > 4) continue;
                    if (world.getBlockState(n).isIn(BlockTags.LOGS)) {
                        seen.add(n);
                        q.add(n.toImmutable());
                    }
                }
            }
            return out;
        }

        /** Настоящее дерево — рядом с брёвнами есть естественная листва (а не стена дома). */
        private boolean natural(List<BlockPos> tree) {
            for (BlockPos p : tree) {
                for (Direction d : Direction.values()) {
                    BlockState s = world.getBlockState(p.offset(d));
                    if (s.getBlock() instanceof LeavesBlock && !s.get(LeavesBlock.PERSISTENT)) return true;
                }
            }
            return false;
        }

        @Override
        protected boolean work() {
            if (currentBase == null) {
                if (treesDone >= trees.size()) return true;
                currentBase = trees.get(treesDone);
                baseLog = world.getBlockState(currentBase);
                logs.clear();
                List<BlockPos> tree = collect(currentBase);
                tree.sort(Comparator.comparingInt(BlockPos::getY));
                logs.addAll(tree);
            }
            if (!walkTo(currentBase, 2.6)) return false;
            while (!logs.isEmpty() && !world.getBlockState(logs.peek()).isIn(BlockTags.LOGS)) logs.poll();
            if (!logs.isEmpty()) {
                if (mine(logs.peek(), 4f)) logs.poll();
                return false;
            }
            replant();
            treesDone++;
            currentBase = null;
            return false;
        }

        private void replant() {
            if (baseLog == null || !world.getBlockState(currentBase).isAir()) return;
            Identifier logId = Registries.BLOCK.getId(baseLog.getBlock());
            String path = logId.getPath();
            String sap = path.contains("mangrove") ? "mangrove_propagule"
                    : path.replace("stripped_", "").replace("_log", "_sapling").replace("_wood", "_sapling");
            Identifier sid = Identifier.of(logId.getNamespace(), sap);
            if (!Registries.BLOCK.containsId(sid)) return;
            BlockState sapling = Registries.BLOCK.get(sid).getDefaultState();
            if (sapling.canPlaceAt(world, currentBase)) place(currentBase, sapling, true);
        }
    }

    // =====================================================================
    // Факелы вокруг
    // =====================================================================
    public static class Torches extends CompanionTask {
        private final ArrayDeque<BlockPos> spots = new ArrayDeque<>();

        public Torches(CompanionEntity c, ServerPlayerEntity owner) {
            super(c, owner, "torches");
            BlockPos o = owner.getBlockPos();
            List<BlockPos> candidates = new ArrayList<>();
            List<BlockPos> existing = new ArrayList<>();
            for (BlockPos p : BlockPos.iterate(o.add(-14, -4, -14), o.add(14, 4, 14))) {
                BlockState s = world.getBlockState(p);
                if (s.getLuminance() >= 10) existing.add(p.toImmutable());
                if (horizontalDistSq(p, o) > 14 * 14) continue;
                if (!s.isAir()) continue;
                BlockPos below = p.down();
                if (!world.getBlockState(below).isSideSolidFullSquare(world, below, Direction.UP)) continue;
                if (world.getLightLevel(LightType.BLOCK, p) > 0) continue;
                if (!world.getBlockState(p.up()).isAir()) continue; // не в норах
                candidates.add(p.toImmutable());
            }
            candidates.sort(Comparator.comparingDouble(p -> p.getSquaredDistance(o)));
            List<BlockPos> chosen = new ArrayList<>();
            for (BlockPos p : candidates) {
                if (chosen.size() >= 12) break;
                boolean ok = p.getSquaredDistance(o) >= 4;
                for (BlockPos q : chosen) if (q.getSquaredDistance(p) < 36) { ok = false; break; }
                for (BlockPos q : existing) if (ok && q.getSquaredDistance(p) < 30) { ok = false; break; }
                if (ok) chosen.add(p);
            }
            spots.addAll(chosen);
        }

        public boolean hasSpots() { return !spots.isEmpty(); }

        @Override
        protected ItemStack tool() { return new ItemStack(Items.TORCH); }

        @Override
        protected boolean work() {
            if (spots.isEmpty()) return true;
            BlockPos p = spots.peek();
            if (!walkTo(p, 2.5)) return false;
            if (world.getBlockState(p).isAir() && canStandOn(p.down())) {
                lookAtBlock(p);
                c.swingHand(net.minecraft.util.Hand.MAIN_HAND);
                place(p, Blocks.TORCH.getDefaultState(), true);
                sparkle(p);
            }
            spots.poll();
            return false;
        }
    }

    // =====================================================================
    // Домик 7×7
    // =====================================================================
    public static class House extends CompanionTask {
        private record Placement(BlockPos pos, BlockState state) {}

        private final List<Placement> plan = new ArrayList<>();
        private final BlockPos center;
        private final BlockPos standPos;
        private int index;
        private int cooldown;

        public House(CompanionEntity c, ServerPlayerEntity owner) {
            super(c, owner, "house");
            Direction f = owner.getHorizontalFacing();
            Direction right = f.rotateYClockwise();
            BlockPos base = owner.getBlockPos();
            this.center = base.offset(f, 6);
            this.standPos = base.offset(f, 2);
            int y0 = base.getY() - 1;
            makePlan(f, right, y0);
        }

        @Override
        protected ItemStack tool() { return new ItemStack(Items.OAK_PLANKS); }

        private BlockPos at(Direction f, Direction right, int fwd, int side, int y) {
            return new BlockPos(center.getX(), y, center.getZ()).offset(f, fwd).offset(right, side);
        }

        private void makePlan(Direction f, Direction right, int y0) {
            // 1. Расчистить место (6 блоков вверх)
            for (int dy = 6; dy >= 1; dy--) for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) {
                plan.add(new Placement(at(f, right, a, b, y0 + dy), Blocks.AIR.getDefaultState()));
            }
            // 2. Фундамент и пол
            for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) {
                plan.add(new Placement(at(f, right, a, b, y0 - 1), null)); // null = «булыжник, если пусто»
                plan.add(new Placement(at(f, right, a, b, y0), Blocks.SPRUCE_PLANKS.getDefaultState()));
            }
            // 3. Стены
            List<Placement> windows = new ArrayList<>();
            for (int dy = 1; dy <= 3; dy++) {
                for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) {
                    boolean edgeA = Math.abs(a) == 3, edgeB = Math.abs(b) == 3;
                    if (!edgeA && !edgeB) continue;
                    BlockPos p = at(f, right, a, b, y0 + dy);
                    if (edgeA && edgeB) {
                        plan.add(new Placement(p, Blocks.OAK_LOG.getDefaultState().with(PillarBlock.AXIS, Direction.Axis.Y)));
                        continue;
                    }
                    boolean doorWall = a == -3;
                    int along = edgeA ? b : a;
                    if (doorWall && along == 0 && dy <= 2) continue; // дверь поставим потом
                    if (dy == 2 && Math.abs(along) == 1 && !doorWall) {
                        windows.add(new Placement(p, Blocks.GLASS_PANE.getDefaultState()));
                        continue;
                    }
                    if (dy == 2 && doorWall && Math.abs(along) == 2) {
                        windows.add(new Placement(p, Blocks.GLASS_PANE.getDefaultState()));
                        continue;
                    }
                    plan.add(new Placement(p, Blocks.OAK_PLANKS.getDefaultState()));
                }
            }
            // 4. Крыша
            for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) {
                plan.add(new Placement(at(f, right, a, b, y0 + 4), Blocks.DARK_OAK_PLANKS.getDefaultState()));
            }
            for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
                plan.add(new Placement(at(f, right, a, b, y0 + 5), Blocks.DARK_OAK_SLAB.getDefaultState().with(SlabBlock.TYPE, net.minecraft.block.enums.SlabType.BOTTOM)));
            }
            plan.addAll(windows);
            // 5. Дверь (лицом к игроку)
            BlockState door = Blocks.SPRUCE_DOOR.getDefaultState().with(DoorBlock.FACING, f).with(DoorBlock.HINGE, DoorHinge.LEFT);
            plan.add(new Placement(at(f, right, -3, 0, y0 + 1), door.with(DoorBlock.HALF, DoubleBlockHalf.LOWER)));
            plan.add(new Placement(at(f, right, -3, 0, y0 + 2), door.with(DoorBlock.HALF, DoubleBlockHalf.UPPER)));
            // 6. Внутри: кровать, верстак, сундук, фонарь, цветок
            BlockState bed = Blocks.RED_BED.getDefaultState().with(BedBlock.FACING, f);
            plan.add(new Placement(at(f, right, 1, -2, y0 + 1), bed.with(BedBlock.PART, BedPart.FOOT)));
            plan.add(new Placement(at(f, right, 2, -2, y0 + 1), bed.with(BedBlock.PART, BedPart.HEAD)));
            plan.add(new Placement(at(f, right, 2, 2, y0 + 1), Blocks.CRAFTING_TABLE.getDefaultState()));
            plan.add(new Placement(at(f, right, 2, 1, y0 + 1), Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, f.getOpposite())));
            plan.add(new Placement(at(f, right, 2, 0, y0 + 1), Blocks.FURNACE.getDefaultState().with(Properties.HORIZONTAL_FACING, f.getOpposite())));
            plan.add(new Placement(at(f, right, -2, 2, y0 + 1), Blocks.POTTED_POPPY.getDefaultState()));
            plan.add(new Placement(at(f, right, -2, -2, y0 + 1), Blocks.POTTED_CORNFLOWER.getDefaultState()));
            plan.add(new Placement(at(f, right, 0, 0, y0 + 3), Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true)));
            plan.add(new Placement(at(f, right, 0, 0, y0 + 1), Blocks.RED_CARPET.getDefaultState()));
            plan.add(new Placement(at(f, right, -4, 1, y0 + 1), Blocks.LANTERN.getDefaultState()));
        }

        @Override
        protected boolean work() {
            if (index >= plan.size()) return true;
            if (ticks < 5) return false;
            if (c.squaredDistanceTo(standPos.getX() + 0.5, standPos.getY(), standPos.getZ() + 0.5) > 4 * 4 && ticks < 120) {
                walkTo(standPos, 1.5);
                return false;
            }
            if (cooldown-- > 0) return false;
            // Расчистка идёт быстро, стройка — по блоку
            int budget = 4;
            while (budget-- > 0 && index < plan.size()) {
                Placement pl = plan.get(index++);
                BlockPos p = pl.pos();
                BlockState cur = world.getBlockState(p);
                if (cur.getHardness(world, p) < 0 || world.getBlockEntity(p) != null) continue;
                if (pl.state() == null) {
                    if (cur.isAir() || cur.isReplaceable() || !cur.getFluidState().isEmpty()) {
                        place(p, Blocks.COBBLESTONE.getDefaultState(), false);
                        return false;
                    }
                    continue;
                }
                if (pl.state().isAir()) {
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
                boolean special = pl.state().getBlock() instanceof BedBlock || pl.state().getBlock() instanceof DoorBlock;
                if (special) world.setBlockState(p, pl.state(), 2 | 16);
                else place(p, pl.state(), index % 2 == 0);
                if (index % 3 == 0) sparkle(p);
                cooldown = 1;
                return false;
            }
            return false;
        }
    }

    // =====================================================================
    // «Принеси, пожалуйста…»
    // =====================================================================
    public static class Fetch extends CompanionTask {
        private final String category;
        private final BlockPos away;
        private int phase; // 0 — уходит, 1 — нет рядом, 2 — вернулся
        private int phaseTicks;

        public Fetch(CompanionEntity c, ServerPlayerEntity owner, String category) {
            super(c, owner, "fetch");
            this.category = category;
            double ang = c.getRandom().nextDouble() * Math.PI * 2;
            this.away = c.getBlockPos().add((int) (Math.cos(ang) * 10), 0, (int) (Math.sin(ang) * 10));
            this.endKey = "fetch.back";
        }

        @Override
        public boolean isAway() { return phase == 1; }

        @Override
        protected boolean work() {
            phaseTicks++;
            switch (phase) {
                case 0 -> {
                    if (phaseTicks % 20 == 1) {
                        BlockPos top = world.getTopPosition(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, away);
                        c.getNavigation().startMovingTo(top.getX() + 0.5, top.getY(), top.getZ() + 0.5, 1.3);
                    }
                    if (phaseTicks > 50 || c.getBlockPos().getSquaredDistance(away) < 9) {
                        world.spawnParticles(net.minecraft.particle.ParticleTypes.END_ROD, c.getX(), c.getBodyY(0.5), c.getZ(), 30, 0.3, 0.6, 0.3, 0.05);
                        c.getNavigation().stop();
                        c.setInvisible(true);
                        phase = 1;
                        phaseTicks = 0;
                    }
                }
                case 1 -> {
                    c.getNavigation().stop();
                    if (phaseTicks >= 300) {
                        c.teleportNear(owner);
                        c.setInvisible(false);
                        world.spawnParticles(net.minecraft.particle.ParticleTypes.END_ROD, c.getX(), c.getBodyY(0.5), c.getZ(), 30, 0.3, 0.6, 0.3, 0.05);
                        fill();
                        phase = 2;
                    }
                }
                default -> { return true; }
            }
            return false;
        }

        private int n(int min, int max) {
            float mul = 1f + c.getAffection() / 50f;
            return Math.max(1, Math.round((min + c.getRandom().nextInt(max - min + 1)) * mul));
        }

        private void fill() {
            var r = c.getRandom();
            switch (category) {
                case "food" -> {
                    addToBag(new ItemStack(Items.BREAD, n(3, 5)));
                    addToBag(new ItemStack(r.nextBoolean() ? Items.COOKED_BEEF : Items.BAKED_POTATO, n(2, 4)));
                    if (c.getPersona() == Persona.LIRA) addToBag(new ItemStack(Items.SWEET_BERRIES, n(2, 5)));
                    else addToBag(new ItemStack(Items.APPLE, n(1, 3)));
                }
                case "wood" -> addToBag(new ItemStack(r.nextInt(3) == 0 ? Items.BIRCH_LOG : Items.OAK_LOG, n(8, 14)));
                case "stone" -> addToBag(new ItemStack(Items.COBBLESTONE, n(16, 28)));
                case "torches" -> addToBag(new ItemStack(Items.TORCH, n(8, 14)));
                case "arrows" -> addToBag(new ItemStack(Items.ARROW, n(8, 14)));
                case "flowers" -> {
                    var flowers = List.of(Items.POPPY, Items.DANDELION, Items.CORNFLOWER, Items.ALLIUM, Items.OXEYE_DAISY, Items.AZURE_BLUET, Items.PINK_TULIP, Items.LILY_OF_THE_VALLEY);
                    for (int i = 0; i < 3; i++) addToBag(new ItemStack(flowers.get(r.nextInt(flowers.size())), n(1, 3)));
                }
                case "ore" -> {
                    addToBag(new ItemStack(Items.COAL, n(4, 8)));
                    addToBag(new ItemStack(Items.RAW_IRON, n(2, 4)));
                    if (r.nextInt(3) == 0) addToBag(new ItemStack(Items.RAW_COPPER, n(2, 5)));
                    if (c.getAffection() >= 60 && r.nextInt(4) == 0) addToBag(new ItemStack(Items.RAW_GOLD, n(1, 3)));
                }
                default -> { // сюрприз
                    var gifts = c.getPersona().dailyGifts;
                    addToBag(new ItemStack(gifts.get(r.nextInt(gifts.size())), n(1, 3)));
                    if (c.getAffection() >= 70 && r.nextInt(6) == 0) addToBag(new ItemStack(Items.DIAMOND, 1));
                    else if (c.getAffection() >= 45 && r.nextInt(4) == 0) addToBag(new ItemStack(Items.EMERALD, n(1, 2)));
                    if (r.nextInt(3) == 0) addToBag(new ItemStack(c.getPersona() == Persona.LIRA ? Items.PINK_TULIP : Items.BLUE_ORCHID, 1));
                }
            }
        }
    }

    /** Минимальная привязанность для «принеси». */
    public static int fetchMin(String category) {
        return switch (category) {
            case "ore" -> 30;
            case "surprise" -> 20;
            default -> 0;
        };
    }

    public static final List<String> FETCH = List.of("food", "wood", "stone", "torches", "arrows", "flowers", "ore", "surprise");
    public static final int HOUSE_MIN = 35;
}
