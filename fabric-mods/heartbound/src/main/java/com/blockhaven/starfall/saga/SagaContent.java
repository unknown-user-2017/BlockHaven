package com.blockhaven.starfall.saga;

import com.blockhaven.starfall.StarfallMod;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.MapColor;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;

/** Блоки, предметы и существа второй главы: Звёздные врата, портал, маяки Астерии, страницы летописи, Тень Тишины. */
public final class SagaContent {
    private SagaContent() {}

    public static final Block STAR_GATE = block("star_gate", new StarGateBlock(AbstractBlock.Settings.create()
            .mapColor(MapColor.PURPLE).strength(5f, 1200f).luminance(s -> 12).sounds(BlockSoundGroup.AMETHYST_BLOCK)), Rarity.EPIC);
    public static final Block STAR_PORTAL = Registry.register(Registries.BLOCK, Identifier.of(StarfallMod.MOD_ID, "star_portal"),
            new StarPortalBlock(AbstractBlock.Settings.create().noCollision().strength(-1f, 3600000f).luminance(s -> 13)
                    .sounds(BlockSoundGroup.GLASS).pistonBehavior(PistonBehavior.BLOCK).dropsNothing().nonOpaque()));
    public static final Block ASTERIA_BEACON = block("asteria_beacon", new AsteriaBeaconBlock(AbstractBlock.Settings.create()
            .mapColor(MapColor.LIGHT_BLUE).strength(-1f, 3600000f).luminance(s -> s.get(AsteriaBeaconBlock.LIT) ? 15 : 3)
            .sounds(BlockSoundGroup.AMETHYST_BLOCK).dropsNothing()), Rarity.EPIC);
    public static final Item CHRONICLE_PAGE = Registry.register(Registries.ITEM, Identifier.of(StarfallMod.MOD_ID, "chronicle_page"),
            new Item(new Item.Settings().maxCount(16).rarity(Rarity.RARE)));

    public static final EntityType<ShadowEntity> SHADOW = Registry.register(Registries.ENTITY_TYPE, Identifier.of(StarfallMod.MOD_ID, "shadow"),
            EntityType.Builder.create(ShadowEntity::new, SpawnGroup.MONSTER).dimensions(0.9f, 2.9f).eyeHeight(2.5f).maxTrackingRange(10)
                    .makeFireImmune().build("shadow"));

    private static Block block(String name, Block block, Rarity rarity) {
        Identifier id = Identifier.of(StarfallMod.MOD_ID, name);
        Registry.register(Registries.ITEM, id, new BlockItem(block, new Item.Settings().rarity(rarity)));
        return Registry.register(Registries.BLOCK, id, block);
    }

    public static void init() {
        FabricDefaultAttributeRegistry.register(SHADOW, ShadowEntity.attributes());
        ItemGroupEvents.modifyEntriesEvent(RegistryKey.of(RegistryKeys.ITEM_GROUP, Identifier.of(StarfallMod.MOD_ID, "main"))).register(e -> {
            e.add(STAR_GATE);
            e.add(CHRONICLE_PAGE);
        });
        Dialogue.register();
        // рецепты мода сразу видны в книге рецептов (в том числе Звёздные врата)
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            var list = server.getRecipeManager().values().stream()
                    .filter(r -> r.id().getNamespace().equals(StarfallMod.MOD_ID)).toList();
            handler.player.unlockRecipes(list);
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (source.getAttacker() instanceof ServerPlayerEntity p) Quests.onKill(p, entity.getType());
        });
        ServerTickEvents.END_SERVER_TICK.register(com.blockhaven.starfall.village.Asteria::tick);
        ServerTickEvents.END_SERVER_TICK.register(Quests::tick);
    }
}
