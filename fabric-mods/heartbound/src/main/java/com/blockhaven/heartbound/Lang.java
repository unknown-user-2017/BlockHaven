package com.blockhaven.heartbound;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.random.Random;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Тексты мода на двух языках (assets/heartbound/texts/ru.json и en.json).
 * Язык выбирается в настройках: auto (как в игре) / ru / en.
 * В строках можно писать [мужской|женский] — подставится по тому, как обращаться к игроку.
 */
public final class Lang {
    private static final Map<String, JsonObject> BUNDLES = new HashMap<>();
    private static final Pattern GENDER = Pattern.compile("\\[([^\\[\\]|]*)\\|([^\\[\\]|]*)\\]");
    /** Язык клиента (заполняется клиентской частью мода; на сервере — null). */
    public static Supplier<String> clientLanguage = () -> null;

    private Lang() {}

    private static JsonObject bundle(String lang) {
        return BUNDLES.computeIfAbsent(lang, l -> {
            try (InputStream in = Lang.class.getResourceAsStream("/assets/heartbound/texts/" + l + ".json")) {
                if (in == null) return new JsonObject();
                return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (Exception e) {
                HeartboundMod.LOGGER.error("Не удалось загрузить тексты {}", l, e);
                return new JsonObject();
            }
        });
    }

    /** "ru" или "en" по коду языка Minecraft (ru_ru, uk_ua, be_by → ru). */
    public static String normalize(String mcLang) {
        if (mcLang == null) return "en";
        String l = mcLang.toLowerCase(Locale.ROOT);
        return l.startsWith("ru") || l.startsWith("uk") || l.startsWith("be") || l.startsWith("kk") ? "ru" : "en";
    }

    /** Язык для игрока на сервере. */
    public static String of(ServerPlayerEntity player) {
        String cfg = HeartboundConfig.get().language;
        if ("ru".equals(cfg) || "en".equals(cfg)) return cfg;
        String client = null;
        try {
            if (player != null && player.getClientOptions() != null) client = player.getClientOptions().language();
        } catch (Exception ignored) {
        }
        return normalize(client);
    }

    /** Язык интерфейса на клиенте. */
    public static String client() {
        String cfg = HeartboundConfig.get().language;
        if ("ru".equals(cfg) || "en".equals(cfg)) return cfg;
        return normalize(clientLanguage.get());
    }

    private static JsonElement raw(String lang, String key) {
        JsonElement e = bundle(lang).get(key);
        if (e == null && !"en".equals(lang)) e = bundle("en").get(key);
        if (e == null && !"ru".equals(lang)) e = bundle("ru").get(key);
        return e;
    }

    public static boolean has(String key) {
        return raw("ru", key) != null;
    }

    public static List<String> list(String lang, String key) {
        JsonElement e = raw(lang, key);
        List<String> out = new ArrayList<>();
        if (e == null) out.add(key);
        else if (e.isJsonArray()) for (JsonElement x : (JsonArray) e) out.add(x.getAsString());
        else out.add(e.getAsString());
        return out;
    }

    /** Первый вариант строки. */
    public static String get(String lang, String key) {
        return list(lang, key).get(0);
    }

    /** Случайный вариант строки (если в файле массив). */
    public static String pick(String lang, String key, Random random) {
        List<String> l = list(lang, key);
        return l.get(random.nextInt(l.size()));
    }

    /** Подставляет род: g = 'm' (мужской), 'f' (женский), иначе — мужской. */
    public static String gender(String s, char g) {
        if (s.indexOf('[') < 0) return s;
        Matcher m = GENDER.matcher(s);
        StringBuilder sb = new StringBuilder();
        while (m.find()) m.appendReplacement(sb, Matcher.quoteReplacement(g == 'f' ? m.group(2) : m.group(1)));
        m.appendTail(sb);
        return sb.toString();
    }

    public static String format(String s, Object... args) {
        if (args.length == 0) return s;
        try {
            return String.format(Locale.ROOT, s, args);
        } catch (Exception e) {
            return s;
        }
    }

    // ---------- Удобные функции для сервера ----------

    public static char genderOf(ServerPlayerEntity p) {
        return p == null ? 'n' : HeartboundState.get(p.getServer()).gender(p.getUuid());
    }

    /** Строка для игрока: его язык, его род, подстановки. */
    public static String tr(ServerPlayerEntity p, String key, Object... args) {
        return format(gender(get(of(p), key), genderOf(p)), args);
    }

    /** Случайная строка для игрока. */
    public static String line(ServerPlayerEntity p, Random r, String key, Object... args) {
        return format(gender(pick(of(p), key, r), genderOf(p)), args);
    }

    // ---------- Для клиента ----------

    /** Строка интерфейса на языке клиента (род — из настроек). */
    public static String ui(String key, Object... args) {
        return format(gender(get(client(), key), HeartboundConfig.get().gender.isEmpty() ? 'n' : HeartboundConfig.get().gender.charAt(0)), args);
    }

    public static List<String> uiList(String key) {
        List<String> out = new ArrayList<>();
        char g = HeartboundConfig.get().gender.isEmpty() ? 'n' : HeartboundConfig.get().gender.charAt(0);
        for (String s : list(client(), key)) out.add(gender(s, g));
        return out;
    }
}
