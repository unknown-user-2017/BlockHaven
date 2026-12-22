package com.blockhaven.heartbound;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.command.CommandSource;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

/** Команда /companion (короткий вариант: /cmp). Всё то же самое есть в окне на клавишу R. */
public final class CompanionCommands {
    private CompanionCommands() {}

    private static final SuggestionProvider<ServerCommandSource> PERSONAS = (ctx, b) ->
            CommandSource.suggestMatching(Arrays.stream(Persona.values()).map(p -> p.id), b);
    private static final SuggestionProvider<ServerCommandSource> ACTIONS = (ctx, b) ->
            CommandSource.suggestMatching(CompanionEntity.ACT_MIN.keySet(), b);
    private static final SuggestionProvider<ServerCommandSource> TASKS = (ctx, b) ->
            CommandSource.suggestMatching(List.of("tunnel", "stairs", "chop", "torches", "house", "stop"), b);
    private static final SuggestionProvider<ServerCommandSource> FETCH = (ctx, b) ->
            CommandSource.suggestMatching(Tasks.FETCH, b);

    public static void register(CommandDispatcher<ServerCommandSource> d) {
        var root = d.register(literal("companion")
                .executes(CompanionCommands::help)
                .then(literal("help").executes(CompanionCommands::help))
                .then(literal("choose").executes(ctx -> { Companions.action(ctx.getSource().getPlayerOrThrow(), -1, "choose", ""); return 1; })
                        .then(argument("who", StringArgumentType.word()).suggests((c, b) -> CommandSource.suggestMatching(List.of("lira", "kai", "both"), b))
                                .executes(ctx -> { Companions.choose(ctx.getSource().getPlayerOrThrow(), StringArgumentType.getString(ctx, "who"), ""); return 1; })))
                .then(literal("summon").then(argument("who", StringArgumentType.word()).suggests(PERSONAS).executes(CompanionCommands::summon)))
                .then(literal("info").executes(ctx -> info(ctx, null))
                        .then(argument("who", StringArgumentType.word()).suggests(PERSONAS).executes(ctx -> info(ctx, who(ctx)))))
                .then(literal("list").executes(CompanionCommands::list))
                .then(literal("talk").then(argument("text", StringArgumentType.greedyString()).executes(CompanionCommands::talk)))
                .then(literal("follow").executes(ctx -> act(ctx, null, "follow", ""))
                        .then(argument("who", StringArgumentType.word()).suggests(PERSONAS).executes(ctx -> act(ctx, who(ctx), "follow", ""))))
                .then(literal("stay").executes(ctx -> act(ctx, null, "sit", ""))
                        .then(argument("who", StringArgumentType.word()).suggests(PERSONAS).executes(ctx -> act(ctx, who(ctx), "sit", ""))))
                .then(literal("act").then(argument("action", StringArgumentType.word()).suggests(ACTIONS)
                        .executes(ctx -> act(ctx, null, StringArgumentType.getString(ctx, "action"), ""))))
                .then(literal("task").then(argument("task", StringArgumentType.word()).suggests(TASKS)
                        .executes(ctx -> {
                            String t = StringArgumentType.getString(ctx, "task");
                            return t.equals("stop") ? act(ctx, null, "stop", "") : act(ctx, null, "task", t);
                        })))
                .then(literal("fetch").then(argument("what", StringArgumentType.word()).suggests(FETCH)
                        .executes(ctx -> act(ctx, null, "fetch", StringArgumentType.getString(ctx, "what")))))
                .then(literal("quest").then(argument("op", StringArgumentType.word())
                        .suggests((c, b) -> CommandSource.suggestMatching(List.of("accept", "decline", "give", "ask"), b))
                        .executes(ctx -> act(ctx, null, "quest", StringArgumentType.getString(ctx, "op")))
                        .then(argument("who", StringArgumentType.word()).suggests(PERSONAS)
                                .executes(ctx -> act(ctx, who(ctx), "quest", StringArgumentType.getString(ctx, "op"))))))
                .then(literal("find").then(argument("what", StringArgumentType.word())
                        .suggests((c, b) -> CommandSource.suggestMatching(Stream.concat(Stream.of("village"), Locator.ORES.stream()), b))
                        .executes(ctx -> act(ctx, null, "find", StringArgumentType.getString(ctx, "what")))))
                .then(literal("guide").executes(ctx -> act(ctx, null, "guide", "")))
                .then(literal("build").then(argument("what", StringArgumentType.word())
                        .suggests((c, b) -> CommandSource.suggestMatching(Builds.KINDS, b))
                        .executes(ctx -> act(ctx, null, "build", StringArgumentType.getString(ctx, "what")))))
                .then(literal("lore").executes(ctx -> act(ctx, null, "lore", ""))
                        .then(argument("who", StringArgumentType.word()).suggests(PERSONAS).executes(ctx -> act(ctx, who(ctx), "lore", ""))))
                .then(literal("story").executes(ctx -> story(ctx, null))
                        .then(argument("who", StringArgumentType.word()).suggests(PERSONAS).executes(ctx -> story(ctx, who(ctx)))))
                .then(literal("gifts").executes(ctx -> gifts(ctx, null))
                        .then(argument("who", StringArgumentType.word()).suggests(PERSONAS).executes(ctx -> gifts(ctx, who(ctx)))))
                .then(literal("gender").then(argument("g", StringArgumentType.word()).suggests((c, b) -> CommandSource.suggestMatching(List.of("m", "f"), b))
                        .executes(CompanionCommands::gender)))
                .then(literal("director").executes(ctx -> { msg(ctx, Text.literal(Director.status(ctx.getSource().getPlayerOrThrow())).formatted(Formatting.LIGHT_PURPLE)); return 1; })
                        .then(literal("event").then(argument("name", StringArgumentType.word())
                                .suggests((c, b) -> CommandSource.suggestMatching(Director.EVENTS, b))
                                .executes(ctx -> {
                                    var p = ctx.getSource().getPlayerOrThrow();
                                    boolean ok = Director.fire(p, StringArgumentType.getString(ctx, "name"));
                                    msg(ctx, Text.literal(Lang.tr(p, ok ? "dir.fired" : "dir.cant")).formatted(ok ? Formatting.LIGHT_PURPLE : Formatting.GRAY));
                                    return ok ? 1 : 0;
                                })))
                        .then(literal("mode").then(argument("m", StringArgumentType.word())
                                .suggests((c, b) -> CommandSource.suggestMatching(List.of("off", "rare", "normal", "often"), b))
                                .executes(ctx -> {
                                    String m = StringArgumentType.getString(ctx, "m");
                                    if (!List.of("off", "rare", "normal", "often").contains(m)) return 0;
                                    HeartboundConfig.get().director = m;
                                    HeartboundConfig.save();
                                    msg(ctx, Text.literal(Director.status(ctx.getSource().getPlayerOrThrow())).formatted(Formatting.LIGHT_PURPLE));
                                    return 1;
                                }))))
                .then(literal("forget").executes(CompanionCommands::forget))
                .then(literal("dismiss").executes(CompanionCommands::dismiss))
                .then(literal("affection").requires(s -> s.hasPermissionLevel(2))
                        .then(argument("value", IntegerArgumentType.integer(0, 100)).executes(CompanionCommands::setAffection)))
                .then(literal("ollama")
                        .executes(CompanionCommands::ollamaStatus)
                        .then(literal("status").executes(CompanionCommands::ollamaStatus))
                        .then(literal("test").executes(CompanionCommands::ollamaTest))
                        .then(literal("on").executes(ctx -> ollamaToggle(ctx, true)))
                        .then(literal("off").executes(ctx -> ollamaToggle(ctx, false)))
                        .then(literal("model").then(argument("name", StringArgumentType.greedyString()).executes(CompanionCommands::ollamaModel)))
                        .then(literal("url").then(argument("url", StringArgumentType.greedyString()).executes(CompanionCommands::ollamaUrl)))));
        d.register(literal("cmp").redirect(root));
    }

