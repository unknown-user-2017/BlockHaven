package com.blockhaven.heartbound.client;

import com.blockhaven.heartbound.HeartboundConfig;
import com.blockhaven.heartbound.Lang;
import com.blockhaven.heartbound.Persona;
import com.blockhaven.heartbound.client.voice.Voice;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.CyclingButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.Locale;

/** Настройки озвучки: движок, громкость, скорость, проверка голосов, скачивание. */
public class VoiceSettingsScreen extends Screen {
    private final Screen parent;
    private float time;

    public VoiceSettingsScreen(Screen parent) {
        super(Text.literal(Lang.ui("ui.voice.title")));
        this.parent = parent;
    }

    @Override
    protected void init() {
        HeartboundConfig cfg = HeartboundConfig.get();
        int cx = width / 2;
        int l = cx - 155, r = cx + 5;
        int y = Math.max(34, height / 2 - 84);

        addDrawableChild(CyclingButtonWidget.<String>builder(v -> Text.literal(Lang.ui("ui.voice.mode." + v)))
                .values("auto", "piper", "system", "off").initially(cfg.voice)
                .tooltip(v -> Tooltip.of(Text.literal(Lang.ui("ui.voice.mode.tip"))))
                .build(l, y, 150, 20, Text.literal(Lang.ui("ui.voice")), (b, v) -> { cfg.voice = v; HeartboundConfig.save(); }));
        addDrawableChild(CyclingButtonWidget.onOffBuilder(cfg.voiceThoughts)
                .tooltip(v -> Tooltip.of(Text.literal(Lang.ui("ui.voice.thoughts.tip"))))
                .build(r, y, 150, 20, Text.literal(Lang.ui("ui.voice.thoughts")), (b, v) -> { cfg.voiceThoughts = v; HeartboundConfig.save(); }));
        y += 24;
        addDrawableChild(new SliderWidget(l, y, 150, 20, Text.empty(), cfg.voiceVolume) {
            { updateMessage(); }
            @Override protected void updateMessage() { setMessage(Text.literal(Lang.ui("ui.voice.volume", Math.round(value * 100)))); }
            @Override protected void applyValue() { cfg.voiceVolume = value; HeartboundConfig.save(); }
        });
        addDrawableChild(new SliderWidget(r, y, 150, 20, Text.empty(), (cfg.voiceSpeed - 0.5) / 1.5) {
            { updateMessage(); }
            @Override protected void updateMessage() {
                setMessage(Text.literal(Lang.ui("ui.voice.speed", String.format(Locale.ROOT, "%.2f", 0.5 + value * 1.5))));
            }
            @Override protected void applyValue() { cfg.voiceSpeed = Math.round((0.5 + value * 1.5) * 20) / 20.0; HeartboundConfig.save(); }
        });
        y += 24;
        pitchSlider(l, y, "ui.voice.pitch.lira", cfg.liraPitch, v -> cfg.liraPitch = v);
        pitchSlider(r, y, "ui.voice.pitch.kai", cfg.kaiPitch, v -> cfg.kaiPitch = v);
        y += 24;
        String lang = Lang.client();
        addDrawableChild(ButtonWidget.builder(Text.literal("▶ " + Lang.ui("ui.voice.test", Persona.LIRA.name(lang))), b -> Voice.test(Persona.LIRA))
                .dimensions(l, y, 150, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("▶ " + Lang.ui("ui.voice.test", Persona.KAI.name(lang))), b -> Voice.test(Persona.KAI))
                .dimensions(r, y, 150, 20).build());
        y += 24;
        addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui("ui.voice.download")), b -> Voice.downloadNow())
                .tooltip(Tooltip.of(Text.literal(Lang.ui("ui.voice.download.tip"))))
                .dimensions(l, y, 150, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui("ui.voice.folder")), b -> Voice.openFolder())
                .tooltip(Tooltip.of(Text.literal(Lang.ui("ui.voice.folder.tip"))))
                .dimensions(r, y, 150, 20).build());
        y += 24;
        addDrawableChild(CyclingButtonWidget.onOffBuilder(cfg.voiceDownload)
                .tooltip(v -> Tooltip.of(Text.literal(Lang.ui("ui.voice.autodl.tip"))))
                .build(l, y, 150, 20, Text.literal(Lang.ui("ui.voice.autodl")), (b, v) -> { cfg.voiceDownload = v; HeartboundConfig.save(); }));
        addDrawableChild(CyclingButtonWidget.onOffBuilder(cfg.voiceFolk)
                .tooltip(v -> Tooltip.of(Text.literal(Lang.ui("ui.voice.folk.tip"))))
                .build(r, y, 150, 20, Text.literal(Lang.ui("ui.voice.folk")), (b, v) -> { cfg.voiceFolk = v; HeartboundConfig.save(); }));
        y += 24;
        addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui("ui.done")), b -> close())
                .dimensions(cx - 75, y, 150, 20).build());
    }

    private static final double PMIN = 0.8, PMAX = 1.35;

    private void pitchSlider(int x, int y, String key, double cur, java.util.function.DoubleConsumer set) {
        addDrawableChild(new SliderWidget(x, y, 150, 20, Text.empty(), (cur - PMIN) / (PMAX - PMIN)) {
            { updateMessage(); }
            private double v() { return Math.round((PMIN + value * (PMAX - PMIN)) * 50) / 50.0; }
            @Override protected void updateMessage() {
                double d = v();
                setMessage(Text.literal(Lang.ui(key, (d >= 1 ? "+" : "−") + Math.round(Math.abs(d - 1) * 100) + "%")));
            }
            @Override protected void applyValue() { set.accept(v()); HeartboundConfig.save(); }
        }).setTooltip(Tooltip.of(Text.literal(Lang.ui("ui.voice.pitch.tip"))));
    }

    @Override
    public void tick() {
        time++;
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.renderBackground(ctx, mouseX, mouseY, delta);
        Ui.stars(ctx, textRenderer, 0, 0, width, height, time + delta, 23);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int cx = width / 2;
        int y = Math.max(34, height / 2 - 84);
        Ui.centered(ctx, textRenderer, Text.literal("♪ " + title.getString() + " ♪").formatted(Formatting.BOLD), cx, y - 22, 0xFF9AD5);
        String st = Voice.status();
        if (st.isEmpty()) st = Lang.ui("ui.voice.hint");
        Ui.wrapped(ctx, textRenderer, st, cx - 150, y + 148, 300, 0xFFB0A8C8, 3);
    }
}
