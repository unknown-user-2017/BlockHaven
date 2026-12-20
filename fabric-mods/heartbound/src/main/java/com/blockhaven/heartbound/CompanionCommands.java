package com.blockhaven.heartbound;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.command.CommandSource;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

/** Команда /companion (короткий вариант: /cmp). */
public final class CompanionCommands {
    private CompanionCommands() {}

    private static final SuggestionProvider<ServerCommandSource> PERSONAS = (ctx, b) ->
            CommandSource.suggestMatching(Arrays.stream(Persona.values()).map(p -> p.id), b);

    public static void register(CommandDispatcher<ServerCommandSource> d) {
        var root = d.register(literal("companion")
                .executes(CompanionCommands::help)
                .then(literal("help").executes(CompanionCommands::help))
                .then(literal("summon").then(argument("who", StringArgumentType.word()).suggests(PERSONAS).executes(CompanionCommands::summon)))
                .then(literal("info").executes(ctx -> info(ctx, null))
                        .then(argument("who", StringArgumentType.word()).suggests(PERSONAS).executes(ctx -> info(ctx, StringArgumentType.getString(ctx, "who")))))
                .then(literal("list").executes(CompanionCommands::list))
                .then(literal("talk").then(argument("text", StringArgumentType.greedyString()).executes(CompanionCommands::talk)))
                .then(literal("follow").executes(ctx -> sit(ctx, false, null))
                        .then(argument("who", StringArgumentType.word()).suggests(PERSONAS).executes(ctx -> sit(ctx, false, who(ctx)))))
                .then(literal("stay").executes(ctx -> sit(ctx, true, null))
                        .then(argument("who", StringArgumentType.word()).suggests(PERSONAS).executes(ctx -> sit(ctx, true, who(ctx)))))
                .then(literal("story").executes(ctx -> story(ctx, null))
                        .then(argument("who", StringArgumentType.word()).suggests(PERSONAS).executes(ctx -> story(ctx, who(ctx)))))
                .then(literal("gifts").executes(ctx -> gifts(ctx, null))
                        .then(argument("who", StringArgumentType.word()).suggests(PERSONAS).executes(ctx -> gifts(ctx, who(ctx)))))
                .then(literal("forget").executes(CompanionCommands::forget))
                .then(literal("dismiss").executes(CompanionCommands::dismiss))
                .then(literal("affection").requires(s -> s.hasPermissionLevel(2))
                        .then(argument("value", IntegerArgumentType.integer(0, 100)).executes(CompanionCommands::setAffection)))
                .then(literal("ollama")
                        .executes(CompanionCommands::ollamaStatus)
                        .then(literal("status").executes(CompanionCommands::ollamaStatus))
                        .then(literal("on").executes(ctx -> ollamaToggle(ctx, true)))
                        .then(literal("off").executes(ctx -> ollamaToggle(ctx, false)))
                        .then(literal("model").then(argument("name", StringArgumentType.greedyString()).executes(CompanionCommands::ollamaModel)))
                        .then(literal("url").then(argument("url", StringArgumentType.greedyString()).executes(CompanionCommands::ollamaUrl)))));
        d.register(literal("cmp").redirect(root));
    }

    private static Persona who(CommandContext<ServerCommandSource> ctx) {
        return Persona.byId(StringArgumentType.getString(ctx, "who"));
    }

    private static void msg(CommandContext<ServerCommandSource> ctx, Text t) {
        ctx.getSource().sendFeedback(() -> t, false);
    }

    private static Text line(String cmd, String desc) {
        return Text.literal("  " + cmd).formatted(Formatting.LIGHT_PURPLE).append(Text.literal(" — " + desc).formatted(Formatting.GRAY));
    }

