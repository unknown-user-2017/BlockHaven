package com.blockhaven.starfall.client;

import com.blockhaven.heartbound.Lang;
import com.blockhaven.starfall.Constellations;
import com.blockhaven.starfall.ModContent;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.OrderedText;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.List;

/**
 * Звёздный журнал: разворот книги. Слева и справа — по странице.
 * Прогресс, сюжет, как найти звезду, рецепты нарисованными сетками верстака,
 * ритуал алтаря, карта неба, страница каждого созвездия и финал — Звёздный мост.
 */
public class JournalScreen extends Screen {
    private static final int PAGE_W = 176, GAP = 10;
    private int PAGE_H = 206;
    private static final int INK = 0xFF3B2A1A, FADED = 0xFF8A7458, GOLD = 0xFFB8860B, TITLE = 0xFF5B2C83;
    private static final int PAPER = 0xFFF4E8CC, PAPER_EDGE = 0xFFD9C49A, COVER = 0xFF2A2460;

    private interface Page { void draw(DrawContext ctx, int x, int y, int mx, int my); }

    private final List<Page> pages = new ArrayList<>();
    private static int spread = 0; // запоминаем, где остановились
    private ItemStack hover = ItemStack.EMPTY;
    private int left, top;

    public JournalScreen() {
        super(Text.literal(Lang.ui("sfj.title")));
        pages.add(this::progress);
        pages.add((c, x, y, mx, my) -> textPage(c, x, y, "sfj.story.title", "sfj.story"));
        pages.add((c, x, y, mx, my) -> textPage(c, x, y, "sfj.story2.title", "sfj.story2"));
        pages.add(this::find);
        pages.add(this::recipes1);
        pages.add(this::recipes2);
        pages.add(this::ritual);
        pages.add(this::map);
        for (int i = 0; i < Constellations.ALL.size(); i++) {
            int idx = i;
            pages.add((c, x, y, mx, my) -> constellation(c, x, y, idx));
        }
        pages.add(this::bridge);
        pages.add(this::gateRecipe);
        pages.add(this::asteria);
        pages.add(this::questLog);
        for (int i = 1; i <= com.blockhaven.starfall.saga.Saga.PAGES; i++) {
            int idx = i;
            pages.add((c, x, y, mx, my) -> chronicle(c, x, y, idx));
        }
        if (pages.size() % 2 == 1) pages.add((c, x, y, mx, my) -> {});
    }

    private int spreads() { return pages.size() / 2; }

