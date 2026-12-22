package com.blockhaven.starfall;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Настройки: config/starfall.json. Меняются в меню мода. */
public class StarfallConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("starfall.json");

    /** Падают ли звёзды вообще. */
    public boolean meteorsEnabled = true;
    /** 0 — редко, 1 — обычно, 2 — часто. */
    public int frequency = 1;
    /** Шанс звездопада в начале ночи, %. */
    public int showerChance = 25;
    /** Красивые следы звёзд на ночном небе. */
    public boolean skyStreaks = true;
    /** Опалённая земля (крупнозернистая земля и магма) вокруг упавшей звезды. */
    public boolean scorchedGround = true;
    /** Выдавать «Дневник астронома» при первом входе. */
    public boolean giveBookOnJoin = true;
    /** Строить звёздную деревню на месте появления в новом мире. */
    public boolean starVillage = true;

    private static StarfallConfig instance;

    public static StarfallConfig get() {
        if (instance == null) load();
        return instance;
    }

    public int meteorChance(boolean shower) {
        if (shower) return frequency == 0 ? 140 : frequency == 1 ? 70 : 35;
        return frequency == 0 ? 900 : frequency == 1 ? 420 : 160;
    }

    public static void load() {
        try {
            if (Files.exists(FILE)) {
                try (Reader r = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
                    instance = GSON.fromJson(r, StarfallConfig.class);
                }
            }
        } catch (Exception e) {
            StarfallMod.LOGGER.warn("Не удалось прочитать starfall.json", e);
        }
        if (instance == null) instance = new StarfallConfig();
        save();
    }

    public static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            try (Writer w = Files.newBufferedWriter(FILE, StandardCharsets.UTF_8)) {
                GSON.toJson(instance, w);
            }
        } catch (Exception e) {
            StarfallMod.LOGGER.warn("Не удалось сохранить starfall.json", e);
        }
    }
}