    private static int help(CommandContext<ServerCommandSource> ctx) {
        msg(ctx, Text.literal("✦ Heartbound: Звёздные спутники ✦").formatted(Formatting.GOLD, Formatting.BOLD));
        msg(ctx, Text.literal("Лира и Кай упали с неба и потеряли память. Подружись с ними — и они вспомнят, кто они.").formatted(Formatting.ITALIC, Formatting.GRAY));
        msg(ctx, line("/companion summon lira|kai", "позвать спутника (или подозвать к себе)"));
        msg(ctx, line("/companion info [lira|kai]", "привязанность, уровень отношений, здоровье"));
        msg(ctx, line("/companion talk <текст>", "сказать ближайшему спутнику"));
        msg(ctx, line("@Лира текст / «Кай, ...»", "то же самое прямо в чате"));
        msg(ctx, line("/companion follow | stay [lira|kai]", "идти за тобой / ждать на месте (или Shift+ПКМ)"));
        msg(ctx, line("/companion gifts", "что любит ближайший спутник"));
        msg(ctx, line("/companion story", "открытые воспоминания"));
        msg(ctx, line("/companion list", "все твои спутники"));
        msg(ctx, line("/companion forget", "очистить память разговора"));
        msg(ctx, line("/companion dismiss", "попрощаться (спутник исчезнет)"));
        msg(ctx, line("/companion ollama [status|on|off|model <имя>|url <адрес>]", "настройка ИИ-разговоров"));
        msg(ctx, line("/companion affection <0-100>", "(для тестов, нужен op) задать привязанность"));
        msg(ctx, Text.literal("ПКМ пустой рукой — поздороваться. ПКМ с предметом — подарить. Короткая команда: /cmp").formatted(Formatting.DARK_GRAY));
        msg(ctx, Text.literal("Клавиша J — меню спутников. Настройки Ollama — кнопка «♥ Спутники и Ollama» на главном экране.").formatted(Formatting.DARK_GRAY));
        return 1;
    }

    private static Optional<CompanionEntity> nearest(CommandContext<ServerCommandSource> ctx, Persona p) throws CommandSyntaxException {
        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
        Optional<CompanionEntity> c = CompanionTalk.findOwned(player, p, 64);
        if (c.isEmpty()) {
            msg(ctx, Text.literal("Рядом нет твоего спутника. Позови его: /companion summon lira или kai").formatted(Formatting.GRAY));
        }
        return c;
    }

    private static int summon(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
        Persona p = Persona.byId(StringArgumentType.getString(ctx, "who"));
        if (p == null) {
            msg(ctx, Text.literal("Таких спутников нет. Есть: lira (Лира), kai (Кай)").formatted(Formatting.RED));
            return 0;
        }
        ServerWorld world = player.getServerWorld();
        double x = player.getX() + player.getRotationVector().x * 2, z = player.getZ() + player.getRotationVector().z * 2;

        for (CompanionEntity c : CompanionTalk.allOwned(player)) {
            if (c.getPersona() == p) {
                if (c.getWorld() == world) {
                    c.setSitting(false);
                    c.setInSittingPose(false);
                    c.requestTeleport(x, player.getY(), z);
                    c.burst(ParticleTypes.END_ROD, 20);
                    c.say(player, p == Persona.LIRA ? "Я тут! Ты звал(а)? ✦" : "Здесь.");
                    return 1;
                }
                c.discard(); // спутник был в другом измерении — переносим его (привязанность сохраняем)
                return spawn(player, p, x, z, c.getAffection(), c.getMemoriesUnlocked());
            }
        }
        return spawn(player, p, x, z, 0, 0);
    }

    private static int spawn(ServerPlayerEntity player, Persona p, double x, double z, int affection, int memories) {
        ServerWorld world = player.getServerWorld();
        CompanionEntity c = HeartboundMod.typeOf(p).create(world);
        if (c == null) return 0;
        c.refreshPositionAndAngles(x, player.getY(), z, player.getYaw() + 180f, 0f);
        c.setOwner(player);
        c.setTamed(true, true);
        c.setCustomName(Text.literal(p.displayName).formatted(p.color));
        c.equipDefaultGear();
        c.restore(affection, memories);
        world.spawnEntity(c);
        world.spawnParticles(ParticleTypes.END_ROD, x, player.getY() + 1, z, 60, 0.3, 1.2, 0.3, 0.08);
        world.spawnParticles(ParticleTypes.FIREWORK, x, player.getY() + 4, z, 30, 0.2, 2.0, 0.2, 0.05);
        world.playSound(null, c.getBlockPos(), SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.NEUTRAL, 1.5f, 1.0f);
        if (affection == 0) {
            c.say(player, p == Persona.LIRA
                    ? "Ай-ай… где я? Ой! Привет! Я… Лира. Кажется. Я упала с неба — и, похоже, прямо к тебе ✦"
                    : "…Голова гудит. Я Кай. Я упал со звёзд. Не знаю почему. Но, похоже, теперь я охраняю тебя.");
            player.sendMessage(Text.literal("Подсказка: дари подарки (ПКМ предметом) и разговаривай — так растёт привязанность и открываются воспоминания.").formatted(Formatting.DARK_GRAY), false);
        } else {
            c.say(player, p == Persona.LIRA ? "Я нашла дорогу к тебе сквозь измерения! ✦" : "Я нашёл дорогу к тебе сквозь измерения.");
        }
        return 1;
    }

