package com.blockhaven.heartbound;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Настройки мода: config/heartbound.json */
public class HeartboundConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("heartbound.json");

    /** Включить разговоры через Ollama. Если выключено — спутник отвечает заготовленными фразами. */
    public boolean ollamaEnabled = true;
    /** Адрес Ollama. Для одиночной игры это твой компьютер. */
    public String ollamaUrl = "http://localhost:11434";
    /** Модель. Если её нет — мод сам возьмёт первую установленную. */
    public String model = "qwen2.5:7b";
    public double temperature = 0.85;
    public int timeoutSeconds = 90;
    /** Сколько последних реплик спутник помнит в разговоре. */
    public int maxHistory = 14;
    /** Спутник иногда сам что-то говорит (ночь, дождь, ранен и т.п.). */
    public boolean ambientChatter = true;

    private static HeartboundConfig instance;

    public static HeartboundConfig get() {
        if (instance == null) load();
        return instance;
    }

    public static void load() {
        try {
            if (Files.exists(FILE)) {
                try (Reader r = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
                    instance = GSON.fromJson(r, HeartboundConfig.class);
                }
            }
        } catch (Exception e) {
            HeartboundMod.LOGGER.warn("Не удалось прочитать heartbound.json, использую настройки по умолчанию", e);
        }
        if (instance == null) instance = new HeartboundConfig();
        save();
    }

    public static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            try (Writer w = Files.newBufferedWriter(FILE, StandardCharsets.UTF_8)) {
                GSON.toJson(instance, w);
            }
        } catch (Exception e) {
            HeartboundMod.LOGGER.warn("Не удалось сохранить heartbound.json", e);
        }
    }
}
