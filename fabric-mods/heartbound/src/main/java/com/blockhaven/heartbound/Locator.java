package com.blockhaven.heartbound;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.BlockState;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.StructureTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.block.Block;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.WorldChunk;

import java.util.List;
import java.util.Map;

/** «Где деревня?», «Покажи железо» — спутники чувствуют руду и знают дорогу. */
public final class Locator {
    private Locator() {}

    public static final List<String> ORES = List.of("iron", "diamond", "gold", "coal", "copper", "redstone", "lapis", "emerald");

    private static final Map<String, TagKey<Block>> TAGS = Map.of(
            "iron", BlockTags.IRON_ORES, "diamond", BlockTags.DIAMOND_ORES, "gold", BlockTags.GOLD_ORES,
            "coal", BlockTags.COAL_ORES, "copper", BlockTags.COPPER_ORES, "redstone", BlockTags.REDSTONE_ORES,
            "lapis", BlockTags.LAPIS_ORES, "emerald", BlockTags.EMERALD_ORES);

    /** Цвет метки на экране. */
    private static final Map<String, Integer> COLORS = Map.of(
            "iron", 0xE8B89A, "diamond", 0x5FF0E6, "gold", 0xFFD34D, "coal", 0x9A9A9A, "copper", 0xE07B4F,
            "redstone", 0xFF4040, "lapis", 0x4F6CFF, "emerald", 0x40E070, "village", 0xFFB347);

    public record Found(BlockPos pos, int count) {}