    private static int info(CommandContext<ServerCommandSource> ctx, String who) throws CommandSyntaxException {
        Persona p = who == null ? null : Persona.byId(who);
        Optional<CompanionEntity> oc = nearest(ctx, p);
        if (oc.isEmpty()) return 0;
        CompanionEntity c = oc.get();
        int a = c.getAffection();
        msg(ctx, c.prefix().append(Text.literal(CompanionEntity.levelName(a)).formatted(Formatting.GOLD)));
        msg(ctx, Text.literal("  Привязанность: " + CompanionEntity.heartsBar(a) + " §7" + a + "/100"));
        int next = -1;
        for (int t : Persona.MEMORY_THRESHOLDS) if (a < t) { next = t; break; }
        msg(ctx, Text.literal("  Воспоминания: " + c.getMemoriesUnlocked() + "/5" + (next > 0 ? " (следующее на " + next + ")" : " — всё вспомнено ♥")).formatted(Formatting.GRAY));
        msg(ctx, Text.literal("  Здоровье: " + Math.round(c.getHealth()) + "/" + Math.round(c.getMaxHealth()) + (c.isSitting() ? " · ждёт на месте" : " · следует за тобой")).formatted(Formatting.GRAY));
        if (a >= 40) msg(ctx, Text.literal("  ✦ Лечит тебя, когда мало здоровья").formatted(Formatting.GREEN));
        if (a >= 60) msg(ctx, Text.literal("  ✦ Каждое утро приносит подарок").formatted(Formatting.GREEN));
        return 1;
    }

    private static int list(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        List<CompanionEntity> all = CompanionTalk.allOwned(ctx.getSource().getPlayerOrThrow());
        if (all.isEmpty()) {
            msg(ctx, Text.literal("У тебя пока нет спутников (или они в незагруженных чанках).").formatted(Formatting.GRAY));
            return 0;
        }
        for (CompanionEntity c : all) {
            msg(ctx, c.prefix().append(Text.literal(CompanionEntity.heartsBar(c.getAffection()) + " §7" + c.getAffection()
                    + " · " + c.getBlockPos().toShortString() + " · " + c.getWorld().getRegistryKey().getValue().getPath())));
        }
        return all.size();
    }

    private static int talk(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        Optional<CompanionEntity> c = nearest(ctx, null);
        if (c.isEmpty()) return 0;
        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
        String text = StringArgumentType.getString(ctx, "text");
        player.sendMessage(Text.literal("Ты → " + c.get().getPersona().displayName + ": ").formatted(Formatting.GRAY).append(Text.literal(text).formatted(Formatting.WHITE)), false);
        CompanionTalk.talk(player, c.get(), text);
        return 1;
    }

    private static int sit(CommandContext<ServerCommandSource> ctx, boolean sit, Persona p) throws CommandSyntaxException {
        Optional<CompanionEntity> oc = nearest(ctx, p);
        if (oc.isEmpty()) return 0;
        CompanionEntity c = oc.get();
        c.setSitting(sit);
        c.setInSittingPose(sit);
        c.getNavigation().stop();
        c.say(ctx.getSource().getPlayerOrThrow(), sit ? "Жду тебя здесь." : "Иду за тобой!");
        return 1;
    }

    private static int story(CommandContext<ServerCommandSource> ctx, Persona who) throws CommandSyntaxException {
        Optional<CompanionEntity> oc = nearest(ctx, who);
        if (oc.isEmpty()) return 0;
        CompanionEntity c = oc.get();
        msg(ctx, Text.literal("✦ Воспоминания: " + c.getPersona().displayName + " ✦").formatted(Formatting.GOLD));
        for (int i = 0; i < 5; i++) {
            if (i < c.getMemoriesUnlocked()) {
                msg(ctx, Text.literal("  " + (i + 1) + ". " + c.getPersona().memories[i]).formatted(Formatting.WHITE));
            } else {
                msg(ctx, Text.literal("  " + (i + 1) + ". ??? (привязанность " + Persona.MEMORY_THRESHOLDS[i] + ")").formatted(Formatting.DARK_GRAY));
            }
        }
        return 1;
    }

    private static int gifts(CommandContext<ServerCommandSource> ctx, Persona who) throws CommandSyntaxException {
        Optional<CompanionEntity> oc = nearest(ctx, who);
        if (oc.isEmpty()) return 0;
        Persona p = oc.get().getPersona();
        msg(ctx, Text.literal("✦ Что любит " + p.displayName + " ✦").formatted(Formatting.GOLD));
        msg(ctx, Text.literal("  ♥♥ Обожает (+8): " + p.lovedHint()).formatted(Formatting.LIGHT_PURPLE));
        msg(ctx, Text.literal("  ♥ Нравится (+4): " + p.likedHint()).formatted(Formatting.AQUA));
        msg(ctx, Text.literal("  Любая еда (+1). Гнилая плоть, ядовитый картофель, кости, земля — лучше не надо (−3).").formatted(Formatting.GRAY));
        msg(ctx, Text.literal("  Ещё +1: разговор (раз в 1,5 мин) и победа над монстром вместе (раз в минуту).").formatted(Formatting.GRAY));
        return 1;
    }

