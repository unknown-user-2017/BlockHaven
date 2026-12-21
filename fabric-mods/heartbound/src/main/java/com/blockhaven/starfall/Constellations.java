package com.blockhaven.starfall;

import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.util.List;
import java.util.function.Supplier;

/**
 * Семь погасших созвездий Астерии: награды, рисунок (для журнала и ночного неба) и место на небе.
 * Названия и истории — в texts/*.json: sf.const.N.name / .lore / .reward
 */
public final class Constellations {
    /** points — звёзды (x, y от −1 до 1), lines — пары номеров звёзд. az/el — где на небе (градусы). */
    public record Constellation(String id, Supplier<List<ItemStack>> reward, float[][] points, int[][] lines, float az, float el) {}

    public static final List<Constellation> ALL = List.of(
            new Constellation("lyra",
                    () -> List.of(new ItemStack(Items.NOTE_BLOCK), new ItemStack(Items.EXPERIENCE_BOTTLE, 8)),
                    new float[][]{{0f, .9f}, {-.25f, .3f}, {.3f, .35f}, {-.35f, -.55f}, {.2f, -.5f}},
                    new int[][]{{0, 1}, {0, 2}, {1, 2}, {1, 3}, {2, 4}, {3, 4}}, 20, 62),
            new Constellation("cassiopeia",
                    () -> List.of(new ItemStack(Items.GOLD_INGOT, 8)),
                    new float[][]{{-1f, .3f}, {-.5f, -.3f}, {0f, .1f}, {.5f, -.4f}, {1f, .25f}},
                    new int[][]{{0, 1}, {1, 2}, {2, 3}, {3, 4}}, 70, 48),
            new Constellation("orion",
                    () -> List.of(new ItemStack(Items.BOW), new ItemStack(Items.ARROW, 32)),
                    new float[][]{{-.5f, .75f}, {.5f, .7f}, {-.17f, 0f}, {0f, .04f}, {.17f, .08f}, {-.55f, -.8f}, {.5f, -.75f}, {0f, 1f}},
                    new int[][]{{0, 2}, {1, 4}, {2, 3}, {3, 4}, {2, 5}, {4, 6}, {0, 7}, {1, 7}}, 125, 40),
            new Constellation("ursa",
                    () -> List.of(new ItemStack(Items.HONEY_BOTTLE, 4), new ItemStack(Items.COOKED_BEEF, 12)),
                    new float[][]{{-.1f, 0f}, {.45f, -.05f}, {.5f, -.5f}, {-.05f, -.55f}, {-.45f, .15f}, {-.8f, .22f}, {-1.1f, .05f}},
                    new int[][]{{0, 1}, {1, 2}, {2, 3}, {3, 0}, {0, 4}, {4, 5}, {5, 6}}, 185, 55),
            new Constellation("cygnus",
                    () -> List.of(new ItemStack(Items.FEATHER, 16), new ItemStack(Items.FIREWORK_ROCKET, 16)),
                    new float[][]{{0f, 1f}, {0f, .25f}, {0f, -.4f}, {0f, -1f}, {-.85f, .1f}, {-.42f, .18f}, {.42f, .3f}, {.85f, .22f}},
                    new int[][]{{0, 1}, {1, 2}, {2, 3}, {4, 5}, {5, 1}, {1, 6}, {6, 7}}, 240, 66),
            new Constellation("draco",
                    () -> List.of(new ItemStack(Items.DIAMOND, 3)),
                    new float[][]{{.9f, .75f}, {.7f, 1f}, {.5f, .8f}, {.72f, .58f}, {.3f, .3f}, {0f, .42f}, {-.3f, .1f}, {-.42f, -.4f}, {-.1f, -.72f}, {.35f, -.82f}},
                    new int[][]{{0, 1}, {1, 2}, {2, 3}, {3, 0}, {2, 4}, {4, 5}, {5, 6}, {6, 7}, {7, 8}, {8, 9}}, 295, 45),
            new Constellation("phoenix",
                    () -> List.of(new ItemStack(Items.TOTEM_OF_UNDYING), new ItemStack(ModContent.CELESTIAL_AMULET)),
                    new float[][]{{0f, .55f}, {0f, 0f}, {-.45f, .15f}, {-.9f, .45f}, {.45f, .15f}, {.9f, .45f}, {0f, -.4f}, {-.25f, -.8f}, {.25f, -.8f}},
                    new int[][]{{0, 1}, {1, 2}, {2, 3}, {1, 4}, {4, 5}, {1, 6}, {6, 7}, {6, 8}}, 340, 72)
    );

    private Constellations() {}
}
