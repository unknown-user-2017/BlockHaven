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
    /** Кат-сцены (камера сбоку) для объятий, поцелуев и танцев. */
    public boolean cutscenes = true;
    /** Писать спутнику в обычный чат (T) без имени, если он рядом. */
    public boolean chatViaT = true;
    /** Самостоятельность: подарки, походы за ресурсами, постройки (на высокой симпатии). */
    public boolean autonomy = true;
    /** Спутники иногда рассказывают о звёздах и прошлом (лор). */
    public boolean loreStories = true;
    /** Необязательные задания от спутников. */
    public boolean quests = true;
    /** Озвучка реплик: off, auto (Piper → голос системы), piper, system. */
    public String voice = "auto";
    /** Громкость озвучки, 0..1. */
    public double voiceVolume = 1.0;
    /** Скорость речи: 0.5..2. */
    public double voiceSpeed = 1.0;
    /** Разрешить скачать Piper и голоса (~60–120 МБ) при первом включении. */
    public boolean voiceDownload = true;
    /** Озвучивать и мысли спутника (курсивные реплики), а не только ответы. */
    public boolean voiceThoughts = true;
    /** Тон голоса: 1 — как есть, больше — выше и звонче (темп речи не меняется). */
    public double liraPitch = 1.14;
    /** Спутники садятся в лодку к игроку или плывут рядом на своей. */
    public boolean companionBoats = true;
    /** Спутник ложится рядом, когда ты спишь (с ♥50). */
    public boolean sleepTogether = true;
    /** Озвучивать жителей звёздной деревни. */
    public boolean voiceFolk = true;
    /** Сами подходят обнять, поцеловать, взять за руку… (решает «режиссёр»). */
    public boolean autoRomance = true;
    /** Звёздный главный экран вместо обычного. */
    public boolean starTitle = true;
    /** Жители, у которых взято задание, светятся контуром (золотым — собираешь, зелёным — можно сдавать). */
    public boolean questGlow = true;
    /** Режиссёр событий: off | rare | normal | often. */
    public String director = "normal";
    /** Режиссёр может устроить засаду мобов (с наградой). */
    public boolean directorDanger = true;
    public double kaiPitch = 1.0;
    /** Голоса Piper (файлы .onnx); пусто — по умолчанию для языка. */
    public String liraVoice = "";
    public String kaiVoice = "";
    /** Адрес, откуда качать Piper и голоса. */
    public String piperUrl = "https://github.com/rhasspy/piper/releases/download/2023.11.14-2/";
    public String voicesUrl = "https://huggingface.co/rhasspy/piper-voices/resolve/v1.0.0/";
    /** Тонкие руки (как у Alex) у скина. */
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
