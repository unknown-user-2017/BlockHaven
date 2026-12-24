package com.blockhaven.heartbound.client;

import com.blockhaven.heartbound.HeartboundConfig;
import com.blockhaven.heartbound.Lang;
import com.blockhaven.heartbound.Persona;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.MessageScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerWarningScreen;
import net.minecraft.client.gui.screen.option.AccessibilityOptionsScreen;
import net.minecraft.client.gui.screen.option.CreditsAndAttributionScreen;
import net.minecraft.client.gui.screen.option.LanguageOptionsScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.realms.gui.screen.RealmsMainScreen;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.world.level.storage.LevelSummary;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Главный экран Heartbound: ночное небо со звёздами, созвездиями, луной и звездопадом,
 * силуэт звёздной деревни на холмах, Лира и Кай по бокам (наведи — скажут что-нибудь),
 * звёздные кнопки и «Продолжить» — сразу в последний мир.
 * Наследует TitleScreen, чтобы другие моды и сама игра считали его главным экраном.
 */
public class StarTitleScreen extends TitleScreen {
    private static boolean introShown;
    private static LevelSummary lastWorld;
    /** Для скриншотов в тестах: «виртуальная мышь» (−1 — настоящая). */
    public static int previewMx = -1, previewMy = -1;

    private final long openedAt = Util.getMeasuringTimeMs();
    private final boolean intro;
    private final String splash;
    private final List<StarButton> mine = new ArrayList<>();
    private int titleY, titleScale, copyX, copyY, copyW;
    // спутники
    private final Doll lira = new Doll(Persona.LIRA), kai = new Doll(Persona.KAI);
    private final List<float[]> hearts = new ArrayList<>();
    private long lastFrame = Util.getMeasuringTimeMs();

    private static final int SPLASHES = 12, LINES = 6;

    /** Положение и реплика спутника на экране. */
    private static final class Doll {
        final Persona p;
        int x, y, scale;
        boolean visible, hovered;
        String line = "";
        long lineUntil, nextHeart;
        int lineIdx = -1;

        Doll(Persona p) { this.p = p; }

        int w() { return 16 * scale; }
        int h() { return 32 * scale; }
        boolean over(double mx, double my) { return visible && mx >= x && mx < x + w() && my >= y && my < y + h(); }
    }

    public StarTitleScreen() {
        super(false);
        intro = !introShown;
        introShown = true;
        splash = Lang.ui("ui.title.splash." + new Random().nextInt(SPLASHES));
        loadLastWorld();
    }