    private static Persona who(CommandContext<ServerCommandSource> ctx) {
        return Persona.byId(StringArgumentType.getString(ctx, "who"));
    }

    private static ServerPlayerEntity player(CommandContext<ServerCommandSource> ctx) {
        return ctx.getSource().getPlayer();
    }

    private static String tr(CommandContext<ServerCommandSource> ctx, String key, Object... args) {
        ServerPlayerEntity p = player(ctx);
        if (p != null) return Lang.tr(p, key, args);
        return Lang.format(Lang.get("en", key), args);
    }

    private static String lang(CommandContext<ServerCommandSource> ctx) {
        ServerPlayerEntity p = player(ctx);
        return p == null ? "en" : Lang.of(p);
    }

    private static void msg(CommandContext<ServerCommandSource> ctx, Text t) {
        ctx.getSource().sendFeedback(() -> t, false);
    }

    private static int help(CommandContext<ServerCommandSource> ctx) {
        String lang = lang(ctx);
        msg(ctx, Text.literal(Lang.get(lang, "cmd.help.title")).formatted(Formatting.GOLD, Formatting.BOLD));
        msg(ctx, Text.literal(Lang.get(lang, "cmd.help.lore")).formatted(Formatting.ITALIC, Formatting.GRAY));
        for (String l : Lang.list(lang, "cmd.help.lines")) {
            int i = l.indexOf(" — ");
            if (i < 0) { msg(ctx, Text.literal(l).formatted(Formatting.DARK_GRAY)); continue; }
            msg(ctx, Text.literal("  " + l.substring(0, i)).formatted(Formatting.LIGHT_PURPLE).append(Text.literal(l.substring(i)).formatted(Formatting.GRAY)));
        }
        return 1;
    }

