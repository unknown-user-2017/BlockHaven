package com.blockhaven.heartbound;

import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Box;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Всё, что связано с разговором: поиск спутника, промпт для Ollama, запасные ответы. */
public final class CompanionTalk {
    private static boolean warnedOllama;

    private CompanionTalk() {}

    /** Ищет спутника игрока (persona == null — любого), ближайшего в пределах radius блоков в текущем мире. */
    public static Optional<CompanionEntity> findOwned(ServerPlayerEntity player, Persona persona, double radius) {
        ServerWorld world = player.getServerWorld();
        List<CompanionEntity> found = new ArrayList<>();
        for (Entity e : world.iterateEntities()) {
            if (e instanceof CompanionEntity c && c.isAlive() && player.getUuid().equals(c.getOwnerUuid())
                    && (persona == null || c.getPersona() == persona)
                    && c.squaredDistanceTo(player) <= radius * radius) {
                found.add(c);
            }
        }
        return found.stream().min(Comparator.comparingDouble(c -> c.squaredDistanceTo(player)));
    }

    public static List<CompanionEntity> allOwned(ServerPlayerEntity player) {
        List<CompanionEntity> list = new ArrayList<>();
        for (ServerWorld w : player.getServer().getWorlds()) {
            for (Entity e : w.iterateEntities()) {
                if (e instanceof CompanionEntity c && c.isAlive() && player.getUuid().equals(c.getOwnerUuid())) list.add(c);
            }
        }
        return list;
    }

    /** Обработка обычного сообщения в чате: «@Лира привет» или «Кай, пойдём в шахту?». */
    public static void onChat(ServerPlayerEntity player, String raw) {
        String text = raw.trim();
        if (text.isEmpty()) return;
        if (com.blockhaven.starfall.village.StarFolkEntity.onChat(player, text)) return;
        String lower = text.toLowerCase(Locale.ROOT);
        CompanionEntity target = null;
        String body = text;

        for (Persona p : Persona.values()) {
            String[] names = {p.name("ru").toLowerCase(Locale.ROOT), p.name("en").toLowerCase(Locale.ROOT), p.id};
            boolean at = false, mention = false;
            for (String name : names) {
                if (lower.startsWith("@" + name)) at = true;
                if (lower.contains(name)) mention = true;
            }
            if (at) {
                target = findOwned(player, p, 48).orElse(null);
                body = text.substring(text.indexOf(' ') > 0 ? text.indexOf(' ') + 1 : text.length()).trim();
                if (target == null) {
                    player.sendMessage(Text.literal(Lang.tr(player, "far", p.name(Lang.of(player)))).formatted(Formatting.GRAY), false);
                    return;
                }
                break;
            }
            if (mention) {
                Optional<CompanionEntity> c = findOwned(player, p, 20);
                if (c.isPresent()) { target = c.get(); break; }
            }
        }
        if (target == null && text.startsWith("@")) {
            target = findOwned(player, null, 24).orElse(null);
            body = text.substring(1).trim();
        }
        // Чат через T: просто пишешь — отвечает спутник, который рядом. «!» в начале — мимо спутника.
        if (target == null && HeartboundConfig.get().chatViaT && !text.startsWith("!")) {
            target = findOwned(player, null, 16).orElse(null);
        }
        if (target == null) return;
        if (body.isEmpty()) body = Lang.list(Lang.of(player), "kw.hello").get(0);
        final CompanionEntity companion = target;
        final String message = body;
        // Ответ отправим после того, как сообщение игрока появится в чате.
        player.getServer().execute(() -> talk(player, companion, message));
    }

    public static void talk(ServerPlayerEntity player, CompanionEntity c, String message) {
        String lang = Lang.of(player);
        if (c.isWaitingForReply()) {
            player.sendMessage(Text.literal(Lang.tr(player, "busy", c.getPersona().name(lang))).formatted(Formatting.GRAY, Formatting.ITALIC), true);
            return;
        }
        c.onTalked();
        c.getLookControl().lookAt(player, 30f, 30f);
        if (intent(player, c, message)) return;
        HeartboundConfig cfg = HeartboundConfig.get();
        if (!cfg.ollamaEnabled) {
            c.speak(player, scripted(player, c, message), true);
            return;
        }

        List<OllamaClient.Message> msgs = new ArrayList<>();
        msgs.add(new OllamaClient.Message("system", systemPrompt(player, c)));
        msgs.addAll(c.history);
        // напоминание о языке — в самом сообщении: модели вроде qwen иначе иногда отвечают по-китайски
        msgs.add(new OllamaClient.Message("user", message + "\n\n" + Lang.get(lang, "prompt.langremind")));

        c.setWaitingForReply(true);
        player.sendMessage(Text.literal(Lang.tr(player, "thinking." + c.getPersona().id)).formatted(c.getPersona().color, Formatting.ITALIC), true);
        ask(player, c, message, msgs, 0);
    }

