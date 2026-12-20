package com.blockhaven.heartbound;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Если Ollama установлена, но не запущена, мод запускает её сам («ollama serve», без окна).
 * Пробует не чаще раза в минуту и только для Ollama на этом же компьютере.
 */
public final class OllamaLauncher {
    private static long lastTry;
    private static volatile String lastResult = "";

    private OllamaLauncher() {}

    /** Последняя попытка: путь к запущенной Ollama или "" (не нашли). */
    public static String lastResult() {
        return lastResult;
    }

    public static synchronized boolean tryStart() {
        long now = System.currentTimeMillis();
        if (now - lastTry < 60_000) return false;
        lastTry = now;
        for (String exe : candidates()) {
            try {
                ProcessBuilder pb = new ProcessBuilder(exe, "serve");
                pb.redirectErrorStream(true);
                pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
                pb.start();
                lastResult = exe;
                HeartboundMod.LOGGER.info("Ollama не отвечала — запустила её сама: {} serve", exe);
                return true;
            } catch (Exception ignored) {
                // нет такого файла — пробуем следующий
            }
        }
        lastResult = "";
        HeartboundMod.LOGGER.warn("Ollama не отвечает, и найти её, чтобы запустить, не получилось");
        return false;
    }

    private static List<String> candidates() {
        List<String> out = new ArrayList<>();
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("win")) {
            addIfExists(out, System.getenv("LOCALAPPDATA"), "Programs", "Ollama", "ollama.exe");
            addIfExists(out, System.getenv("ProgramFiles"), "Ollama", "ollama.exe");
            addIfExists(out, System.getenv("USERPROFILE"), "AppData", "Local", "Programs", "Ollama", "ollama.exe");
            out.add("ollama.exe");
        } else if (os.contains("mac")) {
            addIfExists(out, "/Applications/Ollama.app/Contents/Resources", "ollama");
            addIfExists(out, "/opt/homebrew/bin", "ollama");
            addIfExists(out, "/usr/local/bin", "ollama");
            out.add("ollama");
        } else {
            addIfExists(out, "/usr/local/bin", "ollama");
            addIfExists(out, "/usr/bin", "ollama");
            out.add("ollama");
        }
        return out;
    }

    private static void addIfExists(List<String> out, String root, String... parts) {
        if (root == null || root.isBlank()) return;
        File f = new File(root);
        for (String p : parts) f = new File(f, p);
        if (f.isFile() && !out.contains(f.getAbsolutePath())) out.add(f.getAbsolutePath());
    }
}
