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
    //           цвет      жен.   тон голоса
    ASTRONOMER(0x7FA8FF, false, 0.86f),
    HERBALIST(0x7BE07B, true, 1.12f),
    SMITH(0xFFA060, false, 0.80f),
    BAKER(0xFFD98A, false, 0.96f),
    STORYTELLER(0xD9B8FF, true, 0.95f),
    FISHER(0x6FE0D8, false, 0.88f),
    WANDERER(0xFFE27A, false, 1.03f),
    INNKEEPER(0xFF9A7A, true, 1.02f),
    MASON(0xC8C8D0, false, 0.91f),
    ENCHANTER(0xB07BFF, true, 0.90f),
    SHEPHERD(0xFFF0B0, true, 1.16f),
    GUARD(0x9FB8D8, false, 0.94f),
    GUARD_F(0xA8D8FF, true, 0.98f),
    KID_BOY(0x9AF0FF, true, 1.26f),
    KID_GIRL(0xFFB0E0, true, 1.34f),
    FARMER(0xC8E07A, false, 0.92f),
    BARD(0xFF7AC8, true, 1.06f),
    LIBRARIAN(0xC8B48A, false, 0.83f),
    KEEPER(0xFFE9A0, true, 0.93f),
    ASTERIAN(0xA8C8FF, false, 0.97f),
    ASTERIAN_F(0xE0C8FF, true, 1.04f);

    public final int rgb;
    /** Женский голос (у детей тоже — так звучит естественнее). */
    public final boolean femaleVoice;
    public final float pitch;

    Folk(int rgb, boolean femaleVoice, float pitch) {
        this.rgb = rgb;
        this.femaleVoice = femaleVoice;
        this.pitch = pitch;
    }

    public boolean guard() { return this == GUARD || this == GUARD_F; }

    public boolean kid() { return this == KID_BOY || this == KID_GIRL; }

    /** Стройная модель (как у Лиры). */
    public boolean slim() {
        return this == HERBALIST || this == STORYTELLER || this == INNKEEPER || this == ENCHANTER
                || this == SHEPHERD || this == GUARD_F || this == KID_GIRL || this == BARD || this == KEEPER || this == ASTERIAN_F
                || this == KID_BOY;
    }

    /** Сколько вариантов скина (и имён) у вида: детей и стражей много. */
    public int skins() {
        return switch (this) {
            case KID_BOY, KID_GIRL -> 3;
            case GUARD, GUARD_F, ASTERIAN, ASTERIAN_F -> 3;
            default -> 1;
        };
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

    private static ItemStack book(net.minecraft.registry.DynamicRegistryManager reg,
                                  net.minecraft.registry.RegistryKey<net.minecraft.enchantment.Enchantment> key, int level) {
        var e = reg.get(net.minecraft.registry.RegistryKeys.ENCHANTMENT).getEntry(key);
        return e.map(en -> net.minecraft.item.EnchantedBookItem.forEnchantment(new net.minecraft.enchantment.EnchantmentLevelEntry(en, level)))
                .orElse(new ItemStack(Items.BOOK));
    }

    public TradeOfferList trades(net.minecraft.registry.DynamicRegistryManager reg) {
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
            case INNKEEPER -> {
                o.add(buy(Items.SWEET_BERRIES, 16, 1, 16));
                o.add(buy(Items.CARROT, 16, 1, 16));
                o.add(sell(1, Items.MUSHROOM_STEW, 1, 12));
                o.add(sell(2, Items.RABBIT_STEW, 1, 8));
                o.add(sell(1, Items.BEETROOT_SOUP, 1, 12));
                o.add(sell(2, Items.COOKED_CHICKEN, 6, 12));
                o.add(sell(1, Items.MILK_BUCKET, 1, 8));
                o.add(sell(2, Items.HONEY_BOTTLE, 3, 8));
                o.add(sell(3, Items.GLOW_BERRIES, 12, 8));
                o.add(sell(2, Items.PUMPKIN_PIE, 2, 12));
            }
            case MASON -> {
                o.add(buy(Items.CLAY_BALL, 10, 1, 16));
                o.add(buy(Items.STONE, 20, 1, 16));
                o.add(sell(1, Items.STONE_BRICKS, 16, 16));
                o.add(sell(1, Items.CALCITE, 12, 16));
                o.add(sell(2, Items.QUARTZ_BLOCK, 8, 12));
                o.add(sell(1, Items.POLISHED_DEEPSLATE, 16, 16));
                o.add(sell(1, Items.WHITE_TERRACOTTA, 12, 16));
                o.add(sell(1, Items.GLASS, 16, 16));
                o.add(sell(2, Items.AMETHYST_BLOCK, 4, 12));
                o.add(sell(2, Items.SEA_LANTERN, 2, 12));
                o.add(sell(1, Items.LANTERN, 3, 12));
                o.add(sell(3, Items.PURPUR_BLOCK, 12, 8));
            }
            case ENCHANTER -> {
                o.add(buy(Items.LAPIS_LAZULI, 8, 1, 16));
                o.add(buy(Items.BOOK, 4, 1, 16));
                o.add(sell(1, Items.EXPERIENCE_BOTTLE, 3, 16));
                o.add(new TradeOffer(new TradedItem(Items.EMERALD, 22), Optional.of(new TradedItem(Items.BOOK, 1)),
                        book(reg, net.minecraft.enchantment.Enchantments.MENDING, 1), 2, 10, 0.05f));
                o.add(new TradeOffer(new TradedItem(Items.EMERALD, 12), Optional.of(new TradedItem(Items.BOOK, 1)),
                        book(reg, net.minecraft.enchantment.Enchantments.EFFICIENCY, 3), 4, 6, 0.05f));
                o.add(new TradeOffer(new TradedItem(Items.EMERALD, 12), Optional.of(new TradedItem(Items.BOOK, 1)),
                        book(reg, net.minecraft.enchantment.Enchantments.UNBREAKING, 3), 4, 6, 0.05f));
                o.add(new TradeOffer(new TradedItem(Items.EMERALD, 12), Optional.of(new TradedItem(Items.BOOK, 1)),
                        book(reg, net.minecraft.enchantment.Enchantments.PROTECTION, 3), 4, 6, 0.05f));
                o.add(new TradeOffer(new TradedItem(Items.EMERALD, 12), Optional.of(new TradedItem(Items.BOOK, 1)),
                        book(reg, net.minecraft.enchantment.Enchantments.SHARPNESS, 3), 4, 6, 0.05f));
                o.add(new TradeOffer(new TradedItem(Items.EMERALD, 10), Optional.of(new TradedItem(Items.BOOK, 1)),
                        book(reg, net.minecraft.enchantment.Enchantments.FEATHER_FALLING, 4), 4, 6, 0.05f));
                o.add(new TradeOffer(new TradedItem(Items.EMERALD, 14), Optional.of(new TradedItem(Items.BOOK, 1)),
                        book(reg, net.minecraft.enchantment.Enchantments.FORTUNE, 2), 3, 8, 0.05f));
                o.add(sell(6, Items.ENCHANTING_TABLE, 1, 2));
                o.add(sell(2, Items.BOOKSHELF, 3, 8));
            }
            case SHEPHERD -> {
                o.add(buy(Items.WHEAT, 18, 1, 16));
                o.add(buy(Items.WHITE_WOOL, 16, 1, 16));
                o.add(sell(1, Items.WHITE_WOOL, 8, 16));
                o.add(sell(1, Items.PINK_WOOL, 8, 16));
                o.add(sell(1, Items.LIGHT_BLUE_WOOL, 8, 16));
                o.add(sell(1, Items.PURPLE_WOOL, 8, 16));
                o.add(sell(2, Items.PINK_BED, 1, 6));
                o.add(sell(2, Items.WHITE_BED, 1, 6));
                o.add(sell(1, Items.PURPLE_CARPET, 8, 12));
                o.add(sell(1, Items.SHEARS, 1, 6));
                o.add(sell(2, Items.LEAD, 2, 6));
                o.add(sell(1, Items.PINK_DYE, 6, 12));
            }
            case GUARD, GUARD_F -> {
                o.add(buy(Items.STRING, 14, 1, 16));
                o.add(buy(Items.ROTTEN_FLESH, 24, 1, 16));
                o.add(sell(1, Items.ARROW, 16, 16));
                o.add(sell(3, Items.BOW, 1, 6));
                o.add(sell(4, Items.CROSSBOW, 1, 4));
                o.add(sell(2, Items.SPECTRAL_ARROW, 8, 8));
                o.add(sell(3, Items.SHIELD, 1, 6));
                o.add(sell(1, Items.TORCH, 16, 16));
                o.add(sell(5, Items.CHAINMAIL_CHESTPLATE, 1, 3));
            }
            case KID_BOY, KID_GIRL, KEEPER -> { }
            case FARMER -> {
                o.add(buy(Items.PUMPKIN, 6, 1, 12));
                o.add(buy(Items.MELON, 4, 1, 12));
                o.add(sell(1, Items.WHEAT_SEEDS, 16, 16));
                o.add(sell(1, Items.BEETROOT_SEEDS, 16, 16));
                o.add(sell(1, Items.CARROT, 12, 16));
                o.add(sell(1, Items.POTATO, 12, 16));
                o.add(sell(1, Items.BONE_MEAL, 12, 16));
                o.add(sell(2, Items.IRON_HOE, 1, 6));
                o.add(sell(2, Items.MELON_SEEDS, 8, 8));
                o.add(sell(2, Items.PUMPKIN_SEEDS, 8, 8));
                o.add(sell(3, Items.HAY_BLOCK, 4, 8));
                o.add(sell(2, Items.COMPOSTER, 1, 6));
            }
            case BARD -> {
                o.add(buy(Items.STRING, 12, 1, 16));
                o.add(sell(2, Items.NOTE_BLOCK, 2, 12));
                o.add(sell(4, Items.JUKEBOX, 1, 3));
                o.add(sell(5, Items.MUSIC_DISC_CAT, 1, 2));
                o.add(sell(5, Items.MUSIC_DISC_MALL, 1, 2));
                o.add(sell(5, Items.MUSIC_DISC_STAL, 1, 2));
                o.add(sell(6, Items.MUSIC_DISC_PIGSTEP, 1, 1));
                o.add(sell(3, Items.GOAT_HORN, 1, 2));
                o.add(sell(1, Items.CANDLE, 4, 12));
                o.add(sell(2, Items.FIREWORK_ROCKET, 8, 12));
            }
            case LIBRARIAN -> {
                o.add(buy(Items.PAPER, 20, 1, 16));
                o.add(buy(Items.BOOK, 4, 1, 16));
                o.add(sell(1, Items.BOOKSHELF, 2, 12));
                o.add(sell(1, Items.BOOK, 3, 16));
                o.add(sell(1, Items.WRITABLE_BOOK, 1, 8));
                o.add(sell(2, Items.LANTERN, 2, 12));
                o.add(sell(3, Items.CLOCK, 1, 4));
                o.add(sell(3, Items.COMPASS, 1, 4));
                o.add(sell(5, Items.NAME_TAG, 1, 4));
                o.add(new TradeOffer(new TradedItem(Items.EMERALD, 9), Optional.of(new TradedItem(Items.BOOK, 1)),
                        book(reg, net.minecraft.enchantment.Enchantments.SILK_TOUCH, 1), 2, 10, 0.05f));
                o.add(new TradeOffer(new TradedItem(Items.EMERALD, 8), Optional.of(new TradedItem(Items.BOOK, 1)),
                        book(reg, net.minecraft.enchantment.Enchantments.LOOTING, 2), 3, 8, 0.05f));
            }
            case ASTERIAN, ASTERIAN_F -> {
                o.add(buy(com.blockhaven.starfall.ModContent.STAR_DUST, 6, 2, 16));
                o.add(sell(3, Items.SHULKER_SHELL, 1, 6));
                o.add(sell(2, Items.ENDER_PEARL, 4, 12));
                o.add(sell(2, Items.CHORUS_FRUIT, 16, 12));
                o.add(sell(4, Items.DRAGON_BREATH, 2, 6));
                o.add(sell(6, Items.END_CRYSTAL, 1, 4));
                o.add(sell(8, Items.ENDER_EYE, 4, 6));
                o.add(sell(14, Items.NETHERITE_SCRAP, 1, 3));
                o.add(sell(24, Items.ELYTRA, 1, 1));
                o.add(sell(5, Items.PURPUR_BLOCK, 16, 12));
                o.add(sell(4, Items.END_ROD, 8, 12));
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