    /** Запрос к Ollama; если ответ не на том языке — один повтор с просьбой ответить правильно. */
    private static void ask(ServerPlayerEntity player, CompanionEntity c, String message, List<OllamaClient.Message> msgs, int attempt) {
        String lang = Lang.of(player);
        HeartboundConfig cfg = HeartboundConfig.get();
        var server = player.getServer();
        OllamaClient.chat(msgs).whenComplete((reply0, err) -> server.execute(() -> {
            if (!c.isAlive() || player.isDisconnected()) { c.setWaitingForReply(false); return; }
            if (err != null || reply0 == null || reply0.isBlank()) {
                c.setWaitingForReply(false);
                String why = err == null ? "-" : OllamaClient.describe(lang, err);
                player.sendMessage(Text.literal(Lang.tr(player, "ollama.down", why)).formatted(Formatting.RED), false);
                if (!warnedOllama) {
                    warnedOllama = true;
                    HeartboundMod.LOGGER.warn("Ошибка Ollama: {}", why, err);
                }
                c.speak(player, scripted(player, c, message), true);
                return;
            }
            String reply = reply0;
            if (OllamaClient.foreignScript(reply)) {
                if (attempt == 0) {
                    HeartboundMod.LOGGER.info("Ollama ответила не на том языке — прошу повторить: {}", reply);
                    List<OllamaClient.Message> again = new ArrayList<>(msgs);
                    again.add(new OllamaClient.Message("assistant", reply));
                    again.add(new OllamaClient.Message("user", Lang.get(lang, "prompt.langfix")));
                    ask(player, c, message, again, 1);
                    return;
                }
                reply = OllamaClient.stripForeign(reply);
                if (reply.codePoints().filter(Character::isLetter).count() < 4) reply = scripted(player, c, message);
            }
            c.setWaitingForReply(false);
            warnedOllama = false;
            c.history.add(new OllamaClient.Message("user", message));
            c.history.add(new OllamaClient.Message("assistant", reply));
            int max = Math.max(2, cfg.maxHistory);
            while (c.history.size() > max) c.history.remove(0);
            c.speak(player, reply, true);
        }));
    }

    static String systemPrompt(ServerPlayerEntity player, CompanionEntity c) {
        String lang = Lang.of(player);
        Persona p = c.getPersona();
        int a = c.getAffection();
        long time = c.getWorld().getTimeOfDay() % 24000L;
        List<String> times = Lang.list(lang, "prompt.time");
        String timeStr = times.get(time < 1000 ? 0 : time < 12000 ? 1 : time < 13000 ? 2 : time < 23000 ? 3 : 0);
        String biome = c.getWorld().getBiome(c.getBlockPos()).getKey().map(k -> k.getValue().getPath()).orElse("?");
        int hostiles = c.getWorld().getEntitiesByClass(HostileEntity.class, new Box(c.getBlockPos()).expand(16), e -> true).size();
        String dim = c.getWorld().getRegistryKey().getValue().getPath();
        char g = Lang.genderOf(player);

        StringBuilder memories = new StringBuilder();
        List<String> mem = Lang.list(lang, p.key("memories"));
        for (int i = 0; i < c.getMemoriesUnlocked() && i < mem.size(); i++) memories.append("- ").append(Lang.gender(mem.get(i), g)).append('\n');

        String relation = Lang.list(lang, "prompt.relation").get(CompanionEntity.level(a));
        List<String> lore = Lang.list(lang, p.key("lore"));
        StringBuilder told = new StringBuilder();
        for (int i = 0; i < c.loreIndex() && i < lore.size(); i++) {
            String[] parts = Lang.gender(lore.get(i), g).split("\\s*\\|\\|\\s*");
            told.append("- ").append(String.join(" ", java.util.Arrays.copyOfRange(parts, 1, parts.length))).append('\n');
        }
        String task = c.getTaskKind();

        return Lang.get(lang, p.key("character")) + "\n\n"
                + Lang.format(Lang.get(lang, "prompt.relationline"), CompanionEntity.levelName(lang, a), a, relation) + "\n"
                + (memories.isEmpty() ? Lang.get(lang, "prompt.nomemories") + "\n" : Lang.get(lang, "prompt.memories") + "\n" + memories)
                + (told.isEmpty() ? "" : Lang.get(lang, "prompt.lore") + "\n" + told)
                + Lang.get(lang, "prompt.world") + "\n"
                + Lang.format(Lang.get(lang, "prompt.now"), timeStr, dim, biome,
                        c.getWorld().isRaining() ? Lang.get(lang, "prompt.rain") : "",
                        Math.round(player.getHealth()), player.getHungerManager().getFoodLevel(),
                        hostiles > 0 ? Lang.format(Lang.get(lang, "prompt.mobs"), hostiles) : "") + "\n"
                + Lang.format(Lang.get(lang, "prompt.player"), player.getName().getString(), Lang.get(lang, "prompt.gender." + g))
                + (task.isEmpty() ? "" : Lang.format(Lang.get(lang, "prompt.task"), task)) + "\n\n"
                + Lang.format(Lang.get(lang, "prompt.rules"), p.name(lang));
    }

