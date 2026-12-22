package com.blockhaven.heartbound;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/** Маленький клиент для локальной Ollama (https://ollama.com). Работает асинхронно, игру не тормозит. */
public final class OllamaClient {
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .version(HttpClient.Version.HTTP_1_1)
            .proxy(HttpClient.Builder.NO_PROXY)
            .build();

    public record Message(String role, String content) {}

    /** Понятная человеку ошибка (ключ текста + аргумент). */
    public static final class OllamaException extends RuntimeException {
        public final String key;
        public final String arg;

        OllamaException(String key, String arg) {
            super(key + ": " + arg);
            this.key = key;
            this.arg = arg == null ? "" : arg;
        }
    }

    /** Модель «думает» (qwen3, deepseek-r1…) — тогда просим её не думать вслух. Если Ollama старая и не понимает — запоминаем. */
    private static volatile boolean thinkFlagSupported = true;

    private OllamaClient() {}

    /** Адрес без слэша в конце; localhost → 127.0.0.1 (Ollama слушает IPv4, а Windows иногда идёт на IPv6). */
    public static String normalize(String url) {
        String b = url == null ? "" : url.trim();
        if (b.isEmpty()) b = "http://127.0.0.1:11434";
        if (!b.startsWith("http://") && !b.startsWith("https://")) b = "http://" + b;
        while (b.endsWith("/")) b = b.substring(0, b.length() - 1);
        if (b.endsWith("/api")) b = b.substring(0, b.length() - 4);
        b = b.replace("://localhost", "://127.0.0.1").replace("://0.0.0.0", "://127.0.0.1");
        if (!b.matches("https?://[^/]+:\\d+.*") && !b.startsWith("https://")) b = b + ":11434";
        return b;
    }

    private static String base() {
        return normalize(HeartboundConfig.get().ollamaUrl);
    }

    /** Список установленных моделей (ollama list). */
    public static CompletableFuture<List<String>> listModels() {
        return listModels(base());
    }

    /** То же, но по указанному адресу (для кнопки «Проверить» в меню). */
    public static CompletableFuture<List<String>> listModels(String baseUrl) {
        return reach(baseUrl, OllamaClient::rawList);
    }

