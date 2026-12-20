package com.blockhaven.heartbound.client;

import com.blockhaven.heartbound.Persona;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

/** Общие кусочки красивых окон: рамки, бумажная кукла по скину, сердечки, звёзды. */
public final class Ui {
    private Ui() {}

    public static final int BG = 0xE6170F24;
    public static final int BG2 = 0xCC241834;
    public static final int GOLD = 0xFFE9C46A;

    /** Панель с рамкой цвета спутника и лёгким градиентом. */
    public static void panel(DrawContext ctx, int x, int y, int w, int h, int accent) {
        ctx.fillGradient(x, y, x + w, y + h, 0xFA170F24, 0xFA1D1230);
        int a = 0xFF000000 | (accent & 0xFFFFFF);
        int soft = 0x80000000 | (accent & 0xFFFFFF);
        ctx.fill(x, y, x + w, y + 1, a);
        ctx.fill(x, y + h - 1, x + w, y + h, a);
        ctx.fill(x, y, x + 1, y + h, a);
        ctx.fill(x + w - 1, y, x + w, y + h, a);
        ctx.fill(x + 2, y + 2, x + w - 2, y + 3, soft);
    }

    public static void box(DrawContext ctx, int x, int y, int w, int h, int fill, int border) {
        ctx.fill(x, y, x + w, y + h, fill);
        ctx.fill(x, y, x + w, y + 1, border);
        ctx.fill(x, y + h - 1, x + w, y + h, border);
        ctx.fill(x, y, x + 1, y + h, border);
        ctx.fill(x + w - 1, y, x + w, y + h, border);
    }

    /** Ряд из 10 сердечек по привязанности. */
    public static void hearts(DrawContext ctx, TextRenderer tr, int x, int y, int affection) {
        int full = affection / 10;
        for (int i = 0; i < 10; i++) {
            ctx.drawText(tr, "❤", x + i * 8, y, i < full ? 0xFFFF6FB5 : 0xFF4A3A55, false);
        }
    }

    /** Мерцающие звёздочки на фоне. */
    public static void stars(DrawContext ctx, TextRenderer tr, int x, int y, int w, int h, float time, int seed) {
        for (int i = 0; i < 14; i++) {
            float fx = ((i * 73 + seed * 31) % 100) / 100f, fy = ((i * 41 + seed * 17) % 100) / 100f;
            float tw = 0.5f + 0.5f * MathHelper.sin(time * 0.08f + i * 1.7f);
            int alpha = (int) (40 + tw * 150);
            ctx.drawText(tr, i % 3 == 0 ? "✦" : "·", x + (int) (fx * w), y + (int) (fy * h), (alpha << 24) | 0xFFF2C6, false);
        }
    }

    /**
     * Скин спереди как «бумажная кукла». scale — пикселей на пиксель скина (кукла 16×32 пикселя скина).
     */
    public static void doll(DrawContext ctx, Persona p, int x, int y, int scale) {
        Identifier tex = SkinManager.texture(p);
        boolean slim = p.slim();
        int aw = slim ? 3 : 4;
        RenderSystem.enableBlend();
        for (int layer = 0; layer < 2; layer++) {
            int o = layer * 16; // второй слой скина ниже на 16 пикселей (кроме головы/левых конечностей)
            // голова
            part(ctx, tex, x + 4 * scale, y, 8, 8, layer == 0 ? 8 : 40, 8, scale);
            // тело
            part(ctx, tex, x + 4 * scale, y + 8 * scale, 8, 12, 20, 20 + o, scale);
            // правая рука (слева на экране)
            part(ctx, tex, x + (4 - aw) * scale, y + 8 * scale, aw, 12, 44, 20 + o, scale);
            // левая рука
            part(ctx, tex, x + 12 * scale, y + 8 * scale, aw, 12, layer == 0 ? 36 : 52, 52, scale);
            // правая нога
            part(ctx, tex, x + 4 * scale, y + 20 * scale, 4, 12, 4, 20 + o, scale);
            // левая нога
            part(ctx, tex, x + 8 * scale, y + 20 * scale, 4, 12, layer == 0 ? 20 : 4, 52, scale);
        }
        RenderSystem.disableBlend();
    }

    private static void part(DrawContext ctx, Identifier tex, int x, int y, int w, int h, int u, int v, int s) {
        ctx.drawTexture(tex, x, y, w * s, h * s, u, v, w, h, 64, 64);
    }

    public static void centered(DrawContext ctx, TextRenderer tr, Text t, int cx, int y, int color) {
        ctx.drawTextWithShadow(tr, t, cx - tr.getWidth(t) / 2, y, color);
    }

    /** Текст с переносом строк. Возвращает высоту. */
    public static int wrapped(DrawContext ctx, TextRenderer tr, String s, int x, int y, int width, int color, int maxLines) {
        var lines = tr.wrapLines(Text.literal(s), width);
        int n = Math.min(lines.size(), maxLines);
        for (int i = 0; i < n; i++) ctx.drawTextWithShadow(tr, lines.get(i), x, y + i * 10, color);
        return n * 10;
    }
}
