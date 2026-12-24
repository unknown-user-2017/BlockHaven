package com.blockhaven.starfall.saga;

import com.blockhaven.heartbound.Lang;
import com.blockhaven.starfall.ModContent;
import com.blockhaven.starfall.SfNet;
import com.blockhaven.starfall.StarfallState;
import com.blockhaven.starfall.village.Folk;
import net.minecraft.entity.EntityType;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Задания жителей звёздной деревни: «принеси» и «победи». У каждого жителя — цепочка из одного-двух заданий.
 * Тексты: q.&lt;id&gt;.title / .offer / .done. Награда — вещи и слава деревни.
 */
public final class Quests {
    private Quests() {}

    public enum Kind { BRING, KILL }

    public record Quest(String id, Folk giver, Kind kind, Item item, EntityType<?> mob, int need, int fame,
                        String requires, List<Supplier<ItemStack>> reward) {
        public String title(String lang) { return Lang.get(lang, "q." + id + ".title"); }
    }

    public static final Map<String, Quest> ALL = new LinkedHashMap<>();

    private static Supplier<ItemStack> st(Item i, int n) { return () -> new ItemStack(i, n); }

    @SafeVarargs
    private static void bring(String id, Folk giver, Item item, int need, int fame, String requires, Supplier<ItemStack>... reward) {
        ALL.put(id, new Quest(id, giver, Kind.BRING, item, null, need, fame, requires, List.of(reward)));
    }

    @SafeVarargs
    private static void kill(String id, Folk giver, EntityType<?> mob, int need, int fame, String requires, Supplier<ItemStack>... reward) {
        ALL.put(id, new Quest(id, giver, Kind.KILL, null, mob, need, fame, requires, List.of(reward)));
    }