    private static CompletableFuture<List<String>> rawList(String baseUrl) {
        URI uri;
        try {
            uri = URI.create(normalize(baseUrl) + "/api/tags");
        } catch (IllegalArgumentException e) {
            return CompletableFuture.failedFuture(new OllamaException("ollama.err.url", baseUrl));
        }
        HttpRequest req = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(10)).GET().build();
        return HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)).thenApply(resp -> {
            if (resp.statusCode() != 200) throw new OllamaException("ollama.err.http", resp.statusCode() + " " + shorten(resp.body()));
            List<String> names = new ArrayList<>();
            JsonObject root = JsonParser.parseString(resp.body()).getAsJsonObject();
            for (JsonElement el : root.getAsJsonArray("models")) {
                names.add(el.getAsJsonObject().get("name").getAsString());
            }
            return names;
        }).exceptionally(err -> { throw wrap(err, normalize(baseUrl), 10); });
    }

    /** Модели, с которыми можно разговаривать (без моделей-«эмбеддингов»). */
    public static List<String> chatModels(List<String> all) {
        List<String> out = new ArrayList<>();
        for (String m : all) {
            String l = m.toLowerCase(Locale.ROOT);
            if (l.contains("embed") || l.contains("bge-") || l.contains("minilm") || l.contains("rerank")) continue;
            out.add(m);
        }
        return out;
    }

    /** Отправляет диалог в Ollama и возвращает ответ модели. Если модели нет — пробует первую установленную. */
    public static CompletableFuture<String> chat(List<Message> messages) {
        HeartboundConfig cfg = HeartboundConfig.get();
        String url = base();
        return chatWith(url, cfg.model, messages, cfg.timeoutSeconds).handle((reply, err) -> {
            if (err == null) return CompletableFuture.completedFuture(reply);
            Throwable cause = unwrap(err);
            if (cause instanceof OllamaException oe && (oe.key.equals("ollama.err.nomodel") || oe.key.equals("ollama.err.nochat"))) {
                return listModels(url).thenCompose(models -> {
                    List<String> usable = chatModels(models);
                    usable.remove(cfg.model);
                    if (usable.isEmpty()) throw new OllamaException("ollama.err.empty", "");
                    HeartboundMod.LOGGER.info("Модель {} не подходит, переключаюсь на {}", cfg.model, usable.get(0));
                    cfg.model = usable.get(0);
                    HeartboundConfig.save();
                    return chatWith(url, cfg.model, messages, cfg.timeoutSeconds);
                });
            }
            return CompletableFuture.<String>failedFuture(cause);
        }).thenCompose(f -> f);
    }

    /** Один запрос к /api/chat по указанному адресу и модели. */
    public static CompletableFuture<String> chatWith(String baseUrl, String model, List<Message> messages, int timeoutSeconds) {
        boolean think = thinkFlagSupported;
        return send(baseUrl, model, messages, timeoutSeconds, think).handle((reply, err) -> {
            if (err == null) return CompletableFuture.completedFuture(reply);
            Throwable cause = unwrap(err);
            // Старая Ollama не знает про "think" — повторяем без него.
            if (think && cause instanceof OllamaException oe && oe.key.equals("ollama.err.http")
                    && oe.arg.toLowerCase(Locale.ROOT).contains("think")) {
                thinkFlagSupported = false;
                return send(baseUrl, model, messages, timeoutSeconds, false);
            }
            // Модель всё равно ушла в размышления и не успела ответить — даём ей больше места.
            if (think && cause instanceof OllamaException oe && oe.key.equals("ollama.err.blank")) {
                return send(baseUrl, model, messages, timeoutSeconds, false);
            }
            return CompletableFuture.<String>failedFuture(cause);
        }).thenCompose(f -> f);
    }

    private static CompletableFuture<String> send(String baseUrl, String model, List<Message> messages, int timeoutSeconds, boolean noThink) {
        return reach(baseUrl, b -> rawSend(b, model, messages, timeoutSeconds, noThink));
    }

    private static CompletableFuture<String> rawSend(String baseUrl, String model, List<Message> messages, int timeoutSeconds, boolean noThink) {
        HeartboundConfig cfg = HeartboundConfig.get();
        String b = normalize(baseUrl);
        JsonObject body = new JsonObject();
        body.addProperty("model", model);
        body.addProperty("stream", false);
        if (noThink) body.addProperty("think", false);
        body.addProperty("keep_alive", "30m");
        JsonArray arr = new JsonArray();
        for (Message m : messages) {
            JsonObject o = new JsonObject();
            o.addProperty("role", m.role());
            o.addProperty("content", m.content());
            arr.add(o);
        }
        body.add("messages", arr);
        JsonObject options = new JsonObject();
        options.addProperty("temperature", cfg.temperature);
        options.addProperty("num_predict", noThink ? 300 : 900);
        body.add("options", options);

        HttpRequest req;
        try {
            req = HttpRequest.newBuilder(URI.create(b + "/api/chat"))
                    .timeout(Duration.ofSeconds(Math.max(20, timeoutSeconds)))
                    .header("Content-Type", "application/json; charset=utf-8")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
                    .build();
        } catch (IllegalArgumentException e) {
            return CompletableFuture.failedFuture(new OllamaException("ollama.err.url", baseUrl));
        }

        return HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)).thenApply(resp -> {
            String text = resp.body() == null ? "" : resp.body();
            String low = text.toLowerCase(Locale.ROOT);
            if (resp.statusCode() == 404 && low.contains("not found")) {
                throw new OllamaException("ollama.err.nomodel", model);
            }
            if (resp.statusCode() == 400 && low.contains("does not support chat")) {
                throw new OllamaException("ollama.err.nochat", model);
            }
            if (resp.statusCode() == 500 && (low.contains("memory") || low.contains("allocate"))) {
                throw new OllamaException("ollama.err.memory", model);
            }
            if (resp.statusCode() != 200) {
                throw new OllamaException("ollama.err.http", resp.statusCode() + " " + shorten(text));
            }
            JsonObject root = JsonParser.parseString(text).getAsJsonObject();
            JsonObject msg = root.getAsJsonObject("message");
            String content = msg != null && msg.has("content") && !msg.get("content").isJsonNull() ? msg.get("content").getAsString() : "";
            String reply = clean(content);
            if (reply.isBlank()) throw new OllamaException("ollama.err.blank", model);
            return reply;
        }).exceptionally(err -> { throw wrap(err, b, timeoutSeconds); });
    }

    // ---------- как достучаться до Ollama ----------

    /** Какой адрес на самом деле сработал (например, [::1] вместо 127.0.0.1). */
    private static final java.util.Map<String, String> WORKING = new java.util.concurrent.ConcurrentHashMap<>();

    private static boolean isConnectError(Throwable t) {
        return unwrap(t) instanceof OllamaException oe && oe.key.equals("ollama.err.connect");
    }

    private static boolean isLocal(String b) {
        String l = b.toLowerCase(Locale.ROOT);
        return l.contains("://127.0.0.1") || l.contains("://localhost") || l.contains("://[::1]");
    }

    /** Тот же адрес с другим «локальным» хостом: 127.0.0.1 → localhost → [::1]. */
    private static List<String> localVariants(String b) {
        String rest = b.replaceFirst("^https?://(\\[::1\\]|[^/:]+)", "");
        String scheme = b.startsWith("https://") ? "https://" : "http://";
        List<String> out = new ArrayList<>();
        for (String h : new String[]{"127.0.0.1", "localhost", "[::1]"}) {
            String v = scheme + h + rest;
            if (!v.equals(b)) out.add(v);
        }
        return out;
    }

    /**
     * Делает запрос; если Ollama «не отвечает» на своём компьютере — пробует другие локальные адреса,
     * а если и так никак — сама запускает Ollama и повторяет.
     */
    private static <T> CompletableFuture<T> reach(String configured, java.util.function.Function<String, CompletableFuture<T>> call) {
        String norm = normalize(configured);
        String first = WORKING.getOrDefault(norm, norm);
        return call.apply(first).handle((r, e) -> {
            if (e == null) return CompletableFuture.completedFuture(r);
            if (!isConnectError(e) || !isLocal(first)) return CompletableFuture.<T>failedFuture(unwrap(e));
            return tryVariants(norm, localVariants(first), 0, call, unwrap(e)).handle((r2, e2) -> {
                if (e2 == null) return CompletableFuture.completedFuture(r2);
                if (!isConnectError(e2) || !OllamaLauncher.tryStart()) return CompletableFuture.<T>failedFuture(unwrap(e2));
                // Ollama запущена нами — ждём, пока проснётся, и пробуем снова.
                return waitUntilUp(first, 25).thenCompose(up -> call.apply(first));
            }).thenCompose(f -> f);
        }).thenCompose(f -> f);
    }

    private static <T> CompletableFuture<T> tryVariants(String norm, List<String> variants, int i,
                                                        java.util.function.Function<String, CompletableFuture<T>> call, Throwable last) {
        if (i >= variants.size()) return CompletableFuture.failedFuture(last);
        String v = variants.get(i);
        return call.apply(v).handle((r, e) -> {
            if (e == null) {
                WORKING.put(norm, v);
                HeartboundMod.LOGGER.info("Ollama отвечает по адресу {}", v);
                return CompletableFuture.completedFuture(r);
            }
            if (!isConnectError(e)) {
                WORKING.put(norm, v);
                return CompletableFuture.<T>failedFuture(unwrap(e));
            }
            return tryVariants(norm, variants, i + 1, call, last);
        }).thenCompose(f -> f);
    }

    /** Раз в секунду спрашивает /api/version, пока Ollama не ответит (не дольше seconds). */
    private static CompletableFuture<Boolean> waitUntilUp(String b, int seconds) {
        if (seconds <= 0) return CompletableFuture.completedFuture(false);
        HttpRequest req = HttpRequest.newBuilder(URI.create(b + "/api/version")).timeout(Duration.ofSeconds(2)).GET().build();
        return CompletableFuture.supplyAsync(() -> null, CompletableFuture.delayedExecutor(1, java.util.concurrent.TimeUnit.SECONDS))
                .thenCompose(x -> HTTP.sendAsync(req, HttpResponse.BodyHandlers.discarding()))
                .handle((resp, e) -> e == null && resp.statusCode() == 200)
                .thenCompose(ok -> ok ? CompletableFuture.completedFuture(true) : waitUntilUp(b, seconds - 1));
    }

    /** Загружает модель в память заранее (при входе в мир), чтобы первый ответ пришёл быстрее. */
    public static void warmup() {
        HeartboundConfig cfg = HeartboundConfig.get();
        if (!cfg.ollamaEnabled) return;
        try {
            JsonObject body = new JsonObject();
            body.addProperty("model", cfg.model);
            body.addProperty("keep_alive", "30m");
            reach(cfg.ollamaUrl, b -> {
                HttpRequest req = HttpRequest.newBuilder(URI.create(b + "/api/generate"))
                        .timeout(Duration.ofSeconds(120))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
                        .build();
                return HTTP.sendAsync(req, HttpResponse.BodyHandlers.discarding())
                        .<Integer>thenApply(HttpResponse::statusCode)
                        .exceptionally(err -> { throw wrap(err, b, 120); });
            });
        } catch (Exception ignored) {
        }
    }

    private static Throwable unwrap(Throwable t) {
        while ((t instanceof CompletionException || t instanceof java.util.concurrent.ExecutionException) && t.getCause() != null) {
            t = t.getCause();
        }
        return t;
    }

    /** Переводит сетевые ошибки Java в понятные сообщения. */
    private static RuntimeException wrap(Throwable err, String url, int timeout) {
        Throwable c = unwrap(err);
        if (c instanceof OllamaException oe) return oe;
        if (c instanceof HttpConnectTimeoutException || c instanceof ConnectException
                || (c != null && c.getCause() instanceof ConnectException)) {
            return new OllamaException("ollama.err.connect", url);
        }
        if (c instanceof HttpTimeoutException) {
            return new OllamaException("ollama.err.timeout", String.valueOf(timeout));
        }
        if (c instanceof com.google.gson.JsonParseException || c instanceof IllegalStateException
                || c instanceof NullPointerException || c instanceof ClassCastException) {
            return new OllamaException("ollama.err.notollama", url);
        }
        String m = c == null ? "?" : c.getClass().getSimpleName() + (c.getMessage() == null ? "" : ": " + c.getMessage());
        return new OllamaException("ollama.err.other", shorten(m));
    }

    /** Текст ошибки на языке игрока. */
    public static String describe(String lang, Throwable err) {
        Throwable c = unwrap(err);
        if (c instanceof OllamaException oe) return Lang.format(Lang.get(lang, oe.key), oe.arg);
        return c == null ? "?" : String.valueOf(c.getMessage());
    }

    private static String shorten(String s) {
        if (s == null) return "";
        s = s.replaceAll("\\s+", " ").trim();
        return s.length() > 160 ? s.substring(0, 160) + "…" : s;
    }

    private static boolean isForeign(int cp) {
        Character.UnicodeScript sc = Character.UnicodeScript.of(cp);
        return sc == Character.UnicodeScript.HAN || sc == Character.UnicodeScript.HIRAGANA
                || sc == Character.UnicodeScript.KATAKANA || sc == Character.UnicodeScript.HANGUL
                || sc == Character.UnicodeScript.THAI || sc == Character.UnicodeScript.ARABIC;
    }

    /** В ответе есть иероглифы (или другое чужое письмо) — модель «съехала» с языка. */
    public static boolean foreignScript(String text) {
        return text.codePoints().anyMatch(OllamaClient::isForeign);
    }

    /** Убрать куски на чужом письме вместе с их знаками препинания. */
    public static String stripForeign(String text) {
        StringBuilder b = new StringBuilder();
        text.codePoints().forEach(cp -> {
            if (isForeign(cp) || (cp >= 0x3000 && cp <= 0x303F) || (cp >= 0xFF00 && cp <= 0xFFEF)) b.append(' ');
            else b.appendCodePoint(cp);
        });
        return b.toString().replaceAll("\\s+([,.!?;:])", "$1").replaceAll("([,.!?;:])(\\s*[,.!?;:])+", "$1")
                .replaceAll("\\s+", " ").replaceAll("^[\\s,.;:!?]+", "").trim();
    }

    /** Убирает размышления (<think>), markdown и лишние кавычки, обрезает слишком длинный ответ. */
    static String clean(String text) {
        String t = text.replaceAll("(?s)<think>.*?</think>", "")
                .replaceAll("(?s)<think>.*", "")
                .replaceAll("(?s)^.*?</think>", "")
                .replace("**", "").replace("__", "").replace("#", "")
                .replaceAll("\\s+", " ").trim();
        if (t.startsWith("\"") && t.endsWith("\"") && t.length() > 1) t = t.substring(1, t.length() - 1);
        if (t.length() > 450) {
            int cut = Math.max(t.lastIndexOf('.', 450), Math.max(t.lastIndexOf('!', 450), t.lastIndexOf('?', 450)));
            t = cut > 100 ? t.substring(0, cut + 1) : t.substring(0, 450) + "…";
        }
        return t;
    }
}
