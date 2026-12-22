package com.blockhaven.starfall.saga;

import com.blockhaven.heartbound.Lang;
import com.blockhaven.starfall.village.Folk;
import com.blockhaven.starfall.village.StarFolkEntity;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * Разговор с жителем в отдельном окне: имя, реплика и варианты ответа (торговать, задание, сдать, поговорить…).
 * Сервер решает, что сказать; клиент только показывает и присылает выбор.
 */
public final class Dialogue {
    private Dialogue() {}

    /** Окно разговора: options — строки «id\tподпись», через \n. Пустой текст — закрыть окно. */
    public record Show(int entity, String title, int color, String text, String options) implements CustomPayload {
        public static final Id<Show> ID = new Id<>(Identifier.of("starfall", "dialogue"));
        public static final PacketCodec<RegistryByteBuf, Show> CODEC = PacketCodec.tuple(
                PacketCodecs.VAR_INT, Show::entity,
                PacketCodecs.STRING, Show::title,
                PacketCodecs.INTEGER, Show::color,
                PacketCodecs.STRING, Show::text,
                PacketCodecs.STRING, Show::options,
                Show::new);
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    public record Choose(int entity, String option) implements CustomPayload {
        public static final Id<Choose> ID = new Id<>(Identifier.of("starfall", "dialogue_choice"));
        public static final PacketCodec<RegistryByteBuf, Choose> CODEC = PacketCodec.tuple(
                PacketCodecs.VAR_INT, Choose::entity,
                PacketCodecs.STRING, Choose::option,
                Choose::new);
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(Show.ID, Show.CODEC);
        PayloadTypeRegistry.playC2S().register(Choose.ID, Choose.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Choose.ID, (payload, ctx) -> ctx.server().execute(() -> {
            ServerPlayerEntity p = ctx.player();
            if (p.getWorld().getEntityById(payload.entity()) instanceof StarFolkEntity f && f.isAlive() && f.squaredDistanceTo(p) < 12 * 12) {
                choose(p, f, payload.option());
            }
        }));
    }

    public static boolean canShow(ServerPlayerEntity p) {
        return ServerPlayNetworking.canSend(p, Show.ID);
    }

    /** Последний показанный разговор (для тестов). */
    public static String lastText = "", lastOptions = "";

    private static void show(ServerPlayerEntity p, StarFolkEntity f, String text, List<String[]> opts) {
        StringBuilder sb = new StringBuilder();
        for (String[] o : opts) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(o[0]).append('\t').append(o[1]);
        }
        lastText = text;
        lastOptions = sb.toString();
        if (canShow(p)) ServerPlayNetworking.send(p, new Show(f.getId(), f.name(Lang.of(p)), f.getKind().rgb, text, sb.toString()));
    }

    private static String[] opt(String id, String label) {
        return new String[]{id, label};
    }

    /** Открыть разговор (по правому клику). */
    public static void open(ServerPlayerEntity p, StarFolkEntity f) {
        Folk k = f.getKind();
        if (k == Folk.KEEPER) {
            show(p, f, Saga.keeperGreeting(p), keeperOptions(p));
            return;
        }
        show(p, f, Lang.line(p, f.getRandom(), k.key("greet")), mainOptions(p, f));
    }

    private static List<String[]> mainOptions(ServerPlayerEntity p, StarFolkEntity f) {
        List<String[]> o = new ArrayList<>();
        Folk k = f.getKind();
        Quests.Quest active = Quests.activeFor(p, k);
        if (active != null && Quests.ready(p, active)) o.add(opt("turnin:" + active.id(), "✔ " + Lang.tr(p, "dlg.turnin", active.title(Lang.of(p)))));
        else if (active != null) o.add(opt("progress:" + active.id(), "… " + Lang.tr(p, "dlg.progress", active.title(Lang.of(p)))));
        else {
            Quests.Quest q = Quests.offerFor(p, k);
            if (q != null) o.add(opt("quest:" + q.id(), "! " + Lang.tr(p, "dlg.quest", q.title(Lang.of(p)))));
        }
        if (!f.getOffers().isEmpty()) o.add(opt("trade", "⚖ " + Lang.tr(p, "dlg.trade")));
        o.add(opt("talk", "✎ " + Lang.tr(p, "dlg.talk")));
        o.add(opt("bye", Lang.tr(p, "dlg.bye")));
        return o;
    }

