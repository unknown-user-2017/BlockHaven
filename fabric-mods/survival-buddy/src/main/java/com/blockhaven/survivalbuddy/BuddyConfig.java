package com.blockhaven.survivalbuddy;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Настройки: config/survivalbuddy.json. Меняются в меню мода. */
public class BuddyConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("survivalbuddy.json");

    // Игровые функции (для всего мира; у каждого игрока ещё есть /sb toggle)
    public boolean treeFelling = true;
    public boolean veinMining = true;
    public boolean harvest = true;
    public boolean warnings = true;
    public int maxTreeLogs = 200;
    public int maxVeinOres = 48;

    // HUD
    public boolean hudEnabled = true;
    /** 0 — слева сверху, 1 — справа сверху, 2 — слева снизу, 3 — справа снизу. */
    public int hudCorner = 0;
    public boolean hudShowDirection = true;
    public boolean hudShowTime = true;
    public boolean hudShowBiome = true;

    private static BuddyConfig instance;

    public static BuddyConfig get() {
        if (instance == null) load();
        return instance;
    }

    public static void load() {
        try {
            if (Files.exists(FILE)) {
                try (Reader r = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
                    instance = GSON.fromJson(r, BuddyConfig.class);
                }
            }
        } catch (Exception e) {
            SurvivalBuddyMod.LOGGER.warn("Не удалось прочитать survivalbuddy.json", e);
        }
        if (instance == null) instance = new BuddyConfig();
        save();
    }

    public static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            try (Writer w = Files.newBufferedWriter(FILE, StandardCharsets.UTF_8)) {
                GSON.toJson(instance, w);
            }
        } catch (Exception e) {
            SurvivalBuddyMod.LOGGER.warn("Не удалось сохранить survivalbuddy.json", e);
        }
    }
}
