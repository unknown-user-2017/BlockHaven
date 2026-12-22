package com.blockhaven.heartbound.client;

import com.blockhaven.heartbound.CompanionEntity;
import com.blockhaven.heartbound.Lang;
import com.blockhaven.heartbound.Net;
import com.blockhaven.heartbound.Persona;
import com.blockhaven.heartbound.Tasks;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.entity.Entity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Окно взаимодействий (клавиша R / К): нежности, помощь, просьбы, разговор, воспоминания. */
public class InteractionScreen extends Screen {
    private static int tenderPage = 0;
    /** Вкладка «Помощь»: 0 — дела, 1 — постройки, 2 — найти. */
    private static int helpPage = 0;
    private static final String[] TABS = {"tender", "help", "fetch", "talk", "about"};
    private static int lastTab = 0;

    private CompanionEntity companion;
    private int tab = lastTab;
    private int px, py, pw = 410, ph = 214;
    private TextFieldWidget input;
    private float time;
    private int aboutScroll;

    public InteractionScreen(CompanionEntity companion) {
        super(Text.literal(Lang.ui("ui.title")));
        this.companion = companion;
    }

    /** Мои спутники рядом (ближайший — первый). */
    public static List<CompanionEntity> nearby(MinecraftClient client, double radius) {
        List<CompanionEntity> out = new ArrayList<>();
        if (client.world == null || client.player == null) return out;
        for (Entity e : client.world.getEntities()) {
            if (e instanceof CompanionEntity c && client.player.getUuid().equals(c.getOwnerUuid())
                    && c.squaredDistanceTo(client.player) < radius * radius) out.add(c);
        }
        out.sort(Comparator.comparingDouble(c -> c.squaredDistanceTo(client.player)));
        return out;
    }

