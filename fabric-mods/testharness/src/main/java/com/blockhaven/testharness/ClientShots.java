package com.blockhaven.testharness;

import com.blockhaven.heartbound.CompanionEntity;
import com.blockhaven.heartbound.client.CompanionMenuScreen;
import com.blockhaven.heartbound.client.OllamaSettingsScreen;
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

    private void plan() {
        MinecraftClient mc = MinecraftClient.getInstance();
        step(0, () -> shot("01_title"));
        step(1, () -> mc.setScreen(new OllamaSettingsScreen(mc.currentScreen)));
        step(15, () -> shot("02_ollama_settings"));
        step(1, () -> mc.setScreen(new BuddyScreen(new TitleScreen())));
        step(15, () -> shot("03_buddy_menu"));
        step(1, () -> mc.setScreen(new StarfallScreen(new TitleScreen())));
        step(15, () -> shot("04_starfall_menu"));
        step(1, () -> {
            mc.setScreen(new TitleScreen());
            LevelInfo info = new LevelInfo("shots", GameMode.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), DataConfiguration.SAFE_MODE);
            mc.createIntegratedServerLoader().createAndStart("shots", info, new GeneratorOptions(20261220L, false, false),
                    WorldPresets::createDemoOptions, new TitleScreen());
        });
        // ждём, пока мир загрузится
        step(20, this::waitForWorld);
    }

    private void waitForWorld() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null || mc.currentScreen != null) {
            steps.addFirst(new Step(20, this::waitForWorld));
            return;
        }
        step(100, () -> {
            serverCmd("time set 6000");
            serverCmd("weather clear");
            serverCmd("gamerule doDaylightCycle false");
            serverCmd("gamerule doWeatherCycle false");
            serverCmd("tp @s ~ ~ ~ 0 15");
            serverCmd("fill ~-10 ~ ~-4 ~10 ~20 ~16 air");
            serverCmd("fill ~-10 ~-1 ~-4 ~10 ~-1 ~16 grass_block");
            serverCmd("fill ~-10 ~ ~16 ~10 ~ ~16 poppy");
            mc.player.networkHandler.sendChatCommand("companion summon lira");
            mc.player.networkHandler.sendChatCommand("companion summon kai");
        });
        step(30, () -> {
            serverCmd("companion affection 30");
            serverCmd("execute as @e[type=heartbound:lira] run tp @s ^-1.2 ^ ^3.5 facing entity @p");
            serverCmd("execute as @e[type=heartbound:kai] run tp @s ^1.2 ^ ^3.5 facing entity @p");
            serverCmd("execute at @e[type=heartbound:lira] run tp @e[type=heartbound:lira] ~ ~ ~ facing entity @p");
            serverCmd("execute at @e[type=heartbound:kai] run tp @e[type=heartbound:kai] ~ ~ ~ facing entity @p");
        });
        step(5, () -> {
            // ставим спутников точно перед камерой
            var p = mc.player;
            var s = mc.getServer();
            s.execute(() -> {
                var sw = s.getOverworld();
                for (Entity e : sw.iterateEntities()) {
                    if (e instanceof CompanionEntity c) {
                        boolean lira = c.getPersona().id.equals("lira");
                        double x = p.getX() + (lira ? 1.1 : -1.1), z = p.getZ() + 3.2;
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
        });
        step(15, () -> shot("05_companions_day"));
        step(1, () -> mc.player.networkHandler.sendChatCommand("companion stay kai"));
        step(30, () -> shot("05b_kai_sitting"));
        step(1, () -> mc.player.networkHandler.sendChatMessage("@Лира привет! Расскажи, откуда ты?"));
        step(70, () -> shot("06_chat_with_lira"));
        step(1, () -> mc.setScreen(new CompanionMenuScreen(null)));
        step(15, () -> shot("07_companion_menu_J"));
        step(1, () -> mc.setScreen(new GameMenuScreen(true)));
        step(15, () -> shot("08_pause_menu"));
        step(1, () -> {
            mc.setScreen(null);
            serverCmd("time set 15000");
            BlockPos base = mc.player.getBlockPos();
            var s = mc.getServer();
            s.execute(() -> {
                var sw = s.getOverworld();
                BlockPos a = sw.getTopPosition(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, base.add(-2, 0, 7));
                BlockPos f = sw.getTopPosition(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, base.add(2, 0, 7));
                sw.setBlockState(a, ModContent.STAR_ALTAR.getDefaultState());
                sw.setBlockState(f, ModContent.FALLEN_STAR.getDefaultState());
            });
            mc.player.setYaw(0f);
            mc.player.setPitch(-5f);
        });
        step(60, () -> shot("09_night_altar_star"));
        step(1, () -> mc.player.networkHandler.sendChatCommand("starfall progress"));
        step(10, () -> shot("10_starfall_journal"));
        step(1, () -> mc.player.networkHandler.sendChatCommand("sb where"));
        step(10, () -> shot("11_buddy_where"));
        step(1, () -> {
            serverCmd("time set 6000");
            serverCmd("tp @e[type=heartbound:lira] ~-6 ~ ~-3");
            serverCmd("tp @e[type=heartbound:kai] ~6 ~ ~-3");
            serverCmd("setblock ~-1 ~ ~3 starfall:star_altar");
            serverCmd("setblock ~1 ~ ~3 starfall:fallen_star");
            serverCmd("item replace entity @s hotbar.0 with starfall:star_dust 16");
            serverCmd("item replace entity @s hotbar.1 with starfall:star_shard 4");
            serverCmd("item replace entity @s hotbar.2 with starfall:wishing_star 2");
            serverCmd("item replace entity @s hotbar.3 with starfall:celestial_amulet");
            serverCmd("item replace entity @s hotbar.4 with starfall:star_altar");
            serverCmd("item replace entity @s hotbar.5 with starfall:fallen_star");
            serverCmd("item replace entity @s hotbar.6 with minecraft:air");
            mc.player.getInventory().selectedSlot = 2;
            mc.player.setYaw(0f);
            mc.player.setPitch(35f);
        });
        step(40, () -> { mc.inGameHud.getChatHud().clear(false); });
        step(5, () -> shot("12_starfall_blocks_items"));
        step(5, mc::scheduleStop);
    }
}