    private static Optional<CompanionEntity> nearest(CommandContext<ServerCommandSource> ctx, Persona p) throws CommandSyntaxException {
        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
        Optional<CompanionEntity> c = CompanionTalk.findOwned(player, p, 64);
        if (c.isEmpty()) msg(ctx, Text.literal(tr(ctx, "nocompanion")).formatted(Formatting.GRAY));
        return c;
    }

    private static int summon(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
        Persona p = who(ctx);
        if (p == null) {
            msg(ctx, Text.literal(tr(ctx, "unknown.persona")).formatted(Formatting.RED));
            return 0;
        }
        return Companions.summon(player, p) != null ? 1 : 0;
    }

    private static int act(CommandContext<ServerCommandSource> ctx, Persona p, String action, String arg) throws CommandSyntaxException {
        Optional<CompanionEntity> oc = nearest(ctx, p);
        if (oc.isEmpty()) return 0;
        oc.get().handleAction(ctx.getSource().getPlayerOrThrow(), action, arg);
        return 1;
    }

    private static int info(CommandContext<ServerCommandSource> ctx, Persona p) throws CommandSyntaxException {
        Optional<CompanionEntity> oc = nearest(ctx, p);
        if (oc.isEmpty()) return 0;
        CompanionEntity c = oc.get();
        String lang = lang(ctx);
        int a = c.getAffection();
        msg(ctx, c.prefix(lang).append(Text.literal(CompanionEntity.levelName(lang, a)).formatted(Formatting.GOLD)));
        msg(ctx, Text.literal("  " + Lang.get(lang, "affection") + ": " + CompanionEntity.heartsBar(a) + " §7" + a + "/100"));
        int next = -1;
        for (int t : Persona.MEMORY_THRESHOLDS) if (a < t) { next = t; break; }
        msg(ctx, Text.literal("  " + Lang.format(Lang.get(lang, next > 0 ? "cmd.info.memories" : "cmd.info.allmemories"), c.getMemoriesUnlocked(), next)).formatted(Formatting.GRAY));
        msg(ctx, Text.literal("  " + Lang.format(Lang.get(lang, c.isSitting() ? "cmd.info.waiting" : "cmd.info.following"), Math.round(c.getHealth()), Math.round(c.getMaxHealth()))).formatted(Formatting.GRAY));
        if (!c.getTaskKind().isEmpty()) msg(ctx, Text.literal("  " + Lang.get(lang, "ui.task." + c.getTaskKind())).formatted(Formatting.YELLOW));
        if (a >= 40) msg(ctx, Text.literal("  " + Lang.get(lang, "cmd.info.heals")).formatted(Formatting.GREEN));
        if (a >= 60) msg(ctx, Text.literal("  " + Lang.get(lang, "cmd.info.morning")).formatted(Formatting.GREEN));
        return 1;
    }

    private static int list(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        List<CompanionEntity> all = CompanionTalk.allOwned(ctx.getSource().getPlayerOrThrow());
        if (all.isEmpty()) {
            msg(ctx, Text.literal(tr(ctx, "cmd.list.empty")).formatted(Formatting.GRAY));
            return 0;
        }
        String lang = lang(ctx);
        for (CompanionEntity c : all) {
            msg(ctx, c.prefix(lang).append(Text.literal(CompanionEntity.heartsBar(c.getAffection()) + " §7" + c.getAffection()
                    + " · " + c.getBlockPos().toShortString() + " · " + c.getWorld().getRegistryKey().getValue().getPath())));
        }
        return all.size();
    }

