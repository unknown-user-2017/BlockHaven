package com.blockhaven.heartbound.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;

/**
 * Звёздная кнопка: тёмное аметистовое стекло со срезанными углами, светящаяся рамка,
 * блик, пробегающий при наведении, значок слева и звон аметиста при нажатии.
 */
public class StarButton extends PressableWidget {
    public enum Style {
        /** обычная кнопка — лавандовая */
        MAIN(0xB89CFF),
        /** главная (Продолжить) — золотая */
        PRIMARY(0xE9C46A),
        /** кнопка мода — розовая */
        HEART(0xFF8FD8),
        /** маленькая кнопка в углу */
        SMALL(0x9C8CD8),
        /** ссылка без рамки */
        LINK(0xC8B8FF);

        final int accent;

        Style(int accent) { this.accent = accent; }
    }

    private final Runnable action;
    private final String icon;
    private final Style style;
    /** 0..1 — плавное наведение. */
    private float hover;
    private long last = Util.getMeasuringTimeMs();
    private boolean wasHovered;
    /** 0..1 — появление (заставка главного экрана). */
    public float appear = 1f;
    /** Исходная высота: при появлении кнопка «всплывает» к ней снизу. */
    public int baseY;

    public StarButton(int x, int y, int w, int h, Text message, String icon, Style style, Runnable action) {
        super(x, y, w, h, message);
        this.action = action;
        this.icon = icon;
        this.style = style;
        this.baseY = y;
    }

    @Override
    public void onPress() {
        action.run();
    }

    @Override
    public void playDownSound(SoundManager sm) {
        sm.play(PositionedSoundInstance.master(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.5f, 1.4f));
        sm.play(PositionedSoundInstance.master(SoundEvents.UI_BUTTON_CLICK.value(), 1.7f, 0.2f));
    }

    @Override
    protected void appendClickableNarrations(NarrationMessageBuilder builder) {
        appendDefaultNarrations(builder);
    }

