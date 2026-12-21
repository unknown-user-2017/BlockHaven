package com.blockhaven.heartbound.client;

import com.blockhaven.heartbound.HeartboundConfig;
import com.blockhaven.heartbound.Lang;
import com.blockhaven.heartbound.Persona;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.CyclingButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Util;

/** Настройки спутников: обращение, реплики, самостоятельность, лор, скины. */
public class HubScreen extends Screen {
    private final Screen parent;
    private boolean rebuild;
    private float time;

    public HubScreen(Screen parent) {
        super(Text.literal(Lang.ui("ui.hub.title")));
        this.parent = parent;
    }

    @Override
    protected void init() {
        HeartboundConfig cfg = HeartboundConfig.get();
        int cx = width / 2;
        int l = cx - 155, r = cx + 5;
        int y = Math.max(28, height / 2 - 112);

        addDrawableChild(CyclingButtonWidget.<String>builder(v -> Text.literal(Lang.ui("ui.gender." + (v.isEmpty() ? "n" : v))))
                .values("m", "f", "").initially(cfg.gender)
                .build(l, y, 150, 20, Text.literal(Lang.ui("ui.gender.short")), (b, v) -> { cfg.gender = v; save(); }));
        addDrawableChild(CyclingButtonWidget.<String>builder(v -> Text.literal(v.equals("ask") ? Lang.ui("ui.start.ask")
                        : v.equals("both") ? Lang.ui("ui.choose.both") : Persona.byId(v).name(Lang.client())))
                .values("ask", "lira", "kai", "both").initially(cfg.startCompanion)
                .tooltip(v -> Tooltip.of(Text.literal(Lang.ui("ui.start.tip"))))
                .build(r, y, 150, 20, Text.literal(Lang.ui("ui.start")), (b, v) -> { cfg.startCompanion = v; save(); }));
        y += 24;
        addDrawableChild(CyclingButtonWidget.<String>builder(v -> Text.literal(Lang.ui("ui.chat." + v)))
                .values("all", "important", "none").initially(cfg.chatLines)
                .tooltip(v -> Tooltip.of(Text.literal(Lang.ui("ui.chat.tip"))))
                .build(l, y, 150, 20, Text.literal(Lang.ui("ui.chat")), (b, v) -> { cfg.chatLines = v; save(); }));
        addDrawableChild(CyclingButtonWidget.onOffBuilder(cfg.chatViaT)
                .tooltip(v -> Tooltip.of(Text.literal(Lang.ui("ui.chatt.tip"))))
                .build(r, y, 150, 20, Text.literal(Lang.ui("ui.chatt")), (b, v) -> { cfg.chatViaT = v; save(); }));
        y += 24;
        addDrawableChild(CyclingButtonWidget.onOffBuilder(cfg.ambientChatter)
                .build(l, y, 150, 20, Text.literal(Lang.ui("ui.ambient")), (b, v) -> { cfg.ambientChatter = v; save(); }));
        addDrawableChild(CyclingButtonWidget.onOffBuilder(cfg.autonomy)
                .tooltip(v -> Tooltip.of(Text.literal(Lang.ui("ui.autonomy.tip"))))
                .build(r, y, 150, 20, Text.literal(Lang.ui("ui.autonomy")), (b, v) -> { cfg.autonomy = v; save(); }));
        y += 24;
        addDrawableChild(CyclingButtonWidget.onOffBuilder(cfg.loreStories)
                .tooltip(v -> Tooltip.of(Text.literal(Lang.ui("ui.lore.tip"))))
                .build(l, y, 150, 20, Text.literal(Lang.ui("ui.lore")), (b, v) -> { cfg.loreStories = v; save(); }));
        addDrawableChild(CyclingButtonWidget.onOffBuilder(cfg.quests)
                .tooltip(v -> Tooltip.of(Text.literal(Lang.ui("ui.quests.tip"))))
                .build(r, y, 150, 20, Text.literal(Lang.ui("ui.quests")), (b, v) -> { cfg.quests = v; save(); }));
        y += 32;
        addDrawableChild(CyclingButtonWidget.<Boolean>builder(v -> Text.literal(Lang.ui(v ? "ui.arms.slim" : "ui.arms.wide")))
                .values(true, false).initially(cfg.liraSlim)
                .build(l, y, 150, 20, Text.literal(Lang.ui("ui.arms", Persona.LIRA.name(Lang.client()))), (b, v) -> { cfg.liraSlim = v; save(); }));
        addDrawableChild(CyclingButtonWidget.<Boolean>builder(v -> Text.literal(Lang.ui(v ? "ui.arms.slim" : "ui.arms.wide")))
                .values(true, false).initially(cfg.kaiSlim)
                .build(r, y, 150, 20, Text.literal(Lang.ui("ui.arms", Persona.KAI.name(Lang.client()))), (b, v) -> { cfg.kaiSlim = v; save(); }));
        y += 24;
        addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui("ui.skins.open")), b -> {
            SkinManager.reload();
            Util.getOperatingSystem().open(SkinManager.dir());
        }).dimensions(l, y, 150, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui("ui.skins.reload")), b -> SkinManager.reload())
                .dimensions(r, y, 150, 20).build());
        y += 30;
        addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui("ui.done")), b -> close())
                .dimensions(cx - 75, y, 150, 20).build());
    }

    private void save() {
        HeartboundConfig.save();
    }

    @Override
    public void tick() {
        time++;
        if (rebuild) {
            rebuild = false;
            client.setScreen(new HubScreen(parent));
        }
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.renderBackground(ctx, mouseX, mouseY, delta);
        Ui.stars(ctx, textRenderer, 0, 0, width, height, time + delta, 11);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int cx = width / 2;
        int y = Math.max(28, height / 2 - 112);
        Ui.centered(ctx, textRenderer, Text.literal("♥ " + title.getString() + " ♥").formatted(Formatting.BOLD), cx, y - 20, 0xFF9AD5);
        Ui.centered(ctx, textRenderer, Text.literal(Lang.ui("ui.skins.title")).formatted(Formatting.GRAY), cx, y + 94, 0xFFFFFF);
        String st = SkinManager.lastStatus.isEmpty() ? Lang.ui("ui.skins.none") : SkinManager.lastStatus;
        Ui.centered(ctx, textRenderer, Text.literal(st).formatted(Formatting.DARK_GRAY), cx, y + 150, 0xFFFFFF);
        Ui.centered(ctx, textRenderer, Text.literal(Lang.ui("ui.hub.keys")).formatted(Formatting.DARK_GRAY), cx, Math.min(height - 12, y + 186), 0xFFFFFF);
    }
}