    private static int talk(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        Optional<CompanionEntity> c = nearest(ctx, null);
        if (c.isEmpty()) return 0;
        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
        String text = StringArgumentType.getString(ctx, "text");
        player.sendMessage(Text.literal(tr(ctx, "cmd.talk.you", c.get().getPersona().name(lang(ctx)))).formatted(Formatting.GRAY)
                .append(Text.literal(text).formatted(Formatting.WHITE)), false);
        CompanionTalk.talk(player, c.get(), text);
        return 1;
    }

    private static int story(CommandContext<ServerCommandSource> ctx, Persona who) throws CommandSyntaxException {
        Optional<CompanionEntity> oc = nearest(ctx, who);
        if (oc.isEmpty()) return 0;
        CompanionEntity c = oc.get();
        String lang = lang(ctx);
        msg(ctx, Text.literal(Lang.format(Lang.get(lang, "cmd.story.title"), c.getPersona().name(lang))).formatted(Formatting.GOLD));
        List<String> mem = Lang.list(lang, c.getPersona().key("memories"));
        char g = Lang.genderOf(player(ctx));
        for (int i = 0; i < 5; i++) {
            if (i < c.getMemoriesUnlocked()) {
                msg(ctx, Text.literal("  " + (i + 1) + ". " + Lang.gender(mem.get(i), g)).formatted(Formatting.WHITE));
            } else {
                msg(ctx, Text.literal("  " + (i + 1) + ". " + Lang.format(Lang.get(lang, "cmd.story.locked"), Persona.MEMORY_THRESHOLDS[i])).formatted(Formatting.DARK_GRAY));
            }
        }
        return 1;
    }

    private static int gifts(CommandContext<ServerCommandSource> ctx, Persona who) throws CommandSyntaxException {
        Optional<CompanionEntity> oc = nearest(ctx, who);
        if (oc.isEmpty()) return 0;
        Persona p = oc.get().getPersona();
        String lang = lang(ctx);
        msg(ctx, Text.literal(Lang.format(Lang.get(lang, "cmd.gifts.title"), p.name(lang))).formatted(Formatting.GOLD));
        msg(ctx, Text.literal("  " + Lang.get(lang, "ui.loves") + " " + Lang.get(lang, p.key("lovedhint"))).formatted(Formatting.LIGHT_PURPLE));
        msg(ctx, Text.literal("  " + Lang.get(lang, "ui.likes") + " " + Lang.get(lang, p.key("likedhint"))).formatted(Formatting.AQUA));
        for (String l : Lang.list(lang, "cmd.gifts.rest")) msg(ctx, Text.literal("  " + l).formatted(Formatting.GRAY));
        return 1;
    }

    private static int gender(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
        String g = StringArgumentType.getString(ctx, "g").toLowerCase();
        char ch = Stream.of("f", "ж", "она", "girl", "she").anyMatch(g::startsWith) ? 'f' : 'm';
        HeartboundState.get(p.getServer()).setGender(p.getUuid(), ch);
        msg(ctx, Text.literal(tr(ctx, "cmd.gender")).formatted(Formatting.GRAY));
        return 1;
    }

    private static int forget(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        Optional<CompanionEntity> oc = nearest(ctx, null);
        if (oc.isEmpty()) return 0;
        oc.get().history.clear();
        msg(ctx, Text.literal(tr(ctx, "cmd.forget")).formatted(Formatting.GRAY));
        return 1;
    }

    private static int dismiss(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        Optional<CompanionEntity> oc = nearest(ctx, null);
        if (oc.isEmpty()) return 0;
        CompanionEntity c = oc.get();
        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
        c.sayKeyImportant(player, "dismiss");
        c.burst(ParticleTypes.END_ROD, 50);
        c.discard();
        msg(ctx, Text.literal(tr(ctx, "cmd.dismiss")).formatted(Formatting.GRAY));
        return 1;
    }

    private static int setAffection(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        Optional<CompanionEntity> oc = nearest(ctx, null);
        if (oc.isEmpty()) return 0;
        int v = IntegerArgumentType.getInteger(ctx, "value");
        oc.get().setAffection(v);
        msg(ctx, Text.literal(Lang.get(lang(ctx), "affection") + " = " + v).formatted(Formatting.GRAY));
        return 1;
    }

