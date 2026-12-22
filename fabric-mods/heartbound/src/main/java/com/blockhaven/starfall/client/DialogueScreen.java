package com.blockhaven.starfall.client;

import com.blockhaven.starfall.saga.Dialogue;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.text.OrderedText;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Окно разговора в духе RPG: портрет жителя, имя, реплика печатается по буквам, варианты ответа кнопками
 * (или цифрами 1–9). Esc — попрощаться.
 */
public class DialogueScreen extends Screen {
    private Dialogue.Show data;
    private final List<String> optionIds = new ArrayList<>();
    private final List<String> optionLabels = new ArrayList<>();
    private float shown;
    private long opened;

    public DialogueScreen(Dialogue.Show data) {
        super(Text.literal(data.title()));
        this.data = data;
        parse();
    }

    public static void receive(MinecraftClient mc, Dialogue.Show p) {
        if (p.text().isEmpty()) {
            if (mc.currentScreen instanceof DialogueScreen) mc.setScreen(null);
            return;
        }
        if (mc.currentScreen instanceof DialogueScreen d) d.update(p);
        else if (mc.currentScreen == null || mc.currentScreen instanceof net.minecraft.client.gui.screen.ChatScreen) mc.setScreen(new DialogueScreen(p));
    }

    private void parse() {
        optionIds.clear();
        optionLabels.clear();
        for (String line : data.options().split("\n")) {
            int t = line.indexOf('\t');
            if (t <= 0) continue;
            optionIds.add(line.substring(0, t));
            optionLabels.add(line.substring(t + 1));
        }
    }

    private void update(Dialogue.Show p) {
        data = p;
        parse();
        shown = 0;
        clearAndInit();
    }

    private int panelTop() { return height - 150; }

    private int pw() { return Math.min(width - 16, 540); }

    @Override
    protected void init() {
        opened = System.currentTimeMillis();
        int pw = pw(), px = width / 2 - pw / 2;
        int bx = px + pw - 170;
        int n = optionIds.size();
        int bh = 20, gap = 3;
        int startY = panelTop() + 8 + Math.max(0, (124 - n * (bh + gap)) / 2);
        for (int i = 0; i < n; i++) {
            String id = optionIds.get(i);
            String label = (i + 1) + ". " + optionLabels.get(i);
            addDrawableChild(ButtonWidget.builder(Text.literal(label), b -> choose(id))
                    .dimensions(bx, startY + i * (bh + gap), 166, bh).build());
        }
    }

    private void choose(String id) {
        if (shown < data.text().length() && System.currentTimeMillis() - opened > 150) {
            shown = data.text().length(); // первый клик — допечатать
        }
        ClientPlayNetworking.send(new Dialogue.Choose(data.entity(), id));
        if (id.equals("bye") || id.equals("trade")) close();
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            ClientPlayNetworking.send(new Dialogue.Choose(data.entity(), "bye"));
            close();
            return true;
        }
        if (key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_9) {
            int i = key - GLFW.GLFW_KEY_1;
            if (i < optionIds.size()) { choose(optionIds.get(i)); return true; }
        }
        if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER) {
            shown = data.text().length();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean shouldPause() { return false; }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // без размытия: видно мир и собеседника
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        int pw = pw(), px = width / 2 - pw / 2, top = panelTop(), ph = 140;
        int rgb = data.color() & 0xFFFFFF;
        // затемнение снизу и панель
        ctx.fillGradient(0, top - 40, width, height, 0x00000000, 0xC0000010);
        ctx.fill(px, top, px + pw, top + ph, 0xE0101426);
        ctx.fill(px, top, px + pw, top + 1, 0xFF000000 | rgb);
        ctx.fill(px, top + ph - 1, px + pw, top + ph, 0x80000000 | rgb);
        ctx.fill(px, top, px + 1, top + ph, 0x60FFFFFF);
        ctx.fill(px + pw - 1, top, px + pw, top + ph, 0x60FFFFFF);
        // портрет
        Entity e = client.world == null ? null : client.world.getEntityById(data.entity());
        ctx.fill(px + 6, top + 8, px + 70, top + ph - 8, 0x60000000 | rgb);
        if (e instanceof LivingEntity le) {
            StarFolkRenderer.portrait = true;
            try {
                InventoryScreen.drawEntity(ctx, px + 6, top + 8, px + 70, top + ph - 8, 52, 0.0625f, mouseX, mouseY, le);
            } finally {
                StarFolkRenderer.portrait = false;
            }
        }
        // имя
        ctx.drawTextWithShadow(textRenderer, Text.literal("✦ " + data.title()), px + 78, top + 8, 0xFF000000 | rgb);
        // текст по буквам
        shown = Math.min(data.text().length(), shown + delta * 1.6f);
        String txt = data.text().substring(0, (int) shown);
        int tw = pw - 78 - 176;
        List<OrderedText> lines = textRenderer.wrapLines(StringVisitable.plain(txt), tw);
        int y = top + 22;
        for (OrderedText l : lines) {
            if (y > top + ph - 12) break;
            ctx.drawTextWithShadow(textRenderer, l, px + 78, y, 0xFFEFEFFF);
            y += 10;
        }
        if (shown >= data.text().length()) {
            float blink = MathHelper.sin((System.currentTimeMillis() % 1000) / 1000f * MathHelper.TAU) * 0.5f + 0.5f;
            ctx.drawText(textRenderer, "▼", px + 78 + tw - 8, top + ph - 14, ((int) (blink * 200 + 55) << 24) | rgb, false);
        }
        super.render(ctx, mouseX, mouseY, delta);
    }
}