    @Override
    protected void init() {
        left = width / 2 - PAGE_W - GAP / 2;
        PAGE_H = Math.max(170, Math.min(206, height - 44));
        top = Math.max(8, (height - PAGE_H - 28) / 2 + (height >= PAGE_H + 60 ? 8 : 0));
        spread = Math.min(spread, spreads() - 1);
        int by = top + PAGE_H + 6;
        addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui("sfj.prev")), b -> turn(-1)).dimensions(width / 2 - 120, by, 30, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui("sfj.close")), b -> close()).dimensions(width / 2 - 50, by, 100, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui("sfj.next")), b -> turn(1)).dimensions(width / 2 + 90, by, 30, 20).build());
    }

    private void turn(int d) {
        int n = Math.max(0, Math.min(spreads() - 1, spread + d));
        if (n != spread && client != null && client.player != null) client.player.playSound(SoundEvents.ITEM_BOOK_PAGE_TURN, 1f, 1f);
        spread = n;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        turn(v > 0 ? -1 : 1);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 262 || key == 68) { turn(1); return true; }   // → или D
        if (key == 263 || key == 65) { turn(-1); return true; }  // ← или A
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean shouldPause() { return false; }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        super.render(ctx, mx, my, delta);
        hover = ItemStack.EMPTY;
        // обложка и страницы
        ctx.fill(left - 8, top - 6, left + PAGE_W * 2 + GAP + 8, top + PAGE_H + 4, COVER);
        ctx.fill(left - 6, top - 4, left + PAGE_W * 2 + GAP + 6, top + PAGE_H + 2, 0xFF3A3380);
        for (int s = 0; s < 2; s++) {
            int px = left + s * (PAGE_W + GAP);
            ctx.fill(px, top, px + PAGE_W, top + PAGE_H, PAPER_EDGE);
            ctx.fill(px + 1, top + 1, px + PAGE_W - 1, top + PAGE_H - 1, PAPER);
            ctx.fill(s == 0 ? px + PAGE_W - 6 : px, top + 1, s == 0 ? px + PAGE_W - 1 : px + 5, top + PAGE_H - 1, 0x22000000);
        }
        ctx.fill(left + PAGE_W, top - 4, left + PAGE_W + GAP, top + PAGE_H + 2, 0xFF1E1A48);
        for (int s = 0; s < 2; s++) {
            int i = spread * 2 + s;
            int px = left + s * (PAGE_W + GAP);
            if (i < pages.size()) pages.get(i).draw(ctx, px + 10, top + 10, mx, my);
            String num = String.valueOf(i + 1);
            ctx.drawText(textRenderer, num, px + PAGE_W / 2 - textRenderer.getWidth(num) / 2, top + PAGE_H - 12, FADED, false);
        }
        String pg = Lang.ui("sfj.page", spread + 1, spreads());
        if (top >= 22) ctx.drawCenteredTextWithShadow(textRenderer, title, width / 2, top - 18, 0xFFE9B9);
        // номер разворота — справа от кнопки «дальше», чтобы не налезал на «Закрыть»
        ctx.drawText(textRenderer, pg, width / 2 + 126, top + PAGE_H + 12, 0xFFAAAAAA, true);
        if (!hover.isEmpty()) ctx.drawItemTooltip(textRenderer, hover, mx, my);
    }

    // ---------- помощники рисования ----------

    private static final int TW = PAGE_W - 20;

    private int heading(DrawContext ctx, int x, int y, String key) {
        String t = Lang.ui(key);
        ctx.drawText(textRenderer, Text.literal(t).styled(s -> s.withBold(true)), x + TW / 2 - textRenderer.getWidth(Text.literal(t).styled(s -> s.withBold(true))) / 2, y, TITLE, false);
        ctx.fill(x + 20, y + 11, x + TW - 20, y + 12, 0x55B8860B);
        return y + 17;
    }

    /** Текст с переносами; \n — новый абзац. Если не влезает до maxY — шрифт чуть мельче. Возвращает y после текста. */
    private int para(DrawContext ctx, int x, int y, String text, int color, int maxY) {
        float[] scales = {1f, 0.9f, 0.8f, 0.72f, 0.65f};
        float sc = scales[scales.length - 1];
        for (float s : scales) {
            if (y + measure(text, s) <= maxY) { sc = s; break; }
        }
        ctx.getMatrices().push();
        ctx.getMatrices().translate(x, y, 0);
        ctx.getMatrices().scale(sc, sc, 1f);
        int ly = 0;
        int width = (int) (TW / sc);
        for (String p : text.split("\n")) {
            if (p.isEmpty()) { ly += 5; continue; }
            for (OrderedText line : textRenderer.wrapLines(StringVisitable.plain(p), width)) {
                if (y + (ly + 9) * sc > maxY + 2) break;
                ctx.drawText(textRenderer, line, 0, ly, color, false);
                ly += 10;
            }
        }
        ctx.getMatrices().pop();
        return y + Math.round(ly * sc);
    }

    private int measure(String text, float sc) {
        int h = 0;
        for (String p : text.split("\n")) {
            if (p.isEmpty()) { h += 5; continue; }
            h += 10 * textRenderer.wrapLines(StringVisitable.plain(p), (int) (TW / sc)).size();
        }
        return Math.round(h * sc);
    }

    private void textPage(DrawContext ctx, int x, int y, String title, String body) {
        y = heading(ctx, x, y, title);
        para(ctx, x, y, Lang.ui(body), INK, top + PAGE_H - 26);
    }

    private void slot(DrawContext ctx, int x, int y, ItemStack stack, int mx, int my) {
        ctx.fill(x, y, x + 18, y + 18, 0xFF8B8B8B);
        ctx.fill(x, y, x + 17, y + 17, 0xFF373737);
        ctx.fill(x + 1, y + 1, x + 18, y + 18, 0xFFFFFFFF);
        ctx.fill(x + 1, y + 1, x + 17, y + 17, 0xFF8B8B8B);
        if (!stack.isEmpty()) {
            ctx.drawItem(stack, x + 1, y + 1);
            ctx.drawItemInSlot(textRenderer, stack, x + 1, y + 1);
            if (mx >= x && mx < x + 18 && my >= y && my < y + 18) hover = stack;
        }
    }

    /** Сетка верстака w×h → результат. Возвращает y под рецептом. */
    private int recipe(DrawContext ctx, int x, int y, String nameKey, String noteKey, ItemStack[] grid, int w, ItemStack out, int mx, int my) {
        ctx.drawText(textRenderer, Lang.ui(nameKey), x, y, TITLE, false);
        y += 11;
        int h = grid.length / w;
        int gx = x + 6;
        for (int i = 0; i < grid.length; i++) slot(ctx, gx + (i % w) * 18, y + (i / w) * 18, grid[i], mx, my);
        int ax = gx + w * 18 + 8, ay = y + h * 9 - 4;
        ctx.drawText(textRenderer, "➜", ax, ay, GOLD, false);
        int rx = ax + 16, ry = y + h * 9 - 13;
        ctx.fill(rx - 2, ry - 2, rx + 24, ry + 24, 0x33B8860B);
        slot(ctx, rx + 3, ry + 3, out, mx, my);
        y += h * 18 + 3;
        if (noteKey != null) y = para(ctx, x, y, Lang.ui(noteKey), FADED, 10_000);
        return y + 6;
    }

    private static ItemStack s(Item i) { return new ItemStack(i); }

    private static ItemStack s(Item i, int n) { return new ItemStack(i, n); }

    private static final ItemStack E = ItemStack.EMPTY;

    /** Камень для рецепта алтаря — подходит любой: показываем по очереди. */
    private static ItemStack stone() {
        Item[] all = {Items.COBBLESTONE, Items.COBBLED_DEEPSLATE, Items.BLACKSTONE};
        return new ItemStack(all[(int) (Util.getMeasuringTimeMs() / 1500 % all.length)]);
    }

    private void line(DrawContext ctx, float x0, float y0, float x1, float y1, int color) {
        int steps = (int) Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        for (int i = 0; i <= steps; i++) {
            float t = steps == 0 ? 0 : (float) i / steps;
            int px = Math.round(x0 + (x1 - x0) * t), py = Math.round(y0 + (y1 - y0) * t);
            ctx.fill(px, py, px + 1, py + 1, color);
        }
    }

    private void starDot(DrawContext ctx, int x, int y, int color, boolean big) {
        ctx.fill(x - 1, y, x + 2, y + 1, color);
        ctx.fill(x, y - 1, x + 1, y + 2, color);
        if (big) {
            ctx.fill(x - 2, y, x + 3, y + 1, (color & 0x00FFFFFF) | 0x88000000);
            ctx.fill(x, y - 2, x + 1, y + 3, (color & 0x00FFFFFF) | 0x88000000);
        }
    }

    private void drawConstellation(DrawContext ctx, int cx, int cy, float scale, Constellations.Constellation c, boolean lit) {
        int lineC = lit ? 0xCCE8B04A : 0x66AAB4D0, starC = lit ? 0xFFFFE9A0 : 0xFF9AA6C8;
        for (int[] l : c.lines()) {
            float[] a = c.points()[l[0]], b = c.points()[l[1]];
            line(ctx, cx + a[0] * scale, cy - a[1] * scale, cx + b[0] * scale, cy - b[1] * scale, lineC);
        }
        for (float[] p : c.points()) starDot(ctx, Math.round(cx + p[0] * scale), Math.round(cy - p[1] * scale), starC, lit);
    }

    private void nightBox(DrawContext ctx, int x, int y, int w, int h) {
        ctx.fillGradient(x, y, x + w, y + h, 0xFF0B1030, 0xFF26305E);
        long seed = 7;
        for (int i = 0; i < w * h / 160; i++) {
            seed = seed * 6364136223846793005L + 1442695040888963407L;
            int sx = x + (int) ((seed >>> 33) % w), sy = y + (int) ((seed >>> 17) % h);
            ctx.fill(sx, sy, sx + 1, sy + 1, 0x99FFFFFF);
        }
    }

    // ---------- страницы ----------

    private void progress(DrawContext ctx, int x, int y, int mx, int my) {
        y = heading(ctx, x, y, "sfj.progress");
        int lit = StarfallClient.constellations, found = StarfallClient.starsFound;
        String step = StarfallClient.step;
        int si = java.util.List.of("find", "shard", "altar", "light", "done").indexOf(step);
        boolean[] done = {found > 0 || si >= 1, si >= 2 || lit > 0, (si >= 3 && found > 0) || lit > 0, lit >= 7, lit >= 7};
        String[] keys = {"sfj.check.find", "sfj.check.shard", "sfj.check.altar", "sfj.check.light", "sfj.check.bridge"};
        for (int i = 0; i < keys.length; i++) {
            boolean d = done[i];
            ctx.fill(x, y, x + 9, y + 9, 0xFF8A7458);
            ctx.fill(x + 1, y + 1, x + 8, y + 8, PAPER);
            if (d) ctx.drawText(textRenderer, "✔", x + 1, y, 0xFF2E8B57, false);
            String t = i == 3 ? Lang.ui(keys[i], lit) : Lang.ui(keys[i]);
            ctx.drawText(textRenderer, t, x + 13, y + 1, d ? FADED : INK, false);
            y += 12;
        }
        // небольшая полоска неба с горящими созвездиями
        y += 2;
        nightBox(ctx, x, y, TW, 28);
        for (int i = 0; i < 7; i++) {
            var c = Constellations.ALL.get(i);
            drawConstellation(ctx, x + 11 + i * (TW - 22) / 6, y + 14, 7, c, i < lit);
        }
        y += 32;
        ctx.drawText(textRenderer, Lang.ui("sfj.stats", found, StarfallClient.wishes), x, y, FADED, false);
        y += 12;
        ctx.drawText(textRenderer, Lang.ui("sfj.nextstep"), x, y, TITLE, false);
        y += 11;
        para(ctx, x, y, Lang.ui("sf.progress.step." + step).replaceFirst("^[^:]*:\\s*", ""), INK, top + PAGE_H - 24);
    }

    private void find(DrawContext ctx, int x, int y, int mx, int my) {
        y = heading(ctx, x, y, "sfj.find.title");
        // иллюстрация: ночное небо, падающая звезда и воронка
        int h = 62;
        nightBox(ctx, x, y, TW, h);
        long t = Util.getMeasuringTimeMs();
        float k = (t % 2400) / 2400f;
        float sx = x + 18 + k * (TW - 70), sy = y + 6 + k * 34;
        for (int i = 0; i < 26; i++) {
            float tx = sx - i * 1.6f, ty = sy - i * 0.75f;
            int a = Math.max(0, 230 - i * 9);
            ctx.fill(Math.round(tx), Math.round(ty), Math.round(tx) + 2, Math.round(ty) + 1, (a << 24) | 0xFFD27A);
        }
        ctx.drawText(textRenderer, "✦", Math.round(sx) - 2, Math.round(sy) - 4, 0xFFFFF4C0, false);
        // земля и воронка
        int gy = y + h - 12;
        ctx.fill(x, gy, x + TW, y + h, 0xFF3C6B2A);
        ctx.fill(x, gy + 3, x + TW, y + h, 0xFF5A3E22);
        int cx = x + TW - 36;
        ctx.fill(cx - 14, gy, cx + 14, gy + 4, 0xFF2A2A2A);
        ctx.fill(cx - 9, gy + 4, cx + 9, gy + 7, 0xFF1E1E1E);
        ctx.fill(cx - 10, gy - 14, cx + 10, gy + 2, 0x33FFD27A);
        ctx.drawItem(s(ModContent.FALLEN_STAR.asItem()), cx - 8, gy - 14);
        if (mx >= cx - 8 && mx < cx + 8 && my >= gy - 14 && my < gy + 2) hover = s(ModContent.FALLEN_STAR.asItem());
        y += h + 6;
        y = para(ctx, x, y, Lang.ui("sfj.find"), INK, top + PAGE_H - 44);
        // пыль из звезды
        ctx.drawItem(s(ModContent.FALLEN_STAR.asItem()), x + TW / 2 - 40, y + 2);
        ctx.drawText(textRenderer, "➜", x + TW / 2 - 16, y + 6, GOLD, false);
        ItemStack dust = s(ModContent.STAR_DUST, 3);
        ctx.drawItem(dust, x + TW / 2 + 4, y + 2);
        ctx.drawItemInSlot(textRenderer, dust, x + TW / 2 + 4, y + 2);
        if (my >= y + 2 && my < y + 18 && mx >= x + TW / 2 + 4 && mx < x + TW / 2 + 20) hover = dust;
    }

    private void recipes1(DrawContext ctx, int x, int y, int mx, int my) {
        y = heading(ctx, x, y, "sfj.craft.title");
        ItemStack d = s(ModContent.STAR_DUST);
        y = recipe(ctx, x, y, "sfj.r.shard", "sfj.r.shard.note", new ItemStack[]{d, d, d, d}, 2, s(ModContent.STAR_SHARD), mx, my);
        y = recipe(ctx, x, y, "sfj.r.wish", "sfj.r.wish.note", new ItemStack[]{s(ModContent.STAR_SHARD), s(Items.GOLD_NUGGET)}, 2, s(ModContent.WISHING_STAR), mx, my);
    }

    private void recipes2(DrawContext ctx, int x, int y, int mx, int my) {
        y = heading(ctx, x, y, "sfj.craft2.title");
        ItemStack d = s(ModContent.STAR_DUST), c = stone();
        y = recipe(ctx, x, y, "sfj.r.altar", "sfj.r.altar.note",
                new ItemStack[]{d, d, d, c, s(Items.TORCH), c, c, c, c}, 3, s(ModContent.STAR_ALTAR.asItem()), mx, my);
        y = recipe(ctx, x, y, "sfj.r.journal", "sfj.r.journal.note", new ItemStack[]{s(Items.BOOK), d}, 2, s(ModContent.STAR_JOURNAL), mx, my);
    }

    private void ritual(DrawContext ctx, int x, int y, int mx, int my) {
        y = heading(ctx, x, y, "sfj.ritual.title");
        int h = 54;
        nightBox(ctx, x, y, TW, h);
        // луна
        ctx.fill(x + 14, y + 8, x + 24, y + 18, 0xFFF2F0DC);
        ctx.fill(x + 17, y + 8, x + 24, y + 15, 0xFFD8D4B8);
        int ax = x + TW / 2 - 8, ay = y + h - 22;
        ctx.fill(x, y + h - 6, x + TW, y + h, 0xFF3C6B2A);
        // луч в небо
        long t = Util.getMeasuringTimeMs();
        int a = 90 + (int) (60 * Math.sin(t / 300.0));
        ctx.fill(ax + 6, y + 2, ax + 10, ay, (a << 24) | 0xFFE08A);
        ctx.getMatrices().push();
        ctx.getMatrices().translate(ax - 4, ay - 8, 0);
        ctx.getMatrices().scale(1.5f, 1.5f, 1f);
        ctx.drawItem(s(ModContent.STAR_ALTAR.asItem()), 0, 0);
        ctx.getMatrices().pop();
        ctx.drawItem(s(ModContent.STAR_SHARD), ax + 26, ay - 6);
        if (mx >= ax - 4 && mx < ax + 20 && my >= ay - 8 && my < ay + 16) hover = s(ModContent.STAR_ALTAR.asItem());
        if (mx >= ax + 26 && mx < ax + 42 && my >= ay - 6 && my < ay + 10) hover = s(ModContent.STAR_SHARD);
        y += h + 6;
        para(ctx, x, y, Lang.ui("sfj.ritual"), INK, top + PAGE_H - 26);
    }

    private void map(DrawContext ctx, int x, int y, int mx, int my) {
        y = heading(ctx, x, y, "sfj.map.title");
        int h = 118;
        nightBox(ctx, x, y, TW, h);
        int lit = StarfallClient.constellations;
        // азимут → x, высота → y
        for (int i = 0; i < Constellations.ALL.size(); i++) {
            var c = Constellations.ALL.get(i);
            int cx = x + 14 + Math.round(c.az() / 360f * (TW - 28));
            int cy = y + h - 16 - Math.round((c.el() - 35) / 45f * (h - 40));
            drawConstellation(ctx, cx, cy, 11, c, i < lit);
            String n = Lang.ui("sf.const." + c.id() + ".name");
            float sc = 0.6f;
            ctx.getMatrices().push();
            ctx.getMatrices().translate(cx - textRenderer.getWidth(n) * sc / 2, cy + 13, 0);
            ctx.getMatrices().scale(sc, sc, 1);
            ctx.drawText(textRenderer, n, 0, 0, i < lit ? 0xFFFFE39A : 0xFF8A94B8, false);
            ctx.getMatrices().pop();
        }
        String[] dirs = {"N", "E", "S", "W", "N"};
        for (int i = 0; i < 5; i++) {
            int dx = x + 14 + i * (TW - 28) / 4;
            ctx.drawText(textRenderer, dirs[i], dx - 2, y + h - 9, 0xFF6A74A0, false);
        }
        y += h + 6;
        para(ctx, x, y, Lang.ui("sfj.map"), INK, top + PAGE_H - 26);
    }

    private void constellation(DrawContext ctx, int x, int y, int idx) {
        var c = Constellations.ALL.get(idx);
        boolean lit = idx < StarfallClient.constellations;
        String name = Lang.ui("sf.const." + c.id() + ".name");
        ctx.drawText(textRenderer, Text.literal(name).styled(s -> s.withBold(true)), x, y, TITLE, false);
        String st = Lang.ui(lit ? "sfj.const.lit" : "sfj.const.dark");
        ctx.drawText(textRenderer, st, x + TW - textRenderer.getWidth(st), y, lit ? GOLD : FADED, false);
        y += 14;
        int bh = PAGE_H >= 200 ? 76 : 62;
        nightBox(ctx, x, y, TW, bh);
        drawConstellation(ctx, x + TW / 2, y + bh / 2, bh * 0.39f, c, lit);
        y += bh + 6;
        if (lit) {
            y = para(ctx, x, y, Lang.ui("sf.const." + c.id() + ".lore"), INK, top + PAGE_H - 40);
        } else {
            y = para(ctx, x, y, Lang.ui("sfj.const.locked"), FADED, top + PAGE_H - 40);
        }
        y += 4;
        ctx.drawText(textRenderer, Lang.ui("sfj.const.reward"), x, y, TITLE, false);
        y += 10;
        para(ctx, x, y, Lang.ui("sf.const." + c.id() + ".reward"), FADED, top + PAGE_H - 22);
    }

    private void bridge(DrawContext ctx, int x, int y, int mx, int my) {
        y = heading(ctx, x, y, "sfj.bridge.title");
        boolean open = StarfallClient.constellations >= Constellations.ALL.size();
        int h = 64;
        nightBox(ctx, x, y, TW, h);
        ctx.fill(x, y + h - 6, x + TW, y + h, 0xFF3C6B2A);
        if (open) {
            // дуга моста
            float px = x + 20, py = y + h - 6;
            for (int i = 0; i <= 60; i++) {
                float t = i / 60f;
                float bx = x + 20 + t * (TW - 30), by = y + h - 6 - (float) Math.sin(t * Math.PI * 0.5) * (h - 14);
                line(ctx, px, py, bx, by, 0xFFFFE08A);
                line(ctx, px, py - 1, bx, by - 1, 0x88FFFFFF);
                px = bx; py = by;
            }
            ctx.drawItem(s(ModContent.STAR_ALTAR.asItem()), x + 12, y + h - 22);
        } else {
            ctx.drawText(textRenderer, "?", x + TW / 2 - 2, y + h / 2 - 4, 0xFF8A94B8, false);
        }
        y += h + 6;
        para(ctx, x, y, Lang.ui(open ? "sfj.bridge" : "sfj.bridge.locked"), open ? INK : FADED, top + PAGE_H - 26);
    }

    // ---------- вторая глава: врата, Астерия, задания, летопись ----------

    private void gateRecipe(DrawContext ctx, int x, int y, int mx, int my) {
        y = heading(ctx, x, y, "sfj.gate.title");
        ItemStack a = s(Items.AMETHYST_BLOCK), sh = s(ModContent.STAR_SHARD);
        y = recipe(ctx, x, y, "sfj.r.gate", "sfj.r.gate.note",
                new ItemStack[]{a, sh, a, sh, s(ModContent.WISHING_STAR), sh, a, sh, a}, 3, s(com.blockhaven.starfall.saga.SagaContent.STAR_GATE.asItem()), mx, my);
        boolean ok = StarfallClient.constellations >= Constellations.ALL.size();
        para(ctx, x, y, Lang.ui(ok ? "sfj.gate.ready" : "sfj.gate.locked"), ok ? INK : FADED, top + PAGE_H - 26);
    }

    private void asteria(DrawContext ctx, int x, int y, int mx, int my) {
        y = heading(ctx, x, y, "sfj.asteria.title");
        int h = 58;
        nightBox(ctx, x, y, TW, h);
        int st = StarfallClient.sagaStage;
        if (st >= 1) {
            // парящий остров со Шпилем и маяками
            int cx = x + TW / 2, iy = y + h - 20;
            for (int i = 0; i < 9; i++) ctx.fill(cx - 34 + i * 3, iy + i, cx + 34 - i * 3, iy + i + 1, 0xFFB8B08A - (i << 2));
            ctx.fill(cx - 3, iy - 30, cx + 3, iy, 0xFFC8A8E8);
            ctx.fill(cx - 1, iy - 36, cx + 1, iy - 30, 0xFFE8D8FF);
            boolean alive = st >= 5;
            ctx.fill(cx - 3, iy - 42, cx + 3, iy - 36, alive ? 0xFFFFE9A0 : 0xFF2A1A3A);
            if (alive) ctx.fill(cx - 1, y + 2, cx + 1, iy - 42, 0x88FF9AF0);
            int[] bx = {cx - 48, cx - 24, cx + 24, cx + 48};
            for (int i = 0; i < 4; i++) {
                boolean lit = i < StarfallClient.beacons;
                ctx.fill(bx[i] - 4, iy + 2, bx[i] + 4, iy + 5, 0xFFB8B08A);
                ctx.fill(bx[i] - 1, iy - 10, bx[i] + 1, iy + 2, 0xFFD8D0E8);
                ctx.fill(bx[i] - 2, iy - 13, bx[i] + 2, iy - 10, lit ? 0xFF9AF0FF : 0xFF3A3A4A);
                if (lit) ctx.fill(bx[i], y + 2, bx[i] + 1, iy - 13, 0x669AF0FF);
            }
        } else ctx.drawText(textRenderer, "?", x + TW / 2 - 2, y + h / 2 - 4, 0xFF8A94B8, false);
        y += h + 5;
        String body = Lang.ui("sfj.asteria." + Math.min(6, st), StarfallClient.beacons, StarfallClient.pages, com.blockhaven.starfall.saga.Saga.PAGES);
        para(ctx, x, y, body, st == 0 ? FADED : INK, top + PAGE_H - 26);
    }

    private void questLog(DrawContext ctx, int x, int y, int mx, int my) {
        y = heading(ctx, x, y, "sfj.quests.title");
        String t = Lang.ui("q.title." + com.blockhaven.starfall.saga.Quests.title(StarfallClient.fame));
        ctx.drawText(textRenderer, Text.literal("★ " + t).styled(st -> st.withBold(true)), x, y, GOLD, false);
        y += 11;
        ctx.drawText(textRenderer, Lang.ui("sfj.quests.fame", StarfallClient.fame, StarfallClient.questsDone, StarfallClient.questsTotal), x, y, FADED, false);
        y += 14;
        if (StarfallClient.quests.isEmpty()) {
            para(ctx, x, y, Lang.ui("sfj.quests.none"), FADED, top + PAGE_H - 26);
            return;
        }
        int maxY = top + PAGE_H - 22;
        for (String[] q : StarfallClient.quests) {
            if (y > maxY - 28 || q.length < 4) break;
            boolean ready = "1".equals(q[2]);
            ctx.drawText(textRenderer, (ready ? "✔ " : "◆ ") + q[0], x, y, ready ? 0xFF2E7D32 : TITLE, false);
            y += 10;
            ctx.getMatrices().push();
            ctx.getMatrices().translate(x + 8, y, 0);
            ctx.getMatrices().scale(0.8f, 0.8f, 1f);
            ctx.drawText(textRenderer, q[1], 0, 0, INK, false);
            // у кого сдавать и куда идти — отдельной строкой, чтобы не забыть
            // у кого сдавать и куда идти; не влезает в ширину страницы — направление на следующую строку
            String who = "→ " + q[3], dir = "";
            int cut = who.indexOf(" (");
            if (cut > 0 && textRenderer.getWidth(who) * 0.8f > TW - 10) { dir = "   " + who.substring(cut + 1); who = who.substring(0, cut); }
            int col = ready ? 0xFF2E7D32 : FADED;
            ctx.drawText(textRenderer, who, 0, 10, col, false);
            if (!dir.isEmpty()) ctx.drawText(textRenderer, dir, 0, 20, col, false);
            ctx.getMatrices().pop();
            y += dir.isEmpty() ? 19 : 27;
        }
    }

    private void chronicle(DrawContext ctx, int x, int y, int i) {
        boolean open = StarfallClient.pages >= i;
        if (!open) {
            y = heading(ctx, x, y, "sfj.chron.locked.title");
            para(ctx, x, y, Lang.ui("sfj.chron.locked", i), FADED, top + PAGE_H - 26);
            return;
        }
        textPage(ctx, x, y, "chron." + i + ".title", "chron." + i);
    }
}
