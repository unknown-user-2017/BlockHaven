package com.blockhaven.testharness;

import com.blockhaven.heartbound.CompanionEntity;
import com.blockhaven.heartbound.HeartboundConfig;
import com.blockhaven.heartbound.Net;
import com.blockhaven.heartbound.client.HubScreen;
import com.blockhaven.heartbound.client.InteractionScreen;
import com.blockhaven.heartbound.client.OllamaSettingsScreen;
import com.blockhaven.heartbound.client.SelectionScreen;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.option.Perspective;
import com.blockhaven.starfall.ModContent;
import com.blockhaven.starfall.client.StarfallScreen;
import com.blockhaven.survivalbuddy.client.BuddyScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.entity.Entity;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;

import java.util.ArrayDeque;
import java.util.Deque;

/** Автоматические скриншоты клиента: главный экран, меню модов, мир со спутниками. */
public class ClientShots implements ClientModInitializer {
    private record Step(int delay, Runnable action) {}

    private final Deque<Step> steps = new ArrayDeque<>();
    private int wait = -1;
    private boolean started;

    private void step(int delay, Runnable r) { steps.add(new Step(delay, r)); }

    private static void shot(String name) {
        MinecraftClient mc = MinecraftClient.getInstance();
        mc.getToastManager().clear();
        ScreenshotRecorder.saveScreenshot(mc.runDirectory, name + ".png", mc.getFramebuffer(), t -> TestHarness.LOG.info("SHOT {}", name));
    }

