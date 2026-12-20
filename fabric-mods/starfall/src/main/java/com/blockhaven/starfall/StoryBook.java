package com.blockhaven.starfall;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.WrittenBookContentComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.RawFilteredPair;
import net.minecraft.text.Text;

import java.util.List;

/** «Дневник астронома Эльвы» — книга с сюжетом и подсказками по рецептам. */
public final class StoryBook {
    private static final List<String> PAGES = List.of(
            "§5§lДневник астронома§r\n\nЕсли ты читаешь это — значит, ты тоже видел(а), как падают звёзды.\n\nНе бойся. Небо выбрало тебя.\n\n§8— Эльва",
            "Давным-давно над облаками парил город §5Астерия§0. Башни из аметиста, мосты из света.\n\nЕго жители зажигали созвездия, чтобы мир внизу никогда не оставался в темноте.",
            "Однажды город раскололся. Никто не знает почему.\n\nЕго осколки упали вниз §6падающими звёздами§0, а созвездия одно за другим погасли.\n\nВместе с осколками упали и звёздные дети…",
            "Звёзды всё ещё падают — §lпо ночам§r.\n\nКогда увидишь вспышку, иди к месту падения. Там будет светящийся камень — §6Упавшая звезда§0.\n\nРазбей его — внутри §6Звёздная пыль§0.",
            "§lРецепты§r\n\n§6Звёздный осколок§0:\n4 пыли крестом вокруг аметиста.\n\n§5Звёздный алтарь§0:\nсверху 3 пыли,\nв центре золото, по бокам аметисты,\nснизу 3 каменных кирпича.",
            "§6Звезда желаний§0:\nосколок + золотой слиток + светокаменная пыль (в любом порядке).\n\nПКМ — и звезда исполнит одно желание. Какое — решает небо.",
            "Ночью положи §6Звёздный осколок§0 на алтарь (ПКМ) — и одно созвездие загорится снова.\n\nИх семь:\nЛира, Кассиопея, Орион, Большая Медведица, Лебедь, Дракон и Феникс.",
            "Когда загорятся все семь, небо станет целым.\n\nЯ не дожила до этого дня. Может быть, доживёшь ты.\n\n§8— Эльва\n\n§9/starfall§0 — твой звёздный журнал."
    );

    private StoryBook() {}

    public static ItemStack create() {
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        List<RawFilteredPair<Text>> pages = PAGES.stream().map(p -> RawFilteredPair.<Text>of(Text.literal(p))).toList();
        book.set(DataComponentTypes.WRITTEN_BOOK_CONTENT,
                new WrittenBookContentComponent(RawFilteredPair.of("Дневник астронома"), "Эльва", 0, pages, true));
        return book;
    }
}