    /** Ближайшая руда в загруженных чанках вокруг (радиус в блоках по горизонтали). */
    public static Found ore(ServerWorld w, BlockPos from, String kind, int radius) {
        TagKey<Block> tag = TAGS.get(kind);
        if (tag == null) return null;
        int minY = Math.max(w.getBottomY(), from.getY() - 72);
        int maxY = Math.min(w.getTopY() - 1, from.getY() + 32);
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        int cx0 = (from.getX() - radius) >> 4, cx1 = (from.getX() + radius) >> 4;
        int cz0 = (from.getZ() - radius) >> 4, cz1 = (from.getZ() + radius) >> 4;
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int cx = cx0; cx <= cx1; cx++) for (int cz = cz0; cz <= cz1; cz++) {
            WorldChunk chunk = w.getChunkManager().getWorldChunk(cx, cz);
            if (chunk == null) continue;
            ChunkSection[] sections = chunk.getSectionArray();
            for (int si = 0; si < sections.length; si++) {
                ChunkSection sec = sections[si];
                if (sec == null || sec.isEmpty()) continue;
                int sy = w.sectionIndexToCoord(si) << 4;
                if (sy + 15 < minY || sy > maxY) continue;
                if (!sec.hasAny(s -> s.isIn(tag))) continue;
                for (int y = 0; y < 16; y++) {
                    int wy = sy + y;
                    if (wy < minY || wy > maxY) continue;
                    for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                        BlockState s = sec.getBlockState(x, y, z);
                        if (!s.isIn(tag)) continue;
                        int wx = (cx << 4) + x, wz = (cz << 4) + z;
                        double dx = wx - from.getX(), dy = (wy - from.getY()) * 1.3, dz = wz - from.getZ();
                        double d = dx * dx + dy * dy + dz * dz;
                        if (d < bestD) {
                            bestD = d;
                            best = m.set(wx, wy, wz).toImmutable();
                        }
                    }
                }
            }
        }
        if (best == null) return null;
        int count = 0;
        for (BlockPos p : BlockPos.iterate(best.add(-2, -2, -2), best.add(2, 2, 2))) {
            if (w.getBlockState(p).isIn(tag)) count++;
        }
        return new Found(best, count);
    }

    /** Ближайшая деревня (по генерации мира, даже если там ещё никто не был). */
    public static BlockPos village(ServerWorld w, BlockPos from) {
        try {
            BlockPos p = w.locateStructure(StructureTags.VILLAGE, from, 64, false);
            if (p == null) return null;
            int y = w.getChunkManager().getWorldChunk(p.getX() >> 4, p.getZ() >> 4) != null
                    ? w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, p.getX(), p.getZ()) : from.getY();
            return new BlockPos(p.getX(), y, p.getZ());
        } catch (Exception e) {
            HeartboundMod.LOGGER.warn("Не удалось найти деревню", e);
            return null;
        }
    }

    /** «в 34 блоках на северо-восток, на 18 ниже — 120 34 -56». */
    public static String where(String lang, BlockPos from, BlockPos to, boolean withY) {
        double dx = to.getX() - from.getX(), dz = to.getZ() - from.getZ();
        int dist = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
        float ang = (float) Math.toDegrees(Math.atan2(dx, -dz));
        int idx = Math.floorMod(Math.round(ang / 45f), 8);
        String dir = Lang.list(lang, "dir").get(idx);
        int dy = to.getY() - from.getY();
        String vert = !withY || Math.abs(dy) < 3 ? "" : Lang.format(Lang.get(lang, dy < 0 ? "find.below" : "find.above"), Math.abs(dy));
        String coords = withY ? to.getX() + " " + to.getY() + " " + to.getZ() : to.getX() + " ~ " + to.getZ();
        return Lang.format(Lang.get(lang, "find.where"), dist, dir, vert, coords);
    }

    /** Показать метку на экране игрока. */
    public static void mark(ServerPlayerEntity p, String label, BlockPos pos, String kind) {
        if (ServerPlayNetworking.canSend(p, Net.WaypointPayload.ID)) {
            ServerPlayNetworking.send(p, new Net.WaypointPayload(label, pos.getX(), pos.getY(), pos.getZ(),
                    COLORS.getOrDefault(kind, 0xFF9AD5), 600));
        }
    }

    /** Спутник ищет: kind = village | iron | diamond | … */
    public static void find(ServerPlayerEntity player, CompanionEntity c, String kind) {
        String lang = Lang.of(player);
        ServerWorld w = player.getServerWorld();
        String name = Lang.get(lang, "find.name." + kind);
        c.getLookControl().lookAt(player, 30f, 30f);
        if (kind.equals("village")) {
            BlockPos v = village(w, player.getBlockPos());
            if (v == null) { c.playAnim(Anim.SHY); c.sayKeyImportant(player, "find.novillage"); return; }
            c.playAnim(Anim.POINT);
            faceTowards(c, v);
            c.sayKeyImportant(player, "find.village", where(lang, player.getBlockPos(), v, false));
            mark(player, name, v, kind);
            return;
        }
        if (!TAGS.containsKey(kind)) return;
        Found f = ore(w, player.getBlockPos(), kind, kind.equals("diamond") || kind.equals("emerald") ? 48 : 36);
        if (f == null) {
            c.playAnim(Anim.SHY);
            c.sayKeyImportant(player, "find.none", name, Lang.get(lang, "find.hint." + kind));
            return;
        }
        c.playAnim(Anim.POINT);
        faceTowards(c, f.pos());
        c.sayKeyImportant(player, "find.ore", name, where(lang, player.getBlockPos(), f.pos(), true),
                f.count() > 1 ? Lang.format(Lang.get(lang, "find.count"), f.count()) : "");
        mark(player, name, f.pos(), kind);
    }

    private static void faceTowards(CompanionEntity c, BlockPos p) {
        float yaw = (float) (MathHelper.atan2(p.getZ() + 0.5 - c.getZ(), p.getX() + 0.5 - c.getX()) * 57.2958) - 90f;
        c.setYaw(yaw);
        c.setBodyYaw(yaw);
        c.setHeadYaw(yaw);
    }

    // =====================================================================
    // Проводить до деревни
    // =====================================================================
    public static class Guide extends CompanionTask {
        private final BlockPos target;
        private Vec3d lastCheck;
        private int waitTalk;

        public Guide(CompanionEntity c, ServerPlayerEntity owner, BlockPos target) {
            super(c, owner, "guide");
            this.target = target;
            this.endKey = "guide.arrived";
        }

        @Override
        public void start() {
            super.start();
            lastCheck = c.getPos();
        }

        private double horizontal(Vec3d from) {
            double dx = target.getX() + 0.5 - from.x, dz = target.getZ() + 0.5 - from.z;
            return Math.sqrt(dx * dx + dz * dz);
        }

        @Override
        protected boolean work() {
            if (ticks > 20 * 60 * 20) { endKey = "guide.giveup"; return true; }
            if (horizontal(owner.getPos()) < 28) {
                endKey = "guide.arrived";
                c.playAnim(Anim.CHEER);
                return true;
            }
            double behind = c.distanceTo(owner);
            if (behind > 16) {
                c.getNavigation().stop();
                c.getLookControl().lookAt(owner, 30f, 30f);
                if (waitTalk-- <= 0) {
                    c.sayKey(owner, "guide.wait");
                    c.playAnim(Anim.WAVE);
                    waitTalk = 240;
                }
                if (behind > 56) c.teleportNear(owner);
                return false;
            }
            if (ticks % 20 == 1 || c.getNavigation().isIdle()) {
                Vec3d to = new Vec3d(target.getX() + 0.5 - c.getX(), 0, target.getZ() + 0.5 - c.getZ()).normalize();
                Vec3d step = c.getPos().add(to.multiply(12));
                BlockPos top = world.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, BlockPos.ofFloored(step));
                c.getNavigation().startMovingTo(top.getX() + 0.5, top.getY(), top.getZ() + 0.5, behind < 7 ? 1.2 : 0.85);
            }
            if (ticks % 100 == 0) {
                if (c.getPos().squaredDistanceTo(lastCheck) < 4 && behind < 10) {
                    // застряли — звёздный прыжок на несколько блоков вперёд
                    Vec3d to = new Vec3d(target.getX() - c.getX(), 0, target.getZ() - c.getZ()).normalize();
                    BlockPos top = world.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, BlockPos.ofFloored(c.getPos().add(to.multiply(6))));
                    world.spawnParticles(net.minecraft.particle.ParticleTypes.END_ROD, c.getX(), c.getBodyY(0.5), c.getZ(), 15, 0.3, 0.5, 0.3, 0.03);
                    c.refreshPositionAndAngles(top.getX() + 0.5, top.getY(), top.getZ() + 0.5, c.getYaw(), 0f);
                }
                lastCheck = c.getPos();
            }
            if (ticks % 900 == 450) {
                c.sayKey(owner, "guide.chat", (int) horizontal(owner.getPos()));
            }
            return false;
        }
    }
}
