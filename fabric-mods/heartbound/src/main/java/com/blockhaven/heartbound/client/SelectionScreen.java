package com.blockhaven.heartbound.client;

import com.blockhaven.heartbound.HeartboundConfig;
import com.blockhaven.heartbound.Lang;
import com.blockhaven.heartbound.Net;
import com.blockhaven.heartbound.Persona;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.CyclingButtonWidget;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.MathHelper;

/**
 * «Кто упадёт к тебе со звёзд?» — выбор спутника.
 * В мире: спутник сразу появляется рядом. С главного экрана: выбор запоминается и сработает при входе в новый мир.
 */
public class SelectionScreen extends Screen {
    private final Screen parent;
    private final boolean inWorld;
    private String gender;
    private float time;
    private static final int CARD_W = 140;
    private int CARD_H = 196, dollScale = 3;

    public SelectionScreen(Screen parent, boolean inWorld) {
        super(Text.literal(Lang.ui("ui.choose.title")));
        this.parent = parent;
        this.inWorld = inWorld;
        this.gender = HeartboundConfig.get().gender.isEmpty() ? "" : HeartboundConfig.get().gender;
    }

    private int cardX(int i) {
        return width / 2 + (i == 0 ? -CARD_W - 54 : 54);
    }

    private int cardY() {
        return Math.max(34, height / 2 - CARD_H / 2 - 6);
    }

    @Override
    protected void init() {
        CARD_H = Math.max(140, Math.min(196, height - 84));
        dollScale = CARD_H < 180 ? 2 : 3;
        int cy = cardY();
        int by = Math.min(height - 24, cy + CARD_H + 6);
        Persona[] ps = {Persona.LIRA, Persona.KAI};
        for (int i = 0; i < 2; i++) {
            Persona p = ps[i];
            addDrawableChild(ButtonWidget.builder(Text.literal("♥ " + Lang.ui("ui.choose.pick", p.name(Lang.client()))).formatted(p.color), b -> choose(p.id))
                    .dimensions(cardX(i) + 6, cy + CARD_H - 26, CARD_W - 12, 20).build());
        }
        int cx = width / 2;
        addDrawableChild(ButtonWidget.builder(Text.literal("♥ " + Lang.ui("ui.choose.both") + " ♥"), b -> choose("both"))
                .dimensions(cx - 50, cy + CARD_H / 2 - 22, 100, 20).build());
        addDrawableChild(CyclingButtonWidget.<String>builder(g -> Text.literal(Lang.ui("ui.gender." + (g.isEmpty() ? "n" : g))))
                .values("m", "f", "")
                .initially(gender)
                                .build(cx - 50, cy + CARD_H / 2 + 6, 100, 20, Text.literal(Lang.ui("ui.gender")), (b, v) -> gender = v));
        addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui(inWorld ? "ui.choose.later" : "ui.back")), b -> {
                    if (inWorld) send("later");
                    close();
                })
                .dimensions(cx - 50, by, 100, 20).build());
    }

    private void choose(String who) {
        HeartboundConfig cfg = HeartboundConfig.get();
        cfg.gender = gender;
        if (!inWorld) cfg.startCompanion = who;
        HeartboundConfig.save();
        if (client != null) client.getSoundManager().play(net.minecraft.client.sound.PositionedSoundInstance.master(SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, 1.2f));
        if (inWorld) {
            send(who);
            client.setScreen(null);
        } else {
            close();
        }
    }

    private void send(String who) {
        if (inWorld && ClientPlayNetworking.canSend(Net.ChoosePayload.ID)) {
            ClientPlayNetworking.send(new Net.ChoosePayload(who, gender));
        }
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void tick() {
        time++;
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.renderBackground(ctx, mouseX, mouseY, delta);
        ctx.fillGradient(0, 0, width, height, 0x99100820, 0xCC1A0E2E);
        Ui.stars(ctx, textRenderer, 0, 0, width, height, time + delta, 7);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        float t = time + delta;
        int cx = width / 2;
        int cy = cardY();
        Ui.centered(ctx, textRenderer, Text.literal("✦ " + title.getString() + " ✦").formatted(Formatting.BOLD), cx, cy - 26, Ui.GOLD);
        Ui.centered(ctx, textRenderer, Text.literal(Lang.ui(inWorld ? "ui.choose.sub" : "ui.choose.subtitle")).formatted(Formatting.GRAY), cx, cy - 14, 0xFFFFFF);

        Persona[] ps = {Persona.LIRA, Persona.KAI};
        for (int i = 0; i < 2; i++) {
            Persona p = ps[i];
            int x = cardX(i);
            boolean hover = mouseX >= x && mouseX < x + CARD_W && mouseY >= cy && mouseY < cy + CARD_H;
            boolean preset = !inWorld && HeartboundConfig.get().startCompanion.equals(p.id);
            Ui.panel(ctx, x, cy, CARD_W, CARD_H, hover || preset ? p.rgb : 0x6A5A7A);
            if (hover) ctx.fill(x + 1, cy + 1, x + CARD_W - 1, cy + CARD_H - 1, 0x18000000 | p.rgb);
            int bob = (int) (MathHelper.sin(t * 0.08f + i * 2) * 3);
            int scale = dollScale;
            Ui.doll(ctx, p, x + CARD_W / 2 - 8 * scale, cy + 20 + bob, scale);
            Ui.centered(ctx, textRenderer, Text.literal(p.name(Lang.client())).formatted(p.color, Formatting.BOLD), x + CARD_W / 2, cy + 8, 0xFFFFFF);
            int ty = cy + 20 + 32 * scale + 6;
            int limit = cy + CARD_H - 30;
            for (String line : Lang.uiList("ui.choose." + p.id)) {
                int free = (limit - ty) / 10;
                if (free <= 0) break;
                ty += Ui.wrapped(ctx, textRenderer, line, x + 8, ty, CARD_W - 16, 0xFFD9CCE6, free);
            }
            if (preset) Ui.centered(ctx, textRenderer, Text.literal("✔ " + Lang.ui("ui.choose.selected")), x + CARD_W / 2, cy - 2 + CARD_H - 34, 0xFF9CFFA0);
        }
        if (cy + CARD_H + 40 < height) Ui.centered(ctx, textRenderer, Text.literal(Lang.ui("ui.choose.hint")).formatted(Formatting.DARK_GRAY), cx, cy + CARD_H + 30, 0xFFFFFF);
    }
}
