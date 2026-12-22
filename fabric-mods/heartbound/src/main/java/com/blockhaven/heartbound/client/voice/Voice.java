package com.blockhaven.heartbound.client.voice;

import com.blockhaven.heartbound.CompanionEntity;
import com.blockhaven.heartbound.HeartboundConfig;
import com.blockhaven.heartbound.HeartboundMod;
import com.blockhaven.heartbound.Lang;
import com.blockhaven.heartbound.Persona;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.Util;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Озвучка реплик спутников.
 * <p>
 * Движки: Piper (нейросетевой голос, работает без интернета; мод сам скачивает его и голоса
 * в config/heartbound/voice) и голос системы (Windows — SAPI, macOS — say, Linux — espeak-ng).
 * Звук играет через звуковой движок игры: он идёт от спутника и тише, если тот далеко.
 * Громкость — ползунок «Голос/речь» в настройках звука и «Громкость» в меню озвучки.
 */
public final class Voice {
    private Voice() {}

    private static final ExecutorService SYNTH = Executors.newSingleThreadExecutor(r -> daemon(r, "Heartbound voice"));
    private static final ExecutorService DOWNLOAD = Executors.newSingleThreadExecutor(r -> daemon(r, "Heartbound voice download"));
    private static final AtomicInteger COUNTER = new AtomicInteger();
    private static final Map<Integer, VoiceSound> PLAYING = new ConcurrentHashMap<>();
    private static final Map<String, Piper> PIPERS = new HashMap<>();
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();
    private static volatile boolean downloading;
    private static volatile String status = "";
    private static volatile int progress = -1;
    private static volatile Boolean systemAvailable;
    private static volatile long lastNotice;

    /** Голоса Piper: варианты по порядку (первый скачанный и используется). */
    private record VoiceFile(String name, String url, boolean tar) {}

    private static final String GH_VOICES = "https://github.com/rhasspy/piper/releases/download/v0.0.2/";

    private static List<VoiceFile> catalog(Persona p, String lang) {
        String hf = HeartboundConfig.get().voicesUrl;
        if (!hf.endsWith("/")) hf += "/";
        boolean ru = lang.equals("ru");
        if (p == Persona.LIRA) {
            return ru ? List.of(
                    new VoiceFile("ru-irinia-medium", GH_VOICES + "voice-ru-irinia-medium.tar.gz", true),
                    new VoiceFile("ru_RU-irina-medium", hf + "ru/ru_RU/irina/medium/ru_RU-irina-medium.onnx", false))
                    : List.of(
                    new VoiceFile("en_US-amy-medium", hf + "en/en_US/amy/medium/en_US-amy-medium.onnx", false),
                    new VoiceFile("en-us-amy-low", GH_VOICES + "voice-en-us-amy-low.tar.gz", true));
        }
        return ru ? List.of(
                new VoiceFile("ru_RU-dmitri-medium", hf + "ru/ru_RU/dmitri/medium/ru_RU-dmitri-medium.onnx", false),
                new VoiceFile("ru_RU-denis-medium", hf + "ru/ru_RU/denis/medium/ru_RU-denis-medium.onnx", false))
                : List.of(
                new VoiceFile("en-us-ryan-medium", GH_VOICES + "voice-en-us-ryan-medium.tar.gz", true),
                new VoiceFile("en_US-ryan-medium", hf + "en/en_US/ryan/medium/en_US-ryan-medium.onnx", false));
    }

    // ------------------------------------------------------------------ public

    public static Path dir() {
        return FabricLoader.getInstance().getConfigDir().resolve("heartbound").resolve("voice");
    }

    public static String status() {
        if (downloading) return Lang.ui("ui.voice.downloading", progress < 0 ? "…" : progress + "%");
        return status;
    }

    public static boolean enabled() {
        return !"off".equals(HeartboundConfig.get().voice);
    }

