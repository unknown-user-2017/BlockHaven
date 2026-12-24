package com.blockhaven.starfall;

import com.blockhaven.heartbound.Lang;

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
                .then(literal("book").executes(StarfallCommands::journal))
                .then(literal("journal").executes(StarfallCommands::journal))
                .then(literal("meteor").requires(s -> s.hasPermissionLevel(2)).executes(StarfallCommands::meteor))
                .then(literal("shower").requires(s -> s.hasPermissionLevel(2)).executes(StarfallCommands::shower))
                .then(literal("quests").executes(ctx -> {
                    var p = ctx.getSource().getPlayerOrThrow();
                    var pd = StarfallState.get(p.getServer()).of(p.getUuid());
                    msg(ctx, Text.literal("✦ " + Lang.tr(p, "q.title." + com.blockhaven.starfall.saga.Quests.title(pd.fame)) + " · "
                            + Lang.tr(p, "sfj.quests.fame", pd.fame, pd.done.size(), com.blockhaven.starfall.saga.Quests.ALL.size())).formatted(Formatting.GOLD));
                    for (String id : pd.quests.keySet()) {
                        var q = com.blockhaven.starfall.saga.Quests.ALL.get(id);
                        if (q == null) continue;
                        boolean rd = com.blockhaven.starfall.saga.Quests.ready(p, q);
                        msg(ctx, Text.literal("  ◆ " + q.title(Lang.of(p)) + ": " + com.blockhaven.starfall.saga.Quests.goal(p, q)
                                + " — " + Lang.tr(p, "q.giver", com.blockhaven.starfall.saga.Quests.giverName(p, q)) + " "
                                + com.blockhaven.starfall.saga.Quests.where(p, q.giver())).formatted(rd ? Formatting.GREEN : Formatting.YELLOW));
                    }
                    if (pd.quests.isEmpty()) msg(ctx, Text.literal("  " + Lang.tr(p, "sfj.quests.none")).formatted(Formatting.GRAY));
                    return 1;
                }))
                .then(literal("asteria").requires(s -> s.hasPermissionLevel(2)).executes(ctx -> {
                    com.blockhaven.starfall.saga.Saga.goAsteria(ctx.getSource().getPlayerOrThrow());
                    return 1;
                }))
                .then(literal("village").executes(StarfallCommands::villageInfo)
                        .then(literal("build").requires(s -> s.hasPermissionLevel(2)).executes(StarfallCommands::villageBuild)))
                .then(literal("folk").requires(s -> s.hasPermissionLevel(2))
                        .then(com.mojang.brigadier.builder.RequiredArgumentBuilder.<ServerCommandSource, String>argument("kind", com.mojang.brigadier.arguments.StringArgumentType.word())
                                .suggests((c, b) -> net.minecraft.command.CommandSource.suggestMatching(
                                        java.util.Arrays.stream(com.blockhaven.starfall.village.Folk.values()).map(com.blockhaven.starfall.village.Folk::id), b))
                                .executes(StarfallCommands::folk))));
    }

    private static void msg(CommandContext<ServerCommandSource> ctx, Text t) {
        ctx.getSource().sendFeedback(() -> t, false);
    }

    private static Text line(String cmd, String desc) {
        return Text.literal("  " + cmd).formatted(Formatting.YELLOW).append(Text.literal(" — " + desc).formatted(Formatting.GRAY));
    }

    private static String tr(CommandContext<ServerCommandSource> ctx, String key, Object... args) {
        ServerPlayerEntity p = ctx.getSource().getPlayer();
        return p != null ? Lang.tr(p, key, args) : Lang.format(Lang.get("en", key), args);
    }

    private static int help(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        msg(ctx, Text.literal(tr(ctx, "sf.help.title")).formatted(Formatting.GOLD, Formatting.BOLD));
        msg(ctx, Text.literal(tr(ctx, "sf.help.lore")).formatted(Formatting.ITALIC, Formatting.GRAY));
        msg(ctx, line("/starfall journal", tr(ctx, "sf.help.journal")));
        msg(ctx, line("/starfall progress", tr(ctx, "sf.help.progress")));
        msg(ctx, line("/starfall recipes", tr(ctx, "sf.help.recipes")));
        msg(ctx, line("/starfall meteor", tr(ctx, "sf.help.meteor")));
        msg(ctx, line("/starfall shower", tr(ctx, "sf.help.shower")));
        msg(ctx, line("/starfall village", tr(ctx, "sf.help.village")));
        msg(ctx, line("/starfall quests", tr(ctx, "sf.help.quests")));
        msg(ctx, line("/starfall asteria", tr(ctx, "sf.help.asteria")));
        showProgress(ctx.getSource().getPlayerOrThrow());
        return 1;
    }

    public static void showProgress(ServerPlayerEntity p) {
        StarfallState.PlayerData d = StarfallState.get(p.getServer()).of(p.getUuid());
        p.sendMessage(Text.literal(Lang.tr(p, "sf.progress.title", d.starsFound, d.wishes)).formatted(Formatting.GOLD), false);
        StringBuilder sky = new StringBuilder();
        for (int i = 0; i < Constellations.ALL.size(); i++) {
            Constellations.Constellation c = Constellations.ALL.get(i);
            boolean lit = i < d.constellations;
            p.sendMessage(Text.literal("  " + (lit ? "★ " : "☆ ") + Lang.tr(p, "sf.const." + c.id() + ".name")).formatted(lit ? Formatting.YELLOW : Formatting.DARK_GRAY)
                    .append(Text.literal(lit ? "" : (i == d.constellations ? "  " + Lang.tr(p, "sf.progress.next") : "")).formatted(Formatting.GRAY)), false);
            sky.append(lit ? "§e★" : "§8☆");
        }
        p.sendMessage(Text.literal("  " + Lang.tr(p, "sf.progress.sky") + " " + sky + " §7" + d.constellations + "/7"), false);
        p.sendMessage(Text.literal("  " + Lang.tr(p, "sf.progress.step." + step(p, d))).formatted(Formatting.AQUA), false);
    }

    /** Что делать дальше: find / shard / altar / light / done. */
    public static String step(ServerPlayerEntity p, StarfallState.PlayerData d) {
        if (d.constellations >= Constellations.ALL.size()) {
            return switch (com.blockhaven.starfall.saga.Saga.stage(p)) {
                case 1 -> "gate";
                case 2 -> "keeper";
                case 3 -> "beacons";
                case 4 -> "shadow";
                case 5 -> "epilogue";
                default -> "done";
            };
        }
        if (d.constellations > 0) return "light";
        var inv = p.getInventory();
        boolean dust = false, shard = false, altar = false;
        for (int i = 0; i < inv.size(); i++) {
            var s = inv.getStack(i);
            if (s.isOf(ModContent.STAR_DUST)) dust = true;
            if (s.isOf(ModContent.STAR_SHARD)) shard = true;
            if (s.isOf(ModContent.STAR_ALTAR.asItem())) altar = true;
        }
        if (altar && shard) return "light";
        if (shard) return "altar";
        if (dust || d.starsFound > 0) return "shard";
        return "find";
    }

    private static int recipes(CommandContext<ServerCommandSource> ctx) {
        msg(ctx, Text.literal(tr(ctx, "sf.recipes.title")).formatted(Formatting.GOLD));
        for (String k : new String[]{"shard", "altar", "wish", "journal"}) {
            msg(ctx, Text.literal("  " + tr(ctx, "sf.recipe." + k)).formatted(Formatting.WHITE));
        }
        msg(ctx, Text.literal("  " + tr(ctx, "sf.recipes.dust")).formatted(Formatting.GRAY));
        return 1;
    }

    private static int journal(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
        boolean has = false;
        for (int i = 0; i < p.getInventory().size(); i++) if (p.getInventory().getStack(i).isOf(ModContent.STAR_JOURNAL)) has = true;
        if (!has) {
            var book = new net.minecraft.item.ItemStack(ModContent.STAR_JOURNAL);
            if (!p.giveItemStack(book)) p.dropItem(book, false);
        }
        SfNet.sync(p, true);
        return 1;
    }

    private static int meteor(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
        if (p.getWorld().getRegistryKey() != World.OVERWORLD) {
            msg(ctx, Text.literal(tr(ctx, "sf.meteor.overworld")).formatted(Formatting.RED));
            return 0;
        }
        if (!MeteorManager.spawnNear(p)) {
            msg(ctx, Text.literal(tr(ctx, "sf.meteor.nospace")).formatted(Formatting.RED));
            return 0;
        }
        msg(ctx, Text.literal(tr(ctx, "sf.meteor.look")).formatted(Formatting.GOLD));
        return 1;
    }

    private static int shower(CommandContext<ServerCommandSource> ctx) {
        var server = ctx.getSource().getServer();
        long day = server.getOverworld().getTimeOfDay() / 24000L;
        MeteorManager.startShower(server, day);
        msg(ctx, Text.literal(tr(ctx, "sf.shower.cmd")).formatted(Formatting.GRAY));
        return 1;
    }

    private static int villageInfo(com.mojang.brigadier.context.CommandContext<ServerCommandSource> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var p = ctx.getSource().getPlayerOrThrow();
        var c = StarfallState.get(p.getServer()).village;
        if (c == null) {
            p.sendMessage(Text.literal(Lang.tr(p, "sf.village.none")).formatted(Formatting.GRAY), false);
            return 0;
        }
        p.sendMessage(Text.literal(Lang.tr(p, "sf.village.where", com.blockhaven.heartbound.Locator.where(Lang.of(p), p.getBlockPos(), c, false))).formatted(Formatting.LIGHT_PURPLE), false);
        com.blockhaven.heartbound.Locator.mark(p, Lang.tr(p, "sf.village.mark"), c, "village");
        return 1;
    }

    private static int villageBuild(com.mojang.brigadier.context.CommandContext<ServerCommandSource> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var p = ctx.getSource().getPlayerOrThrow();
        var c = com.blockhaven.starfall.village.VillageContent.buildAt(p.getServerWorld(), p.getBlockPos());
        p.teleport(p.getServerWorld(), c.getX() + 0.5, c.getY(), c.getZ() + 5.5, 180f, 10f);
        p.sendMessage(Text.literal(Lang.tr(p, "sf.village.built")).formatted(Formatting.LIGHT_PURPLE), false);
        return 1;
    }

    private static int folk(com.mojang.brigadier.context.CommandContext<ServerCommandSource> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var p = ctx.getSource().getPlayerOrThrow();
        var f = com.blockhaven.starfall.village.Folk.byName(com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "kind"));
        if (f == null) return 0;
        var at = net.minecraft.util.math.BlockPos.ofFloored(p.getPos().add(p.getRotationVector().multiply(2)));
        com.blockhaven.starfall.village.StarFolkEntity.spawn(p.getServerWorld(), f, at, at);
        return 1;
    }
}