    /** Просьбы словами: «где деревня?», «проводи до деревни», «найди железо», «построй башню», «расскажи о звёздах». */
    static boolean intent(ServerPlayerEntity player, CompanionEntity c, String message) {
        String lang = Lang.of(player);
        String m = " " + message.toLowerCase(Locale.ROOT).replace('ё', 'е') + " ";
        boolean where = has(lang, "kw.where", m) || m.contains("?");
        if (has(lang, "kw.village", m)) {
            if (has(lang, "kw.guide", m)) { c.handleAction(player, "guide", ""); return true; }
            if (where) { c.handleAction(player, "find", "village"); return true; }
        }
        if (where) {
            for (String ore : Locator.ORES) {
                if (has(lang, "kw.ore." + ore, m)) { c.handleAction(player, "find", ore); return true; }
            }
        }
        if (has(lang, "kw.build", m)) {
            for (String kind : List.of("cottage", "gazebo", "tower", "farm", "well", "garden", "house")) {
                if (has(lang, "kw.build." + kind, m)) { c.handleAction(player, "build", kind); return true; }
            }
        }
        if (has(lang, "kw.lore", m) && has(lang, "kw.lore2", m)) { c.handleAction(player, "lore", ""); return true; }
        if (has(lang, "kw.quest", m)) { c.handleAction(player, "quest", "ask"); return true; }
        return false;
    }

    private static boolean has(String lang, String key, String m) {
        for (String w : Lang.list(lang, key)) if (m.contains(w)) return true;
        // ключевые слова на другом языке тоже понимаем
        for (String w : Lang.list(lang.equals("ru") ? "en" : "ru", key)) if (m.contains(w)) return true;
        return false;
    }

    /** Запасные ответы по ключевым словам (когда Ollama выключена или недоступна). */
    static String scripted(ServerPlayerEntity player, CompanionEntity c, String message) {
        String lang = Lang.of(player);
        Persona p = c.getPersona();
        String m = " " + message.toLowerCase(Locale.ROOT) + " ";
        int a = c.getAffection();
        var r = c.getRandom();
        if (has(lang, "kw.love", m)) {
            return Lang.line(player, r, p.key(a >= 70 ? "kw.love.high" : a >= 25 ? "kw.love.mid" : "kw.love.low"));
        }
        if (has(lang, "kw.how", m)) return Lang.line(player, r, p.key("kw.how"));
        if (has(lang, "kw.who", m)) {
            int k = c.getMemoriesUnlocked();
            return k > 0 ? Lang.gender(Lang.list(lang, p.key("memories")).get(k - 1), Lang.genderOf(player)) : Lang.line(player, r, p.key("kw.who"));
        }
        if (has(lang, "kw.help", m)) return Lang.line(player, r, "tips");
        if (has(lang, "kw.bye", m)) return Lang.line(player, r, p.key("kw.bye"));
        if (has(lang, "kw.hello", m)) return Lang.line(player, r, p.key("greet"));
        return Lang.line(player, r, p.key(CompanionEntity.talkKey(a)));
    }
}