    static {
        bring("astro_glass", Folk.ASTRONOMER, Items.GLASS, 8, 10, null, st(Items.EMERALD, 6), st(ModContent.STAR_DUST, 4));
        bring("astro_shard", Folk.ASTRONOMER, ModContent.STAR_SHARD, 1, 15, "astro_glass", st(Items.SPYGLASS, 1), st(ModContent.WISHING_STAR, 1));
        bring("herb_flowers", Folk.HERBALIST, Items.POPPY, 6, 8, null, st(Items.EMERALD, 4), st(Items.GOLDEN_CARROT, 4));
        bring("herb_eyes", Folk.HERBALIST, Items.SPIDER_EYE, 4, 12, "herb_flowers", st(Items.GOLDEN_APPLE, 2), st(Items.EMERALD, 6));
        bring("smith_coal", Folk.SMITH, Items.COAL, 16, 8, null, st(Items.EMERALD, 6), st(Items.IRON_INGOT, 4));
        bring("smith_iron", Folk.SMITH, Items.IRON_INGOT, 12, 15, "smith_coal", st(Items.DIAMOND, 2), st(Items.EMERALD, 8));
        bring("baker_wheat", Folk.BAKER, Items.WHEAT, 20, 8, null, st(Items.BREAD, 12), st(Items.CAKE, 1), st(Items.EMERALD, 3));
        bring("baker_sugar", Folk.BAKER, Items.SUGAR_CANE, 12, 10, "baker_wheat", st(Items.PUMPKIN_PIE, 8), st(Items.EMERALD, 5));
        bring("fisher_cod", Folk.FISHER, Items.COD, 6, 10, null, st(Items.EMERALD, 5), st(Items.NAUTILUS_SHELL, 1));
        bring("mason_cobble", Folk.MASON, Items.COBBLESTONE, 32, 6, null, st(Items.STONE_BRICKS, 24), st(Items.EMERALD, 4));
        bring("shepherd_wool", Folk.SHEPHERD, Items.WHITE_WOOL, 8, 8, null, st(Items.EMERALD, 5), st(Items.LEAD, 2));
        bring("inn_honey", Folk.INNKEEPER, Items.HONEY_BOTTLE, 2, 10, null, st(Items.GOLDEN_APPLE, 1), st(Items.EMERALD, 6));
        bring("ench_lapis", Folk.ENCHANTER, Items.LAPIS_LAZULI, 16, 12, null, st(Items.EXPERIENCE_BOTTLE, 12), st(Items.EMERALD, 6));
        bring("story_pearl", Folk.STORYTELLER, Items.ENDER_PEARL, 2, 12, null, st(Items.EMERALD, 8), st(ModContent.STAR_DUST, 6));
        bring("farmer_bone", Folk.FARMER, Items.BONE_MEAL, 12, 8, null, st(Items.GOLDEN_CARROT, 8), st(Items.EMERALD, 3));
        bring("farmer_pumpkin", Folk.FARMER, Items.PUMPKIN, 4, 10, "farmer_bone", st(Items.HAY_BLOCK, 4), st(Items.EMERALD, 6));
        bring("bard_string", Folk.BARD, Items.STRING, 8, 8, null, st(Items.MUSIC_DISC_CAT, 1), st(Items.NOTE_BLOCK, 2));
        bring("bard_amethyst", Folk.BARD, Items.AMETHYST_SHARD, 6, 10, "bard_string", st(Items.JUKEBOX, 1), st(Items.EMERALD, 6));
        bring("lib_books", Folk.LIBRARIAN, Items.BOOK, 4, 10, null, st(Items.BOOKSHELF, 4), st(Items.EMERALD, 6));
        bring("lib_feather", Folk.LIBRARIAN, Items.FEATHER, 8, 8, "lib_books", st(Items.NAME_TAG, 1), st(Items.EMERALD, 5));
        kill("guard_zombies", Folk.GUARD, EntityType.ZOMBIE, 8, 15, null, st(Items.SHIELD, 1), st(Items.EMERALD, 8));
        kill("guard_skeletons", Folk.GUARD, EntityType.SKELETON, 6, 15, "guard_zombies", st(Items.CROSSBOW, 1), st(Items.EMERALD, 10));
        kill("guardf_spiders", Folk.GUARD_F, EntityType.SPIDER, 5, 12, null, st(Items.BOW, 1), st(Items.ARROW, 32));
        kill("guardf_creepers", Folk.GUARD_F, EntityType.CREEPER, 3, 15, "guardf_spiders", st(Items.IRON_CHESTPLATE, 1), st(Items.EMERALD, 8));
        bring("kidb_slime", Folk.KID_BOY, Items.SLIME_BALL, 2, 6, null, st(Items.COOKIE, 8), st(Items.EMERALD, 2));
        bring("kidb_amethyst", Folk.KID_BOY, Items.AMETHYST_SHARD, 3, 6, "kidb_slime", st(ModContent.STAR_DUST, 3), st(Items.FIREWORK_ROCKET, 6));
        bring("kidg_cornflower", Folk.KID_GIRL, Items.CORNFLOWER, 3, 6, null, st(Items.COOKIE, 8), st(Items.EMERALD, 2));
        bring("kidg_fish", Folk.KID_GIRL, Items.SALMON, 2, 6, "kidg_cornflower", st(Items.CAKE, 1), st(ModContent.STAR_DUST, 3));
        kill("asterian_shulkers", Folk.ASTERIAN, EntityType.ENDERMAN, 5, 15, null, st(Items.SHULKER_SHELL, 2), st(ModContent.WISHING_STAR, 1));
        bring("asterianf_chorus", Folk.ASTERIAN_F, Items.CHORUS_FRUIT, 16, 10, null, st(Items.ENDER_PEARL, 6), st(ModContent.STAR_SHARD, 1));
    }

    // ------------------------------------------------------------------ состояние

    public static StarfallState.PlayerData data(ServerPlayerEntity p) {
        return StarfallState.get(p.getServer()).of(p.getUuid());
    }

    /** Задание, которое этот житель может предложить сейчас (или null). */
    public static Quest offerFor(ServerPlayerEntity p, Folk giver) {
        var d = data(p);
        for (Quest q : ALL.values()) {
            if (q.giver != giver || d.done.contains(q.id) || d.quests.containsKey(q.id)) continue;
            if (q.requires != null && !d.done.contains(q.requires)) continue;
            return q;
        }
        return null;
    }

    /** Взятое у этого жителя задание (или null). */
    public static Quest activeFor(ServerPlayerEntity p, Folk giver) {
        var d = data(p);
        for (String id : d.quests.keySet()) {
            Quest q = ALL.get(id);
            if (q != null && q.giver == giver) return q;
        }
        return null;
    }

    public static int progress(ServerPlayerEntity p, Quest q) {
        if (q.kind == Kind.KILL) return Math.min(q.need, data(p).quests.getOrDefault(q.id, 0));
        return Math.min(q.need, p.getInventory().count(q.item));
    }

