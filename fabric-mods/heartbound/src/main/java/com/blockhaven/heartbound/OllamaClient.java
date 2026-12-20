package com.blockhaven.heartbound;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Маленький клиент для локальной Ollama (https://ollama.com). Работает асинхронно, игру не тормозит. */
public final class OllamaClient {
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .version(HttpClient.Version.HTTP_1_1)
            .build();

    public record Message(String role, String content) {}

    private OllamaClient() {}

    private static String base() {
        String url = HeartboundConfig.get().ollamaUrl.trim();
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    /** Список установленных моделей (ollama list). */
    public static CompletableFuture<List<String>> listModels() {
        return listModels(base());
    }

    /** То же, но по указанному адресу (для кнопки «Проверить» в меню). */
    public static CompletableFuture<List<String>> listModels(String baseUrl) {
        String b = baseUrl.trim();
        if (b.endsWith("/")) b = b.substring(0, b.length() - 1);
        URI uri;
        try {
            uri = URI.create(b + "/api/tags");
        } catch (IllegalArgumentException e) {
            return CompletableFuture.failedFuture(e);
        }
        HttpRequest req = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(10)).GET().build();
        return HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)).thenApply(resp -> {
            if (resp.statusCode() != 200) throw new IllegalStateException("HTTP " + resp.statusCode());
            List<String> names = new ArrayList<>();
            JsonObject root = JsonParser.parseString(resp.body()).getAsJsonObject();
            for (JsonElement el : root.getAsJsonArray("models")) {
                names.add(el.getAsJsonObject().get("name").getAsString());
            }
            return names;
        });
    }

    /** Отправляет диалог в Ollama и возвращает ответ модели. Если модели нет — пробует первую установленную. */
    public static CompletableFuture<String> chat(List<Message> messages) {
        return chatWith(HeartboundConfig.get().model, messages).handle((reply, err) -> {
            if (err == null) return CompletableFuture.completedFuture(reply);
            Throwable cause = err.getCause() != null ? err.getCause() : err;
            if (cause instanceof ModelMissingException) {
                return listModels().thenCompose(models -> {
                    if (models.isEmpty()) {
                        throw new IllegalStateException("В Ollama нет ни одной модели. Выполни: ollama pull qwen2.5:7b");
                    }
                    HeartboundConfig cfg = HeartboundConfig.get();
                    HeartboundMod.LOGGER.info("Модель {} не найдена, переключаюсь на {}", cfg.model, models.get(0));
                    cfg.model = models.get(0);
                    HeartboundConfig.save();
                    return chatWith(cfg.model, messages);
                });
            }
            return CompletableFuture.<String>failedFuture(cause);
        }).thenCompose(f -> f);
    }

    private static CompletableFuture<String> chatWith(String model, List<Message> messages) {
        HeartboundConfig cfg = HeartboundConfig.get();
        JsonObject body = new JsonObject();
        body.addProperty("model", model);
        body.addProperty("stream", false);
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
        options.addProperty("num_predict", 220);
        body.add("options", options);

        HttpRequest req = HttpRequest.newBuilder(URI.create(base() + "/api/chat"))
                .timeout(Duration.ofSeconds(cfg.timeoutSeconds))
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
                .build();

        return HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)).thenApply(resp -> {
            if (resp.statusCode() == 404 && resp.body().contains("not found")) {
                throw new ModelMissingException(model);
            }
            if (resp.statusCode() != 200) {
                throw new IllegalStateException("Ollama ответила HTTP " + resp.statusCode() + ": " + resp.body());
            }
            JsonObject root = JsonParser.parseString(resp.body()).getAsJsonObject();
            String text = root.getAsJsonObject("message").get("content").getAsString();
            return clean(text);
        });
    }

    /** Убирает размышления (<think>), markdown и лишние кавычки, обрезает слишком длинный ответ. */
    static String clean(String text) {
        String t = text.replaceAll("(?s)<think>.*?</think>", "")
                .replace("**", "").replace("__", "").replace("#", "")
                .replaceAll("\\s+", " ").trim();
        if (t.startsWith("\"") && t.endsWith("\"") && t.length() > 1) t = t.substring(1, t.length() - 1);
        if (t.length() > 450) {
            int cut = Math.max(t.lastIndexOf('.', 450), Math.max(t.lastIndexOf('!', 450), t.lastIndexOf('?', 450)));
            t = cut > 100 ? t.substring(0, cut + 1) : t.substring(0, 450) + "…";
        }
        return t;
    }

    static final class ModelMissingException extends RuntimeException {
        ModelMissingException(String model) { super("Модель не найдена: " + model); }
    }
}
