package com.blockhaven.starfall.village;

import com.blockhaven.starfall.ModContent;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemConvertible;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.potion.Potions;
import net.minecraft.village.TradeOffer;
import net.minecraft.village.TradeOfferList;
import net.minecraft.village.TradedItem;

import java.util.Locale;
import java.util.Optional;

/** Жители звёздной деревни: у каждого свой дом, характер, реплики и товары. */
public enum Folk {
    ASTRONOMER(0x7FA8FF),
    HERBALIST(0x7BE07B),
    SMITH(0xFFA060),
    BAKER(0xFFD98A),
    STORYTELLER(0xD9B8FF),
    FISHER(0x6FE0D8),
    WANDERER(0xFFE27A);

    public final int rgb;

    Folk(int rgb) {
        this.rgb = rgb;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String key(String k) {
        return "folk." + id() + "." + k;
    }

    public static Folk byId(int i) {
        Folk[] v = values();
        return i >= 0 && i < v.length ? v[i] : ASTRONOMER;
    }

    public static Folk byName(String s) {
        for (Folk f : values()) if (f.id().equalsIgnoreCase(s)) return f;
        return null;
    }

    // ------------------------------------------------------------------ товары

    private static TradeOffer sell(int emeralds, ItemStack what, int uses) {
        return new TradeOffer(new TradedItem(Items.EMERALD, emeralds), what, uses, 2, 0.05f);
    }

    private static TradeOffer sell(int emeralds, ItemConvertible what, int count, int uses) {
        return sell(emeralds, new ItemStack(what, count), uses);
    }

    private static TradeOffer sell2(int emeralds, ItemConvertible extra, int extraCount, ItemConvertible what, int count, int uses) {
        return new TradeOffer(new TradedItem(Items.EMERALD, emeralds), Optional.of(new TradedItem(extra, extraCount)),
                new ItemStack(what, count), uses, 3, 0.05f);
    }

    private static TradeOffer buy(ItemConvertible what, int count, int emeralds, int uses) {
        return new TradeOffer(new TradedItem(what, count), new ItemStack(Items.EMERALD, emeralds), uses, 2, 0.05f);
    }

    private static ItemStack potion(net.minecraft.registry.entry.RegistryEntry<net.minecraft.potion.Potion> p) {
        return PotionContentsComponent.createStack(Items.POTION, p);
    }

    public TradeOfferList trades() {
        TradeOfferList o = new TradeOfferList();
        Item dust = ModContent.STAR_DUST, shard = ModContent.STAR_SHARD;
        switch (this) {
            case ASTRONOMER -> {
                o.add(buy(dust, 3, 2, 16));
                o.add(sell(3, Items.SPYGLASS, 1, 4));
                o.add(sell(2, Items.COMPASS, 1, 6));
                o.add(sell(2, Items.CLOCK, 1, 6));
                o.add(sell(2, Items.MAP, 1, 8));
                o.add(sell(1, Items.END_ROD, 4, 12));
                o.add(sell2(4, dust, 8, shard, 1, 6));
                o.add(sell2(6, shard, 1, ModContent.WISHING_STAR, 1, 3));
                o.add(sell(2, Items.AMETHYST_SHARD, 8, 12));
            }
            case HERBALIST -> {
                o.add(buy(Items.WHEAT, 16, 1, 16));
                o.add(buy(Items.POPPY, 10, 1, 12));
                o.add(sell(3, potion(Potions.HEALING), 6));
                o.add(sell(3, potion(Potions.NIGHT_VISION), 6));
                o.add(sell(4, potion(Potions.SWIFTNESS), 4));
                o.add(sell(2, Items.GLOW_BERRIES, 8, 12));
                o.add(sell(1, Items.CHERRY_SAPLING, 2, 8));
                o.add(sell(1, Items.BONE_MEAL, 12, 12));
                o.add(sell(1, Items.SWEET_BERRIES, 10, 12));
                o.add(sell(3, Items.GOLDEN_CARROT, 4, 8));
            }
            case SMITH -> {
                o.add(buy(Items.COAL, 15, 1, 16));
                o.add(buy(Items.IRON_INGOT, 4, 1, 16));
                o.add(sell(4, Items.IRON_PICKAXE, 1, 4));
                o.add(sell(4, Items.IRON_SWORD, 1, 4));
                o.add(sell(3, Items.IRON_AXE, 1, 4));
                o.add(sell(3, Items.SHIELD, 1, 4));
                o.add(sell(5, Items.IRON_HELMET, 1, 3));
                o.add(sell(8, Items.IRON_CHESTPLATE, 1, 3));
                o.add(sell(6, Items.IRON_LEGGINGS, 1, 3));
                o.add(sell(4, Items.IRON_BOOTS, 1, 3));
                o.add(sell(2, Items.BUCKET, 1, 6));
                o.add(sell2(16, Items.DIAMOND, 1, Items.DIAMOND_PICKAXE, 1, 2));
            }
            case BAKER -> {
                o.add(buy(Items.WHEAT, 20, 1, 16));
                o.add(buy(Items.PUMPKIN, 6, 1, 12));
                o.add(sell(1, Items.BREAD, 6, 16));
                o.add(sell(1, Items.COOKIE, 8, 16));
                o.add(sell(1, Items.PUMPKIN_PIE, 3, 12));
                o.add(sell(2, Items.CAKE, 1, 6));
                o.add(sell(2, Items.COOKED_BEEF, 5, 12));
                o.add(sell(2, Items.HONEY_BOTTLE, 3, 8));
                o.add(sell2(5, Items.GOLD_INGOT, 2, Items.GOLDEN_APPLE, 1, 4));
            }
            case STORYTELLER -> {
                o.add(buy(Items.PAPER, 24, 1, 16));
                o.add(buy(Items.BOOK, 4, 1, 12));
                o.add(sell(1, Items.BOOK, 2, 12));
                o.add(sell(1, Items.WRITABLE_BOOK, 1, 8));
                o.add(sell(5, Items.NAME_TAG, 1, 4));
                o.add(sell(2, Items.LEAD, 2, 6));
                o.add(sell(2, Items.PAINTING, 2, 8));
                o.add(sell(6, Items.MUSIC_DISC_OTHERSIDE, 1, 2));
                o.add(sell(1, Items.CANDLE, 4, 12));
            }
            case FISHER -> {
                o.add(buy(Items.COD, 8, 1, 16));
                o.add(buy(Items.SALMON, 6, 1, 16));
                o.add(sell(2, Items.FISHING_ROD, 1, 6));
                o.add(sell(1, Items.CHERRY_BOAT, 1, 6));
                o.add(sell(2, Items.COOKED_SALMON, 6, 12));
                o.add(sell(2, Items.TROPICAL_FISH_BUCKET, 1, 4));
                o.add(sell(3, Items.LILY_PAD, 8, 8));
                o.add(sell(8, Items.NAUTILUS_SHELL, 1, 2));
            }
            case WANDERER -> {
                o.add(sell(6, Items.DIAMOND, 1, 3));
                o.add(sell(4, Items.ENDER_PEARL, 2, 4));
                o.add(sell(5, Items.SADDLE, 1, 2));
                o.add(sell(8, Items.GOLDEN_APPLE, 1, 2));
                o.add(sell(8, Items.AXOLOTL_BUCKET, 1, 2));
                o.add(sell(20, Items.TOTEM_OF_UNDYING, 1, 1));
                o.add(sell2(5, dust, 8, shard, 1, 4));
                o.add(buy(dust, 2, 1, 16));
            }
        }
        return o;
    }
}