    public static boolean ready(ServerPlayerEntity p, Quest q) {
        return data(p).quests.containsKey(q.id) && progress(p, q) >= q.need;
    }

    public static void accept(ServerPlayerEntity p, Quest q) {
        var d = data(p);
        if (d.done.contains(q.id) || d.quests.containsKey(q.id)) return;
        d.quests.put(q.id, 0);
        StarfallState.get(p.getServer()).markDirty();
        p.sendMessage(Text.literal("✦ " + Lang.tr(p, "q.accepted", q.title(Lang.of(p)))).formatted(Formatting.GOLD), false);
        p.playSoundToPlayer(SoundEvents.UI_BUTTON_CLICK.value(), SoundCategory.PLAYERS, 0.6f, 1.2f);
        SfNet.sync(p, false);
    }

    /** Сдать задание: забрать вещи, выдать награду. false — если ещё не готово. */
    public static boolean turnIn(ServerPlayerEntity p, Quest q) {
        if (!ready(p, q)) return false;
        var d = data(p);
        if (q.kind == Kind.BRING) {
            int left = q.need;
            var inv = p.getInventory();
            for (int i = 0; i < inv.size() && left > 0; i++) {
                ItemStack s = inv.getStack(i);
                if (!s.isOf(q.item)) continue;
                int take = Math.min(left, s.getCount());
                s.decrement(take);
                left -= take;
            }
        }
        d.quests.remove(q.id);
        d.done.add(q.id);
        int before = d.fame;
        d.fame += q.fame;
        StarfallState.get(p.getServer()).markDirty();
        for (Supplier<ItemStack> r : q.reward) {
            ItemStack s = r.get();
            if (!p.giveItemStack(s)) p.dropItem(s, false);
        }
        p.addExperience(10 + q.fame);
        p.playSoundToPlayer(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.7f, 1.1f);
        p.sendMessage(Text.literal("✦ " + Lang.tr(p, "q.completed", q.title(Lang.of(p)), q.fame)).formatted(Formatting.GOLD), false);
        String t0 = title(before), t1 = title(d.fame);
        if (!t0.equals(t1)) {
            p.sendMessage(Text.literal("★ " + Lang.tr(p, "q.newtitle", Lang.tr(p, "q.title." + t1))).formatted(Formatting.LIGHT_PURPLE, Formatting.BOLD), false);
            p.playSoundToPlayer(SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.8f, 1.0f);
        }
        SfNet.sync(p, false);
        return true;
    }

    /** Что было готово в прошлую проверку — чтобы сказать «можно сдавать» один раз. */
    private static final java.util.Map<java.util.UUID, java.util.Set<String>> wasReady = new java.util.HashMap<>();
    private static final java.util.Map<java.util.UUID, String> lastMarks = new java.util.HashMap<>();