    private static List<String[]> keeperOptions(ServerPlayerEntity p) {
        List<String[]> o = new ArrayList<>();
        o.add(opt("story", "✦ " + Lang.tr(p, "dlg.keeper.story")));
        if (Saga.pagesInInventory(p) > 0) o.add(opt("pages", "📜 " + Lang.tr(p, "dlg.keeper.pages", Saga.pagesInInventory(p))));
        o.add(opt("lore", "✎ " + Lang.tr(p, "dlg.keeper.lore")));
        o.add(opt("bye", Lang.tr(p, "dlg.bye")));
        return o;
    }

    /** Обработать выбор игрока. */
    public static void choose(ServerPlayerEntity p, StarFolkEntity f, String option) {
        Folk k = f.getKind();
        String lang = Lang.of(p);
        f.getLookControl().lookAt(p, 30f, 30f);
        if (option.equals("bye")) {
            close(p, f);
            return;
        }
        if (option.equals("trade")) {
            close(p, f);
            f.openTrade(p);
            return;
        }
        if (option.equals("talk")) {
            String line = Lang.line(p, f.getRandom(), k.key("talk"));
            f.speakQuiet(line);
            show(p, f, line, mainOptions(p, f));
            return;
        }
        if (k == Folk.KEEPER) {
            switch (option) {
                case "story" -> show(p, f, Saga.keeperStory(p), keeperOptions(p));
                case "pages" -> show(p, f, Saga.givePages(p), keeperOptions(p));
                case "lore" -> {
                    String line = Lang.line(p, f.getRandom(), k.key("talk"));
                    f.speakQuiet(line);
                    show(p, f, line, keeperOptions(p));
                }
                default -> close(p, f);
            }
            return;
        }
        int c = option.indexOf(':');
        Quests.Quest q = c < 0 ? null : Quests.ALL.get(option.substring(c + 1));
        if (q == null || q.giver() != k) {
            open(p, f);
            return;
        }
        String act = option.substring(0, c);
        switch (act) {
            case "quest" -> {
                if (Quests.offerFor(p, k) != q) { open(p, f); return; }
                String text = Lang.line(p, f.getRandom(), "q." + q.id() + ".offer") + "\n\n" + Lang.tr(p, "dlg.need") + " " + Quests.goal(p, q);
                List<String[]> o = new ArrayList<>();
                o.add(opt("accept:" + q.id(), "✔ " + Lang.tr(p, "dlg.accept")));
                o.add(opt("later:" + q.id(), Lang.tr(p, "dlg.later")));
                show(p, f, text, o);
            }
            case "accept" -> {
                Quests.accept(p, q);
                show(p, f, Lang.tr(p, "dlg.accepted") + "\n\n" + Lang.tr(p, "dlg.need") + " " + Quests.goal(p, q), mainOptions(p, f));
            }
            case "later" -> show(p, f, Lang.tr(p, "dlg.later.reply"), mainOptions(p, f));
            case "progress" -> show(p, f, Lang.tr(p, "dlg.notyet") + "\n\n" + Lang.tr(p, "dlg.need") + " " + Quests.goal(p, q), mainOptions(p, f));
            case "turnin" -> {
                if (Quests.turnIn(p, q)) {
                    String done = Lang.line(p, f.getRandom(), "q." + q.id() + ".done");
                    f.speakQuiet(done);
                    if (k.kid()) f.getJumpControl().setActive();
                    show(p, f, done + "\n\n" + Lang.tr(p, "dlg.reward", q.fame()), mainOptions(p, f));
                } else show(p, f, Lang.tr(p, "dlg.notyet") + "\n\n" + Lang.tr(p, "dlg.need") + " " + Quests.goal(p, q), mainOptions(p, f));
            }
            default -> open(p, f);
        }
    }

    private static void close(ServerPlayerEntity p, StarFolkEntity f) {
        lastText = "";
        lastOptions = "";
        if (canShow(p)) ServerPlayNetworking.send(p, new Show(f.getId(), "", 0, "", ""));
    }
}
