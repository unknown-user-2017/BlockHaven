package com.blockhaven.heartbound.client;

import com.blockhaven.heartbound.HeartboundConfig;
import com.blockhaven.heartbound.Lang;
import com.blockhaven.starfall.client.StarfallScreen;
import com.blockhaven.survivalbuddy.client.BuddyScreen;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.CyclingButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/** Общее меню мода: спутники, ИИ, озвучка, помощник выживания, звездопад. */
public class MainMenuScreen extends Screen {
    private final Screen parent;
    private boolean rebuild;
    private float time;

    public MainMenuScreen(Screen parent) {
        super(Text.literal(Lang.ui("ui.main.title")));
        this.parent = parent;
    }

    @Override
    protected void init() {
        HeartboundConfig cfg = HeartboundConfig.get();
        int cx = width / 2;
        int l = cx - 155, r = cx + 5;
        int y = Math.max(34, height / 2 - 78);

        addDrawableChild(ButtonWidget.builder(Text.literal("♥ " + Lang.ui("ui.main.companions")), b -> client.setScreen(new HubScreen(this)))
                .dimensions(l, y, 150, 20).tooltip(Tooltip.of(Text.literal(Lang.ui("ui.main.companions.tip")))).build());
        addDrawableChild(CyclingButtonWidget.<String>builder(v -> Text.literal(Lang.ui("ui.lang." + v)))
                .values("auto", "ru", "en").initially(cfg.language)
                .build(r, y, 150, 20, Text.literal(Lang.ui("ui.lang")), (b, v) -> { cfg.language = v; HeartboundConfig.save(); rebuild = true; }));
        y += 24;
        addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui("ui.ollama.open")), b -> client.setScreen(new OllamaSettingsScreen(this)))
                .dimensions(l, y, 150, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("♪ " + Lang.ui("ui.voice.open")), b -> client.setScreen(new VoiceSettingsScreen(this)))
                .dimensions(r, y, 150, 20).build());
        y += 24;
        addDrawableChild(ButtonWidget.builder(Text.literal("✧ " + Lang.ui("ui.main.buddy")), b -> client.setScreen(new BuddyScreen(this)))
                .dimensions(l, y, 150, 20).tooltip(Tooltip.of(Text.literal(Lang.ui("ui.main.buddy.tip")))).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("✦ " + Lang.ui("ui.main.starfall")), b -> client.setScreen(new StarfallScreen(this)))
                .dimensions(r, y, 150, 20).tooltip(Tooltip.of(Text.literal(Lang.ui("ui.main.starfall.tip")))).build());
        y += 24;
        addDrawableChild(CyclingButtonWidget.onOffBuilder(cfg.cutscenes)
                .tooltip(v -> Tooltip.of(Text.literal(Lang.ui("ui.cutscenes.tip"))))
                .build(l, y, 150, 20, Text.literal(Lang.ui("ui.cutscenes")), (b, v) -> { cfg.cutscenes = v; HeartboundConfig.save(); }));
        addDrawableChild(ButtonWidget.builder(Text.literal("♥ " + Lang.ui("ui.choose.open")), b ->
                        client.setScreen(new SelectionScreen(this, client.world != null && client.player != null)))
                .dimensions(r, y, 150, 20).build());
        y += 34;
        addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui("ui.done")), b -> close())
                .dimensions(cx - 75, y, 150, 20).build());
    }

    @Override
    public void tick() {
        time++;
        if (rebuild) {
            rebuild = false;
            client.setScreen(new MainMenuScreen(parent));
        }
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.renderBackground(ctx, mouseX, mouseY, delta);
        Ui.stars(ctx, textRenderer, 0, 0, width, height, time + delta, 17);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int cx = width / 2;
        int y = Math.max(34, height / 2 - 78);
        Ui.centered(ctx, textRenderer, Text.literal("✦ " + title.getString() + " ✦").formatted(Formatting.BOLD), cx, y - 22, 0xFF9AD5);
        int ky = y + 136;
        for (var line : textRenderer.wrapLines(net.minecraft.text.StringVisitable.plain(Lang.ui("ui.main.keys")), Math.min(width - 20, 320))) {
            ctx.drawCenteredTextWithShadow(textRenderer, line, cx, ky, 0xA0A0A0);
            ky += 10;
        }
    }
}
