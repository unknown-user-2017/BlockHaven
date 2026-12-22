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
            if (el instanceof net.minecraft.client.gui.widget.ButtonWidget b && b.getMessage().getString().equals(label)) {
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
    private static final boolean QUICK = "sf".equals(System.getenv("SHOTS")) || SWIM;

    private void plan() {
        MinecraftClient mc = MinecraftClient.getInstance();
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
                        r -> r.get(net.minecraft.registry.RegistryKeys.WORLD_PRESET).entryOf(WorldPresets.FLAT).value().createDimensionsRegistryHolder(),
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