    @Override
    protected void init() {
        pw = Math.min(410, width - 8);
        ph = Math.min(214, height - 8);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        if (companion == null) { initEmpty(); return; }

        int rx = px + 104, rw = pw - 112;
        // вкладки
        int tw = (rw - 4 * 2) / 5;
        for (int i = 0; i < TABS.length; i++) {
            int idx = i;
            ButtonWidget b = addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui("ui.tab." + TABS[i])), btn -> {
                tab = idx;
                lastTab = idx;
                clearAndInit();
            }).dimensions(rx + i * (tw + 2), py + 8, tw, 18).build());
            b.active = i != tab;
        }
        // сменить спутника
        List<CompanionEntity> near = nearby(client, 32);
        if (near.size() > 1) {
            addDrawableChild(ButtonWidget.builder(Text.literal("⇄"), b -> {
                int i = near.indexOf(companion);
                companion = near.get((i + 1) % near.size());
                clearAndInit();
            }).dimensions(px + 80, py + 6, 18, 18).tooltip(Tooltip.of(Text.literal(Lang.ui("ui.switch")))).build());
        }

        int cy = py + 34;
        int bw = (rw - 4) / 2;
        switch (TABS[tab]) {
            case "tender" -> {
                String[] acts = tenderPage == 0
                        ? new String[]{"hug", "cheek_kiss", "kiss", "hold", "hug_behind", "pat", "slow_dance", "sit_together", "stargaze", "gift"}
                        : tenderPage == 1
                        ? new String[]{"wave", "handshake", "high_five", "dance", "twirl", "boop", "tickle", "slap", "laugh"}
                        : new String[]{"head_rest", "forehead_kiss", "waist_hug"};
                int pw = (rw - 8) / 3;
                for (int pg = 0; pg < 3; pg++) {
                    int page = pg;
                    ButtonWidget pb = addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui(pg == 0 ? "ui.tender.romance" : pg == 1 ? "ui.tender.fun" : "ui.tender.cozy")),
                            b -> { tenderPage = page; clearAndInit(); }).dimensions(rx + pg * (pw + 4), py + ph - 26, pw, 20).build());
                    pb.active = tenderPage != pg;
                }
                if (tenderPage == 2) {
                    var cfg = com.blockhaven.heartbound.HeartboundConfig.get();
                    int ty = cy + 2 * 24 + 8;
                    addDrawableChild(net.minecraft.client.gui.widget.CyclingButtonWidget.onOffBuilder(cfg.sleepTogether)
                            .tooltip(v -> Tooltip.of(Text.literal(Lang.ui("ui.cozy.sleep.tip"))))
                            .build(rx, ty, rw, 20, Text.literal(Lang.ui("ui.cozy.sleep")), (b, v) -> { cfg.sleepTogether = v; com.blockhaven.heartbound.HeartboundConfig.save(); }));
                    addDrawableChild(net.minecraft.client.gui.widget.CyclingButtonWidget.onOffBuilder(cfg.autoRomance)
                            .tooltip(v -> Tooltip.of(Text.literal(Lang.ui("ui.cozy.auto.tip"))))
                            .build(rx, ty + 24, rw, 20, Text.literal(Lang.ui("ui.cozy.auto")), (b, v) -> { cfg.autoRomance = v; com.blockhaven.heartbound.HeartboundConfig.save(); }));
                    addDrawableChild(net.minecraft.client.gui.widget.CyclingButtonWidget.<String>builder(v -> Text.literal(Lang.ui("ui.director." + v)))
                            .values("off", "rare", "normal", "often").initially(cfg.director)
                            .tooltip(v -> Tooltip.of(Text.literal(Lang.ui("ui.director.tip"))))
                            .build(rx, ty + 48, rw, 20, Text.literal(Lang.ui("ui.director")), (b, v) -> { cfg.director = v; com.blockhaven.heartbound.HeartboundConfig.save(); }));
                }
                for (int i = 0; i < acts.length; i++) {
                    String a = acts[i];
                    int need = CompanionEntity.ACT_MIN.getOrDefault(a, 0);
                    boolean locked = companion.getAffection() < need;
                    if (a.equals("gift")) need = 0;
                    String key = a.equals("hold") && companion.getAnim() == com.blockhaven.heartbound.Anim.HOLD ? "ui.act.release" : "ui.act." + a;
                    Text label = locked ? Text.literal(Lang.ui(key) + " ♥" + need).formatted(Formatting.GRAY) : Text.literal(Lang.ui(key));
                    ButtonWidget b = ButtonWidget.builder(label, btn -> act(a, ""))
                            .dimensions(rx + (i % 2) * (bw + 4), cy + (i / 2) * 24, bw, 20).build();
                    b.setTooltip(Tooltip.of(Text.literal(locked ? Lang.ui("ui.locked", need, companion.getAffection()) : Lang.ui("ui.tip." + a))));
                    addDrawableChild(b);
                }
            }
            case "help" -> {
                if (helpPage == 1 || helpPage == 2) {
                    List<String> items = new ArrayList<>();
                    if (helpPage == 1) items.addAll(com.blockhaven.heartbound.Builds.KINDS);
                    else { items.add("village"); items.add("guide"); items.addAll(com.blockhaven.heartbound.Locator.ORES); }
                    for (int i = 0; i < items.size(); i++) {
                        String it = items.get(i);
                        ButtonWidget b;
                        if (helpPage == 1) {
                            int need = com.blockhaven.heartbound.Builds.min(it);
                            boolean locked = companion.getAffection() < need;
                            Text label = Text.literal(Lang.ui("ui.build." + it) + (locked ? " ♥" + need : ""));
                            if (locked) label = label.copy().formatted(Formatting.GRAY);
                            b = ButtonWidget.builder(label, btn -> act("build", it)).build();
                            b.setTooltip(Tooltip.of(Text.literal(Lang.ui("ui.build." + it + ".tip"))));
                            b.active = companion.getTaskKind().isEmpty();
                        } else {
                            b = ButtonWidget.builder(Text.literal(Lang.ui("ui.find." + it)),
                                    btn -> act(it.equals("guide") ? "guide" : "find", it)).build();
                            b.setTooltip(Tooltip.of(Text.literal(Lang.ui(it.equals("guide") ? "ui.find.guide.tip" : "ui.find.tip"))));
                        }
                        b.setDimensionsAndPosition(bw, 20, rx + (i % 2) * (bw + 4), cy + (i / 2) * 24);
                        addDrawableChild(b);
                    }
                    addDrawableChild(ButtonWidget.builder(Text.literal("◂ " + Lang.ui("ui.back")), b -> { helpPage = 0; clearAndInit(); })
                            .dimensions(rx, py + ph - 26, 72, 20).build());
                    break;
                }
                String[] tasks = {"tunnel", "stairs", "chop", "torches"};
                for (int i = 0; i < tasks.length; i++) {
                    String t = tasks[i];
                    ButtonWidget b = ButtonWidget.builder(Text.literal(Lang.ui("ui.task." + t + ".btn")), btn -> act("task", t))
                            .dimensions(rx + (i % 2) * (bw + 4), cy + (i / 2) * 24, bw, 20).build();
                    b.setTooltip(Tooltip.of(Text.literal(Lang.ui("ui.task." + t + ".tip"))));
                    b.active = companion.getTaskKind().isEmpty();
                    addDrawableChild(b);
                }
                addDrawableChild(ButtonWidget.builder(Text.literal("⌂ " + Lang.ui("ui.build.open") + " ▸"), b -> { helpPage = 1; clearAndInit(); })
                        .dimensions(rx, cy + 48, bw, 20).tooltip(Tooltip.of(Text.literal(Lang.ui("ui.build.open.tip")))).build());
                addDrawableChild(ButtonWidget.builder(Text.literal("⌖ " + Lang.ui("ui.find.open") + " ▸"), b -> { helpPage = 2; clearAndInit(); })
                        .dimensions(rx + bw + 4, cy + 48, bw, 20).tooltip(Tooltip.of(Text.literal(Lang.ui("ui.find.open.tip")))).build());
                boolean sitting = companion.isInSittingPose();
                addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui(sitting ? "ui.follow" : "ui.sit")), b -> act(sitting ? "follow" : "sit", ""))
                        .dimensions(rx, cy + 72, bw, 20).build());
                ButtonWidget stop = addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui("ui.stop")).formatted(Formatting.RED), b -> act("stop", ""))
                        .dimensions(rx + bw + 4, cy + 72, bw, 20).build());
                stop.active = !companion.getTaskKind().isEmpty();
                // задание
                String[] q = companion.getQuestInfo().split("\\|");
                if (q.length >= 2) {
                    String op = q[1].equals("active") ? "give" : q[1].equals("offered") ? "accept" : "ask";
                    addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui("ui.quest." + op)), b -> act("quest", op))
                            .dimensions(rx + rw - 76, cy + 100, 76, 20).build());
                }
            }
            case "fetch" -> {
                for (int i = 0; i < Tasks.FETCH.size(); i++) {
                    String f = Tasks.FETCH.get(i);
                    int need = Tasks.fetchMin(f);
                    boolean locked = companion.getAffection() < need;
                    Text label = Text.literal(Lang.ui("ui.fetch." + f) + (locked ? " ♥" + need : ""));
                    if (locked) label = label.copy().formatted(Formatting.GRAY);
                    ButtonWidget b = ButtonWidget.builder(label, btn -> act("fetch", f))
                            .dimensions(rx + (i % 2) * (bw + 4), cy + (i / 2) * 24, bw, 20).build();
                    b.active = companion.getTaskKind().isEmpty();
                    addDrawableChild(b);
                }
            }
            case "talk" -> {
                input = new TextFieldWidget(textRenderer, rx, py + ph - 28, rw - 44, 20, Text.literal(Lang.ui("ui.talk.hint")));
                input.setMaxLength(240);
                input.setPlaceholder(Text.literal(Lang.ui("ui.talk.hint")).formatted(Formatting.DARK_GRAY));
                addDrawableChild(input);
                addDrawableChild(ButtonWidget.builder(Text.literal("➤"), b -> sendTalk()).dimensions(rx + rw - 40, py + ph - 28, 40, 20).build());
                setInitialFocus(input);
            }
            default -> { }
        }
        if (TABS[tab].equals("about")) {
            addDrawableChild(ButtonWidget.builder(Text.literal("✦ " + Lang.ui("ui.lore.tell")), b -> act("lore", ""))
                    .dimensions(rx, py + ph - 26, 120, 20).tooltip(Tooltip.of(Text.literal(Lang.ui("ui.lore.tell.tip")))).build());
        }
        if (!TABS[tab].equals("talk")) {
            addDrawableChild(ButtonWidget.builder(Text.literal("⚙"), b -> client.setScreen(new HubScreen(this)))
                    .dimensions(px + pw - 72, py + ph - 26, 20, 20).tooltip(Tooltip.of(Text.literal(Lang.ui("ui.settings")))).build());
            addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui("ui.close")), b -> close())
                    .dimensions(px + pw - 48, py + ph - 26, 42, 20).build());
        }
    }

    private void initEmpty() {
        int cx = width / 2;
        int y = py + 70;
        for (Persona p : Persona.values()) {
            addDrawableChild(ButtonWidget.builder(Text.literal("✦ " + Lang.ui("ui.call", p.name(Lang.client()))).formatted(p.color),
                    b -> { send(-1, "summon", p.id); client.setScreen(null); }).dimensions(cx - 100, y, 200, 20).build());
            y += 24;
        }
        addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui("ui.choose.open")), b -> client.setScreen(new SelectionScreen(this, true)))
                .dimensions(cx - 100, y, 200, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui("ui.settings")), b -> client.setScreen(new HubScreen(this)))
                .dimensions(cx - 100, y + 24, 98, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui("ui.close")), b -> close())
                .dimensions(cx + 2, y + 24, 98, 20).build());
    }

    private void send(int id, String action, String arg) {
        if (ClientPlayNetworking.canSend(Net.ActionPayload.ID)) ClientPlayNetworking.send(new Net.ActionPayload(id, action, arg));
    }

    private void act(String action, String arg) {
        send(companion.getId(), action, arg);
        client.setScreen(null); // закрываем, чтобы увидеть анимацию
    }

    /** Для автоматических скриншотов. */
    public void typeForTest(String text) {
        if (input != null) {
            input.setText(text);
            sendTalk();
        }
    }

    private void sendTalk() {
        if (input == null) return;
        String text = input.getText().trim();
        if (text.isEmpty()) return;
        companion.clientLog.add(new CompanionEntity.ChatLine(true, text));
        send(companion.getId(), "talk", text);
        input.setText("");
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (input != null && input.isFocused() && (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)) {
            sendTalk();
            return true;
        }
        if (input == null || !input.isFocused()) {
            if (HeartboundClient.interactKey != null && HeartboundClient.interactKey.matchesKey(keyCode, scanCode)) {
                close();
                return true;
            }
            if (keyCode >= GLFW.GLFW_KEY_1 && keyCode <= GLFW.GLFW_KEY_5 && companion != null) {
                tab = keyCode - GLFW.GLFW_KEY_1;
                lastTab = tab;
                clearAndInit();
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double h, double v) {
        if (companion != null && TABS[tab].equals("about")) {
            aboutScroll = Math.max(0, aboutScroll - (int) (v * 10));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, h, v);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void tick() {
        time++;
        if (companion != null && (companion.isRemoved() || !companion.isAlive())) {
            companion = null;
            clearAndInit();
        }
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fillGradient(0, 0, width, height, 0x40100820, 0x80100820);
        int accent = companion == null ? 0xC9A0FF : companion.getPersona().rgb;
        Ui.panel(ctx, px, py, pw, ph, accent);
        Ui.stars(ctx, textRenderer, px + 4, py + 4, pw - 8, ph - 8, time + delta, 3);
        if (companion != null) Ui.box(ctx, px + 6, py + 6, 92, 118, 0x40000000, 0x60000000 | companion.getPersona().rgb);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        if (companion == null) {
            Ui.centered(ctx, textRenderer, Text.literal("✦ " + Lang.ui("ui.none.title") + " ✦").formatted(Formatting.BOLD), width / 2, py + 22, Ui.GOLD);
            Ui.wrapped(ctx, textRenderer, Lang.ui("ui.none.text"), width / 2 - 140, py + 40, 280, 0xFFD9CCE6, 3);
            return;
        }
        Persona p = companion.getPersona();
        String lang = Lang.client();

        // Портрет (крутится вслед за мышкой)
        CompanionRenderer.inGui = true;
        try {
            InventoryScreen.drawEntity(ctx, px + 7, py + 7, px + 97, py + 123, 46, 0.0625f, mouseX, mouseY, companion);
        } finally {
            CompanionRenderer.inGui = false;
        }
        int a = companion.getAffection();
        ctx.drawTextWithShadow(textRenderer, Text.literal(p.name(lang)).formatted(p.color, Formatting.BOLD), px + 8, py + 128, 0xFFFFFF);
        Ui.hearts(ctx, textRenderer, px + 8, py + 140, a);
        ctx.drawTextWithShadow(textRenderer, Text.literal(CompanionEntity.levelName(lang, a)), px + 8, py + 152, 0xFFE9C46A);
        ctx.drawTextWithShadow(textRenderer, Text.literal("♥ " + a + "/100"), px + 8, py + 163, 0xFFB9A8C9);
        ctx.drawTextWithShadow(textRenderer, Text.literal("✦ " + Lang.ui("ui.memories") + " " + companion.getMemoriesUnlocked() + "/5"), px + 8, py + 174, 0xFFB9A8C9);
        String task = companion.getTaskKind();
        String status = !task.isEmpty() ? Lang.ui("ui.task." + task) : companion.isInSittingPose() ? Lang.ui("ui.status.waiting") : Lang.ui("ui.status.following");
        Ui.wrapped(ctx, textRenderer, status, px + 8, py + 186, 92, task.isEmpty() ? 0xFF8F7FA0 : 0xFFFFE08A, 2);

        int rx = px + 104, rw = pw - 112;
        int cy = py + 34;
        switch (TABS[tab]) {
            case "tender" -> { }
            case "help" -> {
                if (helpPage == 0) renderQuest(ctx, rx, cy + 100, rw - 80);
            }
            case "fetch" -> Ui.wrapped(ctx, textRenderer, Lang.ui("ui.fetch.note"), rx, cy + 100, rw, 0xFF8F7FA0, 3);
            case "talk" -> renderTalk(ctx, rx, cy, rw);
            case "about" -> renderAbout(ctx, rx, cy, rw, lang);
            default -> { }
        }
    }

    private void renderQuest(DrawContext ctx, int x, int y, int w) {
        String[] q = companion.getQuestInfo().split("\\|");
        if (q.length < 2) {
            Ui.wrapped(ctx, textRenderer, Lang.ui("ui.help.note"), x, y, w + 80, 0xFF8F7FA0, 3);
            return;
        }
        String state = q[1].isEmpty() ? Lang.ui("ui.quest.next") : Lang.ui("ui.quest." + q[1]);
        ctx.drawTextWithShadow(textRenderer, Text.literal("★ " + state).formatted(Formatting.GOLD), x, y, 0xFFFFFF);
        Ui.wrapped(ctx, textRenderer, Lang.ui("quest." + q[0] + ".short"), x, y + 11, w, 0xFFE8DDF2, 3);
    }

    private void renderTalk(DrawContext ctx, int x, int y, int w) {
        int bottom = py + ph - 34;
        Ui.box(ctx, x, y, w, bottom - y, 0x50000000, 0x40FFFFFF);
        List<net.minecraft.text.OrderedText> lines = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        String name = companion.getPersona().name(Lang.client());
        for (CompanionEntity.ChatLine l : companion.clientLog) {
            String prefix = l.me() ? Lang.ui("ui.talk.you") + ": " : name + ": ";
            for (var ol : textRenderer.wrapLines(Text.literal(prefix + l.text()), w - 8)) {
                lines.add(ol);
                colors.add(l.me() ? 0xFFB9E0FF : 0xFFFFFFFF);
            }
        }
        if ("…".equals(companion.getSpeech())) {
            lines.add(Text.literal(Lang.ui("ui.talk.thinking", name) + ".".repeat(1 + ((int) time / 6) % 3)).asOrderedText());
            colors.add(0xFF000000 | companion.getPersona().rgb);
        }
        if (lines.isEmpty()) {
            Ui.wrapped(ctx, textRenderer, Lang.ui("ui.talk.empty"), x + 4, y + 4, w - 8, 0xFF8F7FA0, 6);
            return;
        }
        int max = (bottom - y - 6) / 10;
        int start = Math.max(0, lines.size() - max);
        int ly = y + 4;
        for (int i = start; i < lines.size(); i++) {
            ctx.drawTextWithShadow(textRenderer, lines.get(i), x + 4, ly, colors.get(i));
            ly += 10;
        }
    }

    private void renderAbout(DrawContext ctx, int x, int y, int w, String lang) {
        int bottom = py + ph - 32;
        ctx.enableScissor(x, y, x + w, bottom);
        int ly = y - aboutScroll;
        Persona p = companion.getPersona();
        ctx.drawTextWithShadow(textRenderer, Text.literal("✦ " + Lang.ui("ui.memories")).formatted(Formatting.GOLD), x, ly, 0xFFFFFF);
        ly += 12;
        List<String> mem = Lang.uiList(p.key("memories"));
        int unlocked = companion.getMemoriesUnlocked();
        for (int i = 0; i < 5; i++) {
            if (i < unlocked) ly += Ui.wrapped(ctx, textRenderer, (i + 1) + ". " + mem.get(i), x, ly, w - 4, 0xFFE8DDF2, 6) + 3;
            else {
                ctx.drawTextWithShadow(textRenderer, Text.literal((i + 1) + ". ??? " + Lang.ui("ui.memory.locked", com.blockhaven.heartbound.Persona.MEMORY_THRESHOLDS[i])), x, ly, 0xFF6F607F);
                ly += 13;
            }
        }
        ly += 4;
        ctx.drawTextWithShadow(textRenderer, Text.literal("♥ " + Lang.ui("ui.gifts")).formatted(Formatting.LIGHT_PURPLE), x, ly, 0xFFFFFF);
        ly += 12;
        ly += Ui.wrapped(ctx, textRenderer, Lang.ui("ui.loves") + " " + Lang.ui(p.key("lovedhint")), x, ly, w - 4, 0xFFFFB3DE, 4) + 2;
        ly += Ui.wrapped(ctx, textRenderer, Lang.ui("ui.likes") + " " + Lang.ui(p.key("likedhint")), x, ly, w - 4, 0xFFB3ECFF, 4) + 2;
        Ui.wrapped(ctx, textRenderer, Lang.ui("ui.perks"), x, ly, w - 4, 0xFF9CFFA0, 6);
        ctx.disableScissor();
    }
}
