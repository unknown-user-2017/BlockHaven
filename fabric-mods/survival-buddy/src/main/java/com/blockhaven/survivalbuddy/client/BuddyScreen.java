package com.blockhaven.survivalbuddy.client;

import com.blockhaven.survivalbuddy.BuddyConfig;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.CyclingButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/** Меню помощника: функции, HUD и быстрые команды. Клавиша B, кнопка на главном экране и в паузе, Mod Menu. */
public class BuddyScreen extends Screen {
    private static final String[] CORNERS = {"слева сверху", "справа сверху", "слева снизу", "справа снизу"};
    private final Screen parent;
    private final BuddyConfig cfg = BuddyConfig.get();
    private boolean tree = cfg.treeFelling, vein = cfg.veinMining, harvest = cfg.harvest, warnings = cfg.warnings;
    private boolean hud = cfg.hudEnabled, dir = cfg.hudShowDirection, time = cfg.hudShowTime, biome = cfg.hudShowBiome;
    private int corner = cfg.hudCorner, maxLogs = cfg.maxTreeLogs;

    public BuddyScreen(Screen parent) {
        super(Text.literal("✧ Survival Buddy — помощник выживания"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int l = width / 2 - 155, r = width / 2 + 5;
        addDrawableChild(CyclingButtonWidget.onOffBuilder(tree).build(l, 32, 150, 20, Text.literal("Дерево целиком"), (b, v) -> tree = v));
        addDrawableChild(CyclingButtonWidget.onOffBuilder(vein).build(r, 32, 150, 20, Text.literal("Жила руды"), (b, v) -> vein = v));
        addDrawableChild(CyclingButtonWidget.onOffBuilder(harvest).build(l, 56, 150, 20, Text.literal("Сбор урожая"), (b, v) -> harvest = v));
        addDrawableChild(CyclingButtonWidget.onOffBuilder(warnings).build(r, 56, 150, 20, Text.literal("Подсказки"), (b, v) -> warnings = v));

        addDrawableChild(CyclingButtonWidget.onOffBuilder(hud).build(l, 92, 150, 20, Text.literal("HUD"), (b, v) -> hud = v));
        addDrawableChild(CyclingButtonWidget.<Integer>builder(i -> Text.literal(CORNERS[i]))
                .values(0, 1, 2, 3).initially(corner).build(r, 92, 150, 20, Text.literal("Угол"), (b, v) -> corner = v));
        addDrawableChild(CyclingButtonWidget.onOffBuilder(dir).build(l, 116, 150, 20, Text.literal("Направление"), (b, v) -> dir = v));
        addDrawableChild(CyclingButtonWidget.onOffBuilder(time).build(r, 116, 150, 20, Text.literal("День и время"), (b, v) -> time = v));
        addDrawableChild(CyclingButtonWidget.onOffBuilder(biome).build(l, 140, 150, 20, Text.literal("Биом"), (b, v) -> biome = v));
        addDrawableChild(new SliderWidget(r, 140, 150, 20, Text.empty(), (maxLogs - 20) / 480.0) {
            { updateMessage(); }
            @Override protected void updateMessage() { setMessage(Text.literal("Брёвен за раз: " + (20 + (int) Math.round(value * 480)))); }
            @Override protected void applyValue() { maxLogs = 20 + (int) Math.round(value * 480); }
        });

        boolean inWorld = client != null && client.player != null;
        String[][] quick = {{"Где я?", "sb where"}, {"Точка смерти", "sb death"}, {"Мои метки", "sb wp list"}, {"Совет", "sb tip"}};
        for (int i = 0; i < quick.length; i++) {
            String command = quick[i][1];
            ButtonWidget b = addDrawableChild(ButtonWidget.builder(Text.literal(quick[i][0]), btn -> run(command))
                    .dimensions(l + i * 79, 178, 74, 20).build());
            b.active = inWorld;
        }

        addDrawableChild(ButtonWidget.builder(Text.literal("Сохранить"), b -> { save(); close(); })
                .dimensions(l, height - 26, 150, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Отмена"), b -> close())
                .dimensions(r, height - 26, 150, 20).build());
    }

    private void save() {
        cfg.treeFelling = tree;
        cfg.veinMining = vein;
        cfg.harvest = harvest;
        cfg.warnings = warnings;
        cfg.hudEnabled = hud;
        cfg.hudCorner = corner;
        cfg.hudShowDirection = dir;
        cfg.hudShowTime = time;
        cfg.hudShowBiome = biome;
        cfg.maxTreeLogs = maxLogs;
        BuddyConfig.save();
    }

    private void run(String command) {
        save();
        client.setScreen(null);
        if (client.player != null) client.player.networkHandler.sendChatCommand(command);
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int l = width / 2 - 155;
        ctx.drawCenteredTextWithShadow(textRenderer, title, width / 2, 8, 0x8CE68C);
        ctx.drawTextWithShadow(textRenderer, Text.literal("Функции (Shift — добывать как обычно)").formatted(Formatting.GRAY), l, 21, 0xFFFFFF);
        ctx.drawTextWithShadow(textRenderer, Text.literal("Экран координат (клавиша H)").formatted(Formatting.GRAY), l, 81, 0xFFFFFF);
        boolean inWorld = client != null && client.player != null;
        ctx.drawTextWithShadow(textRenderer, Text.literal(inWorld ? "Быстрые команды" : "Быстрые команды — доступны в игре").formatted(Formatting.GRAY), l, 167, 0xFFFFFF);
    }
}