    /** Новая реплика спутника (вызывается на клиенте, когда меняется облачко). */
    public static void onSpeech(CompanionEntity e, String text, boolean thought) {
        if (!enabled()) return;
        if (thought && !HeartboundConfig.get().voiceThoughts) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || e.squaredDistanceTo(mc.player) > 40 * 40) return;
        if (e.getOwnerUuid() != null && !e.getOwnerUuid().equals(mc.player.getUuid())) return;
        say(e, e.getPersona(), text, thought);
    }

    /**
     * Реплика жителя деревни: женские голоса — голосом Лиры, мужские — голосом Кая, у каждого свой тон.
     * Озвучивается, только если игрок рядом.
     */
    public static void onFolkSpeech(Entity e, boolean female, float pitch, String text) {
        if (!enabled() || !HeartboundConfig.get().voiceFolk) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || e.squaredDistanceTo(mc.player) > 14 * 14) return;
        say(e, female ? Persona.LIRA : Persona.KAI, text, false, pitch);
    }

    /** Проверить голос из меню. */
    public static void test(Persona p) {
        String lang = Lang.client();
        String line = Lang.get(lang, "ui.voice.sample." + p.id);
        say(null, p, line, false);
    }

    /** Остановить все реплики (например, при выходе из мира). */
    public static void stopAll() {
        MinecraftClient mc = MinecraftClient.getInstance();
        for (VoiceSound s : PLAYING.values()) mc.getSoundManager().stop(s);
        PLAYING.clear();
    }

    public static void shutdown() {
        synchronized (PIPERS) {
            for (Piper p : PIPERS.values()) p.close();
            PIPERS.clear();
        }
    }

    /** Скачать Piper и голоса для текущего языка (кнопка в меню). */
    public static void downloadNow() {
        FAILED.clear();
        ensureDownloaded(Lang.client(), true);
    }

    public static void openFolder() {
        try { Files.createDirectories(dir().resolve("voices")); } catch (IOException ignored) {}
        Util.getOperatingSystem().open(dir().toFile());
    }

    // ------------------------------------------------------------------ core

    private static volatile boolean loggedOk;

    private static void say(Entity source, Persona p, String raw, boolean thought) {
        say(source, p, raw, thought, null);
    }

    private static void say(Entity source, Persona p, String raw, boolean thought, Float tone) {
        String text = clean(raw);
        if (text.isBlank()) return;
        String lang = detectLang(text);
        HeartboundConfig cfg = HeartboundConfig.get();
        int key = source == null ? -1 : source.getId();
        SYNTH.submit(() -> {
            try {
                Result r = synth(p, lang, text, cfg, tone);
                if (r == null) return;
                if (!loggedOk) {
                    loggedOk = true;
                    HeartboundMod.LOGGER.info("Озвучка работает: {} сэмплов, {} Гц", r.pcm.data().length / 2, r.pcm.rate());
                }
                MinecraftClient mc = MinecraftClient.getInstance();
                mc.execute(() -> {
                    if (mc.player == null && source != null) return;
                    VoiceSound old = PLAYING.remove(key);
                    if (old != null) mc.getSoundManager().stop(old);
                    float vol = (float) (Math.max(0, Math.min(1, cfg.voiceVolume)) * (thought ? 0.75 : 1.0));
                    if (source != null) vol *= 1.6f; // слышно примерно на 24 блока
                    VoiceSound s = new VoiceSound(source, r.pcm, vol, r.pitch);
                    PLAYING.put(key, s);
                    mc.getSoundManager().play(s);
                });
            } catch (Throwable t) {
                status = Lang.ui("ui.voice.error", shortError(t));
                HeartboundMod.LOGGER.warn("Озвучка: {}", t.toString());
            }
        });
    }

    private record Result(VoiceSound.Pcm pcm, float pitch) {}

    /** Тон спутника из настроек (1 — как у голоса). Лира по умолчанию звонче. */
    static float personaPitch(Persona p, HeartboundConfig cfg) {
        double v = p == Persona.LIRA ? cfg.liraPitch : cfg.kaiPitch;
        return (float) Math.max(0.7, Math.min(1.4, v));
    }

    private static Result synth(Persona p, String lang, String text, HeartboundConfig cfg, Float toneOverride) throws Exception {
        String mode = cfg.voice;
        double speed = Math.max(0.5, Math.min(2.0, cfg.voiceSpeed));
        float tone = toneOverride != null ? toneOverride : personaPitch(p, cfg);
        if (!mode.equals("system")) {
            Path model = model(p, lang);
            float pitch = tone;
            if (model == null && p == Persona.KAI && FAILED.contains(lang + ":kai")) {
                // мужской голос не скачался — говорим женским, но ниже
                model = model(Persona.LIRA, lang);
                pitch = 0.78f * tone;
            }
            if (model != null && piperReady()) {
                // тон поднимаем при проигрывании (вместе со скоростью), поэтому синтезируем во столько же раз медленнее:
                // в итоге темп речи остаётся тем, что выбран в настройках
                VoiceSound.Pcm pcm = piper(model, text, Math.max(0.4, speed / pitch));
                status = Lang.ui("ui.voice.ok.piper", model.getFileName().toString().replace(".onnx", ""));
                return new Result(pcm, pitch);
            }
            if (cfg.voiceDownload) ensureDownloaded(lang, false);
            if (mode.equals("piper")) {
                if (!downloading) status = Lang.ui("ui.voice.nopiper");
                return null;
            }
        }
        if (!systemAvailable()) {
            if (!downloading) status = Lang.ui("ui.voice.nosystem");
            return null;
        }
        boolean female = p == Persona.LIRA;
        SystemVoice sv = systemVoice(text, female, lang, speed);
        if (sv == null) return null;
        if (!downloading) status = Lang.ui("ui.voice.ok.system");
        return new Result(sv.pcm, (sv.genderMatch || female ? 1f : 0.8f) * tone);
    }

    static String clean(String s) {
        String t = s.replaceAll("§.", "")
                .replaceAll("\\*[^*]{0,80}\\*", " ")     // *улыбается*
                .replaceAll("\\([^)]{0,60}\\)", " ")     // (ремарки)
                .replaceAll("[\\[\\]{}<>_#~^|\\\\/]", " ")
                .replaceAll("[\\p{So}\\p{Cn}\\p{Cs}♥❤✦✧★☆♪♫…]+", " ")
                .replace("...", ". ")
                .replaceAll("\\s+", " ")
                .trim();
        return t.length() > 420 ? t.substring(0, 420) : t;
    }

    static String detectLang(String text) {
        int cyr = 0, lat = 0;
        for (char c : text.toCharArray()) {
            if (Character.UnicodeBlock.of(c) == Character.UnicodeBlock.CYRILLIC) cyr++;
            else if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) lat++;
        }
        return cyr >= lat ? "ru" : "en";
    }

    private static String shortError(Throwable t) {
        String m = t.getMessage();
        if (m == null || m.isBlank()) m = t.getClass().getSimpleName();
        return m.length() > 90 ? m.substring(0, 90) + "…" : m;
    }

    private static Thread daemon(Runnable r, String name) {
        Thread t = new Thread(r, name);
        t.setDaemon(true);
        return t;
    }

    // ------------------------------------------------------------------ Piper

    private static String os() {
        String n = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        return n.contains("win") ? "windows" : n.contains("mac") ? "mac" : "linux";
    }

    private static Path piperExe() {
        return dir().resolve("piper").resolve(os().equals("windows") ? "piper.exe" : "piper");
    }

    static boolean piperReady() {
        return Files.isRegularFile(piperExe()) && Files.isDirectory(dir().resolve("piper").resolve("espeak-ng-data"));
    }

    /** Файл голоса для спутника (или null, если не скачан). */
    static Path model(Persona p, String lang) {
        Path voices = dir().resolve("voices");
        String custom = p == Persona.LIRA ? HeartboundConfig.get().liraVoice : HeartboundConfig.get().kaiVoice;
        if (custom != null && !custom.isBlank()) {
            String name = custom.endsWith(".onnx") ? custom : custom + ".onnx";
            Path f = voices.resolve(name);
            if (Files.isRegularFile(f) && Files.isRegularFile(voices.resolve(name + ".json"))) return f;
        }
        for (VoiceFile v : catalog(p, lang)) {
            Path f = voices.resolve(v.name + ".onnx");
            if (Files.isRegularFile(f) && Files.isRegularFile(voices.resolve(v.name + ".onnx.json"))) return f;
        }
        return null;
    }

    private static VoiceSound.Pcm piper(Path model, String text, double speed) throws Exception {
        Piper proc;
        String key = model.getFileName() + "@" + String.format(Locale.ROOT, "%.2f", speed);
        synchronized (PIPERS) {
            proc = PIPERS.get(key);
            if (proc == null || !proc.alive()) {
                if (proc != null) proc.close();
                proc = new Piper(model, speed);
                PIPERS.put(key, proc);
            }
        }
        return proc.speak(text);
    }

    /** Запущенный Piper: держим процесс, чтобы голос не загружался заново на каждую фразу. */
    private static final class Piper {
        private final Process process;
        private final BufferedWriter in;
        private final BufferedReader out;

        Piper(Path model, double speed) throws IOException {
            Path d = dir();
            Files.createDirectories(d.resolve("out"));
            List<String> cmd = new ArrayList<>();
            cmd.add(piperExe().toAbsolutePath().toString());
            // относительные пути: так Piper не споткнётся о русские буквы в пути к папке игры
            cmd.addAll(List.of("--model", "voices/" + model.getFileName(),
                    "--espeak_data", "piper/espeak-ng-data",
                    "--json-input", "--output_dir", "out",
                    "--length_scale", String.format(Locale.ROOT, "%.2f", 1.0 / speed),
                    "--sentence_silence", "0.15", "-q"));
            ProcessBuilder pb = new ProcessBuilder(cmd).directory(d.toFile())
                    .redirectError(ProcessBuilder.Redirect.appendTo(d.resolve("piper.log").toFile()));
            process = pb.start();
            HeartboundMod.LOGGER.info("Озвучка: запущен Piper с голосом {}", model.getFileName());
            in = new BufferedWriter(new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));
            out = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
        }

        boolean alive() { return process.isAlive(); }

        VoiceSound.Pcm speak(String text) throws Exception {
            String name = "p" + COUNTER.incrementAndGet() + ".wav";
            in.write("{\"text\":" + jsonAscii(text) + ",\"output_file\":\"out/" + name + "\"}\n");
            in.flush();
            var watchdog = Executors.newSingleThreadScheduledExecutor(r -> daemon(r, "Heartbound piper watchdog"));
            watchdog.schedule(process::destroy, 40, TimeUnit.SECONDS);
            String line;
            try {
                line = out.readLine();
            } finally {
                watchdog.shutdownNow();
            }
            if (line == null) throw new IOException(Lang.ui("ui.voice.piperdied"));
            Path wav = dir().resolve("out").resolve(name);
            try {
                return readWav(Files.readAllBytes(wav));
            } finally {
                Files.deleteIfExists(wav);
            }
        }

        void close() {
            try { in.close(); } catch (IOException ignored) {}
            process.destroy();
        }
    }

    /** JSON-строка только из ASCII: русские буквы как \\uXXXX (Piper разберёт, кодировка консоли не важна). */
    static String jsonAscii(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c < 0x20 || c > 0x7e) b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        return b.append('"').toString();
    }

    // ------------------------------------------------------------------ download

    private static void ensureDownloaded(String lang, boolean force) {
        if (downloading) return;
        boolean needPiper = !piperReady() && !os().equals("mac");
        boolean needLira = model(Persona.LIRA, lang) == null && !FAILED.contains(lang + ":lira");
        boolean needKai = model(Persona.KAI, lang) == null && !FAILED.contains(lang + ":kai");
        if (needPiper && FAILED.contains("piper") && !force) return;
        if (!needPiper && !needLira && !needKai) return;
        if (os().equals("mac") && !piperReady()) return; // на macOS сборки Piper нет — говорим голосом системы
        downloading = true;
        progress = -1;
        long now = System.currentTimeMillis();
        if (now - lastNotice > 60000) {
            lastNotice = now;
            MinecraftClient mc = MinecraftClient.getInstance();
            mc.execute(() -> {
                if (mc.player != null) mc.player.sendMessage(net.minecraft.text.Text.literal(Lang.ui("ui.voice.dlnotice"))
                        .formatted(net.minecraft.util.Formatting.GRAY, net.minecraft.util.Formatting.ITALIC), false);
            });
        }
        DOWNLOAD.submit(() -> {
            try {
                if (needPiper) {
                    try {
                        installPiper();
                    } catch (Exception e) {
                        FAILED.add("piper");
                        status = Lang.ui("ui.voice.dlfail", "Piper: " + shortError(e));
                        HeartboundMod.LOGGER.warn("Не удалось скачать Piper", e);
                        return;
                    }
                }
                for (Persona p : Persona.values()) {
                    if (model(p, lang) != null) continue;
                    Exception last = null;
                    for (VoiceFile v : catalog(p, lang)) {
                        try {
                            installVoice(v);
                            last = null;
                            break;
                        } catch (Exception e) {
                            last = e;
                            HeartboundMod.LOGGER.warn("Голос {} не скачался: {}", v.name, e.toString());
                        }
                    }
                    if (last != null) {
                        FAILED.add(lang + ":" + p.id);
                        status = Lang.ui("ui.voice.dlfail", p.name(lang) + ": " + shortError(last));
                    }
                }
                if (model(Persona.LIRA, lang) != null) {
                    status = model(Persona.KAI, lang) != null ? Lang.ui("ui.voice.dldone") : Lang.ui("ui.voice.dlkaifallback");
                }
            } finally {
                downloading = false;
                progress = -1;
            }
        });
    }

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.ALWAYS)
            .connectTimeout(Duration.ofSeconds(20))
            .build();

    private static Path download(String url, Path to) throws Exception {
        Files.createDirectories(to.getParent());
        Path part = to.resolveSibling(to.getFileName() + ".part");
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(15))
                .header("User-Agent", "Heartbound-Minecraft-mod").GET().build();
        HttpResponse<InputStream> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofInputStream());
        if (resp.statusCode() != 200) {
            resp.body().close();
            throw new IOException("HTTP " + resp.statusCode() + " — " + URI.create(url).getHost());
        }
        long total = resp.headers().firstValueAsLong("content-length").orElse(-1);
        try (InputStream is = resp.body(); var os = Files.newOutputStream(part)) {
            byte[] buf = new byte[1 << 16];
            long done = 0;
            int n;
            while ((n = is.read(buf)) > 0) {
                os.write(buf, 0, n);
                done += n;
                if (total > 0) progress = (int) (done * 100 / total);
            }
        }
        Files.move(part, to, StandardCopyOption.REPLACE_EXISTING);
        return to;
    }

    private static void installPiper() throws Exception {
        String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        String base = HeartboundConfig.get().piperUrl;
        if (!base.endsWith("/")) base += "/";
        String file = switch (os()) {
            case "windows" -> "piper_windows_amd64.zip";
            default -> arch.contains("aarch64") || arch.contains("arm") ? "piper_linux_aarch64.tar.gz" : "piper_linux_x86_64.tar.gz";
        };
        Path tmp = dir().resolve("download").resolve(file);
        download(base + file, tmp);
        try (InputStream is = Files.newInputStream(tmp)) {
            if (file.endsWith(".zip")) unzip(is, dir(), null);
            else untar(new GZIPInputStream(is), dir(), null);
        }
        Files.deleteIfExists(tmp);
        Path exe = piperExe();
        if (!Files.isRegularFile(exe)) throw new IOException("piper not found in archive");
        exe.toFile().setExecutable(true);
    }

    private static void installVoice(VoiceFile v) throws Exception {
        Path voices = dir().resolve("voices");
        Files.createDirectories(voices);
        if (v.tar) {
            Path tmp = dir().resolve("download").resolve(v.name + ".tar.gz");
            download(v.url, tmp);
            try (InputStream is = Files.newInputStream(tmp)) {
                untar(new GZIPInputStream(is), voices, n -> n.endsWith(".onnx") || n.endsWith(".onnx.json"));
            }
            Files.deleteIfExists(tmp);
        } else {
            download(v.url + ".json", voices.resolve(v.name + ".onnx.json"));
            download(v.url, voices.resolve(v.name + ".onnx"));
        }
        if (!Files.isRegularFile(voices.resolve(v.name + ".onnx"))) throw new IOException(v.name + ".onnx missing");
        // проверим, что это настоящий конфиг голоса
        try (var r = Files.newBufferedReader(voices.resolve(v.name + ".onnx.json"))) {
            JsonParser.parseReader(r).getAsJsonObject().getAsJsonObject("audio").get("sample_rate").getAsInt();
        }
    }

    private static Path safe(Path root, String name) throws IOException {
        Path p = root.resolve(name).normalize();
        if (!p.startsWith(root.normalize())) throw new IOException("bad entry " + name);
        return p;
    }

    private static void unzip(InputStream in, Path root, java.util.function.Predicate<String> filter) throws IOException {
        try (ZipInputStream zis = new ZipInputStream(in)) {
            ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                if (filter != null && !filter.test(e.getName())) continue;
                Path to = safe(root, filter != null ? Path.of(e.getName()).getFileName().toString() : e.getName());
                if (e.isDirectory()) { Files.createDirectories(to); continue; }
                Files.createDirectories(to.getParent());
                Files.copy(zis, to, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    /** Простой разбор .tar (файлы, папки, ссылки). */
    private static void untar(InputStream in, Path root, java.util.function.Predicate<String> filter) throws IOException {
        byte[] hdr = new byte[512];
        String longName = null;
        List<String[]> links = new ArrayList<>();
        while (true) {
            if (in.readNBytes(hdr, 0, 512) < 512) break;
            boolean empty = true;
            for (byte b : hdr) if (b != 0) { empty = false; break; }
            if (empty) break;
            String name = str(hdr, 0, 100);
            String prefix = str(hdr, 345, 155);
            if (!prefix.isEmpty() && hdr[257] == 'u') name = prefix + "/" + name;
            if (longName != null) { name = longName; longName = null; }
            long size = Long.parseLong(str(hdr, 124, 12).trim().isEmpty() ? "0" : str(hdr, 124, 12).trim(), 8);
            int mode = str(hdr, 100, 8).trim().isEmpty() ? 0 : Integer.parseInt(str(hdr, 100, 8).trim(), 8);
            char type = (char) hdr[156];
            String link = str(hdr, 157, 100);
            long padded = (size + 511) / 512 * 512;
            if (type == 'L') {
                longName = new String(in.readNBytes((int) size), StandardCharsets.UTF_8).replace("\0", "");
                in.skipNBytes(padded - size);
                continue;
            }
            if (name.startsWith("./")) name = name.substring(2);
            boolean take = filter == null || filter.test(name);
            String outName = filter != null ? Path.of(name).getFileName().toString() : name;
            if (type == '0' || type == 0) {
                if (take && !outName.isEmpty()) {
                    Path to = safe(root, outName);
                    Files.createDirectories(to.getParent());
                    try (var os = Files.newOutputStream(to)) {
                        long left = size;
                        byte[] buf = new byte[1 << 16];
                        while (left > 0) {
                            int n = in.read(buf, 0, (int) Math.min(buf.length, left));
                            if (n < 0) throw new IOException("truncated tar");
                            os.write(buf, 0, n);
                            left -= n;
                        }
                    }
                    if ((mode & 0100) != 0) to.toFile().setExecutable(true);
                    in.skipNBytes(padded - size);
                } else {
                    in.skipNBytes(padded);
                }
            } else {
                in.skipNBytes(padded);
                if (!take) continue;
                if (type == '5') Files.createDirectories(safe(root, outName));
                else if (type == '2' || type == '1') links.add(new String[]{outName, link, String.valueOf(type)});
            }
        }
        for (String[] l : links) {
            Path at = safe(root, l[0]);
            Path target = l[2].equals("2") ? at.getParent().resolve(l[1]) : safe(root, l[1]);
            if (!Files.exists(target)) continue;
            Files.deleteIfExists(at);
            try {
                if (l[2].equals("2")) Files.createSymbolicLink(at, Path.of(l[1]));
                else Files.copy(target, at);
            } catch (Exception e) {
                Files.copy(target, at, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    private static String str(byte[] b, int off, int len) {
        int end = off;
        while (end < off + len && b[end] != 0) end++;
        return new String(b, off, end - off, StandardCharsets.UTF_8);
    }

    // ------------------------------------------------------------------ system voice

    private record SystemVoice(VoiceSound.Pcm pcm, boolean genderMatch) {}

    private static String espeak() {
        for (String exe : new String[]{"espeak-ng", "espeak"}) {
            for (String dirName : System.getenv().getOrDefault("PATH", "").split(java.io.File.pathSeparator)) {
                if (!dirName.isEmpty() && Files.isExecutable(Path.of(dirName, exe))) return Path.of(dirName, exe).toString();
            }
        }
        return null;
    }

    static boolean systemAvailable() {
        if (systemAvailable == null) {
            systemAvailable = switch (os()) {
                case "windows", "mac" -> true;
                default -> espeak() != null;
            };
        }
        return systemAvailable;
    }

    private static String ps(String s) {
        return "'" + s.replace("'", "''") + "'";
    }

    private static SystemVoice systemVoice(String text, boolean female, String lang, double speed) throws Exception {
        Path out = dir().resolve("out");
        Files.createDirectories(out);
        int n = COUNTER.incrementAndGet();
        Path txt = out.resolve("s" + n + ".txt");
        Path wav = out.resolve("s" + n + ".wav");
        Files.writeString(txt, text, StandardCharsets.UTF_8);
        boolean match = true;
        try {
            List<String> cmd;
            switch (os()) {
                case "windows" -> {
                    String script = String.join("\n",
                            "$ErrorActionPreference='Stop'",
                            "Add-Type -AssemblyName System.Speech",
                            "$s=New-Object System.Speech.Synthesis.SpeechSynthesizer",
                            "$v=@($s.GetInstalledVoices()|?{$_.Enabled -and $_.VoiceInfo.Culture.TwoLetterISOLanguageName -eq '" + lang + "'})",
                            "if($v.Count -eq 0){exit 3}",
                            "$m=@($v|?{$_.VoiceInfo.Gender -eq '" + (female ? "Female" : "Male") + "'})",
                            "$code=0; if($m.Count -eq 0){$m=$v; $code=4}",
                            "$s.SelectVoice($m[0].VoiceInfo.Name)",
                            "$s.Rate=" + Math.round(Math.max(-10, Math.min(10, (speed - 1) * 10))),
                            "$f=New-Object System.Speech.AudioFormat.SpeechAudioFormatInfo(22050,[System.Speech.AudioFormat.AudioBitsPerSample]::Sixteen,[System.Speech.AudioFormat.AudioChannel]::Mono)",
                            "$s.SetOutputToWaveFile(" + ps(wav.toAbsolutePath().toString()) + ",$f)",
                            "$s.Speak([IO.File]::ReadAllText(" + ps(txt.toAbsolutePath().toString()) + ",[Text.Encoding]::UTF8))",
                            "$s.Dispose()",
                            "exit $code");
                    String enc = Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
                    cmd = List.of("powershell", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-EncodedCommand", enc);
                }
                case "mac" -> {
                    String v = lang.equals("ru") ? (female ? "Milena" : "Yuri") : (female ? "Samantha" : "Daniel");
                    cmd = List.of("say", "-v", v, "-r", String.valueOf(Math.round(175 * speed)),
                            "-o", wav.toString(), "--file-format=WAVE", "--data-format=LEI16@22050", "-f", txt.toString());
                }
                default -> cmd = List.of(espeak(), "-v", lang + (female ? "+f3" : "+m3"), "-s", String.valueOf(Math.round(160 * speed)),
                        "-w", wav.toString(), "-f", txt.toString());
            }
            int code = run(cmd);
            if (code == 3) {
                status = Lang.ui("ui.voice.nolang", lang.toUpperCase(Locale.ROOT));
                return null;
            }
            if (code == 4) match = false;
            if (code != 0 && code != 4 && os().equals("mac")) {
                // нет нужного голоса — пусть скажет голосом по умолчанию
                code = run(List.of("say", "-o", wav.toString(), "--file-format=WAVE", "--data-format=LEI16@22050", "-f", txt.toString()));
            }
            if (!Files.isRegularFile(wav)) throw new IOException("TTS exit " + code);
            return new SystemVoice(readWav(Files.readAllBytes(wav)), match);
        } finally {
            Files.deleteIfExists(txt);
            Files.deleteIfExists(wav);
        }
    }

    private static int run(List<String> cmd) throws Exception {
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        if (!p.waitFor(40, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new IOException("TTS timeout");
        }
        return p.exitValue();
    }

    // ------------------------------------------------------------------ WAV

    /** WAV → 16-битный моно PCM. */
    static VoiceSound.Pcm readWav(byte[] b) throws IOException {
        ByteBuffer bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
        if (b.length < 12 || bb.getInt(0) != 0x46464952 || bb.getInt(8) != 0x45564157) throw new IOException("not a WAV");
        int pos = 12, channels = 1, rate = 22050, bits = 16, fmt = 1;
        int dataOff = -1, dataLen = 0;
        while (pos + 8 <= b.length) {
            int id = bb.getInt(pos), len = bb.getInt(pos + 4);
            if (id == 0x20746d66) { // "fmt "
                fmt = bb.getShort(pos + 8) & 0xffff;
                channels = bb.getShort(pos + 10);
                rate = bb.getInt(pos + 12);
                bits = bb.getShort(pos + 22);
            } else if (id == 0x61746164) { // "data"
                dataOff = pos + 8;
                dataLen = (len <= 0 || dataOff + len > b.length) ? b.length - dataOff : len;
                break;
            }
            pos += 8 + Math.max(0, len) + (len & 1);
        }
        if (dataOff < 0) throw new IOException("WAV without data");
        if (fmt != 1 && fmt != 0xFFFE) throw new IOException("WAV format " + fmt);
        int bytesPer = bits / 8;
        int frames = dataLen / (bytesPer * channels);
        byte[] out = new byte[frames * 2];
        for (int i = 0; i < frames; i++) {
            int sum = 0;
            for (int c = 0; c < channels; c++) {
                int at = dataOff + (i * channels + c) * bytesPer;
                int s = switch (bytesPer) {
                    case 1 -> ((b[at] & 0xff) - 128) << 8;
                    case 2 -> bb.getShort(at);
                    case 3 -> (b[at + 2] << 8) | (b[at + 1] & 0xff);
                    default -> bb.getInt(at) >> 16;
                };
                sum += s;
            }
            short v = (short) (sum / channels);
            out[i * 2] = (byte) v;
            out[i * 2 + 1] = (byte) (v >> 8);
        }
        return new VoiceSound.Pcm(out, rate);
    }
}
