package com.blockhaven.starfall.client;

import com.blockhaven.starfall.StarfallConfig;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.CyclingButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/** Меню Звездопада: частота звёзд, звездопады, эффекты и звёздный журнал. */
public class StarfallScreen extends Screen {
    private static final String[] FREQ = {"редко", "обычно", "часто"};
    private final Screen parent;
    private final StarfallConfig cfg = StarfallConfig.get();
    private boolean enabled = cfg.meteorsEnabled, streaks = cfg.skyStreaks, scorched = cfg.scorchedGround, book = cfg.giveBookOnJoin;
    private int frequency = cfg.frequency, showerChance = cfg.showerChance;

    public StarfallScreen(Screen parent) {
        super(Text.literal("✦ Звездопад — настройки"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int l = width / 2 - 155, r = width / 2 + 5;
        addDrawableChild(CyclingButtonWidget.onOffBuilder(enabled).build(l, 32, 150, 20, Text.literal("Падающие звёзды"), (b, v) -> enabled = v));
        addDrawableChild(CyclingButtonWidget.<Integer>builder(i -> Text.literal(FREQ[i]))
                .values(0, 1, 2).initially(frequency).build(r, 32, 150, 20, Text.literal("Как часто"), (b, v) -> frequency = v));
        addDrawableChild(new SliderWidget(l, 56, 150, 20, Text.empty(), showerChance / 100.0) {
            { updateMessage(); }
            @Override protected void updateMessage() { setMessage(Text.literal("Звездопад: " + (int) Math.round(value * 100) + "% ночей")); }
            @Override protected void applyValue() { showerChance = (int) Math.round(value * 100); }
        });
        addDrawableChild(CyclingButtonWidget.onOffBuilder(streaks).build(r, 56, 150, 20, Text.literal("Следы на небе"), (b, v) -> streaks = v));
        addDrawableChild(CyclingButtonWidget.onOffBuilder(scorched).build(l, 80, 150, 20, Text.literal("Воронки"), (b, v) -> scorched = v));
        addDrawableChild(CyclingButtonWidget.onOffBuilder(book).build(r, 80, 150, 20, Text.literal("Дневник при входе"), (b, v) -> book = v));

        boolean inWorld = client != null && client.player != null;
        String[][] quick = {{"Журнал", "starfall progress"}, {"Рецепты", "starfall recipes"}, {"Дневник", "starfall book"}, {"Помощь", "starfall help"}};
        for (int i = 0; i < quick.length; i++) {
            String command = quick[i][1];
            ButtonWidget b = addDrawableChild(ButtonWidget.builder(Text.literal(quick[i][0]), btn -> run(command))
                    .dimensions(l + i * 79, 126, 74, 20).build());
            b.active = inWorld;
        }

        addDrawableChild(ButtonWidget.builder(Text.literal("Сохранить"), b -> { save(); close(); })
                .dimensions(l, height - 26, 150, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Отмена"), b -> close())
                .dimensions(r, height - 26, 150, 20).build());
    }

    private void save() {
        cfg.meteorsEnabled = enabled;
        cfg.frequency = frequency;
        cfg.showerChance = showerChance;
        cfg.skyStreaks = streaks;
        cfg.scorchedGround = scorched;
        cfg.giveBookOnJoin = book;
        StarfallConfig.save();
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
        ctx.drawCenteredTextWithShadow(textRenderer, title, width / 2, 8, 0xFFD966);
        ctx.drawTextWithShadow(textRenderer, Text.literal("Небо").formatted(Formatting.GRAY), l, 21, 0xFFFFFF);
        boolean inWorld = client != null && client.player != null;
        ctx.drawTextWithShadow(textRenderer, Text.literal(inWorld ? "Звёздный журнал" : "Звёздный журнал — доступен в игре").formatted(Formatting.GRAY), l, 115, 0xFFFFFF);
        int y = 154;
        for (String line : new String[]{
                "Ночью иди к месту падения звезды и разбей её — внутри звёздная пыль.",
                "Ночью клади Звёздный осколок на алтарь — зажигай созвездия (7 штук).",
                "Звезда желаний (ПКМ) исполняет одно случайное доброе желание."}) {
            ctx.drawCenteredTextWithShadow(textRenderer, Text.literal(line).formatted(Formatting.DARK_GRAY), width / 2, y, 0xFFFFFF);
            y += 11;
        }
    }
}