    private static void serverCmd(String cmd) {
        MinecraftClient mc = MinecraftClient.getInstance();
        IntegratedServer s = mc.getServer();
        if (s == null || mc.player == null) return;
        s.execute(() -> {
            ServerPlayerEntity sp = s.getPlayerManager().getPlayer(mc.player.getUuid());
            if (sp != null) s.getCommandManager().executeWithPrefix(sp.getCommandSource().withLevel(4), cmd);
        });
    }

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (!started) {
                if (!(mc.currentScreen instanceof TitleScreen)) return;
                started = true;
                plan();
                wait = 80;
            }
            if (steps.isEmpty()) return;
            if (wait > 0) { wait--; return; }
            Step st = steps.poll();
            try {
                st.action().run();
            } catch (Throwable t) {
                TestHarness.LOG.error("Шаг клиента упал", t);
            }
            if (!steps.isEmpty()) wait = steps.peek().delay();
        });
    }

    private static CompanionEntity find(String id) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) return null;
        for (Entity e : mc.world.getEntities()) if (e instanceof CompanionEntity c && c.getPersona().id.equals(id)) return c;
        return null;
    }

    private static void act(String who, String action, String arg) {
        CompanionEntity c = find(who);
        if (c != null) ClientPlayNetworking.send(new Net.ActionPayload(c.getId(), action, arg));
    }

    private static void setAffection(String who, int v) {
        var s = MinecraftClient.getInstance().getServer();
        s.execute(() -> {
            for (Entity e : s.getOverworld().iterateEntities()) {
                if (e instanceof CompanionEntity c && c.getPersona().id.equals(who)) c.setAffection(v);
            }
        });
    }

    /** Сыграть парную анимацию и сделать снимки в моменты shots (тики от начала). */
    private void scene(String action, int length, int... shots) {
        step(10, () -> { placeInFront(0.0, -3.0, 2.5); act("lira", action, ""); });
        int t = 0;
        char c = 'a';
        for (int at : shots) {
            String name = "anim_" + action + "_" + c++;
            step(at - t, () -> shot(name));
            t = at;
        }
        step(Math.max(5, length - t + 25), () -> { });
    }

    private static void press(String label) {
        var screen = MinecraftClient.getInstance().currentScreen;
        if (screen == null) return;
        for (var el : screen.children()) {
            if (el instanceof net.minecraft.client.gui.widget.PressableWidget b && b.getMessage().getString().equals(label)) {
                b.onPress();
                return;
            }
        }
        System.out.println("BUTTON NOT FOUND: " + label);
    }

    private static void clearChat() {
        MinecraftClient.getInstance().inGameHud.getChatHud().clear(false);
    }

    private static void perspective(Perspective p) {
        MinecraftClient.getInstance().options.setPerspective(p);
    }

    /** Поставить спутников перед камерой. */
    private static void placeInFront(double liraX, double kaiX, double dist) {
        MinecraftClient mc = MinecraftClient.getInstance();
        var p = mc.player;
        var s = mc.getServer();
        s.execute(() -> {
            var sw = s.getOverworld();
            for (Entity e : sw.iterateEntities()) {
                if (e instanceof CompanionEntity c) {
                    boolean lira = c.getPersona().id.equals("lira");
                    double x = p.getX() + (lira ? liraX : kaiX), z = p.getZ() + dist;
                    int y = sw.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
                    c.refreshPositionAndAngles(x, y, z, 180f, 0f);
                    c.setHeadYaw(180f);
                    c.setBodyYaw(180f);
                    c.getNavigation().stop();
                }
            }
        });
        mc.player.setYaw(0f);
        mc.player.setPitch(12f);
    }

    private static final boolean SWIM = "swim".equals(System.getenv("SHOTS"));
    private static final boolean VILLAGE = "village".equals(System.getenv("SHOTS"));
    private static final boolean QUICK = "sf".equals(System.getenv("SHOTS")) || SWIM || VILLAGE;

    private void plan() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if ("title".equals(System.getenv("SHOTS"))) { titlePlan(); return; }
        if ("voice".equals(System.getenv("SHOTS"))) {
            step(1, () -> com.blockhaven.heartbound.client.voice.Voice.test(com.blockhaven.heartbound.Persona.LIRA));
            step(200, () -> com.blockhaven.heartbound.client.voice.Voice.test(com.blockhaven.heartbound.Persona.KAI));
            step(200, () -> TestHarness.LOG.info("VOICE STATUS: {}", com.blockhaven.heartbound.client.voice.Voice.status()));
            step(5, mc::scheduleStop);
            return;
        }
        if (QUICK) {
            var cfg0 = HeartboundConfig.get();
            cfg0.language = "ru"; cfg0.startCompanion = "ask"; cfg0.gender = "f"; cfg0.chatLines = "important";
            step(1, () -> mc.setScreen(new com.blockhaven.heartbound.client.MainMenuScreen(new TitleScreen())));
            step(15, () -> shot("00_main_menu"));
            step(1, () -> {
                mc.setScreen(new TitleScreen());
                LevelInfo info = new LevelInfo("shots3", GameMode.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), DataConfiguration.SAFE_MODE);
                mc.createIntegratedServerLoader().createAndStart("shots3", info, new GeneratorOptions(20261221L, false, false),
                        r -> r.get(net.minecraft.registry.RegistryKeys.WORLD_PRESET).entryOf(VILLAGE ? WorldPresets.DEFAULT : WorldPresets.FLAT).value().createDimensionsRegistryHolder(),
                        new TitleScreen());
            });
            step(20, this::waitForWorld);
            return;
        }
        var cfg = HeartboundConfig.get();
        cfg.language = "ru";
        cfg.startCompanion = "ask";
        cfg.gender = "f";
        cfg.chatLines = "important";
        step(0, () -> shot("01_title"));
        step(1, () -> mc.setScreen(new com.blockhaven.heartbound.client.MainMenuScreen(new TitleScreen())));
        step(15, () -> shot("00_main_menu"));
        step(1, () -> mc.setScreen(new com.blockhaven.heartbound.client.VoiceSettingsScreen(new TitleScreen())));
        step(15, () -> shot("00b_voice_settings"));
        step(1, () -> mc.setScreen(new StarfallScreen(new TitleScreen())));
        step(15, () -> shot("00c_starfall_settings"));
        step(1, () -> mc.setScreen(new HubScreen(mc.currentScreen)));
        step(15, () -> shot("hb_01_hub"));
        step(1, () -> mc.setScreen(new SelectionScreen(new TitleScreen(), false)));
        step(20, () -> shot("hb_02_choose_title"));
        step(1, () -> mc.setScreen(new OllamaSettingsScreen(new TitleScreen())));
        step(15, () -> shot("02_ollama_settings"));
        step(1, () -> press(com.blockhaven.heartbound.Lang.ui("ui.ollama.check")));
        step(20, () -> shot("02b_ollama_checked"));
        step(1, () -> press(com.blockhaven.heartbound.Lang.ui("ui.ollama.test")));
        step(30, () -> shot("02c_ollama_test"));
        step(1, () -> {
            HeartboundConfig.get().ollamaUrl = "http://localhost:11999";
            mc.setScreen(new OllamaSettingsScreen(new TitleScreen()));
        });
        step(5, () -> press(com.blockhaven.heartbound.Lang.ui("ui.ollama.check")));
        step(40, () -> shot("02d_ollama_error"));
        step(1, () -> HeartboundConfig.get().ollamaUrl = "http://localhost:11434");
        step(1, () -> {
            mc.setScreen(new TitleScreen());
            LevelInfo info = new LevelInfo("shots2", GameMode.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), DataConfiguration.SAFE_MODE);
            mc.createIntegratedServerLoader().createAndStart("shots2", info, new GeneratorOptions(20261220L, false, false),
                    WorldPresets::createDemoOptions, new TitleScreen());
        });
        // ждём, пока мир загрузится
        step(20, this::waitForWorld);
    }

    /** Звёздный главный экран: вид, наведение, реплика, разные масштабы, обычное меню, «Продолжить». */
    private void titlePlan() {
        MinecraftClient mc = MinecraftClient.getInstance();
        var cfg = HeartboundConfig.get();
        cfg.language = "ru"; cfg.gender = "f";
        var STS = com.blockhaven.heartbound.client.StarTitleScreen.class;
        step(1, () -> {
            TestHarness.LOG.info("TITLE CLASS {}", mc.currentScreen == null ? "null" : mc.currentScreen.getClass().getSimpleName());
            mc.setScreen(new TitleScreen()); // заново — с уже загруженным «последним миром»
        });
        step(40, () -> TestHarness.LOG.info("TITLE CLASS2 {}", mc.currentScreen.getClass().getSimpleName()));
        step(30, () -> shot("t_01_title"));
        step(1, () -> hoverButton(0));
        step(12, () -> shot("t_02_hover_continue"));
        step(1, () -> hoverButton(3));
        step(12, () -> shot("t_03_hover_heart"));
        step(1, () -> {
            if (mc.currentScreen instanceof com.blockhaven.heartbound.client.StarTitleScreen st) {
                int[] d = st.dollCenter(true);
                com.blockhaven.heartbound.client.StarTitleScreen.previewMx = d[0];
                com.blockhaven.heartbound.client.StarTitleScreen.previewMy = d[1];
            }
        });
        step(14, () -> shot("t_04_lira_says"));
        step(1, () -> {
            if (mc.currentScreen instanceof com.blockhaven.heartbound.client.StarTitleScreen st) {
                int[] d = st.dollCenter(false);
                com.blockhaven.heartbound.client.StarTitleScreen.previewMx = d[0];
                com.blockhaven.heartbound.client.StarTitleScreen.previewMy = d[1];
            }
        });
        step(14, () -> shot("t_05_kai_says"));
        step(1, () -> { com.blockhaven.heartbound.client.StarTitleScreen.previewMx = -1; win(854, 480, 0); });
        step(20, () -> shot("t_06_small"));
        step(1, () -> win(1920, 1080, 0));
        step(20, () -> shot("t_07_fullhd"));
        step(1, () -> win(1920, 1080, 2));
        step(20, () -> shot("t_07b_fullhd_gui2"));
        step(1, () -> win(1280, 800, 0));
        step(5, () -> press(com.blockhaven.heartbound.Lang.ui("ui.title.classic")));
        step(20, () -> { TestHarness.LOG.info("CLASSIC CLASS {} starTitle={}", mc.currentScreen.getClass().getSimpleName(), HeartboundConfig.get().starTitle); shot("t_08_classic"); });
        step(1, () -> press(com.blockhaven.heartbound.Lang.ui("ui.title.star")));
        step(20, () -> TestHarness.LOG.info("BACK CLASS {} starTitle={}", mc.currentScreen.getClass().getSimpleName(), HeartboundConfig.get().starTitle));
        step(1, () -> hoverButton(-1));
        step(1, () -> {
            for (var el : mc.currentScreen.children())
                if (el instanceof com.blockhaven.heartbound.client.StarButton b && b.getMessage().getString().startsWith("Продолжить")) {
                    TestHarness.LOG.info("CONTINUE {}", b.getMessage().getString());
                    b.onPress();
                    return;
                }
            TestHarness.LOG.info("CONTINUE NOT FOUND");
        });
        step(20, this::waitTitleWorld);
    }

    private void waitTitleWorld() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null || mc.currentScreen != null) {
            if (mc.currentScreen != null) mc.currentScreen.close();
            steps.addFirst(new Step(20, this::waitTitleWorld));
            return;
        }
        TestHarness.LOG.info("CONTINUE LOADED WORLD OK");
        steps.add(new Step(60, () -> shot("t_09_continued")));
        steps.add(new Step(5, () -> mc.scheduleStop()));
    }

    private static void win(int w, int h, int gui) {
        MinecraftClient mc = MinecraftClient.getInstance();
        mc.options.getGuiScale().setValue(gui);
        org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getHandle(), w, h);
        mc.execute(() -> {
            mc.onResolutionChanged();
            TestHarness.LOG.info("WIN {}x{} gui={} -> scaled {}x{}", mc.getWindow().getFramebufferWidth(), mc.getWindow().getFramebufferHeight(), gui,
                    mc.getWindow().getScaledWidth(), mc.getWindow().getScaledHeight());
        });
    }

    private static void hoverButton(int idx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        com.blockhaven.heartbound.client.StarTitleScreen.previewMx = -1;
        if (idx < 0) return;
        int n = 0;
        for (var el : mc.currentScreen.children()) {
            if (el instanceof com.blockhaven.heartbound.client.StarButton b && n++ == idx) {
                com.blockhaven.heartbound.client.StarTitleScreen.previewMx = b.getX() + b.getWidth() / 2;
                com.blockhaven.heartbound.client.StarTitleScreen.previewMy = b.getY() + b.getHeight() / 2;
            }
        }
    }

    private void waitForWorld() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null || (mc.currentScreen != null && !(mc.currentScreen instanceof SelectionScreen))) {
            steps.addFirst(new Step(20, this::waitForWorld));
            return;
        }
        step(1, () -> {
            serverCmd("time set 6000");
            serverCmd("weather clear");
            serverCmd("gamerule doDaylightCycle false");
            serverCmd("gamerule doWeatherCycle false");
            serverCmd("tp @s ~ ~ ~ 0 15");
            if (VILLAGE) return;
            serverCmd("fill ~-12 ~ ~-6 ~12 ~20 ~22 air");
            serverCmd("fill ~-12 ~-1 ~-6 ~12 ~-1 ~22 grass_block");
            serverCmd("fill ~-12 ~ ~22 ~12 ~ ~22 poppy");
        });
        step(5, this::waitForChoice);
    }

    /** Окно выбора должно появиться само (через 3 секунды после входа). */
    private int choiceWait;

    private void waitForChoice() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!(mc.currentScreen instanceof SelectionScreen) && choiceWait++ < 30) {
            steps.addFirst(new Step(10, this::waitForChoice));
            return;
        }
        TestHarness.LOG.info("CHOICE SCREEN OPENED: {}", mc.currentScreen instanceof SelectionScreen);
        step(15, () -> shot("hb_03_choose_ingame"));
        step(1, () -> {
            ClientPlayNetworking.send(new Net.ChoosePayload("both", "f"));
            mc.setScreen(null);
        });
        if (SWIM) { swim(); return; }
        if (VILLAGE) { village4(); return; }
        if (QUICK) { quick(); return; }
        step(30, () -> {
            setAffection("lira", 30);
            placeInFront(1.1, -1.1, 3.2);
        });
        step(5, () -> {
            clearChat();
            placeInFront(1.1, -1.1, 4.5);
            mc.player.setPitch(-4f);
            act("lira", "wave", "");
            act("kai", "wave", "");
        });
        step(12, () -> shot("hb_04_companions_bubbles"));
        step(1, () -> {
            setAffection("lira", 30);
            mc.setScreen(new InteractionScreen(find("lira")));
        });
        step(15, () -> shot("hb_05_tab_tender"));
        step(1, () -> ((InteractionScreen) mc.currentScreen).keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_2, 0, 0));
        step(10, () -> shot("hb_06_tab_help"));
        step(1, () -> ((InteractionScreen) mc.currentScreen).keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_3, 0, 0));
        step(10, () -> shot("hb_07_tab_fetch"));
        step(1, () -> ((InteractionScreen) mc.currentScreen).keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_5, 0, 0));
        step(10, () -> shot("hb_08_tab_about"));
        step(1, () -> ((InteractionScreen) mc.currentScreen).keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_4, 0, 0));
        step(5, () -> {
            var scr = (InteractionScreen) mc.currentScreen;
            scr.typeForTest("Привет! Расскажи, откуда ты?");
        });
        step(70, () -> shot("hb_09_tab_talk"));
        step(1, () -> mc.setScreen(null));
        // ---- анимации ----
        step(5, () -> {
            serverCmd("execute as @e[type=heartbound:kai] run tp @s ~3 ~ ~4");
            act("kai", "sit", "");
            placeInFront(0.0, -3.0, 2.5);
            perspective(Perspective.THIRD_PERSON_BACK);
        });
        step(5, () -> {
            setAffection("lira", 100);
            perspective(Perspective.FIRST_PERSON);
        });
        step(60, () -> { clearChat(); MinecraftClient.getInstance().getToastManager().clear(); });
        scene("hug", 80, 18, 40);
        scene("kiss", 90, 30, 52);
        scene("handshake", 54, 22);
        scene("slap", 64, 22, 40);
        scene("slow_dance", 220, 50, 120);
        step(20, () -> perspective(Perspective.THIRD_PERSON_BACK));
        step(70, () -> { clearChat(); act("lira", "hold", ""); });
        step(10, () -> {
            perspective(Perspective.THIRD_PERSON_BACK);
            mc.player.setYaw(0f);
            mc.player.setPitch(18f);
        });
        step(15, () -> shot("hb_12_hold_hands"));
        step(1, () -> {
            act("lira", "hold", "");
            mc.player.setYaw(0f);
            mc.player.setPitch(12f);
            perspective(Perspective.FIRST_PERSON);
            placeInFront(0.0, -3.0, 3.0);
        });
        step(10, () -> { clearChat(); act("lira", "dance", ""); });
        step(30, () -> shot("hb_13_dance"));
        step(90, () -> act("lira", "pat", ""));
        step(15, () -> shot("hb_14_pat"));
        step(60, () -> act("kai", "follow", ""));
        step(5, () -> {
            placeInFront(1.2, -1.2, 3.0);
            act("kai", "wave", "");
            act("lira", "handshake", "");
        });
        step(14, () -> shot("hb_15_wave_handshake"));
        // ---- 3.0: мысли, поиск руды, меню построек ----
        step(60, () -> {
            clearChat();
            placeInFront(1.2, -1.2, 3.5);
            var s = mc.getServer();
            s.execute(() -> {
                for (Entity e : s.getOverworld().iterateEntities())
                    if (e instanceof CompanionEntity c && c.getPersona().id.equals("lira"))
                        c.think(s.getPlayerManager().getPlayerList().get(0), "Интересно, о чём [он|она] сейчас думает…");
            });
        });
        step(10, () -> shot("hb_20_thought"));
        step(1, () -> {
            serverCmd("setblock ~6 ~-4 ~9 iron_ore");
            serverCmd("setblock ~7 ~-4 ~9 iron_ore");
        });
        step(5, () -> act("lira", "find", "iron"));
        step(15, () -> shot("hb_21_find_iron"));
        step(1, () -> { mc.player.setYaw(-150f); mc.player.setPitch(0f); });
        step(5, () -> shot("hb_22_waypoint_offscreen"));
        step(1, () -> { mc.player.setYaw(0f); mc.player.setPitch(12f); mc.setScreen(new InteractionScreen(find("lira"))); });
        step(5, () -> ((InteractionScreen) mc.currentScreen).keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_2, 0, 0));
        step(5, () -> press("⌂ " + com.blockhaven.heartbound.Lang.ui("ui.build.open") + " ▸"));
        step(10, () -> shot("hb_23_build_menu"));
        step(1, () -> press("◂ " + com.blockhaven.heartbound.Lang.ui("ui.back")));
        step(5, () -> press("⌖ " + com.blockhaven.heartbound.Lang.ui("ui.find.open") + " ▸"));
        step(10, () -> shot("hb_24_find_menu"));
        step(1, () -> mc.setScreen(null));
        // ---- 3.0: коттедж и башня одновременно ----
        step(10, () -> {
            serverCmd("fill ~-20 ~ ~-6 ~20 ~22 ~30 air");
            serverCmd("fill ~-20 ~-1 ~-6 ~20 ~-1 ~30 grass_block");
            act("kai", "follow", "");
            act("lira", "follow", "");
        });
        step(10, () -> {
            act("lira", "build", "cottage");
            act("kai", "build", "tower");
        });
        step(1500, () -> {
            serverCmd("tp @s ~-14 ~9 ~-8 -30 25");
            clearChat();
        });
        step(30, () -> shot("hb_25_cottage_tower"));
        step(1, () -> serverCmd("tp @s ~14 ~-9 ~8 0 12"));
        // ---- Звездопад: упавшая звезда, журнал, созвездия ----
        step(20, () -> {
            serverCmd("fill ~-3 ~ ~1 ~3 ~4 ~6 air");
            serverCmd("setblock ~ ~ ~3 starfall:fallen_star");
            mc.player.setPitch(25f);
        });
        step(20, () -> shot("sf_01_fallen_star"));
        step(1, () -> serverCmd("time set 18000"));
        step(30, () -> shot("sf_02_fallen_star_night"));
        step(1, () -> serverCmd("starfall journal"));
        step(15, () -> shot("sf_10_journal_1"));
        for (int i = 2; i <= 8; i++) {
            int n = i;
            step(1, () -> mc.currentScreen.keyPressed(262, 0, 0));
            step(8, () -> shot("sf_10_journal_" + n));
        }
        step(1, () -> {
            var s = mc.getServer();
            s.execute(() -> {
                var sp = s.getPlayerManager().getPlayerList().get(0);
                com.blockhaven.starfall.StarfallState.get(s).of(sp.getUuid()).constellations = 7;
                com.blockhaven.starfall.SfNet.sync(sp, false);
            });
            mc.setScreen(null);
        });
        step(10, () -> { mc.player.setYaw(20f); mc.player.setPitch(-55f); });
        step(20, () -> shot("sf_20_sky_lyra"));
        step(1, () -> { mc.player.setYaw(125f); mc.player.setPitch(-35f); });
        step(20, () -> shot("sf_21_sky_orion"));
        step(1, () -> { mc.player.setYaw(-120f); mc.player.setPitch(-60f); });
        step(20, () -> shot("sf_22_sky_cygnus"));
        step(1, () -> serverCmd("starfall journal"));
        step(10, () -> mc.currentScreen.keyPressed(262, 0, 0));
        step(1, () -> mc.currentScreen.keyPressed(262, 0, 0));
        step(1, () -> mc.currentScreen.keyPressed(262, 0, 0));
        step(10, () -> shot("sf_11_journal_map_lit"));
        step(1, () -> { for (int k = 0; k < 4; k++) mc.currentScreen.keyPressed(262, 0, 0); });
        step(10, () -> shot("sf_12_journal_bridge"));
        step(1, () -> { mc.setScreen(null); serverCmd("time set 6000"); mc.player.setPitch(12f); mc.player.setYaw(0f); });
        step(20, () -> {
            HeartboundConfig.get().language = "en";
            mc.setScreen(new InteractionScreen(find("lira")));
        });
        step(5, () -> ((InteractionScreen) mc.currentScreen).keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_1, 0, 0));
        step(10, () -> shot("hb_17_english"));
        step(1, () -> {
            HeartboundConfig.get().language = "ru";
            mc.setScreen(new GameMenuScreen(true));
        });
        step(15, () -> shot("08_pause_menu"));
        step(5, mc::scheduleStop);
    }

    /** Плавание и голова: спутники плывут за игроком по пруду. */
    private void swim() {
        MinecraftClient mc = MinecraftClient.getInstance();
        step(30, () -> {
            serverCmd("fill ~-10 ~ ~ ~10 ~2 ~26 glass");
            serverCmd("fill ~-9 ~ ~1 ~9 ~2 ~25 water");
            serverCmd("fill ~-2 ~ ~-3 ~2 ~2 ~-1 stone");
            serverCmd("tp @s ~ ~3 ~-2 0 28");
            serverCmd("execute as @e[type=heartbound:lira] at @p run tp @s ~-2 ~-1 ~9");
            serverCmd("execute as @e[type=heartbound:kai] at @p run tp @s ~2 ~-1 ~10");
        });
        step(1, () -> act("lira", "follow", ""));
        step(1, () -> act("kai", "follow", ""));
        step(2, ClientShots::clearChat);
        step(8, () -> shot("hb_40_swim_1"));
        step(8, () -> { shot("hb_41_swim_2"); logC(); });
        step(8, () -> { shot("hb_42_swim_3"); logC(); });
        step(30, () -> { shot("hb_42_swim_4"); logC(); });
        // голова: игрок обходит спутников кругом, они должны смотреть, а не крутить головой
        step(30, () -> { serverCmd("fill ~-12 ~-3 ~-2 ~12 ~3 ~28 air"); serverCmd("fill ~-12 ~-4 ~-2 ~12 ~-4 ~28 grass_block"); serverCmd("tp @s ~ ~-3 ~ 0 20"); placeInFront(1.1, -1.1, 3.5); });
        step(10, ClientShots::clearChat);
        for (int i = 0; i < 8; i++) {
            int n = i;
            double ang = Math.toRadians(-60 + i * 30);
            step(12, () -> serverCmd(String.format(java.util.Locale.ROOT,
                    "execute at @e[type=heartbound:lira,limit=1] run tp @p ~%.2f ~ ~%.2f facing entity @e[type=heartbound:lira,limit=1] eyes",
                    Math.sin(ang) * 4.0, Math.cos(ang) * 4.0)));
            step(8, () -> shot("hb_43_head_" + n));
        }
        step(5, mc::scheduleStop);
    }

    private static net.minecraft.util.math.BlockPos vc() {
        return com.blockhaven.starfall.StarfallState.get(MinecraftClient.getInstance().getServer()).village;
    }

    /** Камера в точку c+(dx,dy,dz), смотрит на c+(lx,ly,lz). */
    private static void look(double dx, double dy, double dz, double lx, double ly, double lz) {
        var c = vc();
        if (c == null) { TestHarness.LOG.error("НЕТ ДЕРЕВНИ"); return; }
        onServer(sp -> { sp.getAbilities().flying = true; sp.sendAbilitiesUpdate(); });
        serverCmd(String.format(java.util.Locale.ROOT, "tp @s %.2f %.2f %.2f facing %.2f %.2f %.2f",
                c.getX() + dx + 0.5, c.getY() + dy, c.getZ() + dz + 0.5, c.getX() + lx + 0.5, c.getY() + ly, c.getZ() + lz + 0.5));
    }

    private static void onServer(java.util.function.Consumer<ServerPlayerEntity> r) {
        var mc = MinecraftClient.getInstance();
        var s = mc.getServer();
        s.execute(() -> {
            ServerPlayerEntity sp = s.getPlayerManager().getPlayer(mc.player.getUuid());
            if (sp != null) r.accept(sp);
        });
    }

    private void sceneBy(String who, String action, int length, int... shots) {
        step(10, () -> { placeInFront(who.equals("lira") ? 0.0 : -3.0, who.equals("kai") ? 0.0 : 3.0, 2.5); act(who, action, ""); });
        int t = 0;
        char ch = 'a';
        for (int at : shots) {
            String name = "anim_" + who + "_" + action + "_" + ch++;
            step(at - t, () -> shot(name));
            t = at;
        }
        step(Math.max(5, length - t + 25), () -> { });
    }

    /** Звёздная деревня, жители, торговля, лодка, сон в обнимку и новые нежности. */
    private void village() {
        MinecraftClient mc = MinecraftClient.getInstance();
        step(20, () -> {
            TestHarness.LOG.info("VILLAGE CENTER {}", vc());
            HeartboundConfig.get().director = "off";
            onServer(sp -> { sp.getAbilities().flying = true; sp.sendAbilitiesUpdate(); });
            var c = vc();
            serverCmd(String.format("execute as @e[type=heartbound:lira] run tp @s %d %d %d", c.getX() + 5, c.getY(), c.getZ() + 4));
            serverCmd(String.format("execute as @e[type=heartbound:kai] run tp @s %d %d %d", c.getX() + 4, c.getY(), c.getZ() + 5));
            mc.options.hudHidden = true;
            perspective(Perspective.FIRST_PERSON);
        });
        step(5, () -> { act("lira", "sit", ""); act("kai", "sit", ""); serverCmd("time set 6000"); serverCmd("gamerule doDaylightCycle false"); serverCmd("gamerule sendCommandFeedback false"); });
        String[][] views = {
                {"v_01_overview", "44", "34", "50", "0", "0", "0"},
                {"v_02_overview_back", "-46", "30", "-42", "0", "2", "0"},
                {"v_03_overview_high", "0", "62", "40", "0", "0", "2"},
                {"v_04_plaza", "0", "1.6", "16", "0", "2.5", "0"},
                {"v_05_market", "4", "2.5", "-3", "11", "1", "-11"},
                {"v_06_tavern", "0", "3", "21", "0", "5", "34"},
                {"v_07_tavern_inside", "4", "1.6", "30.5", "-3", "0.8", "37"},
                {"v_08_tower", "25", "5", "2", "36", "7", "0"},
                {"v_09_tower_inside", "34", "1.6", "1.5", "36", "0.3", "0"},
                {"v_10_pond", "-26", "5", "1", "-37", "-1", "0"},
                {"v_11_houses_ne", "13", "4", "-6", "19", "3", "-19"},
                {"v_12_family_balcony", "-6", "3.5", "-10", "-9", "4", "-21"},
                {"v_13_pen", "24", "6", "16", "30", "0", "24"},
                {"v_14_windmill", "-14", "7", "30", "-28", "5", "28"},
                {"v_15_guard_tower", "22", "8", "22", "33", "6", "33"},
                {"v_16_sky_island", "8", "24", "-18", "25", "18", "-31"},
                {"v_17_orchard", "-14", "8", "-28", "-30", "2", "-27"},
                {"v_18_observatory", "5", "3", "-20", "0", "6", "-34"},
                {"v_19_storyteller", "-8", "4", "12", "-19", "4", "21"},
        };
        for (String[] v : views) {
            double[] d = new double[6];
            for (int i = 0; i < 6; i++) d[i] = Double.parseDouble(v[i + 1]);
            step(1, () -> look(d[0], d[1], d[2], d[3], d[4], d[5]));
            step(v == views[0] ? 80 : 35, () -> { clearChat(); shot(v[0]); });
        }
        // жители в ряд — посмотреть скины
        step(1, () -> look(0, 2.5, 27, 0, 1.2, 16));
        step(20, () -> onServer(sp -> {
            var c = vc();
            var w = sp.getServerWorld();
            w.getEntitiesByClass(com.blockhaven.starfall.village.StarFolkEntity.class, new net.minecraft.util.math.Box(c).expand(70), e -> true).forEach(Entity::discard);
            var kinds = com.blockhaven.starfall.village.Folk.values();
            for (int i = 0; i < kinds.length; i++) {
                var e = com.blockhaven.starfall.village.StarFolkEntity.spawn(w, kinds[i], c.add(-7 + i, 0, 16), c);
                e.setAiDisabled(true);
                e.refreshPositionAndAngles(c.getX() - 6.5 + i, c.getY(), c.getZ() + 16.5, 0f, 0f);
                e.setHeadYaw(0f);
                e.setBodyYaw(0f);
            }
        }));
        step(30, () -> shot("v_20_folk_lineup_a"));
        step(1, () -> look(-4, 1.6, 20, -4, 1.3, 16.5));
        step(20, () -> shot("v_21_folk_lineup_b"));
        step(1, () -> { mc.options.hudHidden = false; look(6.5, 1.3, 19.5, 6.5, 1.0, 16.5); });
        step(5, () -> { clearChat(); });
        step(1, () -> onServer(sp -> sp.getServerWorld().getEntitiesByClass(com.blockhaven.starfall.village.StarFolkEntity.class, sp.getBoundingBox().expand(20),
                e -> e.getKind() == com.blockhaven.starfall.village.Folk.KID_BOY || e.getKind() == com.blockhaven.starfall.village.Folk.KID_GIRL).forEach(e -> e.say(sp, "talk"))));
        step(10, () -> { shot("v_22_kids_speech"); });
        step(1, () -> { clearChat(); look(4, 1.6, 19.5, 4, 1.6, 16.5); });
        step(5, () -> { clearChat(); });
        step(1, () -> onServer(sp -> sp.getServerWorld().getEntitiesByClass(com.blockhaven.starfall.village.StarFolkEntity.class, sp.getBoundingBox().expand(20),
                e -> e.getKind() == com.blockhaven.starfall.village.Folk.GUARD).forEach(e -> e.say(sp, "talk"))));
        step(10, () -> shot("v_23_guard_speech"));
        step(40, () -> {
            for (Entity e : mc.world.getEntities()) {
                if (e instanceof com.blockhaven.starfall.village.StarFolkEntity f && f.getKind() == com.blockhaven.starfall.village.Folk.ENCHANTER) {
                    mc.interactionManager.interactEntity(mc.player, f, net.minecraft.util.Hand.MAIN_HAND);
                }
            }
        });
        step(20, () -> shot("v_24_trade_enchanter"));
        step(1, () -> { if (mc.player != null) mc.player.closeHandledScreen(); clearChat(); mc.options.hudHidden = true; });
        // голова Кая: долго стоит без дела — голова не должна заваливаться
        step(10, () -> {
            var c = vc();
            act("kai", "stop", "");
            serverCmd(String.format("execute as @e[type=heartbound:kai] run tp @s %d %d %d 180 0", c.getX() + 16, c.getY(), c.getZ() + 3));
            onServer(sp -> { sp.getAbilities().flying = false; sp.sendAbilitiesUpdate(); });
            serverCmd(String.format(java.util.Locale.ROOT, "tp @s %.1f %d %.1f 0 10", c.getX() + 16.5, c.getY(), c.getZ() + 0.5));
        });
        for (int i = 0; i < 12; i++) {
            int n = i;
            step(200, () -> {
                for (Entity e : mc.world.getEntities()) {
                    if (e instanceof CompanionEntity ce && ce.getPersona().id.equals("kai")
                            && mc.getEntityRenderDispatcher().getRenderer(ce) instanceof net.minecraft.client.render.entity.LivingEntityRenderer<?, ?> lr
                            && lr.getModel() instanceof net.minecraft.client.render.entity.model.BipedEntityModel<?> m) {
                        TestHarness.LOG.info("HEADCHECK t={} roll={} pitch={} yaw={} dist={}", n * 200, m.head.roll, m.head.pitch, m.head.yaw, ce.distanceTo(mc.player));
                    }
                }
                var c = vc();
                serverCmd(String.format("execute as @e[type=heartbound:kai] run tp @s %d %d %d 180 0", c.getX() + 16, c.getY(), c.getZ() + 3));
            });
        }
        step(5, () -> shot("v_25_kai_after_idle"));
        // ночь
        step(5, () -> { serverCmd("time set 18000"); mc.options.hudHidden = true; onServer(sp -> { sp.getAbilities().flying = true; sp.sendAbilitiesUpdate(); }); look(44, 34, 50, 0, 0, 0); });
        step(80, () -> shot("v_40_village_night"));
        step(1, () -> look(0, 1.6, 16, 0, 3, 0));
        step(40, () -> shot("v_41_plaza_night"));
        step(1, () -> look(0, 3, 21, 0, 5, 34));
        step(40, () -> shot("v_42_tavern_night"));
        step(5, mc::scheduleStop);
    }


    /** База для камеры: деревня или Астерия. */
    private static net.minecraft.util.math.BlockPos base;

    private static void lookAt(double dx, double dy, double dz, double lx, double ly, double lz) {
        var c = base;
        onServer(sp -> { sp.getAbilities().flying = true; sp.sendAbilitiesUpdate(); });
        serverCmd(String.format(java.util.Locale.ROOT, "tp @s %.2f %.2f %.2f facing %.2f %.2f %.2f",
                c.getX() + dx + 0.5, c.getY() + dy, c.getZ() + dz + 0.5, c.getX() + lx + 0.5, c.getY() + ly, c.getZ() + lz + 0.5));
    }

    /** Камера внутри дома жителя: у двери, смотрим на дальнюю стену. */
    private static void inside(com.blockhaven.starfall.village.Folk kind, double up, double side) {
        onServer(sp -> {
            var w = sp.getServerWorld();
            var list = w.getEntitiesByClass(com.blockhaven.starfall.village.StarFolkEntity.class, new net.minecraft.util.math.Box(base).expand(90),
                    e -> e.getKind() == kind && e.getHome() != null);
            if (list.isEmpty()) { TestHarness.LOG.error("нет дома {}", kind); return; }
            var h = list.get(0).getHome();
            int dx = base.getX() - h.getX(), dz = base.getZ() - h.getZ();
            int fx = Math.abs(dx) > Math.abs(dz) ? Integer.signum(dx) : 0, fz = fx == 0 ? Integer.signum(dz) : 0;
            // дверь со стороны центра: встаём у двери внутри (3 блока от центра дома), смотрим вглубь
            double cx = h.getX() + 0.5 + fx * 3.2 + (-fz) * side, cz = h.getZ() + 0.5 + fz * 3.2 + fx * side;
            sp.getAbilities().flying = true;
            sp.sendAbilitiesUpdate();
            float yaw = (float) Math.toDegrees(Math.atan2(-(-fx), -fz)) ;
            sp.networkHandler.requestTeleport(cx, h.getY() + up, cz, (float) (Math.toDegrees(Math.atan2(fx, -fz))), 22f);
        });
    }

    /** Камера снаружи перед фасадом дома жителя, на уровне балкона. */
    private static void outside(com.blockhaven.starfall.village.Folk kind) {
        onServer(sp -> {
            var w = sp.getServerWorld();
            var list = w.getEntitiesByClass(com.blockhaven.starfall.village.StarFolkEntity.class, new net.minecraft.util.math.Box(base).expand(90),
                    e -> e.getKind() == kind && e.getHome() != null);
            if (list.isEmpty()) { TestHarness.LOG.error("нет дома {}", kind); return; }
            var h = list.get(0).getHome();
            int dx = base.getX() - h.getX(), dz = base.getZ() - h.getZ();
            int fx = Math.abs(dx) > Math.abs(dz) ? Integer.signum(dx) : 0, fz = fx == 0 ? Integer.signum(dz) : 0;
            double cx = h.getX() + 0.5 + fx * 10 + fz * 3, cz = h.getZ() + 0.5 + fz * 10 - fx * 3;
            serverCmd(String.format(java.util.Locale.ROOT, "tp @s %.2f %.2f %.2f facing %.2f %.2f %.2f",
                    cx, h.getY() + 6.5, cz, h.getX() + 0.5 + fx * 5, h.getY() + 4.5, h.getZ() + 0.5 + fz * 5));
        });
    }

    private void views(String[][] views, int first) {
        for (String[] v : views) {
            double[] d = new double[6];
            for (int i = 0; i < 6; i++) d[i] = Double.parseDouble(v[i + 1]);
            step(1, () -> lookAt(d[0], d[1], d[2], d[3], d[4], d[5]));
            step(v == views[0] ? first : 35, () -> { clearChat(); shot(v[0]); });
        }
    }

    /** 4.0: большая деревня, дома изнутри, диалог, журнал, врата, Астерия, Тень, спасение. */
    private void village4() {
        MinecraftClient mc = MinecraftClient.getInstance();
        step(20, () -> {
            base = vc();
            TestHarness.LOG.info("VILLAGE CENTER {}", base);
            HeartboundConfig.get().director = "off";
            onServer(sp -> { sp.getAbilities().flying = true; sp.sendAbilitiesUpdate(); });
            serverCmd(String.format("execute as @e[type=heartbound:lira] run tp @s %d %d %d", base.getX() + 5, base.getY(), base.getZ() + 4));
            serverCmd(String.format("execute as @e[type=heartbound:kai] run tp @s %d %d %d", base.getX() + 4, base.getY(), base.getZ() + 5));
            mc.options.hudHidden = true;
            perspective(Perspective.FIRST_PERSON);
        });
        step(5, () -> { serverCmd("time set 6000"); serverCmd("gamerule doDaylightCycle false"); serverCmd("gamerule sendCommandFeedback false"); serverCmd("gamerule doMobSpawning false"); });
        views(new String[][]{
                {"w_01_overview", "60", "46", "66", "0", "0", "0"},
                {"w_02_overview_back", "-62", "42", "-58", "0", "2", "0"},
                {"w_03_top", "0", "95", "30", "0", "0", "4"},
                {"w_04_plaza", "0", "2", "18", "0", "2.5", "0"},
                {"w_05_edge_blend", "90", "22", "0", "40", "0", "0"},
                {"w_06_ring_ne", "18", "16", "-18", "40", "2", "-40"},
                {"w_07_ring_sw", "-18", "16", "18", "-40", "2", "40"},
                {"w_08_ring_se", "18", "14", "18", "40", "2", "36"},
                {"w_09_ring_nw", "-18", "14", "-18", "-40", "2", "-36"},
        }, 100);
        int gi = 0;
        for (int[] g : com.blockhaven.starfall.village.StarVillage.gateOffsets()) {
            int n = gi++;
            step(1, () -> lookAt(g[0] + g[2] * 15, 3, g[1] + g[3] * 15, g[0], 2, g[1]));
            step(30, () -> shot("w_1" + n + "_gate_in"));
            step(1, () -> lookAt(g[0] - g[2] * 6, 3, g[1] - g[3] * 6, g[0] + g[2] * 14, 1, g[1] + g[3] * 14));
            step(30, () -> shot("w_1" + n + "_gate_out"));
        }
        step(1, () -> outside(com.blockhaven.starfall.village.Folk.KID_GIRL));
        step(30, () -> shot("w_18_balcony"));
        step(1, () -> outside(com.blockhaven.starfall.village.Folk.BARD));
        step(30, () -> shot("w_19_balcony2"));
        com.blockhaven.starfall.village.Folk[] homes = {com.blockhaven.starfall.village.Folk.SMITH, com.blockhaven.starfall.village.Folk.BAKER,
                com.blockhaven.starfall.village.Folk.LIBRARIAN, com.blockhaven.starfall.village.Folk.BARD, com.blockhaven.starfall.village.Folk.KID_BOY,
                com.blockhaven.starfall.village.Folk.SHEPHERD, com.blockhaven.starfall.village.Folk.HERBALIST, com.blockhaven.starfall.village.Folk.FARMER};
        for (var k : homes) {
            step(1, () -> inside(k, 1.4, 0));
            step(30, () -> shot("w_2" + k.ordinal() % 10 + "_inside_" + k.id()));
        }
        step(1, () -> inside(com.blockhaven.starfall.village.Folk.KID_BOY, 5.6, 0));
        step(30, () -> shot("w_30_family_upstairs"));
        // новые жители в ряд
        step(1, () -> lookAt(0, 2.4, 29, 0, 1.2, 18));
        step(20, () -> onServer(sp -> {
            var w = sp.getServerWorld();
            w.getEntitiesByClass(com.blockhaven.starfall.village.StarFolkEntity.class, new net.minecraft.util.math.Box(base.add(0, 0, 18)).expand(10), e -> true).forEach(Entity::discard);
            Object[][] row = {{"KID_BOY", 0}, {"KID_BOY", 1}, {"KID_BOY", 2}, {"KID_GIRL", 0}, {"KID_GIRL", 1}, {"KID_GIRL", 2}, {"GUARD", 1}, {"GUARD_F", 2},
                    {"FARMER", 0}, {"BARD", 0}, {"LIBRARIAN", 0}, {"KEEPER", 0}, {"ASTERIAN", 0}, {"ASTERIAN_F", 1}, {"ASTERIAN", 2}};
            for (int i = 0; i < row.length; i++) {
                var k = com.blockhaven.starfall.village.Folk.valueOf((String) row[i][0]);
                var e = com.blockhaven.starfall.village.StarFolkEntity.spawn(w, k, (Integer) row[i][1], base.add(-7 + i, 0, 18), base);
                e.setAiDisabled(true);
                e.refreshPositionAndAngles(base.getX() - 6.5 + i, base.getY(), base.getZ() + 18.5, 0f, 0f);
                e.setHeadYaw(0f);
                e.setBodyYaw(0f);
            }
        }));
        step(30, () -> shot("w_31_new_folk"));
        // диалог с задачей
        step(1, () -> { mc.options.hudHidden = false; lookAt(2.5, 1.6, 21.5, 2.5, 1.5, 18.5); });
        step(15, () -> {
            for (Entity e : mc.world.getEntities()) {
                if (e instanceof com.blockhaven.starfall.village.StarFolkEntity f && f.getKind() == com.blockhaven.starfall.village.Folk.BARD) {
                    mc.interactionManager.interactEntity(mc.player, f, net.minecraft.util.Hand.MAIN_HAND);
                }
            }
        });
        step(60, () -> shot("w_32_dialogue"));
        step(1, () -> ClientPlayNetworking.send(new com.blockhaven.starfall.saga.Dialogue.Choose(farm(mc), "quest:bard_string")));
        step(60, () -> shot("w_33_dialogue_quest"));
        step(1, () -> ClientPlayNetworking.send(new com.blockhaven.starfall.saga.Dialogue.Choose(farm(mc), "accept:bard_string")));
        step(30, () -> { mc.setScreen(null); clearChat(); });
        step(1, () -> lookAt(-3, 1.8, 24, 0, 2.2, 18));
        step(30, () -> shot("w_34_quest_marks"));
        // журнал: рецепт врат, задания
        step(1, () -> onServer(sp -> {
            var d = com.blockhaven.starfall.StarfallState.get(sp.getServer()).of(sp.getUuid());
            d.constellations = 7;
            com.blockhaven.starfall.SfNet.sync(sp, false);
        }));
        step(10, () -> { setSpread(8); mc.setScreen(new com.blockhaven.starfall.client.JournalScreen()); });
        step(20, () -> shot("w_35_journal_gate"));
        step(1, () -> { setSpread(9); mc.setScreen(new com.blockhaven.starfall.client.JournalScreen()); });
        step(20, () -> shot("w_36_journal_asteria_quests"));
        step(1, () -> { mc.setScreen(null); mc.options.hudHidden = true; });
        // Звёздные врата у деревни
        step(1, () -> onServer(sp -> {
            var w = sp.getServerWorld();
            var gp = base.add(8, 0, 9);
            var st = com.blockhaven.starfall.saga.SagaContent.STAR_GATE.getDefaultState().with(com.blockhaven.starfall.saga.StarGateBlock.FACING, net.minecraft.util.math.Direction.SOUTH);
            w.setBlockState(gp, st);
            com.blockhaven.starfall.saga.StarGateBlock.tryOpen(w, gp, st, sp);
        }));
        step(1, () -> lookAt(8, 2.5, 16, 8, 3, 9));
        step(60, () -> shot("w_37_star_gate"));
        // в Астерию
        step(1, () -> { serverCmd("difficulty normal"); onServer(com.blockhaven.starfall.saga.Saga::goAsteria); });
        step(100, () -> { base = com.blockhaven.starfall.village.Asteria.center(); mc.options.hudHidden = false; });
        step(40, () -> shot("w_40_asteria_arrival"));
        step(1, () -> mc.options.hudHidden = true);
        views(new String[][]{
                {"w_41_asteria_overview", "70", "50", "80", "0", "8", "0"},
                {"w_42_asteria_side", "-110", "10", "20", "0", "-5", "0"},
                {"w_43_asteria_top", "0", "110", "40", "0", "0", "0"},
                {"w_44_spire", "0", "6", "30", "0", "22", "0"},
                {"w_45_keeper_hall", "0", "2", "5.3", "0", "1", "-3"},
                {"w_46_lighthouse", "38", "14", "-34", "59", "16", "-59"},
                {"w_47_bridge", "30", "4", "30", "52", "6", "52"},
                {"w_48_gate_home", "0", "3", "36", "0", "3", "46"},
                {"w_49_streets", "-12", "6", "26", "-30", "3", "10"},
        }, 140);
        step(1, () -> lookAt(0, 2, 5.3, 0, 1, 1));
        step(20, () -> {
            mc.options.hudHidden = false;
            for (Entity e : mc.world.getEntities()) {
                if (e instanceof com.blockhaven.starfall.village.StarFolkEntity f && f.getKind() == com.blockhaven.starfall.village.Folk.KEEPER) {
                    mc.interactionManager.interactEntity(mc.player, f, net.minecraft.util.Hand.MAIN_HAND);
                }
            }
        });
        step(40, () -> ClientPlayNetworking.send(new com.blockhaven.starfall.saga.Dialogue.Choose(keeperId(mc), "story")));
        step(200, () -> shot("w_50_keeper_story"));
        step(1, () -> { mc.setScreen(null); mc.options.hudHidden = true; clearChat(); });
        // маяки — зажечь и посмотреть на лучи, Тень
        step(1, () -> onServer(sp -> {
            var w = sp.getServerWorld();
            var ac = com.blockhaven.starfall.village.Asteria.center();
            for (var q : net.minecraft.util.math.BlockPos.iterate(ac.add(-75, 10, -75), ac.add(75, 24, 75))) {
                var bs = w.getBlockState(q);
                if (bs.isOf(com.blockhaven.starfall.saga.SagaContent.ASTERIA_BEACON) && !bs.get(com.blockhaven.starfall.saga.AsteriaBeaconBlock.LIT))
                    com.blockhaven.starfall.saga.AsteriaBeaconBlock.light(w, q.toImmutable(), bs, sp);
            }
        }));
        step(40, () -> faceShadow(9, 4));
        step(40, () -> shot("w_51_shadow"));
        step(1, () -> faceShadow(5, 1.5));
        step(25, () -> { mc.options.hudHidden = false; shot("w_52_shadow_close"); });
        step(1, () -> { mc.options.hudHidden = true; lookAt(80, 30, 90, 0, 20, 0); });
        step(80, () -> shot("w_53_beacon_beams"));
        step(1, () -> onServer(sp -> sp.getServerWorld().getEntitiesByClass(com.blockhaven.starfall.saga.ShadowEntity.class,
                new net.minecraft.util.math.Box(com.blockhaven.starfall.village.Asteria.center()).expand(100), e -> true)
                .forEach(e -> { e.setHealth(1); e.damage(sp.getDamageSources().playerAttack(sp), 30); })));
        step(60, () -> { lookAt(70, 40, 80, 0, 30, 0); });
        step(80, () -> shot("w_54_asteria_saved"));
        step(1, () -> lookAt(22, 52, 22, 0, 50, 0));
        step(60, () -> shot("w_55_heart_star"));
        step(5, mc::scheduleStop);
    }

    /** Камера перед Тенью: на расстоянии dist, выше на up, смотрим ей в грудь. */
    private static void faceShadow(double dist, double up) {
        onServer(sp -> {
            var list = sp.getServerWorld().getEntitiesByClass(com.blockhaven.starfall.saga.ShadowEntity.class,
                    new net.minecraft.util.math.Box(com.blockhaven.starfall.village.Asteria.center()).expand(100), e -> true);
            if (list.isEmpty()) { TestHarness.LOG.error("Тени нет"); return; }
            var e = list.get(0);
            e.setAiDisabled(true);
            // со стороны арки прибытия (юг): там прямая аллея
            var dir = new net.minecraft.util.math.Vec3d(0, 0, 1);
            double x = e.getX() + dir.x * dist, z = e.getZ() + dir.z * dist, y = e.getY() + up;
            serverCmd(String.format(java.util.Locale.ROOT, "tp @s %.2f %.2f %.2f facing %.2f %.2f %.2f", x, y, z, e.getX(), e.getY() + 1.8, e.getZ()));
        });
    }

    private static int farm(MinecraftClient mc) {
        for (Entity e : mc.world.getEntities())
            if (e instanceof com.blockhaven.starfall.village.StarFolkEntity f && f.getKind() == com.blockhaven.starfall.village.Folk.BARD && f.squaredDistanceTo(mc.player) < 100) return f.getId();
        return -1;
    }

    private static int keeperId(MinecraftClient mc) {
        for (Entity e : mc.world.getEntities())
            if (e instanceof com.blockhaven.starfall.village.StarFolkEntity f && f.getKind() == com.blockhaven.starfall.village.Folk.KEEPER) return f.getId();
        return -1;
    }

    private static void setSpread(int n) {
        try {
            var f = com.blockhaven.starfall.client.JournalScreen.class.getDeclaredField("spread");
            f.setAccessible(true);
            f.setInt(null, n);
        } catch (Exception e) { TestHarness.LOG.error("spread", e); }
    }

    private static void logC() {
        MinecraftClient.getInstance().world.getEntities().forEach(e -> {
            if (e instanceof com.blockhaven.heartbound.CompanionEntity c)
                TestHarness.LOG.info("SWIMCLIENT {} swim={} water={} ground={} d={}", c.getPersona(), c.clientSwim, c.isTouchingWater(), c.isOnGround(), c.getX() - c.prevX);
        });
        var s = MinecraftClient.getInstance().getServer();
        s.execute(() -> s.getWorlds().forEach(w -> w.iterateEntities().forEach(e -> {
            if (e instanceof com.blockhaven.heartbound.CompanionEntity c)
                TestHarness.LOG.info("SWIMC {} pos={} water={} sub={} anim={} goals={} vel={}", c.getPersona(), c.getPos(), c.isTouchingWater(), c.isSubmergedInWater(), c.getAnim(), c.runningGoals(), c.getVelocity());
        })));
    }

    private void quick() {
        MinecraftClient mc = MinecraftClient.getInstance();
        step(30, () -> { setAffection("lira", 100); setAffection("kai", 100); placeInFront(1.2, -1.2, 4.0); });
        // ---- поиск руды: метка над чатом ----
        step(5, () -> { serverCmd("setblock ~-5 ~-3 ~8 iron_ore"); serverCmd("setblock ~-6 ~-3 ~8 iron_ore"); });
        step(5, () -> act("lira", "find", "iron"));
        step(15, () -> shot("hb_21_find_iron"));
        // ---- постройки ----
        step(5, () -> { act("lira", "build", "cottage"); act("kai", "build", "tower"); });
        step(1600, () -> { clearChat(); serverCmd("execute at @e[type=heartbound:lira,limit=1] run tp @s ~-14 ~12 ~-14 -45 32"); });
        step(40, () -> shot("hb_25_cottage_tower"));
        step(1, () -> serverCmd("execute at @e[type=heartbound:lira,limit=1] run tp @s ~16 ~10 ~16 135 30"));
        step(40, () -> shot("hb_26_cottage_tower_2"));
        // ---- упавшая звезда на открытом месте ----
        step(1, () -> {
            serverCmd("tp @s 40 -60 40 0 20");
            serverCmd("setblock 40 -60 43 starfall:fallen_star");
            serverCmd("fill 39 -61 42 41 -61 44 coarse_dirt");
        });
        step(40, () -> shot("sf_01_fallen_star"));
        step(1, () -> serverCmd("time set 18000"));
        step(40, () -> shot("sf_02_fallen_star_night"));
        // ---- журнал ----
        step(1, () -> serverCmd("starfall journal"));
        step(15, () -> shot("sf_10_journal_1"));
        for (int i = 2; i <= 8; i++) {
            int n = i;
            step(1, () -> mc.currentScreen.keyPressed(262, 0, 0));
            step(8, () -> shot("sf_10_journal_" + n));
        }
        // ---- все созвездия горят ----
        step(1, () -> {
            var s = mc.getServer();
            s.execute(() -> {
                var sp = s.getPlayerManager().getPlayerList().get(0);
                com.blockhaven.starfall.StarfallState.get(s).of(sp.getUuid()).constellations = 7;
                com.blockhaven.starfall.SfNet.sync(sp, false);
            });
            mc.setScreen(null);
            clearChat();
        });
        float[][] views = {{-160, -62}, {-55, -40}, {5, -55}, {60, -66}, {-90, -45}};
        String[] names = {"lyra", "orion", "ursa", "cygnus", "east_wide"};
        for (int i = 0; i < views.length; i++) {
            float[] v = views[i];
            String n = names[i];
            step(5, () -> { mc.player.setYaw(v[0]); mc.player.setPitch(v[1]); });
            step(15, () -> shot("sf_2" + "_sky_" + n));
        }
        step(1, () -> serverCmd("starfall journal"));
        step(10, () -> mc.currentScreen.keyPressed(263, 0, 0));
        for (int i = 0; i < 8; i++) step(1, () -> mc.currentScreen.keyPressed(263, 0, 0));
        step(1, () -> { for (int k = 0; k < 3; k++) mc.currentScreen.keyPressed(262, 0, 0); });
        step(10, () -> shot("sf_11_journal_map_lit"));
        step(1, () -> mc.currentScreen.keyPressed(262, 0, 0));
        step(10, () -> shot("sf_13_journal_lyra_lit"));
        step(1, () -> { for (int k = 0; k < 4; k++) mc.currentScreen.keyPressed(262, 0, 0); });
        step(10, () -> shot("sf_12_journal_bridge"));
        step(5, mc::scheduleStop);
    }
}