    private static int forget(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        Optional<CompanionEntity> oc = nearest(ctx, null);
        if (oc.isEmpty()) return 0;
        oc.get().history.clear();
        msg(ctx, Text.literal("Память разговора очищена (привязанность и воспоминания остались).").formatted(Formatting.GRAY));
        return 1;
    }

    private static int dismiss(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        Optional<CompanionEntity> oc = nearest(ctx, null);
        if (oc.isEmpty()) return 0;
        CompanionEntity c = oc.get();
        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
        c.say(player, c.getPersona() == Persona.LIRA ? "Ты… прогоняешь меня? Ладно. Я буду смотреть на тебя с неба ✦" : "Понял. Если позовёшь — вернусь.");
        c.burst(ParticleTypes.END_ROD, 50);
        c.discard();
        msg(ctx, Text.literal("Спутник вернулся на небо. Его можно снова позвать, но знакомиться придётся заново.").formatted(Formatting.GRAY));
        return 1;
    }

    private static int setAffection(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        Optional<CompanionEntity> oc = nearest(ctx, null);
        if (oc.isEmpty()) return 0;
        int v = IntegerArgumentType.getInteger(ctx, "value");
        oc.get().setAffection(v);
        msg(ctx, Text.literal("Привязанность = " + v).formatted(Formatting.GRAY));
        return 1;
    }

    private static int ollamaStatus(CommandContext<ServerCommandSource> ctx) {
        HeartboundConfig cfg = HeartboundConfig.get();
        ServerCommandSource src = ctx.getSource();
        msg(ctx, Text.literal("Ollama: " + (cfg.ollamaEnabled ? "§aвключена" : "§cвыключена") + "§7 · " + cfg.ollamaUrl + " · модель §f" + cfg.model).formatted(Formatting.GRAY));
        msg(ctx, Text.literal("Проверяю соединение…").formatted(Formatting.DARK_GRAY));
        OllamaClient.listModels().whenComplete((models, err) -> src.getServer().execute(() -> {
            if (err != null) {
                src.sendFeedback(() -> Text.literal("✗ Ollama недоступна. Установи с ollama.com, запусти и скачай модель: ollama pull qwen2.5:7b").formatted(Formatting.RED), false);
            } else if (models.isEmpty()) {
                src.sendFeedback(() -> Text.literal("✓ Ollama работает, но моделей нет. Выполни: ollama pull qwen2.5:7b").formatted(Formatting.YELLOW), false);
            } else {
                src.sendFeedback(() -> Text.literal("✓ Ollama работает. Модели: " + String.join(", ", models)).formatted(Formatting.GREEN), false);
                if (!models.contains(cfg.model) && models.stream().noneMatch(m -> m.startsWith(cfg.model + ":"))) {
                    src.sendFeedback(() -> Text.literal("  Модели «" + cfg.model + "» нет — будет взята " + models.get(0) + ". Сменить: /companion ollama model <имя>").formatted(Formatting.YELLOW), false);
                }
            }
        }));
        return 1;
    }

    private static int ollamaToggle(CommandContext<ServerCommandSource> ctx, boolean on) {
        HeartboundConfig.get().ollamaEnabled = on;
        HeartboundConfig.save();
        msg(ctx, Text.literal(on ? "Разговоры через Ollama включены." : "Ollama выключена — спутники отвечают заготовленными фразами.").formatted(Formatting.GRAY));
        return 1;
    }

    private static int ollamaModel(CommandContext<ServerCommandSource> ctx) {
        HeartboundConfig.get().model = StringArgumentType.getString(ctx, "name").trim();
        HeartboundConfig.save();
        msg(ctx, Text.literal("Модель: " + HeartboundConfig.get().model).formatted(Formatting.GRAY));
        return 1;
    }

    private static int ollamaUrl(CommandContext<ServerCommandSource> ctx) {
        HeartboundConfig.get().ollamaUrl = StringArgumentType.getString(ctx, "url").trim();
        HeartboundConfig.save();
        msg(ctx, Text.literal("Адрес Ollama: " + HeartboundConfig.get().ollamaUrl).formatted(Formatting.GRAY));
        return 1;
    }
}
