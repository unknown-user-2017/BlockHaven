package com.blockhaven.heartbound;

import net.minecraft.block.Blocks;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Difficulty;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.*;

/**
 * «Режиссёр», как в Left 4 Dead: следит за темпом игры у каждого игрока и время от времени устраивает события.
 * Когда спокойно — нежности, болтовня Лиры и Кая, закат, светлячки, звездопад, клад, странник;
 * когда слишком долго спокойно — небольшая засада (с наградой); после напряжения — только тёплые, спокойные моменты.
 */
public final class Director {
    private Director() {}

    /** События (для команды /companion director event …). */
    public static final List<String> EVENTS = List.of("romance", "banter", "sweet", "sunset", "sleep", "wisps", "shower",
            "treasure", "wanderer", "ambush");

    private static final Map<UUID, St> STATE = new HashMap<>();

    /** Внешние события (странник из деревни) — подключаются из Звездопада. */
    public static java.util.function.Predicate<ServerPlayerEntity> wandererHook = p -> false;
    /** Центр звёздной деревни (засад рядом не будет). */
    public static java.util.function.Function<MinecraftServer, BlockPos> villageCenter = s -> null;

    static final class St {
        float intensity;
        int nextIn = 120;
        int sinceExcite;
        int relax;
        int idleSec;
        Vec3d lastPos;
        float lastHp = -1;
        final Map<String, Long> last = new HashMap<>();
        // разговор Лиры и Кая
        final ArrayDeque<Object[]> lines = new ArrayDeque<>();
        int lineDelay;
        // светлячки / звездопад
        int wisps, shower;
        // засада
        final List<UUID> ambush = new ArrayList<>();
        int ambushWarn, ambushTimer;
        // клад
        BlockPos treasure;
        int treasureTimer;
        String lastEvent = "-";
    }

    private static St st(ServerPlayerEntity p) {
        return STATE.computeIfAbsent(p.getUuid(), u -> new St());
    }

    public static void clear() {
        STATE.clear();
    }