    public static boolean enabled() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return HeartboundConfig.get().starTitle && (mc == null || !mc.isDemo());
    }

    /** Кнопка «✦ Звёздное меню» на обычном главном экране, чтобы вернуться. */
    public static void registerHooks() {
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen.getClass() != TitleScreen.class || client.isDemo()) return;
            Text t = Text.literal(Lang.ui("ui.title.star"));
            int bw = client.textRenderer.getWidth(t) + 12;
            Screens.getButtons(screen).add(ButtonWidget.builder(t, b -> {
                HeartboundConfig.get().starTitle = true;
                HeartboundConfig.save();
                client.setScreen(new StarTitleScreen());
            }).dimensions(w - bw - 4, 4, bw, 16).build());
        });
    }

    private void loadLastWorld() {
        MinecraftClient mc = MinecraftClient.getInstance();
        try {
            var storage = mc.getLevelStorage();
            storage.loadSummaries(storage.getLevelList()).thenAccept(list -> {
                LevelSummary best = list.stream()
                        .filter(s -> !s.isUnavailable() && !s.isLocked())
                        .max(Comparator.comparingLong(LevelSummary::getLastPlayed)).orElse(null);
                mc.execute(() -> {
                    boolean changed = (best == null) != (lastWorld == null)
                            || (best != null && !best.getName().equals(lastWorld.getName()));
                    lastWorld = best;
                    if (changed && mc.currentScreen == this) clearAndInit();
                });
            });
        } catch (Exception e) {
            lastWorld = null;
        }
    }

    // ───────────────────────── кнопки ─────────────────────────

    @Override
    protected void init() {
        mine.clear();
        orders.clear();
        TextRenderer tr = textRenderer;
        boolean cont = lastWorld != null;
        int rows = (cont ? 1 : 0) + 4;
        titleScale = height >= 400 ? 4 : height >= 230 ? 3 : 2;
        int bh = height >= 240 ? 20 : 18, gap = height >= 240 ? 4 : 3;
        // заголовок и кнопки — одним блоком посередине неба (над холмами)
        int block = 8 * titleScale + 22 + rows * (bh + gap);
        titleY = Math.max(10, (int) ((height * 0.80f - block) / 2));
        int start = titleY + 8 * titleScale + 22;
        int bottomLimit = height - 22;
        if (start + rows * (bh + gap) > bottomLimit) {
            titleScale = 2;
            start = titleY + 8 * titleScale + 20;
        }
        if (start + rows * (bh + gap) > bottomLimit) { bh = 16; gap = 2; }
        int bw = MathHelper.clamp((int) (width * 0.46f), 160, 220);
        int bx = width / 2 - bw / 2;
        int y = start;
        int i = 0;

        if (cont) {
            LevelSummary s = lastWorld;
            String name = s.getDisplayName();
            StarButton b = add(new StarButton(bx, y, bw, bh, Text.literal(Lang.ui("ui.title.continue", name)), "▶", StarButton.Style.PRIMARY,
                    () -> playWorld(s)), i++);
            b.setTooltip(Tooltip.of(Text.literal(Lang.ui("ui.title.lastplayed", when(s.getLastPlayed())))));
            y += bh + gap;
        }
        add(new StarButton(bx, y, bw, bh, Text.translatable("menu.singleplayer"), "✦", StarButton.Style.MAIN,
                () -> client.setScreen(new SelectWorldScreen(this))), i++);
        y += bh + gap;
        StarButton mp = add(new StarButton(bx, y, bw, bh, Text.translatable("menu.multiplayer"), "☄", StarButton.Style.MAIN,
                () -> client.setScreen(client.options.skipMultiplayerWarning ? new MultiplayerScreen(this) : new MultiplayerWarningScreen(this))), i++);
        if (!client.isMultiplayerEnabled()) {
            mp.active = false;
            mp.setTooltip(Tooltip.of(Text.translatable("title.multiplayer.disabled")));
        }
        y += bh + gap;
        StarButton hb = add(new StarButton(bx, y, bw, bh, Text.literal(Lang.ui("ui.title.heartbound")), "♥", StarButton.Style.HEART,
                () -> client.setScreen(new MainMenuScreen(this))), i++);
        hb.setTooltip(Tooltip.of(Text.literal(Lang.ui("ui.title.heartbound.tip"))));
        y += bh + gap;
        int half = (bw - gap) / 2;
        add(new StarButton(bx, y, half, bh, Text.literal(Lang.ui("ui.title.options")), "⚙", StarButton.Style.MAIN,
                () -> client.setScreen(new OptionsScreen(this, client.options))), i);
        add(new StarButton(bx + bw - half, y, half, bh, Text.literal(Lang.ui("ui.title.quit")), "✖", StarButton.Style.MAIN,
                client::scheduleStop), i++);

        // маленькие кнопки внизу слева
        int sh = 14, sx = 4, sy = height - sh - 4;
        List<Object[]> small = new ArrayList<>();
        small.add(new Object[]{Lang.ui("ui.title.lang"), (Runnable) () -> client.setScreen(new LanguageOptionsScreen(this, client.options, client.getLanguageManager()))});
        small.add(new Object[]{Lang.ui("ui.title.access"), (Runnable) () -> client.setScreen(new AccessibilityOptionsScreen(this, client.options))});
        small.add(new Object[]{"Realms", (Runnable) () -> client.setScreen(new RealmsMainScreen(this))});
        if (FabricLoader.getInstance().isModLoaded("modmenu")) {
            small.add(new Object[]{Lang.ui("ui.title.mods"), (Runnable) this::openModMenu});
        }
        for (Object[] o : small) {
            String label = (String) o[0];
            int w = tr.getWidth(label) + 14;
            add(new StarButton(sx, sy, w, sh, Text.literal(label), "", StarButton.Style.SMALL, (Runnable) o[1]), rows + 1);
            sx += w + 3;
        }

        // «обычное меню» — справа вверху
        Text cl = Text.literal(Lang.ui("ui.title.classic"));
        int cw = tr.getWidth(cl) + tr.getWidth("☰") + 4 + 16;
        StarButton classic = add(new StarButton(width - cw - 4, 4, cw, 12, cl, "☰", StarButton.Style.LINK, () -> {
            HeartboundConfig.get().starTitle = false;
            HeartboundConfig.save();
            client.setScreen(new TitleScreen());
        }), rows + 1);
        classic.setTooltip(Tooltip.of(Text.literal(Lang.ui("ui.title.classic.tip"))));

        // копирайт Mojang — справа внизу, как в обычном меню
        Text copy = Text.translatable("title.credits");
        copyW = tr.getWidth(copy);
        copyX = width - copyW - 4;
        copyY = height - 12;
        if (copyX < sx + 6) copyY = height - sh - 16; // узкий экран — над маленькими кнопками нет места, поднимаем

        // спутники
        int scale = MathHelper.clamp(Math.round(height * 0.34f / 32f), 2, 5);
        int dollW = 16 * scale;
        int lx = Math.min((int) (width * 0.2f) - dollW / 2, bx - 14 - dollW);
        int rx = Math.max((int) (width * 0.8f) - dollW / 2, bx + bw + 14);
        for (Doll d : new Doll[]{lira, kai}) {
            d.scale = scale;
            d.visible = lx >= 2 && rx + dollW <= width - 2;
            d.x = d == lira ? lx : rx;
            d.y = (int) hillMid(d.x + dollW / 2f) - 32 * scale + 1;
        }
    }

    private StarButton add(StarButton b, int order) {
        b.appear = intro ? 0f : 1f;
        b.setTooltipDelay(java.time.Duration.ofMillis(250));
        mine.add(b);
        orders.add(order);
        return addDrawableChild(b);
    }

    private final List<Integer> orders = new ArrayList<>();

    private void playWorld(LevelSummary s) {
        if (s.requiresConversion() || s.shouldPromptBackup() || !s.isVersionAvailable()) {
            // старый мир — пусть игра сама спросит про резервную копию
            client.setScreen(new SelectWorldScreen(this));
            return;
        }
        client.setScreen(new MessageScreen(Text.translatable("selectWorld.data_read")));
        client.createIntegratedServerLoader().start(s.getName(), () -> client.setScreen(new TitleScreen()));
    }

    private void openModMenu() {
        try {
            Class<?> c = Class.forName("com.terraformersmc.modmenu.gui.ModsScreen");
            client.setScreen((Screen) c.getConstructor(Screen.class).newInstance(this));
        } catch (Throwable t) {
            client.setScreen(new MainMenuScreen(this));
        }
    }

    private static String when(long millis) {
        Locale loc = "ru".equals(Lang.client()) ? Locale.forLanguageTag("ru") : Locale.ENGLISH;
        return DateTimeFormatter.ofPattern("d MMMM, HH:mm", loc).format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()));
    }

    // ───────────────────────── поведение ─────────────────────────

    @Override
    public void tick() {}

    @Override
    public void removed() {}

    @Override
    public void onDisplayed() {}

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        if (button == 0 && mx >= copyX && mx <= copyX + copyW && my >= copyY - 1 && my <= copyY + 9) {
            client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.UI_BUTTON_CLICK, 1f));
            client.setScreen(new CreditsAndAttributionScreen(this));
            return true;
        }
        for (Doll d : new Doll[]{lira, kai}) {
            if (button == 0 && d.over(mx, my)) {
                say(d, true);
                client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, d == lira ? 1.6f : 1.1f, 1.2f));
                for (int i = 0; i < 4; i++) heart(d);
                return true;
            }
        }
        return false;
    }

    private void say(Doll d, boolean next) {
        if (d.lineIdx < 0 || next) d.lineIdx = (d.lineIdx < 0 ? new Random().nextInt(LINES) : d.lineIdx + 1) % LINES;
        d.line = Lang.ui("ui.title." + d.p.id + "." + d.lineIdx);
        d.lineUntil = Util.getMeasuringTimeMs() + 4500;
    }

    private void heart(Doll d) {
        Random r = new Random();
        hearts.add(new float[]{d.x + d.w() / 2f + (r.nextFloat() - 0.5f) * d.w(), d.y + d.scale * 4, -12 - r.nextFloat() * 10,
                0f, d == lira ? 0 : 1, (r.nextFloat() - 0.5f) * 8});
    }

    // ───────────────────────── рисование ─────────────────────────

    @Override
    public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
        drawSky(ctx, mx, (Util.getMeasuringTimeMs() - openedAt));
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        int mx = previewMx >= 0 ? previewMx : mouseX, my = previewMy >= 0 ? previewMy : mouseY;
        long now = Util.getMeasuringTimeMs();
        long t = now - openedAt;
        float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        float e = intro ? MathHelper.clamp(t / 2200f, 0f, 1f) : 1f;

        drawSky(ctx, mx, t);
        drawDolls(ctx, mx, my, now, dt, e);
        drawTitle(ctx, t, e);

        // кнопки «всплывают» по очереди
        for (int i = 0; i < mine.size(); i++) {
            StarButton b = mine.get(i);
            int ord = i < orders.size() ? orders.get(i) : 0;
            float a = intro ? MathHelper.clamp((t - 900 - ord * 110) / 380f, 0f, 1f) : 1f;
            float ease = 1f - (1f - a) * (1f - a);
            b.appear = ease;
            b.setY(b.baseY + Math.round((1f - ease) * 10));
        }
        for (ClickableWidget w : Screens.getButtons(this)) w.render(ctx, mx, my, delta);

        // нижние надписи
        float ta = MathHelper.clamp((t - 1600) / 600f, 0f, 1f);
        if (!intro) ta = 1f;
        if (ta > 0.05f) {
            int a = (int) (ta * 255) << 24;
            String ver = "Minecraft " + net.minecraft.SharedConstants.getGameVersion().getName() + " · Heartbound " + version();
            ctx.drawTextWithShadow(textRenderer, ver, 4, 4, a | 0x8F86A8);
            boolean overCopy = mx >= copyX && mx <= copyX + copyW && my >= copyY - 1 && my <= copyY + 9;
            ctx.drawTextWithShadow(textRenderer, Text.translatable("title.credits"), copyX, copyY, a | (overCopy ? 0xFFE7B0 : 0x8F86A8));
            if (overCopy) ctx.fill(copyX, copyY + 9, copyX + copyW, copyY + 10, a | 0xFFE7B0);
        }
        // затемнение в начале
        if (intro && t < 1200) {
            int a = (int) ((1f - t / 1200f) * 255);
            ctx.fill(0, 0, width, height, (a << 24));
        }
    }

    /** Середина фигурки спутника (для тестов). */
    public int[] dollCenter(boolean ofLira) {
        Doll d = ofLira ? lira : kai;
        return new int[]{d.x + d.w() / 2, d.y + d.h() / 2};
    }

    private static String version() {
        return FabricLoader.getInstance().getModContainer("heartbound").map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("");
    }

    // ── небо ──

    private static final int STARS = 190;
    private static final float[][] STAR = new float[STARS][];
    private static final int[] STAR_COLORS = {0xFFFFFF, 0xFFF2C6, 0xCFE2FF, 0xFFD1EE, 0xE6DCFF};

    static {
        Random r = new Random(1221);
        for (int i = 0; i < STARS; i++) {
            float size = r.nextFloat() < 0.08f ? 3 : r.nextFloat() < 0.35f ? 2 : 1;
            // x, y (0..1), размер, фаза, скорость мерцания, цвет, глубина
            STAR[i] = new float[]{r.nextFloat(), (float) Math.pow(r.nextFloat(), 1.4) * 0.72f, size,
                    r.nextFloat() * 6.28f, 0.6f + r.nextFloat() * 1.8f, r.nextInt(STAR_COLORS.length), 0.3f + r.nextFloat()};
        }
    }

    /** Созвездия: точки в долях экрана и пары линий. Сердце — для Heartbound, Ковш, Лира. */
    private static final float[][][] CONST = {
            // сердце
            {{0.80f, 0.20f}, {0.835f, 0.155f}, {0.87f, 0.175f}, {0.905f, 0.155f}, {0.94f, 0.20f}, {0.92f, 0.27f}, {0.87f, 0.33f}, {0.82f, 0.27f}},
            // ковш
            {{0.22f, 0.30f}, {0.255f, 0.325f}, {0.29f, 0.32f}, {0.32f, 0.35f}, {0.315f, 0.41f}, {0.37f, 0.43f}, {0.38f, 0.365f}},
            // лира
            {{0.64f, 0.30f}, {0.655f, 0.36f}, {0.685f, 0.355f}, {0.68f, 0.42f}, {0.65f, 0.425f}},
    };
    private static final int[][][] LINKS = {
            {{0, 1}, {1, 2}, {2, 3}, {3, 4}, {4, 5}, {5, 6}, {6, 7}, {7, 0}},
            {{0, 1}, {1, 2}, {2, 3}, {3, 4}, {4, 5}, {5, 6}, {6, 3}},
            {{0, 1}, {0, 2}, {1, 2}, {1, 4}, {2, 3}, {3, 4}},
    };

    /** Высота среднего холма (там стоят спутники и деревня) в координатах экрана. */
    private float hillMid(float x) {
        return height * 0.80f + MathHelper.sin(x * 0.012f + 2.3f) * height * 0.025f + MathHelper.sin(x * 0.034f) * height * 0.008f;
    }

    private void drawSky(DrawContext ctx, int mx, long t) {
        // всё небо рисуем в полупикселях — звёзды и луна выходят аккуратнее
        ctx.getMatrices().push();
        ctx.getMatrices().scale(0.5f, 0.5f, 1f);
        int W = width * 2, H = height * 2;
        float par = (mx - width / 2f) / Math.max(1, width);
        float time = t / 1000f;

        int mid = (int) (H * 0.55f);
        ctx.fillGradient(0, 0, W, mid, 0xFF070516, 0xFF1C1140);
        ctx.fillGradient(0, mid, W, H, 0xFF1C1140, 0xFF4E2B66);

        // северное сияние
        for (int x = 0; x < W; x += 3) {
            float wave = MathHelper.sin(x * 0.004f + time * 0.25f) * 0.5f + MathHelper.sin(x * 0.011f - time * 0.4f) * 0.3f;
            int top = (int) (H * (0.12f + 0.05f * wave));
            int len = (int) (H * (0.10f + 0.05f * (MathHelper.sin(x * 0.007f + time * 0.3f) + 1f)));
            float a = 0.10f + 0.07f * MathHelper.sin(x * 0.006f + time * 0.5f);
            int col = lerpColor(0x5CFFC8, 0xC07CFF, x / (float) W);
            ctx.fillGradient(x, top, x + 3, top + len, ((int) (a * 255) << 24) | col, col & 0xFFFFFF);
        }

        // звёзды
        for (float[] s : STAR) {
            float tw = 0.55f + 0.45f * MathHelper.sin(time * s[4] + s[3]);
            int x = (int) (s[0] * W - par * 14 * s[6]);
            int y = (int) (s[1] * H);
            int col = STAR_COLORS[(int) s[5]];
            int a = (int) (tw * 230);
            int size = (int) s[2];
            if (size == 3) {
                ctx.fill(x - 2, y, x + 3, y + 1, ((a / 3) << 24) | col);
                ctx.fill(x, y - 2, x + 1, y + 3, ((a / 3) << 24) | col);
                ctx.fill(x - 1, y - 1, x + 2, y + 2, ((a / 2) << 24) | col);
                ctx.fill(x, y, x + 1, y + 1, (a << 24) | col);
            } else {
                ctx.fill(x, y, x + size, y + size, (a << 24) | col);
            }
        }

        // созвездия
        for (int c = 0; c < CONST.length; c++) {
            float fade = 0.35f + 0.25f * MathHelper.sin(time * 0.6f + c * 2f);
            float[][] pts = CONST[c];
            for (int[] l : LINKS[c]) {
                float x0 = pts[l[0]][0] * W - par * 10, y0 = pts[l[0]][1] * H, x1 = pts[l[1]][0] * W - par * 10, y1 = pts[l[1]][1] * H;
                float len = (float) Math.hypot(x1 - x0, y1 - y0);
                int n = (int) (len / 3);
                for (int i = 1; i < n; i++) {
                    float k = i / (float) n;
                    int px = (int) (x0 + (x1 - x0) * k), py = (int) (y0 + (y1 - y0) * k);
                    ctx.fill(px, py, px + 1, py + 1, ((int) (fade * 120) << 24) | 0xB8A8FF);
                }
            }
            for (float[] p : pts) {
                int px = (int) (p[0] * W - par * 10), py = (int) (p[1] * H);
                ctx.fill(px - 2, py - 2, px + 3, py + 3, ((int) (fade * 60) << 24) | 0xC8B8FF);
                ctx.fill(px - 1, py - 1, px + 2, py + 2, 0xFFFFF4D8);
            }
        }

        // луна
        int mR = (int) (H * 0.075f);
        int mX = (int) (W * 0.11f - par * 6), mY = (int) (H * 0.24f);
        disk(ctx, mX, mY, (int) (mR * 2.4f), 0x0CFFF2D0);
        disk(ctx, mX, mY, (int) (mR * 1.6f), 0x16FFF2D0);
        disk(ctx, mX, mY, mR, 0xFFFFF4DC);
        disk(ctx, mX - mR / 3, mY - mR / 4, mR / 4, 0x30C8B89A);
        disk(ctx, mX + mR / 3, mY + mR / 5, mR / 5, 0x28C8B89A);
        disk(ctx, mX + mR / 6, mY - mR / 2, mR / 7, 0x22C8B89A);

        // падающие звёзды
        for (int k = 0; k < 2; k++) {
            long period = k == 0 ? 4300 : 6700;
            long tt = t + k * 2100;
            long seed = tt / period;
            float p = (tt % period) / 900f;
            if (p > 1f) continue;
            Random r = new Random(seed * 31 + k);
            float sx = W * (0.15f + r.nextFloat() * 0.7f), sy = H * (0.03f + r.nextFloat() * 0.25f);
            float dir = r.nextBoolean() ? 1 : -1;
            float dx = dir * W * 0.22f, dy = H * (0.10f + r.nextFloat() * 0.08f);
            float hx = sx + dx * p, hy = sy + dy * p;
            float alpha = p < 0.8f ? 1f : (1f - p) * 5f;
            for (int i = 0; i < 26; i++) {
                float q = i / 26f;
                int px = (int) (hx - dx * 0.25f * q), py = (int) (hy - dy * 0.25f * q);
                int a = (int) ((1f - q) * 220 * alpha);
                ctx.fill(px, py, px + 2, py + 1, (a << 24) | 0xFFF6DA);
            }
            ctx.fill((int) hx - 1, (int) hy - 1, (int) hx + 2, (int) hy + 2, ((int) (255 * alpha) << 24) | 0xFFFFFF);
        }

        // дальние холмы и туман
        for (int x = 0; x < W; x += 2) {
            float wx = x + par * 10;
            int y = (int) (H * 0.70f + MathHelper.sin(wx * 0.002f + 1f) * H * 0.035f + MathHelper.sin(wx * 0.0055f) * H * 0.014f);
            ctx.fill(x, y, x + 2, H, 0xFF2B1B47);
        }
        ctx.fillGradient(0, (int) (H * 0.66f), W, (int) (H * 0.80f), 0x00553070, 0x40553070);

        // средний холм с деревней
        for (int x = 0; x < W; x += 2) {
            int y = (int) (hillMid(x / 2f) * 2);
            ctx.fill(x, y, x + 2, H, 0xFF170F28);
        }
        drawVillage(ctx, W, H, time);

        // светлячки
        for (int i = 0; i < 26; i++) {
            float fx = ((i * 97) % 100) / 100f, ph = i * 1.37f;
            int x = (int) (fx * W + MathHelper.sin(time * 0.4f + ph) * 30);
            int y = (int) (H * (0.70f + ((i * 53) % 25) / 100f) + MathHelper.sin(time * 0.7f + ph * 2) * 14);
            float a = 0.5f + 0.5f * MathHelper.sin(time * 1.6f + ph);
            ctx.fill(x - 2, y - 2, x + 3, y + 3, ((int) (a * 50) << 24) | 0xE8FF8A);
            ctx.fill(x, y, x + 2, y + 2, ((int) (a * 230) << 24) | 0xF4FFB8);
        }

        // ближний холм
        for (int x = 0; x < W; x += 2) {
            float wx = x - par * 16;
            int y = (int) (H * 0.93f + MathHelper.sin(wx * 0.0028f + 4f) * H * 0.025f);
            ctx.fill(x, y, x + 2, H, 0xFF0B0714);
        }
        ctx.getMatrices().pop();
    }

    /** Силуэты домиков на среднем холме: крыши, тёплые окна, аметистовые фонари, маяк. */
    private void drawVillage(DrawContext ctx, int W, int H, float time) {
        float[] spots = {0.05f, 0.12f, 0.27f, 0.36f, 0.64f, 0.73f, 0.87f, 0.95f};
        int sil = 0xFF170F28;
        for (int i = 0; i < spots.length; i++) {
            int cx = (int) (spots[i] * W);
            int ground = (int) (hillMid(cx / 2f) * 2) + 4;
            int hw = 16 + (i * 7) % 10, hh = 18 + (i * 5) % 9;
            int x0 = cx - hw, x1 = cx + hw, top = ground - hh;
            ctx.fill(x0, top, x1, ground, sil);
            // крыша ступеньками
            int rh = hw + 4;
            for (int r = 0; r < rh; r += 2) ctx.fill(x0 - 4 + r, top - r, x1 + 4 - r, top - r + 2, sil);
            // труба
            if (i % 3 == 0) ctx.fill(x1 - 9, top - rh + 6, x1 - 4, top - 4, sil);
            // окна
            for (int wdx = 0; wdx < 2; wdx++) {
                float fl = 0.75f + 0.25f * MathHelper.sin(time * (2.1f + i) + wdx * 3 + i);
                int wx = x0 + 6 + wdx * (hw * 2 - 18);
                int wy = top + 6;
                ctx.fill(wx - 2, wy - 2, wx + 8, wy + 10, ((int) (fl * 40) << 24) | 0xFFC86A);
                ctx.fill(wx, wy, wx + 6, wy + 8, ((int) (fl * 255) << 24) | 0xFFC86A);
                ctx.fill(wx + 2, wy, wx + 3, wy + 8, 0x80000000 | 0x7A4A20);
            }
            // фонарь между домами
            if (i % 2 == 1) {
                int lx = x1 + 12;
                int lg = (int) (hillMid(lx / 2f) * 2) + 2;
                ctx.fill(lx, lg - 22, lx + 2, lg, sil);
                float g = 0.7f + 0.3f * MathHelper.sin(time * 1.3f + i);
                ctx.fill(lx - 5, lg - 30, lx + 7, lg - 18, ((int) (g * 50) << 24) | 0xC77DFF);
                ctx.fill(lx - 2, lg - 27, lx + 4, lg - 21, ((int) (g * 255) << 24) | 0xD9A6FF);
            }
        }
        // маяк Астерии вдали справа
        int tx = (int) (W * 0.91f);
        int tg = (int) (H * 0.70f + MathHelper.sin((tx) * 0.002f + 1f) * H * 0.035f + MathHelper.sin(tx * 0.0055f) * H * 0.014f);
        ctx.fill(tx - 4, tg - 46, tx + 4, tg, 0xFF2B1B47);
        ctx.fill(tx - 6, tg - 50, tx + 6, tg - 46, 0xFF2B1B47);
        float beam = 0.6f + 0.4f * MathHelper.sin(time * 2f);
        ctx.fill(tx - 3, tg - 57, tx + 3, tg - 50, ((int) (beam * 255) << 24) | 0xFFF0A8);
        ctx.fillGradient(tx - 1, 0, tx + 1, tg - 57, 0x00FFF0A8, ((int) (beam * 50) << 24) | 0xFFF0A8);
    }

    private static void disk(DrawContext ctx, int cx, int cy, int r, int argb) {
        for (int dy = -r; dy <= r; dy++) {
            int half = (int) Math.sqrt((double) r * r - (double) dy * dy);
            ctx.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, argb);
        }
    }

    private static int lerpColor(int a, int b, float t) {
        int r = (int) MathHelper.lerp(t, (a >> 16) & 255, (b >> 16) & 255);
        int g = (int) MathHelper.lerp(t, (a >> 8) & 255, (b >> 8) & 255);
        int bl = (int) MathHelper.lerp(t, a & 255, b & 255);
        return (r << 16) | (g << 8) | bl;
    }

    // ── заголовок ──

    private void drawTitle(DrawContext ctx, long t, float e) {
        float a = intro ? MathHelper.clamp((t - 400) / 900f, 0f, 1f) : 1f;
        if (a < 0.03f) return;
        TextRenderer tr = textRenderer;
        String title = "Heartbound";
        int s = titleScale;
        int tw = 0;
        for (char ch : title.toCharArray()) tw += tr.getWidth(Text.literal(String.valueOf(ch)).formatted(Formatting.BOLD));
        float sx = width / 2f - tw * s / 2f;
        int ty = titleY + Math.round((1f - a) * -6);
        int[] grad = {0xFF8FD8, 0xFFA3C8, 0xFFB8B0, 0xF7C98E, 0xE9C46A, 0xE9C46A, 0xD9B8FF, 0xC8A8FF, 0xB89CFF, 0xA890FF};
        float x = 0;
        for (int i = 0; i < title.length(); i++) {
            Text ch = Text.literal(String.valueOf(title.charAt(i))).formatted(Formatting.BOLD);
            float bob = MathHelper.sin(t / 520f + i * 0.55f) * 0.7f;
            ctx.getMatrices().push();
            ctx.getMatrices().translate(sx + x * s, ty + bob * s * 0.5f, 0);
            ctx.getMatrices().scale(s, s, 1f);
            int al = (int) (a * 255) << 24;
            // свечение
            int glow = ((int) (a * 70) << 24) | 0xC86AFF;
            ctx.drawText(tr, ch, -1, 0, glow, false);
            ctx.drawText(tr, ch, 1, 0, glow, false);
            ctx.drawText(tr, ch, 0, -1, glow, false);
            ctx.drawText(tr, ch, 0, 1, glow, false);
            ctx.drawText(tr, ch, 1, 1, al | 0x2A1240, false);
            ctx.drawText(tr, ch, 0, 0, al | grad[i % grad.length], false);
            ctx.getMatrices().pop();
            x += tr.getWidth(ch);
        }
        // сердце-пульс и звезда по бокам
        float beat = 1f + 0.12f * Math.max(0f, MathHelper.sin(t / 180f)) * Math.max(0f, MathHelper.sin(t / 900f));
        int al = (int) (a * 255) << 24;
        drawScaled(ctx, "❤", sx - 9 * s * 0.8f, ty + 4 * s, s * 0.8f * beat, al | 0xFF6FB5);
        drawScaled(ctx, "✦", sx + tw * s + 7 * s * 0.8f, ty + 4 * s, s * 0.8f * (0.9f + 0.1f * MathHelper.sin(t / 300f)), al | 0xE9C46A);

        // подзаголовок
        String sub = Lang.ui("ui.title.subtitle");
        ctx.drawCenteredTextWithShadow(tr, sub, width / 2, ty + 8 * s + 4, ((int) (a * 255) << 24) | 0xC8B8FF);

        // жёлтая надпись-сплэш, как в Minecraft, но звёздная
        float sa = intro ? MathHelper.clamp((t - 1500) / 500f, 0f, 1f) : 1f;
        if (sa > 0.05f) {
            ctx.getMatrices().push();
            float sw = Math.min(1.1f, 100f / (tr.getWidth(splash) + 32)) * tr.getWidth(splash);
            ctx.getMatrices().translate(Math.min(width - sw * 0.5f - 4, width / 2f + tw * s / 2f + sw * 0.32f), ty + 8 * s, 0);
            ctx.getMatrices().multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-16f));
            float ps = 1.6f - MathHelper.abs(MathHelper.sin((t % 1000) / 1000f * MathHelper.TAU) * 0.1f);
            ps = ps * 100f / (tr.getWidth(splash) + 32);
            ps = Math.min(ps, 1.1f);
            ctx.getMatrices().scale(ps, ps, 1f);
            ctx.drawCenteredTextWithShadow(tr, splash, 0, -8, ((int) (sa * 255) << 24) | 0xFFFF55);
            ctx.getMatrices().pop();
        }
    }

    private void drawScaled(DrawContext ctx, String s, float cx, float cy, float scale, int color) {
        ctx.getMatrices().push();
        ctx.getMatrices().translate(cx, cy, 0);
        ctx.getMatrices().scale(scale, scale, 1f);
        ctx.drawText(textRenderer, s, -textRenderer.getWidth(s) / 2, -4, color, true);
        ctx.getMatrices().pop();
    }

    // ── Лира и Кай ──

    private void drawDolls(DrawContext ctx, int mx, int my, long now, float dt, float e) {
        float a = intro ? MathHelper.clamp((now - openedAt - 700) / 900f, 0f, 1f) : 1f;
        for (Doll d : new Doll[]{lira, kai}) {
            if (!d.visible || a < 0.03f) continue;
            boolean over = d.over(mx, my);
            if (over && !d.hovered) {
                say(d, d.lineIdx >= 0);
                client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.BLOCK_AMETHYST_CLUSTER_STEP, d == lira ? 1.7f : 1.2f, 0.5f));
            }
            d.hovered = over;
            if (over && now > d.nextHeart) {
                heart(d);
                d.nextHeart = now + 420;
            }
            float breathe = MathHelper.sin(now / 700f + (d == lira ? 0 : 1.7f)) * 0.6f;
            float hop = over ? -Math.abs(MathHelper.sin(now / 160f)) * 2.5f : 0f;
            // тень под ногами
            int fx = d.x + d.w() / 2, fy = d.y + d.h();
            ctx.fill(fx - d.w() / 2 + 2, fy - 1, fx + d.w() / 2 - 2, fy + 1, (int) (a * 90) << 24);
            // ореол цвета спутника
            int col = d.p.rgb & 0xFFFFFF;
            float glow = (over ? 0.09f : 0.04f) * a;
            int gr = d.w() * 3 / 4;
            for (int k = 6; k >= 1; k--) disk(ctx, fx, d.y + d.h() / 3, gr * k / 4, ((int) (glow * 255) << 24) | col);
            ctx.getMatrices().push();
            ctx.getMatrices().translate(0, breathe + hop + (1f - a) * 8, 0);
            RenderSystem.setShaderColor(1f, 1f, 1f, a);
            Ui.doll(ctx, d.p, d.x, d.y, d.scale);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            ctx.getMatrices().pop();
            // имя
            if (a > 0.5f) {
                Text name = Text.literal(Lang.ui(d.p.id + ".name")).withColor(col);
                ctx.drawCenteredTextWithShadow(textRenderer, name, fx, fy + 4, 0xFFFFFFFF);
            }
            // реплика
            if (!d.line.isEmpty() && now < d.lineUntil) bubble(ctx, d, now);
        }
        // сердечки
        for (int i = hearts.size() - 1; i >= 0; i--) {
            float[] h = hearts.get(i);
            h[3] += dt;
            if (h[3] > 1.6f) { hearts.remove(i); continue; }
            float x = h[0] + MathHelper.sin(h[3] * 4f + h[5]) * 3f, y = h[1] + h[2] * h[3] * 2.2f;
            int al = (int) ((1f - h[3] / 1.6f) * 255);
            ctx.drawText(textRenderer, h[4] == 0 ? "❤" : "✦", (int) x, (int) y, (al << 24) | (h[4] == 0 ? 0xFF6FB5 : 0x7FE6FF), false);
        }
    }

    private void bubble(DrawContext ctx, Doll d, long now) {
        TextRenderer tr = textRenderer;
        int maxW = Math.min(130, width / 3);
        var lines = tr.wrapLines(Text.literal(d.line), maxW);
        int w = 0;
        for (var l : lines) w = Math.max(w, tr.getWidth(l));
        int bw = w + 10, bh = lines.size() * 10 + 8;
        int cx = d.x + d.w() / 2;
        int bx = MathHelper.clamp(cx - bw / 2, 3, width - bw - 3);
        int by = Math.max(titleY + 8 * titleScale + 18, d.y - bh - 8);
        float fade = MathHelper.clamp((d.lineUntil - now) / 400f, 0f, 1f);
        int a = (int) (fade * 230);
        int col = d.p.rgb & 0xFFFFFF;
        ctx.getMatrices().push();
        ctx.getMatrices().translate(0, 0, 200);
        ctx.fill(bx + 1, by, bx + bw - 1, by + bh, (a << 24) | 0x170F24);
        ctx.fill(bx, by + 1, bx + bw, by + bh - 1, (a << 24) | 0x170F24);
        ctx.fill(bx + 1, by, bx + bw - 1, by + 1, (a << 24) | col);
        ctx.fill(bx + 1, by + bh - 1, bx + bw - 1, by + bh, (a << 24) | col);
        ctx.fill(bx, by + 1, bx + 1, by + bh - 1, (a << 24) | col);
        ctx.fill(bx + bw - 1, by + 1, bx + bw, by + bh - 1, (a << 24) | col);
        // хвостик к голове
        int tx = MathHelper.clamp(cx, bx + 6, bx + bw - 6);
        for (int i = 0; i < 4; i++) ctx.fill(tx - 3 + i, by + bh + i - 1, tx + 3 - i, by + bh + i, (a << 24) | (i == 0 ? 0x170F24 : col));
        int ta = Math.max(8, (int) (fade * 255));
        for (int i = 0; i < lines.size(); i++) ctx.drawText(tr, lines.get(i), bx + 5, by + 5 + i * 10, (ta << 24) | 0xF2ECFF, false);
        ctx.getMatrices().pop();
    }
}