    private static int ollamaStatus(CommandContext<ServerCommandSource> ctx) {
        HeartboundConfig cfg = HeartboundConfig.get();
        ServerCommandSource src = ctx.getSource();
        String lang = lang(ctx);
        msg(ctx, Text.literal("Ollama: " + (cfg.ollamaEnabled ? "§a" + Lang.get(lang, "ui.on") : "§c" + Lang.get(lang, "ui.off"))
                + "§7 · " + cfg.ollamaUrl + " · " + Lang.get(lang, "ui.ollama.model") + " §f" + cfg.model).formatted(Formatting.GRAY));
        msg(ctx, Text.literal(Lang.get(lang, "ui.ollama.checking")).formatted(Formatting.DARK_GRAY));
        OllamaClient.listModels().whenComplete((models, err) -> src.getServer().execute(() -> {
            if (err != null) {
                src.sendFeedback(() -> Text.literal(Lang.get(lang, "cmd.ollama.down") + " " + OllamaClient.describe(lang, err)).formatted(Formatting.RED), false);
            } else if (models.isEmpty()) {
                src.sendFeedback(() -> Text.literal(Lang.get(lang, "ui.ollama.nomodels")).formatted(Formatting.YELLOW), false);
            } else {
                src.sendFeedback(() -> Text.literal(Lang.format(Lang.get(lang, "cmd.ollama.ok"), String.join(", ", models))).formatted(Formatting.GREEN), false);
                if (!models.contains(cfg.model) && models.stream().noneMatch(m -> m.startsWith(cfg.model + ":"))) {
                    src.sendFeedback(() -> Text.literal(Lang.format(Lang.get(lang, "cmd.ollama.missing"), cfg.model, models.get(0))).formatted(Formatting.YELLOW), false);
                }
            }
        }));
        return 1;
    }

    private static int ollamaTest(CommandContext<ServerCommandSource> ctx) {
        HeartboundConfig cfg = HeartboundConfig.get();
        ServerCommandSource src = ctx.getSource();
        String lang = lang(ctx);
        msg(ctx, Text.literal(Lang.format(Lang.get(lang, "ui.ollama.testing"), cfg.model)).formatted(Formatting.GRAY));
        long start = System.currentTimeMillis();
        OllamaClient.chat(java.util.List.of(new OllamaClient.Message("user", Lang.get(lang, "prompt.test"))))
                .whenComplete((reply, err) -> src.getServer().execute(() -> {
                    if (err != null) {
                        src.sendFeedback(() -> Text.literal(Lang.format(Lang.get(lang, "ui.ollama.testfail"), OllamaClient.describe(lang, err))).formatted(Formatting.RED), false);
                    } else {
                        String secs = String.format(java.util.Locale.ROOT, "%.1f", (System.currentTimeMillis() - start) / 1000.0);
                        src.sendFeedback(() -> Text.literal(Lang.format(Lang.get(lang, "cmd.ollama.testok"), secs, reply)
                                + " · " + HeartboundConfig.get().model).formatted(Formatting.GREEN), false);
                    }
                }));
        return 1;
    }

    private static int ollamaToggle(CommandContext<ServerCommandSource> ctx, boolean on) {
        HeartboundConfig.get().ollamaEnabled = on;
        HeartboundConfig.save();
        msg(ctx, Text.literal(tr(ctx, on ? "cmd.ollama.on" : "cmd.ollama.off")).formatted(Formatting.GRAY));
        return 1;
    }

    private static int ollamaModel(CommandContext<ServerCommandSource> ctx) {
        HeartboundConfig.get().model = StringArgumentType.getString(ctx, "name").trim();
        HeartboundConfig.save();
        msg(ctx, Text.literal(Lang.get(lang(ctx), "ui.ollama.model") + ": " + HeartboundConfig.get().model).formatted(Formatting.GRAY));
        return 1;
    }

    private static int ollamaUrl(CommandContext<ServerCommandSource> ctx) {
        HeartboundConfig.get().ollamaUrl = StringArgumentType.getString(ctx, "url").trim();
        HeartboundConfig.save();
        msg(ctx, Text.literal(Lang.get(lang(ctx), "ui.ollama.url") + ": " + HeartboundConfig.get().ollamaUrl).formatted(Formatting.GRAY));
        return 1;
    }
}
