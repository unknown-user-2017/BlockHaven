package com.blockhaven.heartbound.client;

import com.blockhaven.heartbound.HeartboundConfig;
import com.blockhaven.heartbound.Lang;
import com.blockhaven.heartbound.OllamaClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ConfirmLinkScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.CyclingButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.List;

/** Настройки Ollama: открывается с главного экрана, из меню паузы, из меню спутников и из Mod Menu. */
public class OllamaSettingsScreen extends Screen {
    private static final int Y_TOGGLES = 22, Y_URL = 54, Y_MODEL = 86, Y_CHECK = 110, Y_SLIDERS = 168;

    private final Screen parent;
    private final HeartboundConfig cfg = HeartboundConfig.get();

    private boolean enabled = cfg.ollamaEnabled;
    private boolean ambient = cfg.ambientChatter;
    private double temperature = cfg.temperature;
    private int history = cfg.maxHistory;
    private TextFieldWidget urlField;
    private TextFieldWidget modelField;
    private ButtonWidget pickModel;
    private Text status = Text.literal(Lang.ui("ui.ollama.status")).formatted(Formatting.GRAY);
    private List<String> models = new ArrayList<>();
    private int modelIndex = -1;

    public OllamaSettingsScreen(Screen parent) {
        super(Text.literal(Lang.ui("ui.ollama.title")));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int cx = width / 2;
        int left = cx - 155;
        int y = Y_TOGGLES;

        addDrawableChild(CyclingButtonWidget.onOffBuilder(enabled)
                .build(left, y, 150, 20, Text.literal(Lang.ui("ui.ollama.enabled")), (b, v) -> enabled = v));
        addDrawableChild(CyclingButtonWidget.onOffBuilder(ambient)
                .build(cx + 5, y, 150, 20, Text.literal(Lang.ui("ui.ambient")), (b, v) -> ambient = v));
        y = Y_URL;

        String oldUrl = urlField != null ? urlField.getText() : cfg.ollamaUrl;
        urlField = new TextFieldWidget(textRenderer, left, y, 310, 20, Text.literal(Lang.ui("ui.ollama.url")));
        urlField.setMaxLength(200);
        urlField.setText(oldUrl);
        addDrawableChild(urlField);
        y = Y_MODEL;

        String oldModel = modelField != null ? modelField.getText() : cfg.model;
        modelField = new TextFieldWidget(textRenderer, left, y, 226, 20, Text.literal(Lang.ui("ui.ollama.model")));
        modelField.setMaxLength(100);
        modelField.setText(oldModel);
        addDrawableChild(modelField);
        pickModel = addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui("ui.ollama.pick")), b -> nextModel())
                .dimensions(left + 230, y, 80, 20).build());
        pickModel.active = !models.isEmpty();
        y = Y_CHECK;

        addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui("ui.ollama.check")), b -> check())
                .dimensions(left, y, 122, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui("ui.ollama.test")), b -> test())
                .dimensions(left + 126, y, 92, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui("ui.ollama.download")),
                        ConfirmLinkScreen.opening(this, "https://ollama.com/download"))
                .dimensions(left + 222, y, 88, 20).build());
        y = Y_SLIDERS;

        addDrawableChild(new SliderWidget(left, y, 150, 20, Text.empty(), temperature / 1.5) {
            { updateMessage(); }
            @Override protected void updateMessage() { setMessage(Text.literal(Lang.ui("ui.ollama.temp", String.format("%.2f", value * 1.5)))); }
            @Override protected void applyValue() { temperature = Math.round(value * 1.5 * 100) / 100.0; }
        });
        addDrawableChild(new SliderWidget(cx + 5, y, 150, 20, Text.empty(), (history - 2) / 38.0) {
            { updateMessage(); }
            @Override protected void updateMessage() { setMessage(Text.literal(Lang.ui("ui.ollama.history", 2 + (int) Math.round(value * 38)))); }
            @Override protected void applyValue() { history = 2 + (int) Math.round(value * 38); }
        });

        int by = height - 26;
        addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui("ui.save")), b -> { save(); close(); })
                .dimensions(cx - 155, by, 150, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal(Lang.ui("ui.cancel")), b -> close())
                .dimensions(cx + 5, by, 150, 20).build());
    }

    private void nextModel() {
        if (models.isEmpty()) return;
        modelIndex = (modelIndex + 1) % models.size();
        modelField.setText(models.get(modelIndex));
    }

    private void check() {
        status = Text.literal(Lang.ui("ui.ollama.checking")).formatted(Formatting.YELLOW);
        String url = urlField.getText();
        OllamaClient.listModels(url).whenComplete((list, err) -> MinecraftClient.getInstance().execute(() -> {
            if (err != null) {
                status = Text.literal("✗ " + OllamaClient.describe(Lang.client(), err)).formatted(Formatting.RED);
                models = new ArrayList<>();
            } else if (OllamaClient.chatModels(list).isEmpty()) {
                status = Text.literal(Lang.ui("ui.ollama.nomodels")).formatted(Formatting.GOLD);
                models = new ArrayList<>();
            } else {
                models = new ArrayList<>(OllamaClient.chatModels(list));
                modelIndex = models.indexOf(modelField.getText().trim());
                if (modelIndex < 0) {
                    // Выбранной модели нет — сразу подставляем первую установленную.
                    modelIndex = 0;
                    modelField.setText(models.get(0));
                    status = Text.literal(Lang.ui("ui.ollama.autopicked", models.size(), models.get(0))).formatted(Formatting.GOLD);
                } else {
                    status = Text.literal(Lang.ui("ui.ollama.found", models.size())).formatted(Formatting.GREEN);
                }
            }
            if (pickModel != null) pickModel.active = !models.isEmpty();
        }));
    }

    private void test() {
        String url = urlField.getText();
        String model = modelField.getText().trim();
        status = Text.literal(Lang.ui("ui.ollama.testing", model)).formatted(Formatting.YELLOW);
        long start = System.currentTimeMillis();
        List<OllamaClient.Message> msgs = List.of(new OllamaClient.Message("user", Lang.ui("prompt.test")));
        OllamaClient.chatWith(url, model, msgs, Math.max(120, cfg.timeoutSeconds)).whenComplete((reply, err) ->
                MinecraftClient.getInstance().execute(() -> {
                    if (err != null) {
                        status = Text.literal(Lang.ui("ui.ollama.testfail", OllamaClient.describe(Lang.client(), err))).formatted(Formatting.RED);
                    } else {
                        String secs = String.format(java.util.Locale.ROOT, "%.1f", (System.currentTimeMillis() - start) / 1000.0);
                        String r = reply.length() > 60 ? reply.substring(0, 60) + "…" : reply;
                        status = Text.literal(Lang.ui("ui.ollama.testok", secs, r)).formatted(Formatting.GREEN);
                    }
                }));
    }

    private void save() {
        cfg.ollamaEnabled = enabled;
        cfg.ambientChatter = ambient;
        cfg.ollamaUrl = urlField.getText().trim().isEmpty() ? "http://localhost:11434" : urlField.getText().trim();
        cfg.model = modelField.getText().trim().isEmpty() ? "qwen2.5:7b" : modelField.getText().trim();
        cfg.temperature = MathHelper.clamp(temperature, 0.0, 1.5);
        cfg.maxHistory = MathHelper.clamp(history, 2, 40);
        HeartboundConfig.save();
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int cx = width / 2;
        int left = cx - 155;
        ctx.drawCenteredTextWithShadow(textRenderer, title, cx, 8, 0xFF9AD5);
        ctx.drawTextWithShadow(textRenderer, Text.literal(Lang.ui("ui.ollama.url")).formatted(Formatting.GRAY), left, Y_URL - 10, 0xFFFFFF);
        ctx.drawTextWithShadow(textRenderer, Text.literal(Lang.ui("ui.ollama.model")).formatted(Formatting.GRAY), left, Y_MODEL - 10, 0xFFFFFF);
        int sy = Y_CHECK + 25;
        var lines = textRenderer.wrapLines(status, Math.min(width - 10, 380));
        if (lines.size() == 1) sy += 10; else if (lines.size() == 2) sy += 5;
        for (int i = 0; i < Math.min(3, lines.size()); i++) {
            ctx.drawCenteredTextWithShadow(textRenderer, lines.get(i), cx, sy + i * 10, 0xFFFFFF);
        }
        ctx.drawCenteredTextWithShadow(textRenderer, Text.literal(Lang.ui("ui.ollama.help1")).formatted(Formatting.DARK_GRAY), cx, Y_SLIDERS + 24, 0xFFFFFF);
        ctx.drawCenteredTextWithShadow(textRenderer, Text.literal(Lang.ui("ui.ollama.help2")).formatted(Formatting.DARK_GRAY), cx, Y_SLIDERS + 34, 0xFFFFFF);
    }
}