    public static void tick(MinecraftServer server) {
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            St s = st(p);
            perTick(p, s);
            if ((server.getTicks() + p.getId()) % 20 == 0) second(p, s);
        }
    }

    /** Для игроков вне списка (тестовый игрок): только очередь реплик и эффекты, без случайных событий. */
    public static void tickLines(ServerPlayerEntity p) {
        perTick(p, st(p));
    }

    // ------------------------------------------------------------------ каждую секунду / тик

    private static void perTick(ServerPlayerEntity p, St s) {
        if (!s.lines.isEmpty() && --s.lineDelay <= 0) {
            Object[] l = s.lines.poll();
            CompanionEntity c = (CompanionEntity) l[0];
            if (c.isAlive() && c.getWorld() == p.getWorld()) {
                c.speak(p, (String) l[1], true);
                CompanionEntity other = (CompanionEntity) l[2];
                if (other != null && other.isAlive()) c.getLookControl().lookAt(other, 30f, 30f);
            }
            s.lineDelay = Math.min(220, 60 + ((String) l[1]).length() * 2);
        }
    }

    private static void second(ServerPlayerEntity p, St s) {
        ServerWorld w = p.getServerWorld();
        HeartboundConfig cfg = HeartboundConfig.get();
        // --- темп: урон и монстры повышают напряжение, оно спадает само
        float hp = p.getHealth();
        if (s.lastHp >= 0 && hp < s.lastHp) s.intensity += (s.lastHp - hp) * 1.5f;
        s.lastHp = hp;
        int hostiles = w.getEntitiesByClass(HostileEntity.class, p.getBoundingBox().expand(10), e -> e.getTarget() == p || e.squaredDistanceTo(p) < 36).size();
        s.intensity = Math.min(40, s.intensity + Math.min(3, hostiles) * 0.6f) * 0.96f;
        Vec3d pos = p.getPos();
        s.idleSec = s.lastPos != null && pos.squaredDistanceTo(s.lastPos) < 0.05 ? s.idleSec + 1 : 0;
        s.lastPos = pos;

        tickWisps(p, s);
        tickShower(p, s);
        tickAmbush(p, s);
        tickTreasure(p, s);

        if (cfg.director.equals("off") || !p.isAlive() || p.isSleeping() || p.isSpectator()) return;
        boolean calm = s.intensity < 4 && s.ambush.isEmpty();
        if (!calm) return;
        s.sinceExcite++;
        if (s.relax > 0) s.relax--;
        if (--s.nextIn > 0) return;
        s.nextIn = interval(cfg, p.getRandom());
        String e = choose(p, s);
        if (e != null) fire(p, e);
    }

    private static int interval(HeartboundConfig cfg, Random r) {
        return switch (cfg.director) {
            case "rare" -> 360 + r.nextInt(240);
            case "often" -> 90 + r.nextInt(90);
            default -> 180 + r.nextInt(180);
        };
    }

    // ------------------------------------------------------------------ выбор события

    private static String choose(ServerPlayerEntity p, St s) {
        ServerWorld w = p.getServerWorld();
        HeartboundConfig cfg = HeartboundConfig.get();
        long t = w.getTimeOfDay() % 24000L;
        boolean night = t > 13000 && t < 23000;
        boolean over = w.getRegistryKey() == World.OVERWORLD;
        boolean sky = w.isSkyVisible(p.getBlockPos());
        List<CompanionEntity> cs = companions(p);
        int bestAff = cs.stream().mapToInt(CompanionEntity::getAffection).max().orElse(0);
        Map<String, Double> wt = new LinkedHashMap<>();
        if (!cs.isEmpty()) {
            if (cfg.autoRomance && bestAff >= 30) wt.put("romance", 3.0 + bestAff / 25.0);
            if (cs.size() >= 2) wt.put("banter", 3.0);
            wt.put("sweet", 1.5);
            if (over && sky && t > 11600 && t < 12900) wt.put("sunset", 8.0);
            if (over && night && t < 18500 && bestAff >= 45) wt.put("sleep", 2.5);
        }
        if (night && over) wt.put("wisps", 1.5);
        if (night && over && sky) wt.put("shower", 1.6);
        if (over && sky && s.relax == 0) wt.put("treasure", 1.6);
        if (over && !night && s.relax == 0) wt.put("wanderer", 1.4);
        if (cfg.directorDanger && s.relax == 0 && s.sinceExcite > 600 && w.getDifficulty() != Difficulty.PEACEFUL
                && !p.isCreative() && p.getHealth() >= 14 && (night || p.getY() < 40)) {
            wt.put("ambush", Math.min(4.0, 1.0 + (s.sinceExcite - 600) / 300.0));
        }
        // не повторять одно и то же слишком часто
        wt.keySet().removeIf(k -> !ready(p, s, k));
        if (wt.isEmpty()) return null;
        double sum = wt.values().stream().mapToDouble(Double::doubleValue).sum();
        double r = p.getRandom().nextDouble() * sum;
        for (var e : wt.entrySet()) {
            r -= e.getValue();
            if (r <= 0) return e.getKey();
        }
        return null;
    }

    private static boolean ready(ServerPlayerEntity p, St s, String e) {
        long now = p.getServerWorld().getTime();
        long gap = switch (e) {
            case "romance" -> 3600;
            case "banter", "sweet" -> 6000;
            case "sunset", "sleep", "shower" -> 18000;
            case "wisps", "treasure" -> 18000;
            case "wanderer", "ambush" -> 24000;
            default -> 0;
        };
        Long l = s.last.get(e);
        return l == null || now - l >= gap;
    }

    /** Запустить событие сейчас. Возвращает ключ результата для команды. */
    public static boolean fire(ServerPlayerEntity p, String e) {
        St s = st(p);
        boolean ok = switch (e) {
            case "romance" -> romance(p);
            case "banter" -> banter(p, s);
            case "sweet" -> sweet(p);
            case "sunset" -> sunset(p, s);
            case "sleep" -> sleepInvite(p);
            case "wisps" -> { s.wisps = 40; say(p, "dir.wisps", true); yield true; }
            case "shower" -> shower(p, s);
            case "treasure" -> treasure(p, s);
            case "wanderer" -> wandererHook.test(p);
            case "ambush" -> ambush(p, s);
            default -> false;
        };
        if (ok) {
            s.last.put(e, p.getServerWorld().getTime());
            s.lastEvent = e;
            HeartboundMod.LOGGER.info("Режиссёр: {} для {}", e, p.getName().getString());
        }
        return ok;
    }

    public static String status(ServerPlayerEntity p) {
        St s = st(p);
        return Lang.format(Lang.get(Lang.of(p), "dir.status"), HeartboundConfig.get().director,
                String.format(Locale.ROOT, "%.1f", s.intensity), s.nextIn, s.sinceExcite / 60, s.lastEvent);
    }

    // ------------------------------------------------------------------ события

    static List<CompanionEntity> companions(ServerPlayerEntity p) {
        return p.getServerWorld().getEntitiesByClass(CompanionEntity.class, p.getBoundingBox().expand(20),
                c -> c.isOwner(p) && c.isAlive());
    }

    /** Кто из спутников скажет реплику (свободный и с наибольшей привязанностью). */
    private static CompanionEntity speaker(ServerPlayerEntity p) {
        List<CompanionEntity> cs = companions(p);
        cs.removeIf(c -> c.isWaitingForReply());
        if (cs.isEmpty()) return null;
        return cs.get(p.getRandom().nextInt(cs.size()));
    }

    private static boolean say(ServerPlayerEntity p, String key, boolean thought) {
        CompanionEntity c = speaker(p);
        if (c == null) return false;
        if (thought) c.think(p, Lang.line(p, c.getRandom(), c.getPersona().key(key)));
        else c.sayKey(p, key);
        return true;
    }

    private record Act(Anim anim, int need) {}

    private static final List<Act> KAI_ACTS = List.of(new Act(Anim.HIGH_FIVE, 0), new Act(Anim.BOOP, 30), new Act(Anim.HUG, 40),
            new Act(Anim.HOLD, 45), new Act(Anim.CHEEK_KISS, 50), new Act(Anim.HUG_BEHIND, 55), new Act(Anim.SLAP_PLAYER, 60),
            new Act(Anim.FOREHEAD_KISS, 62), new Act(Anim.WAIST_HUG, 70), new Act(Anim.KISS, 80));
    private static final List<Act> LIRA_ACTS = List.of(new Act(Anim.BOOP, 25), new Act(Anim.TICKLE, 35), new Act(Anim.HUG, 40),
            new Act(Anim.HOLD, 45), new Act(Anim.CHEEK_KISS, 50), new Act(Anim.HEAD_REST, 55), new Act(Anim.HUG_BEHIND, 60),
            new Act(Anim.SLAP_PLAYER, 75), new Act(Anim.KISS, 80));

    /** Нежность, которую спутник выберет сам при такой привязанности. */
    public static Anim pickAct(CompanionEntity c, Random r) {
        List<Act> pool = c.getPersona() == Persona.KAI ? KAI_ACTS : LIRA_ACTS;
        int a = c.getAffection();
        double sum = 0;
        List<Act> ok = new ArrayList<>();
        for (Act x : pool) if (a >= x.need) { ok.add(x); sum += 1 + x.need / 20.0; }
        if (ok.isEmpty()) return null;
        double roll = r.nextDouble() * sum;
        for (Act x : ok) {
            roll -= 1 + x.need / 20.0;
            if (roll <= 0) return x.anim;
        }
        return ok.get(ok.size() - 1).anim;
    }

    static boolean romance(ServerPlayerEntity p) {
        if (!CompanionEntity.ownerFree(p)) return false;
        List<CompanionEntity> cs = companions(p);
        cs.removeIf(c -> !c.canInitiate(p) || c.getAffection() < 25);
        if (cs.isEmpty()) return false;
        // чем выше привязанность, тем охотнее
        cs.sort(Comparator.comparingInt(c -> -c.getAffection() - p.getRandom().nextInt(30)));
        CompanionEntity c = cs.get(0);
        Anim a = pickAct(c, p.getRandom());
        return a != null && c.initiate(p, a);
    }

    private static boolean banter(ServerPlayerEntity p, St s) {
        List<CompanionEntity> cs = companions(p);
        CompanionEntity lira = null, kai = null;
        for (CompanionEntity c : cs) {
            if (c.isWaitingForReply() || c.isBusy()) continue;
            if (c.getPersona() == Persona.LIRA) lira = c; else kai = c;
        }
        if (lira == null || kai == null || !s.lines.isEmpty()) return false;
        List<String> all = Lang.list(Lang.of(p), "banter");
        if (all.isEmpty()) return false;
        String dlg = Lang.gender(all.get(p.getRandom().nextInt(all.size())), Lang.genderOf(p));
        for (String part : dlg.split("\\s*\\|\\|\\s*")) {
            boolean isKai = part.startsWith("K:");
            String text = part.replaceFirst("^[LK]:\\s*", "");
            s.lines.add(new Object[]{isKai ? kai : lira, text, isKai ? lira : kai});
        }
        s.lineDelay = 5;
        return true;
    }

    private static boolean sweet(ServerPlayerEntity p) {
        CompanionEntity c = speaker(p);
        if (c == null) return false;
        String key = c.getAffection() >= 60 ? "dir.sweet.high" : c.getAffection() >= 25 ? "dir.sweet.mid" : "dir.sweet.low";
        c.getLookControl().lookAt(p, 30f, 30f);
        c.sayKey(p, key);
        return true;
    }

    private static boolean sunset(ServerPlayerEntity p, St s) {
        List<CompanionEntity> cs = companions(p);
        cs.removeIf(c -> !c.canInitiate(p) || c.getAffection() < 30);
        if (cs.isEmpty()) return false;
        CompanionEntity c = cs.get(0);
        if (s.idleSec >= 3 && CompanionEntity.ownerFree(p) && c.initiate(p, Anim.SIT_TOGETHER)) {
            c.sayKey(p, "dir.sunset");
            return true;
        }
        c.playAnim(Anim.SKY);
        c.sayKey(p, "dir.sunset_call");
        return true;
    }

    private static boolean sleepInvite(ServerPlayerEntity p) {
        List<CompanionEntity> cs = companions(p);
        cs.removeIf(c -> c.getAffection() < 45 || c.isWaitingForReply());
        if (cs.isEmpty()) return false;
        CompanionEntity c = cs.get(p.getRandom().nextInt(cs.size()));
        c.getLookControl().lookAt(p, 30f, 30f);
        c.playAnim(Anim.SHY);
        c.sayKey(p, "dir.sleep");
        return true;
    }

    // --- светлячки
    private static void tickWisps(ServerPlayerEntity p, St s) {
        if (s.wisps <= 0) return;
        s.wisps--;
        ServerWorld w = p.getServerWorld();
        Random r = p.getRandom();
        for (int i = 0; i < 6; i++) {
            double x = p.getX() + (r.nextDouble() - 0.5) * 14, y = p.getY() + 0.5 + r.nextDouble() * 3, z = p.getZ() + (r.nextDouble() - 0.5) * 14;
            w.spawnParticles(p, i % 2 == 0 ? ParticleTypes.GLOW : ParticleTypes.END_ROD, false, x, y, z, 1, 0.1, 0.1, 0.1, 0.005);
        }
    }

    // --- звездопад
    private static boolean shower(ServerPlayerEntity p, St s) {
        if (!p.getServerWorld().isSkyVisible(p.getBlockPos())) return false;
        s.shower = 35;
        say(p, "dir.shower", false);
        CompanionEntity c = speaker(p);
        if (c != null) c.playAnim(Anim.SKY);
        return true;
    }

    private static void tickShower(ServerPlayerEntity p, St s) {
        if (s.shower <= 0) return;
        s.shower--;
        ServerWorld w = p.getServerWorld();
        Random r = p.getRandom();
        for (int k = 0; k < 3; k++) {
            double sx = p.getX() + (r.nextDouble() - 0.5) * 120, sz = p.getZ() + (r.nextDouble() - 0.5) * 120;
            double sy = Math.max(p.getY() + 60, 170) + r.nextDouble() * 30;
            double ang = r.nextDouble() * Math.PI * 2, dx = Math.cos(ang) * 1.3, dz = Math.sin(ang) * 1.3;
            for (int i = 0; i < 12; i++) {
                w.spawnParticles(p, i < 3 ? ParticleTypes.FIREWORK : ParticleTypes.END_ROD, true, sx + dx * i, sy - i * 0.55, sz + dz * i, 1, 0, 0, 0, 0);
            }
        }
        // одна-две звезды падают по-настоящему
        if (s.shower == 25 || s.shower == 8) {
            try {
                com.blockhaven.starfall.MeteorManager.spawnNear(p);
            } catch (Throwable ignored) {
            }
        }
    }

    // --- клад
    private static boolean treasure(ServerPlayerEntity p, St s) {
        ServerWorld w = p.getServerWorld();
        Random r = p.getRandom();
        CompanionEntity c = speaker(p);
        for (int attempt = 0; attempt < 16; attempt++) {
            double ang = r.nextDouble() * Math.PI * 2, dist = 14 + r.nextDouble() * 10;
            BlockPos col = BlockPos.ofFloored(p.getX() + Math.cos(ang) * dist, 0, p.getZ() + Math.sin(ang) * dist);
            if (!w.isChunkLoaded(col)) continue;
            BlockPos top = w.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, col);
            BlockPos ground = top.down();
            var gs = w.getBlockState(ground);
            if (!(gs.isIn(BlockTags.DIRT) || gs.isIn(BlockTags.SAND) || gs.isOf(Blocks.GRAVEL) || gs.isOf(Blocks.STONE))) continue;
            if (!w.getBlockState(top).isReplaceable()) continue;
            BlockPos chest = ground.down();
            w.setBlockState(chest, Blocks.CHEST.getDefaultState());
            if (w.getBlockEntity(chest) instanceof ChestBlockEntity be) fillTreasure(be, r);
            // метка — звёздный цветок
            w.setBlockState(top, Blocks.TORCHFLOWER.getDefaultState());
            s.treasure = chest;
            s.treasureTimer = 600;
            String lang = Lang.of(p);
            Locator.mark(p, Lang.get(lang, "dir.treasure.mark"), chest, "gold");
            if (c != null) {
                c.playAnim(Anim.POINT);
                c.sayKeyImportant(p, "dir.treasure", Locator.where(lang, p.getBlockPos(), chest, false));
            } else {
                p.sendMessage(Text.literal(Lang.tr(p, "dir.treasure.nocomp", Locator.where(lang, p.getBlockPos(), chest, false))).formatted(Formatting.GOLD), false);
            }
            return true;
        }
        return false;
    }

    private static void fillTreasure(ChestBlockEntity be, Random r) {
        List<ItemStack> loot = new ArrayList<>(List.of(
                new ItemStack(Items.IRON_INGOT, 3 + r.nextInt(6)),
                new ItemStack(Items.GOLD_INGOT, 2 + r.nextInt(4)),
                new ItemStack(Items.BREAD, 3 + r.nextInt(4)),
                new ItemStack(Items.EMERALD, 2 + r.nextInt(5)),
                new ItemStack(Items.AMETHYST_SHARD, 3 + r.nextInt(6)),
                new ItemStack(com.blockhaven.starfall.ModContent.STAR_DUST, 2 + r.nextInt(4))));
        if (r.nextInt(3) == 0) loot.add(new ItemStack(Items.DIAMOND, 1 + r.nextInt(2)));
        if (r.nextInt(3) == 0) loot.add(new ItemStack(Items.GOLDEN_APPLE));
        if (r.nextInt(4) == 0) loot.add(new ItemStack(Items.NAME_TAG));
        if (r.nextInt(4) == 0) loot.add(new ItemStack(com.blockhaven.starfall.ModContent.STAR_SHARD));
        int slot = 0;
        for (ItemStack st : loot) be.setStack((slot += 1 + r.nextInt(3)) % 27, st);
    }

    private static void tickTreasure(ServerPlayerEntity p, St s) {
        if (s.treasure == null) return;
        ServerWorld w = p.getServerWorld();
        if (--s.treasureTimer <= 0 || !(w.getBlockEntity(s.treasure) instanceof ChestBlockEntity be)) {
            s.treasure = null;
            return;
        }
        if (p.squaredDistanceTo(Vec3d.ofCenter(s.treasure)) < 3 * 3 || be.isEmpty()) {
            s.treasure = null;
            say(p, "dir.treasure.found", false);
            CompanionEntity c = speaker(p);
            if (c != null) { c.playAnim(Anim.CHEER); c.addAffection(1); }
            return;
        }
        w.spawnParticles(p, ParticleTypes.END_ROD, true, s.treasure.getX() + 0.5, s.treasure.getY() + 2.5, s.treasure.getZ() + 0.5, 3, 0.15, 0.8, 0.15, 0.01);
    }

    // --- засада
    private static boolean ambush(ServerPlayerEntity p, St s) {
        BlockPos vc = villageCenter.apply(p.getServer());
        if (vc != null && p.getBlockPos().getSquaredDistance(vc) < 80 * 80) return false;
        if (p.getServerWorld().getDifficulty() == Difficulty.PEACEFUL) return false;
        s.ambushWarn = 5;
        say(p, "dir.ambush.warn", false);
        p.playSoundToPlayer(SoundEvents.AMBIENT_CAVE.value(), SoundCategory.AMBIENT, 1f, 0.8f);
        return true;
    }

    private static void tickAmbush(ServerPlayerEntity p, St s) {
        ServerWorld w = p.getServerWorld();
        if (s.ambushWarn > 0 && --s.ambushWarn == 0) {
            Random r = p.getRandom();
            int n = 3 + r.nextInt(2);
            boolean cave = p.getY() < 40 && !w.isSkyVisible(p.getBlockPos());
            for (int i = 0; i < n; i++) {
                EntityType<? extends MobEntity> type = switch (r.nextInt(cave ? 2 : 4)) {
                    case 0 -> EntityType.ZOMBIE;
                    case 1 -> EntityType.SKELETON;
                    case 2 -> EntityType.SPIDER;
                    default -> EntityType.ZOMBIE;
                };
                BlockPos at = spot(w, p, r, cave);
                if (at == null) continue;
                MobEntity m = type.create(w);
                if (m == null) continue;
                m.refreshPositionAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, r.nextFloat() * 360, 0);
                m.initialize(w, w.getLocalDifficulty(at), SpawnReason.EVENT, null);
                m.addCommandTag("hb_ambush");
                m.setTarget(p);
                w.spawnEntity(m);
                s.ambush.add(m.getUuid());
            }
            s.ambushTimer = 120;
            s.intensity += 6;
            if (s.ambush.isEmpty()) return;
            p.playSoundToPlayer(SoundEvents.EVENT_RAID_HORN.value(), SoundCategory.HOSTILE, 0.35f, 1.6f);
            say(p, "dir.ambush.go", false);
            return;
        }
        if (s.ambush.isEmpty()) return;
        s.ambush.removeIf(u -> {
            var e = w.getEntity(u);
            return e == null || !e.isAlive();
        });
        if (--s.ambushTimer <= 0 && !s.ambush.isEmpty()) {
            for (UUID u : s.ambush) { var e = w.getEntity(u); if (e != null) e.discard(); }
            s.ambush.clear();
        }
        if (s.ambush.isEmpty()) {
            // победа: награда и обязательная передышка
            s.sinceExcite = 0;
            s.relax = 240;
            s.nextIn = Math.min(s.nextIn, 60);
            CompanionEntity c = speaker(p);
            if (c != null) {
                c.playAnim(Anim.CHEER);
                c.sayKey(p, "dir.ambush.win");
                c.addAffection(2);
            }
            ItemStack prize = new ItemStack(com.blockhaven.starfall.ModContent.STAR_DUST, 2 + p.getRandom().nextInt(3));
            if (!p.giveItemStack(prize)) p.dropItem(prize, false);
        }
    }

    private static BlockPos spot(ServerWorld w, ServerPlayerEntity p, Random r, boolean cave) {
        for (int a = 0; a < 20; a++) {
            double ang = r.nextDouble() * Math.PI * 2, d = 11 + r.nextDouble() * 6;
            int x = (int) Math.floor(p.getX() + Math.cos(ang) * d), z = (int) Math.floor(p.getZ() + Math.sin(ang) * d);
            for (int dy = 4; dy >= -4; dy--) {
                BlockPos at = new BlockPos(x, p.getBlockY() + dy, z);
                if (w.getBlockState(at.down()).isSolidBlock(w, at.down()) && w.getBlockState(at).isAir() && w.getBlockState(at.up()).isAir()
                        && w.getFluidState(at).isEmpty()) return at;
            }
            if (!cave) {
                BlockPos top = w.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
                if (Math.abs(top.getY() - p.getBlockY()) < 6 && w.getFluidState(top.down()).isEmpty()) return top;
            }
        }
        return null;
    }

    /** Для тестов: живые мобы засады. */
    public static int ambushLeft(ServerPlayerEntity p) {
        return st(p).ambush.size() + (st(p).ambushWarn > 0 ? 100 : 0);
    }

    public static BlockPos treasureOf(ServerPlayerEntity p) {
        return st(p).treasure;
    }

    public static boolean talking(ServerPlayerEntity p) {
        return !st(p).lines.isEmpty();
    }

    static Box around(ServerPlayerEntity p, double r) {
        return p.getBoundingBox().expand(r);
    }
}
