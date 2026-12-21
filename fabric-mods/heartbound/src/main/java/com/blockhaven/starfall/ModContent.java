package com.blockhaven.starfall;

import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.MapColor;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;

public final class ModContent {
    private ModContent() {}

    public static final Block FALLEN_STAR = block("fallen_star", new FallenStarBlock(AbstractBlock.Settings.create()
            .mapColor(MapColor.YELLOW).strength(1.2f).luminance(s -> 15).sounds(BlockSoundGroup.AMETHYST_BLOCK).nonOpaque()), Rarity.UNCOMMON);
    public static final Block STAR_ALTAR = block("star_altar", new StarAltarBlock(AbstractBlock.Settings.create()
            .mapColor(MapColor.PURPLE).strength(3.0f, 1200f).luminance(s -> 10).sounds(BlockSoundGroup.AMETHYST_BLOCK).nonOpaque()), Rarity.RARE);

    public static final net.minecraft.block.entity.BlockEntityType<FallenStarBlock.Entity> FALLEN_STAR_ENTITY = Registry.register(
            Registries.BLOCK_ENTITY_TYPE, Identifier.of(StarfallMod.MOD_ID, "fallen_star"),
            net.minecraft.block.entity.BlockEntityType.Builder.create(FallenStarBlock.Entity::new, FALLEN_STAR).build(null));

    public static final Item STAR_JOURNAL = item("star_journal", new JournalItem(new Item.Settings().maxCount(1).rarity(Rarity.UNCOMMON)));
    public static final Item STAR_DUST = item("star_dust", new Item(new Item.Settings()));
    public static final Item STAR_SHARD = item("star_shard", new Item(new Item.Settings().rarity(Rarity.UNCOMMON)));
    public static final Item WISHING_STAR = item("wishing_star", new WishingStarItem(new Item.Settings().maxCount(16).rarity(Rarity.RARE)));
    public static final Item CELESTIAL_AMULET = item("celestial_amulet", new Item(new Item.Settings().maxCount(1).rarity(Rarity.EPIC)
            .component(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true)));

    public static final ItemGroup GROUP = Registry.register(Registries.ITEM_GROUP, Identifier.of(StarfallMod.MOD_ID, "main"),
            FabricItemGroup.builder()
                    .icon(() -> new ItemStack(WISHING_STAR))
                    .displayName(Text.translatable("itemGroup.starfall.main"))
                    .entries((ctx, e) -> {
                        e.add(STAR_JOURNAL);
                        e.add(STAR_DUST);
                        e.add(STAR_SHARD);
                        e.add(WISHING_STAR);
                        e.add(CELESTIAL_AMULET);
                        e.add(FALLEN_STAR);
                        e.add(STAR_ALTAR);
                    })
                    .build());

    private static Block block(String name, Block block, Rarity rarity) {
        Identifier id = Identifier.of(StarfallMod.MOD_ID, name);
        Registry.register(Registries.ITEM, id, new BlockItem(block, new Item.Settings().rarity(rarity)));
        return Registry.register(Registries.BLOCK, id, block);
    }

    private static Item item(String name, Item item) {
        return Registry.register(Registries.ITEM, Identifier.of(StarfallMod.MOD_ID, name), item);
    }

    public static void init() {
        // Загрузка класса регистрирует всё выше.
    }
}
