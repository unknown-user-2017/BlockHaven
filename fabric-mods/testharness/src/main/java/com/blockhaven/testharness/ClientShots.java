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

    private void plan() {
        MinecraftClient mc = MinecraftClient.getInstance();
        var cfg = HeartboundConfig.get();
        cfg.language = "ru";
        cfg.startCompanion = "ask";
        cfg.gender = "f";
        cfg.chatLines = "important";
        step(0, () -> shot("01_title"));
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
        scene("cheek_kiss", 64, 26);
        scene("hug_behind", 80, 30);
        scene("slow_dance", 220, 50, 120);
        scene("twirl", 76, 30);
        scene("slap", 64, 22, 40);
        scene("tickle", 70, 30);
        scene("boop", 44, 20);
        scene("high_five", 36, 14);
        scene("handshake", 54, 22);
        scene("pat", 70, 30);
        scene("sit_together", 240, 60);
        scene("stargaze", 260, 70);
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
        // ---- домик ----
        step(60, () -> {
            setAffection("lira", 100);
            act("lira", "task", "house");
        });
        step(900, () -> {
            act("lira", "sit", "");
            act("kai", "sit", "");
            serverCmd("tp @e[type=heartbound:lira] ~-3 ~ ~2");
            serverCmd("tp @e[type=heartbound:kai] ~-2 ~ ~2");
            serverCmd("tp @s ~-9 ~5 ~-4 -35 22");
            clearChat();
        });
        step(30, () -> shot("hb_16_house"));
        step(1, () -> serverCmd("tp @s ~6 ~-4 ~2 0 12"));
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
}
