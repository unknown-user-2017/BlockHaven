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
    public int timeoutSeconds = 180;
    /** Сколько последних реплик спутник помнит в разговоре. */
    public int maxHistory = 14;
    /** Спутник иногда сам что-то говорит (ночь, дождь, ранен и т.п.). */
    public boolean ambientChatter = true;
    /** Язык мода: auto (как в игре), ru, en. */
    public String language = "auto";
    /** Как обращаться к игроку: m (он), f (она), "" — спросить при выборе спутника. */
    public String gender = "";
    /** Спутник при первом входе в мир: ask (показать окно выбора), lira, kai, both. */
    public String startCompanion = "ask";
    /** Какие реплики дублировать в чат: all, important (разговоры и воспоминания), none (только облачка). */
    public String chatLines = "important";
    /** Тонкие руки (как у Alex) у скина. */
    /** Кат-сцены (камера сбоку) для объятий, поцелуев и танцев. */
    public boolean cutscenes = true;
    public boolean liraSlim = false;
    public boolean kaiSlim = false;
    /** Версия встроенных скинов: при смене скинов в моде руки сбрасываются под них. */
    public int skinsVersion = 0;
    private static final int SKINS_VERSION = 2;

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
                if (instance != null) {
                    if (instance.language == null) instance.language = "auto";
                    if (instance.gender == null) instance.gender = "";
                    if (instance.startCompanion == null) instance.startCompanion = "ask";
                    if (instance.chatLines == null) instance.chatLines = "important";
                    if (instance.timeoutSeconds < 120) instance.timeoutSeconds = 180;
                    if (instance.ollamaUrl == null || instance.ollamaUrl.isBlank()) instance.ollamaUrl = "http://localhost:11434";
                    if (instance.model == null || instance.model.isBlank()) instance.model = "qwen2.5:7b";
                }
            }
        } catch (Exception e) {
            HeartboundMod.LOGGER.warn("Не удалось прочитать heartbound.json, использую настройки по умолчанию", e);
        }
        if (instance == null) instance = new HeartboundConfig();
        if (instance.skinsVersion < SKINS_VERSION) {
            // В 2.0.1 встроены новые скины Лиры и Кая — у обоих широкие руки.
            instance.liraSlim = false;
            instance.kaiSlim = false;
            instance.skinsVersion = SKINS_VERSION;
        }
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
