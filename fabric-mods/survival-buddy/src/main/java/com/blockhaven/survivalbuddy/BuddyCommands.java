package com.blockhaven.survivalbuddy;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.command.CommandSource;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.random.ChunkRandom;
import net.minecraft.world.LightType;
import net.minecraft.world.World;

import java.util.List;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

/** Команда /sb (полное имя: /buddy). */
public final class BuddyCommands {
    private BuddyCommands() {}

    private static final List<String> TIPS = List.of(
            "Первая ночь: выкопай нору в склоне холма и закрой вход блоком — монстры не доберутся.",
            "Кровать задаёт точку возрождения. Ставь её в каждом новом доме.",
            "Овцы дают шерсть для кровати: нужно 3 шерсти одного цвета и 3 доски.",
            "Железо удобнее всего искать в горах и в пещерах на высоте около 16.",
            "Алмазы чаще всего лежат на высоте от −50 до −60. Бери железную кирку!",
            "Вода спасает от падения: прыгни в неё — и урон не получишь.",
            "Лаву можно потушить ведром воды — получится обсидиан.",
            "Криперы боятся кошек и оцелотов. Заведи котика!",
            "Если заблудился — солнце и луна встают на востоке и садятся на западе.",
            "Факелы не дают монстрам появляться. Освещай шахты!",
            "Щит блокирует стрелы скелетов и взрывы криперов (частично).",
            "Сундук рядом со входом в шахту — и ничего не потеряешь, если погибнешь.",
            "Деревенские жители торгуют: изумруды можно получить, продавая им пшеницу или бумагу.",
            "Компас всегда указывает на точку первого появления в мире.",
            "Карта рисует местность, пока держишь её в руке. Отличный способ не потеряться.",
            "Костёр лечит? Нет, но на нём можно жарить еду без топлива!",
            "Мёд снимает отравление. А молоко — вообще все эффекты.",
            "Эндермены не трогают тебя, если не смотреть им в глаза. Или надень тыкву!",
            "Ферма из воды и мотыги — бесконечная еда. Пшеница, морковь и картофель растут быстро.",
            "Зачаровывай инструменты: стол зачарований + книжные полки вокруг = мощные чары.",
            "Под водой помогает дверь: в её клетке можно дышать.",
            "В Незере кровать взрывается! Спи только в Верхнем мире.",
            "Чтобы найти слизней, ищи «слизневые чанки» — проверь командой /sb where.",
            "Метки (/sb wp add дом) помогут вернуться домой из любого путешествия."
    );

    private static final SuggestionProvider<ServerCommandSource> WAYPOINTS = (ctx, b) -> {
        ServerPlayerEntity p = ctx.getSource().getPlayer();
        if (p == null) return b.buildFuture();
        return CommandSource.suggestMatching(BuddyState.get(p.getServer()).of(p.getUuid()).waypoints.keySet(), b);
    };

    public static void register(CommandDispatcher<ServerCommandSource> d) {
        var root = d.register(literal("sb")
                .executes(BuddyCommands::help)
                .then(literal("help").executes(BuddyCommands::help))
                .then(literal("death").executes(BuddyCommands::death))
                .then(literal("where").executes(BuddyCommands::where))
                .then(literal("tip").executes(BuddyCommands::tip))
                .then(literal("settings").executes(BuddyCommands::settings))
                .then(literal("toggle").then(argument("feature", StringArgumentType.word())
                        .suggests((c, b) -> CommandSource.suggestMatching(List.of("tree", "vein", "harvest", "warnings"), b))
                        .executes(BuddyCommands::toggle)))
                .then(literal("wp")
                        .executes(BuddyCommands::wpList)
                        .then(literal("list").executes(BuddyCommands::wpList))
                        .then(literal("add").then(argument("name", StringArgumentType.greedyString()).executes(BuddyCommands::wpAdd)))
                        .then(literal("del").then(argument("name", StringArgumentType.greedyString()).suggests(WAYPOINTS).executes(BuddyCommands::wpDel)))
                        .then(literal("find").then(argument("name", StringArgumentType.greedyString()).suggests(WAYPOINTS).executes(BuddyCommands::wpFind)))));
        d.register(literal("buddy").redirect(root));
    }

    private static void msg(CommandContext<ServerCommandSource> ctx, Text t) {
        ctx.getSource().sendFeedback(() -> t, false);
    }

