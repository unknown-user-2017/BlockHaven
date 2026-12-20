package com.blockhaven.starfall;

import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.util.List;
import java.util.function.Supplier;

/** Семь погасших созвездий Астерии и награды за них. */
public final class Constellations {
    public record Constellation(String name, String lore, String rewardText, Supplier<List<ItemStack>> reward) {}

    public static final List<Constellation> ALL = List.of(
            new Constellation("Лира",
                    "Маленькая арфа, на которой Астерия играла звёздам колыбельные. Говорят, одна из её звёзд упала совсем недавно… и у неё были фиолетовые волосы.",
                    "нотный блок и 8 пузырьков опыта",
                    () -> List.of(new ItemStack(Items.NOTE_BLOCK), new ItemStack(Items.EXPERIENCE_BOTTLE, 8))),
            new Constellation("Кассиопея",
                    "Трон звёздной королевы. Она правила Астерией и первой заметила трещину в небе.",
                    "8 золотых слитков",
                    () -> List.of(new ItemStack(Items.GOLD_INGOT, 8))),
            new Constellation("Орион",
                    "Небесный охотник. Его пояс из трёх звёзд был дорогой домой для всех стражей Астерии.",
                    "лук и 32 стрелы",
                    () -> List.of(new ItemStack(Items.BOW), new ItemStack(Items.ARROW, 32))),
            new Constellation("Большая Медведица",
                    "Ковш, которым жители Астерии черпали свет, чтобы раздавать его миру внизу.",
                    "мёд и жареная говядина",
                    () -> List.of(new ItemStack(Items.HONEY_BOTTLE, 4), new ItemStack(Items.COOKED_BEEF, 12))),
            new Constellation("Лебедь",
                    "Белые крылья неба. Когда Астерия раскололась, Лебедь пытался удержать её осколки.",
                    "16 перьев и 16 фейерверков",
                    () -> List.of(new ItemStack(Items.FEATHER, 16), new ItemStack(Items.FIREWORK_ROCKET, 16))),
            new Constellation("Дракон",
                    "Древний страж северного неба. Он спал, когда город падал, и до сих пор винит себя.",
                    "3 алмаза",
                    () -> List.of(new ItemStack(Items.DIAMOND, 3))),
            new Constellation("Феникс",
                    "Птица, которая сгорает и рождается заново. Последнее созвездие — и первое, что зажжётся в новом небе.",
                    "тотем бессмертия и Небесный амулет",
                    () -> List.of(new ItemStack(Items.TOTEM_OF_UNDYING), new ItemStack(ModContent.CELESTIAL_AMULET)))
    );

    private Constellations() {}
}
