package com.blockhaven.starfall;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.world.World;

import static net.minecraft.server.command.CommandManager.literal;

/** Команда /starfall — звёздный журнал. */
public final class StarfallCommands {
    private StarfallCommands() {}

    public static void register(CommandDispatcher<ServerCommandSource> d) {
        d.register(literal("starfall")
                .executes(StarfallCommands::help)
                .then(literal("help").executes(StarfallCommands::help))
                .then(literal("progress").executes(ctx -> { showProgress(ctx.getSource().getPlayerOrThrow()); return 1; }))
                .then(literal("recipes").executes(StarfallCommands::recipes))
                .then(literal("book").executes(StarfallCommands::book))
                .then(literal("meteor").requires(s -> s.hasPermissionLevel(2)).executes(StarfallCommands::meteor))
                .then(literal("shower").requires(s -> s.hasPermissionLevel(2)).executes(StarfallCommands::shower)));
    }

    private static void msg(CommandContext<ServerCommandSource> ctx, Text t) {
        ctx.getSource().sendFeedback(() -> t, false);
    }

    private static Text line(String cmd, String desc) {
        return Text.literal("  " + cmd).formatted(Formatting.YELLOW).append(Text.literal(" — " + desc).formatted(Formatting.GRAY));
    }

    private static int help(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        msg(ctx, Text.literal("✦ Starfall: Звездопад ✦").formatted(Formatting.GOLD, Formatting.BOLD));
        msg(ctx, Text.literal("Небесный город Астерия раскололся, и его осколки падают по ночам. Собери их и зажги семь погасших созвездий.").formatted(Formatting.ITALIC, Formatting.GRAY));
        msg(ctx, line("/starfall progress", "твой звёздный журнал"));
        msg(ctx, line("/starfall recipes", "все рецепты"));
        msg(ctx, line("/starfall book", "получить «Дневник астронома» ещё раз"));
        msg(ctx, line("/starfall meteor", "(op) уронить звезду рядом прямо сейчас"));
        msg(ctx, line("/starfall shower", "(op) устроить звездопад этой ночью"));
        showProgress(ctx.getSource().getPlayerOrThrow());
        return 1;
    }

    public static void showProgress(ServerPlayerEntity p) {
        StarfallState.PlayerData d = StarfallState.get(p.getServer()).of(p.getUuid());
        p.sendMessage(Text.literal("✦ Звёздный журнал ✦  найдено звёзд: " + d.starsFound + " · желаний: " + d.wishes).formatted(Formatting.GOLD), false);
        StringBuilder sky = new StringBuilder();
        for (int i = 0; i < Constellations.ALL.size(); i++) {
            Constellations.Constellation c = Constellations.ALL.get(i);
            boolean lit = i < d.constellations;
            p.sendMessage(Text.literal("  " + (lit ? "★ " : "☆ ") + c.name()).formatted(lit ? Formatting.YELLOW : Formatting.DARK_GRAY)
                    .append(Text.literal(lit ? "" : (i == d.constellations ? "  ← следующее" : "")).formatted(Formatting.GRAY)), false);
            sky.append(lit ? "§e★" : "§8☆");
        }
        p.sendMessage(Text.literal("  Небо: " + sky + " §7" + d.constellations + "/7"), false);
    }

    private static int recipes(CommandContext<ServerCommandSource> ctx) {
        msg(ctx, Text.literal("✦ Рецепты Звездопада ✦").formatted(Formatting.GOLD));
        msg(ctx, Text.literal("  Звёздный осколок: 4 звёздной пыли крестом + аметист в центре").formatted(Formatting.WHITE));
        msg(ctx, Text.literal("  Звёздный алтарь: ряд 1 — 3 пыли; ряд 2 — аметист, золото, аметист; ряд 3 — 3 каменных кирпича").formatted(Formatting.WHITE));
        msg(ctx, Text.literal("  Звезда желаний: осколок + золотой слиток + светокаменная пыль (без формы)").formatted(Formatting.WHITE));
        msg(ctx, Text.literal("  Небесный амулет — награда за все 7 созвездий").formatted(Formatting.LIGHT_PURPLE));
        msg(ctx, Text.literal("  Звёздную пыль даёт Упавшая звезда (иногда и осколок).").formatted(Formatting.GRAY));
        return 1;
    }

    private static int book(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
        var book = StoryBook.create();
        if (!p.giveItemStack(book)) p.dropItem(book, false);
        msg(ctx, Text.literal("Дневник астронома у тебя в инвентаре.").formatted(Formatting.GRAY));
        return 1;
    }

    private static int meteor(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
        if (p.getWorld().getRegistryKey() != World.OVERWORLD) {
            msg(ctx, Text.literal("Звёзды падают только в Верхнем мире.").formatted(Formatting.RED));
            return 0;
        }
        if (!MeteorManager.spawnNear(p)) {
            msg(ctx, Text.literal("Не нашлось места для падения — попробуй на открытой местности.").formatted(Formatting.RED));
            return 0;
        }
        msg(ctx, Text.literal("Смотри на небо! ✦").formatted(Formatting.GOLD));
        return 1;
    }

    private static int shower(CommandContext<ServerCommandSource> ctx) {
        var server = ctx.getSource().getServer();
        long day = server.getOverworld().getTimeOfDay() / 24000L;
        MeteorManager.startShower(server, day);
        msg(ctx, Text.literal("Звездопад начнётся, как только стемнеет (или прямо сейчас, если уже ночь). Подсказка: /time set night").formatted(Formatting.GRAY));
        return 1;
    }
}
