package com.blockhaven.heartbound;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.Formatting;

import java.util.List;
import java.util.Set;

/**
 * Спутники. Оба — «звёздные дети» из небесного города Астерии, который рассыпался на звёзды.
 * Они упали в мир Minecraft и потеряли память. Чем сильнее привязанность — тем больше они вспоминают.
 * Все тексты — в assets/heartbound/texts/*.json (ключи начинаются с id: lira.*, kai.*).
 */
public enum Persona {
    LIRA("lira", Formatting.LIGHT_PURPLE, 0xFF8FD8,
            Set.of(Items.AMETHYST_SHARD, Items.SWEET_BERRIES, Items.CAKE, Items.GLOW_BERRIES),
            Set.of(Items.COOKIE, Items.HONEY_BOTTLE, Items.PUMPKIN_PIE, Items.DIAMOND, Items.EMERALD, Items.SPYGLASS),
            List.of(Items.AMETHYST_SHARD, Items.GLOW_BERRIES, Items.COOKIE, Items.EXPERIENCE_BOTTLE, Items.GOLDEN_CARROT, Items.FIREWORK_ROCKET, Items.LAPIS_LAZULI)),

    KAI("kai", Formatting.AQUA, 0x7FE6FF,
            Set.of(Items.COMPASS, Items.GOLDEN_APPLE, Items.COOKED_SALMON, Items.BOOK),
            Set.of(Items.APPLE, Items.BREAD, Items.IRON_INGOT, Items.COOKED_COD, Items.DIAMOND, Items.EMERALD, Items.SHIELD),
            List.of(Items.IRON_INGOT, Items.ARROW, Items.COOKED_SALMON, Items.APPLE, Items.GOLDEN_APPLE, Items.TORCH, Items.BREAD));

    /** Пороги привязанности, на которых открываются воспоминания. */
    public static final int[] MEMORY_THRESHOLDS = {10, 25, 45, 70, 100};

    public final String id;
    public final Formatting color;
    public final int rgb;
    private final Set<Item> loved;
    private final Set<Item> liked;
    public final List<Item> dailyGifts;

    Persona(String id, Formatting color, int rgb, Set<Item> loved, Set<Item> liked, List<Item> dailyGifts) {
        this.id = id;
        this.color = color;
        this.rgb = rgb;
        this.loved = loved;
        this.liked = liked;
        this.dailyGifts = dailyGifts;
    }

    /** Имя на нужном языке. */
    public String name(String lang) {
        return Lang.get(lang, id + ".name");
    }

    /** Ключ текста этого спутника: key("greet") → "lira.greet". */
    public String key(String k) {
        return id + "." + k;
    }

    public boolean slim() {
        return this == LIRA ? HeartboundConfig.get().liraSlim : HeartboundConfig.get().kaiSlim;
    }

    public static Persona byId(String id) {
        if (id == null) return null;
        for (Persona p : values()) {
            if (p.id.equalsIgnoreCase(id) || p.name("ru").equalsIgnoreCase(id) || p.name("en").equalsIgnoreCase(id)) return p;
        }
        return null;
    }

    public enum GiftReaction { LOVED, LIKED, NEUTRAL, DISLIKED, NOT_A_GIFT }

    public GiftReaction react(ItemStack stack) {
        if (stack.isEmpty()) return GiftReaction.NOT_A_GIFT;
        Item item = stack.getItem();
        if (loved.contains(item)) return GiftReaction.LOVED;
        if (liked.contains(item)) return GiftReaction.LIKED;
        if (this == LIRA && stack.isIn(ItemTags.FLOWERS)) return GiftReaction.LIKED;
        if (item == Items.ROTTEN_FLESH || item == Items.POISONOUS_POTATO || item == Items.SPIDER_EYE
                || item == Items.DIRT || item == Items.BONE) return GiftReaction.DISLIKED;
        if (stack.contains(DataComponentTypes.FOOD) || stack.isIn(ItemTags.FLOWERS)) return GiftReaction.NEUTRAL;
        return GiftReaction.NOT_A_GIFT;
    }
}
