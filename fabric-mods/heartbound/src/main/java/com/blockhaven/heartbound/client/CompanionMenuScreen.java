package com.blockhaven.heartbound.client;

import com.blockhaven.heartbound.CompanionEntity;
import com.blockhaven.heartbound.Persona;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.entity.Entity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/** Игровое меню спутников (клавиша J или кнопка в меню паузы). */
public class CompanionMenuScreen extends Screen {
    private final Screen parent;

    public CompanionMenuScreen(Screen parent) {
        super(Text.literal("♥ Звёздные спутники"));
        this.parent = parent;
    }

    private CompanionEntity find(Persona p) {
        if (client == null || client.world == null || client.player == null) return null;
        CompanionEntity best = null;
        for (Entity e : client.world.getEntities()) {
            if (e instanceof CompanionEntity c && c.getPersona() == p && client.player.getUuid().equals(c.getOwnerUuid())) {
                if (best == null || c.squaredDistanceTo(client.player) < best.squaredDistanceTo(client.player)) best = c;
            }
        }
        return best;
    }

    private int rowY(int i) {
        return 34 + i * 62;
    }

    @Override
    protected void init() {
        int left = width / 2 - 155;
        Persona[] ps = Persona.values();
        for (int i = 0; i < ps.length; i++) {
            Persona p = ps[i];
            CompanionEntity c = find(p);
            int y = rowY(i) + 22;
            addDrawableChild(ButtonWidget.builder(Text.literal(c == null ? "Позвать" : "Подозвать"), b -> run("companion summon " + p.id))
                    .dimensions(left, y, 74, 20).build());
            boolean sitting = c != null && c.isInSittingPose();
            ButtonWidget sit = addDrawableChild(ButtonWidget.builder(Text.literal(sitting ? "Идём!" : "Жди тут"),
                    b -> run("companion " + (sitting ? "follow " : "stay ") + p.id)).dimensions(left + 79, y, 74, 20).build());
            ButtonWidget story = addDrawableChild(ButtonWidget.builder(Text.literal("Воспомин."), b -> run("companion story " + p.id))
                    .dimensions(left + 158, y, 74, 20).build());
            ButtonWidget gifts = addDrawableChild(ButtonWidget.builder(Text.literal("Что любит"), b -> run("companion gifts " + p.id))
                    .dimensions(left + 237, y, 74, 20).build());
            sit.active = story.active = gifts.active = c != null;
        }
        int by = height - 26;
        addDrawableChild(ButtonWidget.builder(Text.literal("Настройки Ollama…"), b -> client.setScreen(new OllamaSettingsScreen(this)))
                .dimensions(width / 2 - 155, by, 150, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Закрыть"), b -> close())
                .dimensions(width / 2 + 5, by, 150, 20).build());
    }

    private void run(String command) {
        client.setScreen(null);
        if (client.player != null) client.player.networkHandler.sendChatCommand(command);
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
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int left = width / 2 - 155;
        ctx.drawCenteredTextWithShadow(textRenderer, title, width / 2, 10, 0xFF9AD5);
        Persona[] ps = Persona.values();
        for (int i = 0; i < ps.length; i++) {
            Persona p = ps[i];
            CompanionEntity c = find(p);
            int y = rowY(i);
            ctx.fill(left - 4, y - 4, left + 315, y + 46, 0x40000000);
            ctx.drawTextWithShadow(textRenderer, Text.literal(p.displayName).formatted(p.color, Formatting.BOLD), left, y, 0xFFFFFF);
            Text info;
            if (c == null) {
                info = Text.literal("не рядом — нажми «Позвать»").formatted(Formatting.GRAY);
            } else {
                int a = c.getAffection();
                int dist = (int) Math.sqrt(c.squaredDistanceTo(client.player));
                info = Text.literal(CompanionEntity.heartsBar(a) + " §f" + a + "/100 §7· " + CompanionEntity.levelName(a)
                        + " · " + dist + " бл." + (c.isInSittingPose() ? " · ждёт" : ""));
            }
            ctx.drawTextWithShadow(textRenderer, info, left + 40, y, 0xFFFFFF);
            ctx.drawTextWithShadow(textRenderer, Text.literal("Говори в чате: «@" + p.displayName + " привет!» · ПКМ предметом — подарок").formatted(Formatting.DARK_GRAY), left, y + 11, 0xFFFFFF);
        }
    }
}
