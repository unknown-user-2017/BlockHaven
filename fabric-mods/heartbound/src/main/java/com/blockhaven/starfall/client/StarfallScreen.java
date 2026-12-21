package com.blockhaven.starfall.client;

import com.blockhaven.heartbound.Lang;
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
    private final Screen parent;
    private final StarfallConfig cfg = StarfallConfig.get();
    private boolean enabled = cfg.meteorsEnabled, streaks = cfg.skyStreaks, scorched = cfg.scorchedGround, book = cfg.giveBookOnJoin;
    private int frequency = cfg.frequency, showerChance = cfg.showerChance;

    public StarfallScreen(Screen parent) {
        super(Text.literal(Lang.ui("ui.sf.title")));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int l = width / 2 - 155, r = width / 2 + 5;
        addDrawableChild(CyclingButtonWidget.onOffBuilder(enabled).build(l, 32, 150, 20, Text.literal(Lang.ui("ui.sf.meteors")), (b, v) -> enabled = v));
        addDrawableChild(CyclingButtonWidget.<Integer>builder(i -> Text.literal(Lang.ui("ui.sf.freq." + i)))
                .values(0, 1, 2).initially(frequency).build(r, 32, 150, 20, Text.literal(Lang.ui("ui.sf.freq")), (b, v) -> frequency = v));
        addDrawableChild(new SliderWidget(l, 56, 150, 20, Text.empty(), showerChance / 100.0) {
            { updateMessage(); }
            @Override protected void updateMessage() { setMessage(Text.literal(Lang.ui("ui.sf.shower", (int) Math.round(value * 100)))); }
            @Override protected void applyValue() { showerChance = (int) Math.round(value * 100); }
        });
        addDrawableChild(CyclingButtonWidget.onOffBuilder(streaks).build(r, 56, 150, 20, Text.literal(Lang.ui("ui.sf.streaks")), (b, v) -> streaks = v));
        addDrawableChild(CyclingButtonWidget.onOffBuilder(scorched).build(l, 80, 150, 20, Text.literal(Lang.ui("ui.sf.craters")), (b, v) -> scorched = v));
        addDrawableChild(CyclingButtonWidget.onOffBuilder(book).build(r, 80, 150, 20, Text.literal(Lang.ui("ui.sf.joinbook")), (b, v) -> book = v));

        boolean inWorld = client != null && client.player != null;
        String[][] quick = {{Lang.ui("ui.sf.q.journal"), "starfall journal"}, {Lang.ui("ui.sf.q.progress"), "starfall progress"}, {Lang.ui("ui.sf.q.recipes"), "starfall recipes"}, {Lang.ui("ui.sf.q.help"), "starfall help"}};
        for (int i = 0; i < quick.length; i++) {
            String command = quick[i][1];
            ButtonWidget b = addDrawableChild(ButtonWidget.builder(Text.literal(quick[i][0]), btn -> run(command))
                    .dimensions(l + i * 79, 126, 74, 20).build());
            b.active = inWorld;
        }

        addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui("ui.sf.save")), b -> { save(); close(); })
                .dimensions(l, height - 26, 150, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui("ui.sf.cancel")), b -> close())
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
        ctx.drawTextWithShadow(textRenderer, Text.literal(Lang.ui("ui.sf.sky")).formatted(Formatting.GRAY), l, 21, 0xFFFFFF);
        boolean inWorld = client != null && client.player != null;
        ctx.drawTextWithShadow(textRenderer, Text.literal(Lang.ui(inWorld ? "ui.sf.journal" : "ui.sf.journal.off")).formatted(Formatting.GRAY), l, 115, 0xFFFFFF);
        int y = 154;
        for (String line : Lang.uiList("ui.sf.tips")) {
            ctx.drawCenteredTextWithShadow(textRenderer, Text.literal(line).formatted(Formatting.DARK_GRAY), width / 2, y, 0xFFFFFF);
            y += 11;
        }
    }
}
