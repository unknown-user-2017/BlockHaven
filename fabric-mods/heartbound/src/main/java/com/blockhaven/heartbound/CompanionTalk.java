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

    /** Обработка обычного сообщения в чате. */
    public static void onChat(ServerPlayerEntity player, String raw) {
        String text = raw.trim();
        if (text.isEmpty()) return;
        String lower = text.toLowerCase(Locale.ROOT);
        CompanionEntity target = null;
        String body = text;

        for (Persona p : Persona.values()) {
            String name = p.displayName.toLowerCase(Locale.ROOT);
            if (lower.startsWith("@" + name) || lower.startsWith("@" + p.id)) {
                target = findOwned(player, p, 48).orElse(null);
                body = text.substring(text.indexOf(' ') > 0 ? text.indexOf(' ') + 1 : text.length()).trim();
                if (target == null) {
                    player.sendMessage(Text.literal(p.displayName + " далеко и не слышит тебя. (/companion summon " + p.id + ")").formatted(Formatting.GRAY), false);
                    return;
                }
                break;
            }
            if (lower.contains(name) || lower.contains(p.id)) {
                Optional<CompanionEntity> c = findOwned(player, p, 20);
                if (c.isPresent()) { target = c.get(); break; }
            }
        }
        if (target == null && text.startsWith("@")) {
            target = findOwned(player, null, 24).orElse(null);
            body = text.substring(1).trim();
        }
        if (target == null) return;
        if (body.isEmpty()) body = "Привет!";
        final CompanionEntity companion = target;
        final String message = body;
        // Ответ отправим после того, как сообщение игрока появится в чате.
        player.getServer().execute(() -> talk(player, companion, message));
    }

    public static void talk(ServerPlayerEntity player, CompanionEntity c, String message) {
        if (c.isWaitingForReply()) {
            player.sendMessage(Text.literal(c.getPersona().displayName + " ещё думает над прошлым ответом…").formatted(Formatting.GRAY, Formatting.ITALIC), true);
            return;
        }
        c.onTalked();
        c.getLookControl().lookAt(player, 30f, 30f);
        HeartboundConfig cfg = HeartboundConfig.get();
        if (!cfg.ollamaEnabled) {
            c.say(player, scripted(c, message));
            return;
        }

        List<OllamaClient.Message> msgs = new ArrayList<>();
        msgs.add(new OllamaClient.Message("system", systemPrompt(player, c)));
        msgs.addAll(c.history);
        msgs.add(new OllamaClient.Message("user", message));

        c.setWaitingForReply(true);
        player.sendMessage(Text.literal("✦ " + c.getPersona().displayName + (c.getPersona() == Persona.LIRA ? " задумалась…" : " задумался…"))
                .formatted(c.getPersona().color, Formatting.ITALIC), true);

        var server = player.getServer();
        OllamaClient.chat(msgs).whenComplete((reply, err) -> server.execute(() -> {
            c.setWaitingForReply(false);
            if (!c.isAlive() || player.isDisconnected()) return;
            if (err != null || reply == null || reply.isBlank()) {
                if (!warnedOllama) {
                    warnedOllama = true;
                    Throwable cause = err != null && err.getCause() != null ? err.getCause() : err;
                    player.sendMessage(Text.literal("[Heartbound] Ollama не отвечает (" + (cause == null ? "пустой ответ" : cause.getMessage())
                            + "). Запусти Ollama и проверь /companion ollama status. Пока отвечаю заготовками.").formatted(Formatting.RED), false);
                    HeartboundMod.LOGGER.warn("Ошибка Ollama", err);
                }
                c.say(player, scripted(c, message));
                return;
            }
            warnedOllama = false;
            c.history.add(new OllamaClient.Message("user", message));
            c.history.add(new OllamaClient.Message("assistant", reply));
            int max = Math.max(2, cfg.maxHistory);
            while (c.history.size() > max) c.history.remove(0);
            c.say(player, reply);
        }));
    }

    static String systemPrompt(ServerPlayerEntity player, CompanionEntity c) {
        Persona p = c.getPersona();
        int a = c.getAffection();
        long time = c.getWorld().getTimeOfDay() % 24000L;
        String timeStr = time < 1000 ? "рассвет" : time < 12000 ? "день" : time < 13000 ? "закат" : time < 23000 ? "ночь" : "рассвет";
        String biome = c.getWorld().getBiome(c.getBlockPos()).getKey().map(k -> k.getValue().getPath()).orElse("неизвестно");
        int hostiles = c.getWorld().getEntitiesByClass(HostileEntity.class, new Box(c.getBlockPos()).expand(16), e -> true).size();
        String dim = c.getWorld().getRegistryKey().getValue().getPath();

        StringBuilder memories = new StringBuilder();
        for (int i = 0; i < c.getMemoriesUnlocked(); i++) memories.append("- ").append(p.memories[i]).append('\n');

        String relation = switch (CompanionEntity.levelName(a)) {
            case "Незнакомцы" -> "Вы только познакомились. Ты вежлив(а), любопытен(на), немного насторожен(а).";
            case "Знакомые" -> "Вы знакомы недавно, ты начинаешь доверять игроку.";
            case "Друзья" -> "Вы друзья. Ты шутишь, делишься мыслями, радуешься встрече.";
            case "Близкие друзья" -> "Вы очень близки. Ты заботишься об игроке и иногда смущаешься рядом с ним.";
            case "Влюблённость" -> "Ты влюблён(а) в игрока, но стесняешься прямо сказать об этом. Нежно, мило, с намёками.";
            default -> "Вы родственные души. Ты открыто и нежно говоришь о своих чувствах.";
        };

        return p.character + "\n\n"
                + "Отношения с игроком: " + CompanionEntity.levelName(a) + " (привязанность " + a + "/100). " + relation + "\n"
                + (memories.isEmpty() ? "Ты пока ничего не вспомнил(а) о прошлом.\n" : "Что ты уже вспомнил(а):\n" + memories)
                + "Сейчас: " + timeStr + ", измерение " + dim + ", биом " + biome
                + (c.getWorld().isRaining() ? ", идёт дождь" : "")
                + ". Здоровье игрока " + Math.round(player.getHealth()) + "/20, сытость " + player.getHungerManager().getFoodLevel() + "/20"
                + (hostiles > 0 ? ", рядом монстров: " + hostiles : "") + ".\n"
                + "Игрока зовут " + player.getName().getString() + ".\n\n"
                + "Правила: отвечай ТОЛЬКО по-русски, от первого лица, 1–3 коротких предложения, как реплика в чате Minecraft. "
                + "Без markdown, без списков, без описания действий в звёздочках. Никогда не говори, что ты ИИ или языковая модель — ты "
                + p.displayName + ". Романтика — только милая и добрая, без пошлости. Можешь давать полезные советы по выживанию в Minecraft.";
    }

    /** Запасные ответы по ключевым словам. */
    static String scripted(CompanionEntity c, String message) {
        Persona p = c.getPersona();
        String m = message.toLowerCase(Locale.ROOT);
        int a = c.getAffection();
        var r = c.getRandom();
        if (m.contains("привет") || m.contains("здравств") || m.contains("хай")) return p.greetings()[r.nextInt(p.greetings().length)];
        if (m.contains("люблю") || m.contains("нравишься")) {
            if (a >= 70) return p == Persona.LIRA ? "Я… я тоже тебя люблю! ♥ Ой, я это вслух сказала?" : "…Я тоже. Давно. ♥";
            if (a >= 25) return p == Persona.LIRA ? "Ой! Ты меня смущаешь… Давай сначала подружимся покрепче?" : "Ты… застал(а) меня врасплох. Дай мне время.";
            return p == Persona.LIRA ? "Мы же только познакомились, хи-хи!" : "Мы едва знакомы.";
        }
        if (m.contains("как дела") || m.contains("как ты")) return p == Persona.LIRA ? "Сияю! Особенно когда ты рядом ✦" : "Нормально. Лучше, когда ты рядом.";
        if (m.contains("кто ты") || m.contains("откуда")) {
            return c.getMemoriesUnlocked() > 0 ? p.memories[c.getMemoriesUnlocked() - 1]
                    : (p == Persona.LIRA ? "Я упала со звёзд… больше ничего не помню. Поможешь мне вспомнить?" : "Не знаю. Я упал с неба. Это всё.");
        }
        if (m.contains("помоги") || m.contains("что делать") || m.contains("совет")) {
            String[] tips = {"Ночью ставь факелы вокруг дома — монстры не появляются на свету.",
                    "Железо чаще всего встречается на высоте около 16 и в горах.",
                    "Если заблудился — запомни, где садится солнце: это запад.",
                    "Алмазы ищи глубоко, ниже нулевой высоты.",
                    "Кровать ставит точку возрождения. Не забудь поспать!"};
            return tips[r.nextInt(tips.length)];
        }
        if (m.contains("пока") || m.contains("спокойной")) return p == Persona.LIRA ? "Сладких снов! Пусть тебе приснятся звёзды ✦" : "Спи. Я посторожу.";
        String[] lines = p.talkFallback(a);
        return lines[r.nextInt(lines.length)];
    }
}
