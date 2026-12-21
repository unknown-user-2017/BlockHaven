package com.blockhaven.heartbound;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.registry.tag.StructureTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Необязательные задания спутников: принести что-то, посмотреть вместе на звёзды, сходить в деревню.
 * Предлагают сами (кнопки в чате «Помогу» / «Не сейчас»), отказаться можно всегда.
 */
public final class Quests {
    private Quests() {}

    /** item == null — особое задание (stargaze, village). */
    public record Q(String id, Predicate<ItemStack> item, Item icon, int count, int min, int affection, Supplier<ItemStack> reward) {}

    private static ItemStack starItem(String id, int n) {
        Item it = Registries.ITEM.get(Identifier.of("starfall", id));
        return new ItemStack(it == Items.AIR ? Items.GLOWSTONE_DUST : it, n);
    }

    private static ItemStack named(Item item, String key, Formatting color) {
        ItemStack s = new ItemStack(item);
        s.set(DataComponentTypes.CUSTOM_NAME, Text.translatable(key).formatted(color).styled(st -> st.withItalic(false)));
        return s;
    }

    private static Predicate<ItemStack> is(Item i) { return s -> s.isOf(i); }

    static final List<Q> LIRA = List.of(
            new Q("glow", is(Items.GLOW_BERRIES), Items.GLOW_BERRIES, 4, 5, 6, () -> new ItemStack(Items.FIREWORK_ROCKET, 4)),
            new Q("amethyst", is(Items.AMETHYST_SHARD), Items.AMETHYST_SHARD, 6, 15, 6, () -> named(Items.SPYGLASS, "item.heartbound.lira_spyglass", Formatting.LIGHT_PURPLE)),
            new Q("stargaze", null, Items.SPYGLASS, 1, 25, 8, () -> starItem("star_dust", 4)),
            new Q("flowers", s -> s.isIn(ItemTags.FLOWERS), Items.POPPY, 8, 35, 6, () -> new ItemStack(Items.GOLDEN_CARROT, 6)),
            new Q("cake", is(Items.CAKE), Items.CAKE, 1, 50, 10, () -> starItem("wishing_star", 1)),
            new Q("lapis", is(Items.LAPIS_LAZULI), Items.LAPIS_LAZULI, 12, 65, 8, () -> new ItemStack(Items.EXPERIENCE_BOTTLE, 10)));

    static final List<Q> KAI = List.of(
            new Q("salmon", is(Items.COOKED_SALMON), Items.COOKED_SALMON, 3, 5, 6, () -> new ItemStack(Items.ARROW, 16)),
            new Q("iron", is(Items.IRON_INGOT), Items.IRON_INGOT, 8, 15, 6, () -> named(Items.SHIELD, "item.heartbound.kai_shield", Formatting.AQUA)),
            new Q("village", null, Items.EMERALD, 1, 25, 8, () -> new ItemStack(Items.EMERALD, 5)),
            new Q("books", is(Items.BOOK), Items.BOOK, 3, 35, 6, () -> starItem("star_dust", 4)),
            new Q("apple", is(Items.GOLDEN_APPLE), Items.GOLDEN_APPLE, 1, 50, 10, () -> starItem("wishing_star", 1)),
            new Q("watch", null, Items.SPYGLASS, 1, 65, 8, () -> new ItemStack(Items.DIAMOND, 2)));

    public static List<Q> of(Persona p) {
        return p == Persona.LIRA ? LIRA : KAI;
    }

    static Q current(CompanionEntity c) {
        List<Q> l = of(c.getPersona());
        return c.life.questIndex < l.size() ? l.get(c.life.questIndex) : null;
    }

    private static String key(CompanionEntity c, Q q, String part) {
        return "quest." + q.id + "." + part;
    }

    /** Раз в секунду. true — что-то сказал. */
    static boolean tick(ServerPlayerEntity owner, CompanionEntity c) {
        Life l = c.life;
        Q q = current(c);
        if (q == null) return false;
        switch (l.questState) {
            case "offered" -> {
                l.questTimer -= 20;
                if (l.questTimer <= 0) { l.questState = ""; l.questCd = 6000; sync(c); }
            }
            case "active" -> {
                if (q.id.equals("village") && c.age % 200 == 0
                        && owner.getServerWorld().getStructureAccessor().getStructureContaining(owner.getBlockPos(), StructureTags.VILLAGE).hasChildren()) {
                    complete(owner, c, q);
                    return true;
                }
            }
            default -> {
                if (l.questCd > 0) { l.questCd -= 20; return false; }
                if (c.getAffection() < q.min || c.isBusy() || c.getAnim() != Anim.NONE) return false;
                offer(owner, c, q);
                return true;
            }
        }
        return false;
    }