    /** Раз в 2 секунды: собрала нужное — сообщить, у кого сдавать, и обновить подсветку. */
    public static void tick(net.minecraft.server.MinecraftServer server) {
        if (server.getTicks() % 40 != 0) return;
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) check(p);
    }

    public static void check(ServerPlayerEntity p) {
        {
            var d = data(p);
            if (d.quests.isEmpty()) { wasReady.remove(p.getUuid()); lastMarks.remove(p.getUuid()); return; }
            var before = wasReady.computeIfAbsent(p.getUuid(), k -> new java.util.HashSet<>());
            java.util.Set<String> now = new java.util.HashSet<>();
            for (String id : d.quests.keySet()) {
                Quest q = ALL.get(id);
                if (q == null || !ready(p, q)) continue;
                now.add(id);
                if (!before.contains(id)) {
                    p.sendMessage(Text.literal("✦ " + Lang.tr(p, "q.ready", q.title(Lang.of(p)), giverName(p, q)) + " " + where(p, q.giver))
                            .formatted(Formatting.GREEN), false);
                    p.playSoundToPlayer(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.6f, 1.4f);
                }
            }
            before.clear();
            before.addAll(now);
            String m = marks(p);
            if (!m.equals(lastMarks.put(p.getUuid(), m))) SfNet.sync(p, false);
        }
    }

    /** Ближайший житель-заказчик рядом с игроком (в том же мире), или null. */
    public static com.blockhaven.starfall.village.StarFolkEntity findGiver(ServerPlayerEntity p, Folk f) {
        var list = p.getServerWorld().getEntitiesByClass(com.blockhaven.starfall.village.StarFolkEntity.class,
                p.getBoundingBox().expand(400, 200, 400), e -> e.getKind() == f && e.isAlive());
        com.blockhaven.starfall.village.StarFolkEntity best = null;
        for (var e : list) if (best == null || e.squaredDistanceTo(p) < best.squaredDistanceTo(p)) best = e;
        return best;
    }

    /** Имя заказчика: «Фермер Колос», а если его не видно — название ремесла. */
    public static String giverName(ServerPlayerEntity p, Quest q) {
        var e = findGiver(p, q.giver);
        return e != null ? e.name(Lang.of(p)) : Lang.get(Lang.of(p), q.giver.key("name"));
    }

    /** «(север-восток, 45 бл.)» — куда идти к заказчику; пусто, если он в другом мире. */
    public static String where(ServerPlayerEntity p, Folk f) {
        var e = findGiver(p, f);
        if (e == null) {
            // деревня в обычном мире
            BlockPos v = StarfallState.get(p.getServer()).village;
            if (v == null || p.getServerWorld() != p.getServer().getOverworld()) return "";
            return "(" + dir(p, v.getX() - p.getX(), v.getZ() - p.getZ()) + ")";
        }
        return "(" + dir(p, e.getX() - p.getX(), e.getZ() - p.getZ()) + ")";
    }

    private static String dir(ServerPlayerEntity p, double dx, double dz) {
        int dist = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
        if (dist < 6) return Lang.tr(p, "q.where.here");
        // 0 = юг, по часовой: юго-запад, запад…
        int oct = Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(-dx, dz)) / 45.0), 8);
        return Lang.tr(p, "q.where", Lang.tr(p, "q.dir." + oct), dist);
    }

    /** Звание по славе. */
    public static String title(int fame) {
        if (fame >= 200) return "legend";
        if (fame >= 120) return "hero";
        if (fame >= 60) return "defender";
        if (fame >= 20) return "friend";
        return "guest";
    }

    /** Засчитать победу над мобом. */
    public static void onKill(ServerPlayerEntity p, EntityType<?> type) {
        var d = data(p);
        boolean changed = false;
        for (var e : d.quests.entrySet()) {
            Quest q = ALL.get(e.getKey());
            if (q == null || q.kind != Kind.KILL || q.mob != type || e.getValue() >= q.need) continue;
            e.setValue(e.getValue() + 1);
            changed = true;
            p.sendMessage(Text.literal("✦ " + q.title(Lang.of(p)) + ": " + e.getValue() + "/" + q.need).formatted(Formatting.GRAY), true);
        }
        if (changed) {
            StarfallState.get(p.getServer()).markDirty();
            SfNet.sync(p, false);
        }
    }

    /** Строка цели: «8 × Стекло» или «Зомби: 3/8». */
    public static String goal(ServerPlayerEntity p, Quest q) {
        String what = q.kind == Kind.BRING ? q.item.getName().getString() : q.mob.getName().getString();
        return Lang.tr(p, q.kind == Kind.BRING ? "q.goal.bring" : "q.goal.kill", what, progress(p, q), q.need);
    }

    /** Для журнала и меток над головами: «id|название|цель|готово;…» и «вид:!|?,…». */
    public static String encode(ServerPlayerEntity p) {
        var d = data(p);
        String lang = Lang.of(p);
        StringBuilder sb = new StringBuilder();
        for (String id : d.quests.keySet()) {
            Quest q = ALL.get(id);
            if (q == null) continue;
            if (sb.length() > 0) sb.append(';');
            sb.append(clean(q.title(lang))).append('|').append(clean(goal(p, q))).append('|')
                    .append(ready(p, q) ? 1 : 0).append('|').append(clean(giverName(p, q) + " " + where(p, q.giver)));
        }
        return sb.toString();
    }

    public static String marks(ServerPlayerEntity p) {
        StringBuilder sb = new StringBuilder();
        for (Folk f : Folk.values()) {
            char m = 0;
            Quest a = activeFor(p, f);
            if (a != null && ready(p, a)) m = '?';
            else if (a != null) m = '*'; // взято, ещё собираем — житель подсвечен
            else if (offerFor(p, f) != null) m = '!';
            if (m == 0) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(f.id()).append(':').append(m);
        }
        return sb.toString();
    }

    private static String clean(String s) {
        return s.replace(';', ',').replace('|', '/').replace('\n', ' ');
    }

    public static List<String> ids() {
        return new ArrayList<>(ALL.keySet());
    }

}