    /** Цвет с прозрачностью, умноженной на появление кнопки. */
    private int c(int rgb, float alpha) {
        int a = MathHelper.clamp((int) (alpha * appear * 255), 0, 255);
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    private static int mix(int a, int b, float t) {
        int r = (int) MathHelper.lerp(t, (a >> 16) & 255, (b >> 16) & 255);
        int g = (int) MathHelper.lerp(t, (a >> 8) & 255, (b >> 8) & 255);
        int bl = (int) MathHelper.lerp(t, a & 255, b & 255);
        return (r << 16) | (g << 8) | bl;
    }

    @Override
    protected void renderWidget(DrawContext ctx, int mx, int my, float delta) {
        long now = Util.getMeasuringTimeMs();
        float dt = Math.min(0.1f, (now - last) / 1000f);
        last = now;
        boolean on = active && isSelected();
        hover = MathHelper.clamp(hover + (on ? dt : -dt) * 7f, 0f, 1f);
        if (on && !wasHovered && isHovered() && appear > 0.9f) {
            MinecraftClient.getInstance().getSoundManager().play(
                    PositionedSoundInstance.master(SoundEvents.BLOCK_AMETHYST_CLUSTER_STEP, 1.8f, 0.35f));
        }
        wasHovered = on;
        if (appear <= 0.02f) return;

        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        int accent = active ? style.accent : 0x6A6480;
        float hv = hover;
        TextRenderer tr = MinecraftClient.getInstance().textRenderer;

        if (style != Style.LINK) {
            // мягкое свечение вокруг при наведении
            if (hv > 0) {
                ctx.fill(x, y - 2, x + w, y - 1, c(accent, 0.18f * hv));
                ctx.fill(x, y + h + 1, x + w, y + h + 2, c(accent, 0.18f * hv));
                ctx.fill(x - 2, y, x - 1, y + h, c(accent, 0.18f * hv));
                ctx.fill(x + w + 1, y, x + w + 2, y + h, c(accent, 0.18f * hv));
                ctx.fill(x, y - 1, x + w, y, c(accent, 0.35f * hv));
                ctx.fill(x, y + h, x + w, y + h + 1, c(accent, 0.35f * hv));
                ctx.fill(x - 1, y, x, y + h, c(accent, 0.35f * hv));
                ctx.fill(x + w, y, x + w + 1, y + h, c(accent, 0.35f * hv));
            }
            // стекло со срезанными углами
            int top = mix(0x231636, mix(0x3A2558, accent, 0.18f), hv);
            int bot = mix(0x120A20, 0x24163C, hv);
            float glass = active ? 0.86f : 0.6f;
            ctx.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, c(top, glass), c(bot, glass));
            // рамка
            float ba = active ? 0.55f + 0.45f * hv : 0.35f;
            ctx.fill(x + 2, y, x + w - 2, y + 1, c(accent, ba));
            ctx.fill(x + 2, y + h - 1, x + w - 2, y + h, c(accent, ba * 0.8f));
            ctx.fill(x, y + 2, x + 1, y + h - 2, c(accent, ba));
            ctx.fill(x + w - 1, y + 2, x + w, y + h - 2, c(accent, ba));
            ctx.fill(x + 1, y + 1, x + 2, y + 2, c(accent, ba));
            ctx.fill(x + w - 2, y + 1, x + w - 1, y + 2, c(accent, ba));
            ctx.fill(x + 1, y + h - 2, x + 2, y + h - 1, c(accent, ba * 0.8f));
            ctx.fill(x + w - 2, y + h - 2, x + w - 1, y + h - 1, c(accent, ba * 0.8f));
            // блик сверху
            ctx.fill(x + 3, y + 1, x + w - 3, y + 2, c(0xFFFFFF, 0.10f + 0.10f * hv));
            // бегущий блик
            if (hv > 0.05f) {
                ctx.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
                float p = (now % 1400) / 1400f;
                int bx = x - h + (int) (p * (w + 2 * h));
                for (int row = 0; row < h; row++) {
                    int sx = bx + (h - row) / 2;
                    ctx.fill(sx, y + row, sx + 5, y + row + 1, c(0xFFFFFF, 0.10f * hv));
                    ctx.fill(sx + 7, y + row, sx + 9, y + row + 1, c(0xFFFFFF, 0.06f * hv));
                }
                ctx.disableScissor();
            }
            // ромбики по краям
            int my2 = y + h / 2;
            ctx.fill(x + 3, my2 - 1, x + 4, my2 + 1, c(accent, 0.5f + 0.5f * hv));
            ctx.fill(x + w - 4, my2 - 1, x + w - 3, my2 + 1, c(accent, 0.5f + 0.5f * hv));
        }

        // значок и надпись
        int textColor = active ? mix(0xEDE6FF, 0xFFFFFF, hv) : 0x8A8299;
        if (style == Style.PRIMARY && active) textColor = mix(0xFFE7B0, 0xFFF6DA, hv);
        if (style == Style.LINK) textColor = mix(0xB0A4D8, 0xFFE7B0, hv);
        if (appear < 0.08f) return;
        Text msg = getMessage();
        int iconW = icon.isEmpty() ? 0 : tr.getWidth(icon) + 4;
        int room = w - 12 - iconW;
        String plain = msg.getString();
        if (tr.getWidth(msg) > room) msg = Text.literal(tr.trimToWidth(plain, room - tr.getWidth("…")) + "…");
        int tw = tr.getWidth(msg) + iconW;
        int tx = x + (w - tw) / 2 + (int) (hv * 1.5f);
        int ty = y + (h - 8) / 2 + 1;
        if (!icon.isEmpty()) {
            float pulse = 1f + 0.15f * hv * MathHelper.sin(now / 160f);
            int ix = tx + tr.getWidth(icon) / 2, iy = ty + 4;
            ctx.getMatrices().push();
            ctx.getMatrices().translate(ix, iy, 0);
            ctx.getMatrices().scale(pulse, pulse, 1f);
            ctx.drawText(tr, icon, -tr.getWidth(icon) / 2, -4, c(active ? mix(accent, 0xFFFFFF, hv * 0.4f) : 0x6A6480, 1f), style != Style.LINK);
            ctx.getMatrices().pop();
        }
        ctx.drawText(tr, msg, tx + iconW, ty, c(textColor, 1f), style != Style.LINK);
        if (style == Style.LINK && hv > 0) ctx.fill(tx + iconW, ty + 9, tx + tw, ty + 10, c(textColor, hv));
    }
}