    /** Предложить задание (или напомнить активное). */
    static void offer(ServerPlayerEntity owner, CompanionEntity c, Q q) {
        Life l = c.life;
        l.questState = "offered";
        l.questTimer = 2400;
        sync(c);
        c.getLookControl().lookAt(owner, 30f, 30f);
        c.sayKeyImportant(owner, key(c, q, "ask"));
        String lang = Lang.of(owner);
        String who = c.getPersona().id;
        MutableText buttons = Text.literal("   ")
                .append(button(Lang.get(lang, "quest.accept"), "/companion quest accept " + who, Formatting.GREEN, Lang.get(lang, "quest.accept.tip")))
                .append(Text.literal("  "))
                .append(button(Lang.get(lang, "quest.decline"), "/companion quest decline " + who, Formatting.GRAY, Lang.get(lang, "quest.decline.tip")));
        owner.sendMessage(buttons, false);
        owner.playSoundToPlayer(SoundEvents.BLOCK_NOTE_BLOCK_BELL.value(), SoundCategory.NEUTRAL, 0.6f, 1.4f);
    }

    private static Text button(String label, String command, Formatting color, String tip) {
        return Text.literal("[" + label + "]").styled(s -> s.withColor(color).withBold(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal(tip))));
    }

    /** accept / decline / give / ask (из окна, чата или команды). */
    public static void action(ServerPlayerEntity owner, CompanionEntity c, String arg) {
        Life l = c.life;
        Q q = current(c);
        if (q == null) { c.sayKey(owner, "quest.alldone"); return; }
        switch (arg) {
            case "accept" -> {
                if (!l.questState.equals("offered") && !l.questState.isEmpty()) return;
                l.questState = "active";
                sync(c);
                c.playAnim(Anim.CHEER);
                c.sayKeyImportant(owner, key(c, q, "accepted"));
            }
            case "decline" -> {
                if (l.questState.equals("active") || l.questState.equals("offered")) {
                    l.questState = "";
                    l.questCd = 12000;
                    sync(c);
                    c.sayKey(owner, "quest.declined");
                }
            }
            case "ask" -> {
                if (l.questState.equals("active")) c.sayKeyImportant(owner, key(c, q, "ask"));
                else if (c.getAffection() < q.min) c.sayKey(owner, "quest.later", q.min);
                else offer(owner, c, q);
            }
            case "give" -> {
                if (!l.questState.equals("active")) return;
                if (q.item == null) { c.sayKey(owner, key(c, q, "hint")); return; }
                int have = count(owner, q.item);
                if (have < q.count && !owner.isCreative()) { c.sayKey(owner, "quest.notyet", have, q.count); return; }
                if (!owner.isCreative()) take(owner, q.item, q.count);
                complete(owner, c, q);
            }
            default -> { }
        }
    }

    /** Событие для особых заданий: stargaze — смотрели вместе на звёзды ночью. */
    static void onEvent(ServerPlayerEntity owner, CompanionEntity c, String event) {
        Q q = current(c);
        if (q == null || !c.life.questState.equals("active")) return;
        if ((q.id.equals("stargaze") || q.id.equals("watch")) && event.equals("stargaze")) {
            long t = c.getWorld().getTimeOfDay() % 24000L;
            if (t > 13000 && t < 23000) complete(owner, c, q);
            else c.sayKey(owner, key(c, q, "hint"));
        }
    }

    private static void complete(ServerPlayerEntity owner, CompanionEntity c, Q q) {
        Life l = c.life;
        l.questIndex++;
        l.questState = "";
        l.questCd = 9000;
        sync(c);
        c.addAffection(q.affection);
        c.playAnim(Anim.CHEER);
        c.sayKeyImportant(owner, key(c, q, "done"));
        ItemStack reward = q.reward.get();
        if (!owner.giveItemStack(reward.copy())) owner.dropItem(reward.copy(), false);
        owner.sendMessage(Text.literal("✦ " + Lang.tr(owner, "quest.reward", q.affection))
                .append(Text.translatable(reward.getItem().getTranslationKey())).formatted(Formatting.GOLD), false);
        owner.playSoundToPlayer(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.7f, 1.2f);
        c.burst(ParticleTypes.HEART, 12);
    }

    static int count(ServerPlayerEntity p, Predicate<ItemStack> item) {
        int n = 0;
        for (int i = 0; i < p.getInventory().size(); i++) {
            ItemStack s = p.getInventory().getStack(i);
            if (item.test(s)) n += s.getCount();
        }
        return n;
    }

    private static void take(ServerPlayerEntity p, Predicate<ItemStack> item, int count) {
        for (int i = 0; i < p.getInventory().size() && count > 0; i++) {
            ItemStack s = p.getInventory().getStack(i);
            if (!item.test(s)) continue;
            int t = Math.min(count, s.getCount());
            s.decrement(t);
            count -= t;
        }
    }

    /** Что показывать в окне спутника: "id|state|count|icon". */
    static void sync(CompanionEntity c) {
        Q q = current(c);
        c.setQuestInfo(q == null ? "" : q.id + "|" + c.life.questState + "|" + q.count + "|" + Registries.ITEM.getId(q.icon));
    }
}