    private static Text line(String cmd, String desc) {
        return Text.literal("  " + cmd).formatted(Formatting.GREEN)
                .styled(s -> s.withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, cmd.split(" <")[0].split("\\|")[0])))
                .append(Text.literal(" — " + desc).formatted(Formatting.GRAY));
    }

    static String dimName(String id) {
        return switch (id) {
            case "minecraft:overworld" -> "Верхний мир";
            case "minecraft:the_nether" -> "Незер";
            case "minecraft:the_end" -> "Энд";
            default -> id;
        };
    }

    private static int help(CommandContext<ServerCommandSource> ctx) {
        msg(ctx, Text.literal("✧ Survival Buddy — помощник выживания").formatted(Formatting.GREEN, Formatting.BOLD));
        msg(ctx, Text.literal("Автоматически: рубка дерева топором целиком, жила руды киркой, ПКМ по спелому урожаю — сбор и пересадка, "
                + "подсказки о голоде, здоровье, темноте и закате. Зажми Shift, чтобы добывать как обычно.").formatted(Formatting.GRAY));
        msg(ctx, line("/sb death", "где ты погиб и куда идти"));
        msg(ctx, line("/sb where", "координаты, биом, свет, слизневый чанк, день"));
        msg(ctx, line("/sb wp add <имя>", "поставить метку здесь"));
        msg(ctx, line("/sb wp find <имя>", "как дойти до метки"));
        msg(ctx, line("/sb wp list", "все метки"));
        msg(ctx, line("/sb wp del <имя>", "удалить метку"));
        msg(ctx, line("/sb tip", "случайный совет"));
        msg(ctx, line("/sb toggle tree|vein|harvest|warnings", "включить/выключить функцию"));
        msg(ctx, line("/sb settings", "что сейчас включено"));
        msg(ctx, Text.literal("  Клавиша H — HUD с координатами, направлением и временем (меняется в Настройки → Управление).").formatted(Formatting.DARK_GRAY));
        return 1;
    }

    private static int death(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
        BuddyState.Point d = BuddyState.get(p.getServer()).of(p.getUuid()).death;
        if (d == null) {
            msg(ctx, Text.literal("Ты ещё ни разу не погибал. Так держать! !").formatted(Formatting.GREEN));
            return 0;
        }
        msg(ctx, Text.literal("☠ Последняя смерть: " + d.pos().getX() + " " + d.pos().getY() + " " + d.pos().getZ() + " (" + dimName(d.dimension()) + ")").formatted(Formatting.YELLOW));
        if (p.getWorld().getRegistryKey().getValue().toString().equals(d.dimension())) {
            msg(ctx, Text.literal("  ➜ " + Directions.describe(p, d.pos())).formatted(Formatting.AQUA));
        } else {
            msg(ctx, Text.literal("  ➜ Это в другом измерении: " + dimName(d.dimension())).formatted(Formatting.GRAY));
        }
        return 1;
    }

    private static int where(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
        World w = p.getWorld();
        BlockPos pos = p.getBlockPos();
        ChunkPos cp = new ChunkPos(pos);
        String biome = w.getBiome(pos).getKey().map(k -> k.getValue().getPath()).orElse("?");
        boolean slime = w.getRegistryKey() == World.OVERWORLD
                && ChunkRandom.getSlimeRandom(cp.x, cp.z, p.getServerWorld().getSeed(), 987234911L).nextInt(10) == 0;
        long tod = w.getTimeOfDay();
        long t = tod % 24000L;
        int hours = (int) ((t / 1000 + 6) % 24);
        int minutes = (int) (t % 1000 * 60 / 1000);
        msg(ctx, Text.literal("⌖ " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + " · " + dimName(w.getRegistryKey().getValue().toString())).formatted(Formatting.YELLOW));
        msg(ctx, Text.literal("  Смотришь на: " + Directions.facing(p.getYaw()) + " · биом: " + biome).formatted(Formatting.GRAY));
        msg(ctx, Text.literal("  Чанк " + cp.x + ", " + cp.z + (slime ? " · §aслизневый чанк! ■" : " · не слизневый")).formatted(Formatting.GRAY));
        msg(ctx, Text.literal("  Свет: " + w.getLightLevel(LightType.BLOCK, pos) + " (блоки), " + w.getLightLevel(LightType.SKY, pos) + " (небо)"
                + " · день " + (tod / 24000L + 1) + String.format(", %02d:%02d", hours, minutes)).formatted(Formatting.GRAY));
        return 1;
    }

    private static int tip(CommandContext<ServerCommandSource> ctx) {
        String t = TIPS.get(ctx.getSource().getWorld().getRandom().nextInt(TIPS.size()));
        msg(ctx, Text.literal("✎ " + t).formatted(Formatting.AQUA));
        return 1;
    }

    private static Text flag(String name, boolean on) {
        return Text.literal("  " + (on ? "✔ " : "✘ ") + name).formatted(on ? Formatting.GREEN : Formatting.RED);
    }

    private static int settings(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
        BuddyState.PlayerData d = BuddyState.get(p.getServer()).of(p.getUuid());
        msg(ctx, Text.literal("Настройки Survival Buddy:").formatted(Formatting.GREEN));
        msg(ctx, flag("tree — рубка дерева целиком", d.treeFelling));
        msg(ctx, flag("vein — добыча всей жилы руды", d.veinMining));
        msg(ctx, flag("harvest — сбор урожая с пересадкой", d.harvest));
        msg(ctx, flag("warnings — подсказки над хотбаром", d.warnings));
        return 1;
    }

    private static int toggle(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
        BuddyState s = BuddyState.get(p.getServer());
        BuddyState.PlayerData d = s.of(p.getUuid());
        String f = StringArgumentType.getString(ctx, "feature");
        boolean now;
        switch (f) {
            case "tree" -> now = d.treeFelling = !d.treeFelling;
            case "vein" -> now = d.veinMining = !d.veinMining;
            case "harvest" -> now = d.harvest = !d.harvest;
            case "warnings" -> now = d.warnings = !d.warnings;
            default -> {
                msg(ctx, Text.literal("Неизвестная функция. Есть: tree, vein, harvest, warnings").formatted(Formatting.RED));
                return 0;
            }
        }
        s.markDirty();
        msg(ctx, Text.literal(f + ": " + (now ? "включено ✔" : "выключено ✘")).formatted(now ? Formatting.GREEN : Formatting.RED));
        return 1;
    }

    private static int wpList(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
        var wps = BuddyState.get(p.getServer()).of(p.getUuid()).waypoints;
        if (wps.isEmpty()) {
            msg(ctx, Text.literal("Меток пока нет. Поставь: /sb wp add дом").formatted(Formatting.GRAY));
            return 0;
        }
        msg(ctx, Text.literal("⚑ Твои метки:").formatted(Formatting.YELLOW));
        String here = p.getWorld().getRegistryKey().getValue().toString();
        wps.forEach((name, pt) -> msg(ctx, Text.literal("  " + name).formatted(Formatting.GREEN)
                .styled(s -> s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/sb wp find " + name)))
                .append(Text.literal(" " + pt.pos().toShortString() + " · " + (pt.dimension().equals(here) ? Directions.describe(p, pt.pos()) : dimName(pt.dimension())))
                        .formatted(Formatting.GRAY))));
        return wps.size();
    }

    private static int wpAdd(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
        BuddyState s = BuddyState.get(p.getServer());
        var wps = s.of(p.getUuid()).waypoints;
        String name = StringArgumentType.getString(ctx, "name").trim();
        if (wps.size() >= 50 && !wps.containsKey(name)) {
            msg(ctx, Text.literal("Слишком много меток (50). Удали ненужные: /sb wp del <имя>").formatted(Formatting.RED));
            return 0;
        }
        wps.put(name, new BuddyState.Point(p.getWorld().getRegistryKey().getValue().toString(), p.getBlockPos()));
        s.markDirty();
        msg(ctx, Text.literal("⚑ Метка «" + name + "» поставлена на " + p.getBlockPos().toShortString()).formatted(Formatting.GREEN));
        return 1;
    }

    private static int wpDel(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
        BuddyState s = BuddyState.get(p.getServer());
        String name = StringArgumentType.getString(ctx, "name").trim();
        if (s.of(p.getUuid()).waypoints.remove(name) == null) {
            msg(ctx, Text.literal("Метки «" + name + "» нет.").formatted(Formatting.RED));
            return 0;
        }
        s.markDirty();
        msg(ctx, Text.literal("Метка «" + name + "» удалена.").formatted(Formatting.GRAY));
        return 1;
    }

    private static int wpFind(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
        String name = StringArgumentType.getString(ctx, "name").trim();
        BuddyState.Point pt = BuddyState.get(p.getServer()).of(p.getUuid()).waypoints.get(name);
        if (pt == null) {
            msg(ctx, Text.literal("Метки «" + name + "» нет. Список: /sb wp list").formatted(Formatting.RED));
            return 0;
        }
        if (!pt.dimension().equals(p.getWorld().getRegistryKey().getValue().toString())) {
            msg(ctx, Text.literal("«" + name + "» находится в другом измерении: " + dimName(pt.dimension())).formatted(Formatting.GRAY));
            return 0;
        }
        msg(ctx, Text.literal("⚑ " + name + " (" + pt.pos().toShortString() + "): " + Directions.describe(p, pt.pos())).formatted(Formatting.AQUA));
        return 1;
    }
}
