package com.blockhaven.heartbound;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.Formatting;

import java.util.List;
import java.util.Set;

/**
 * Характеры спутников. Оба — «звёздные дети» из небесного города Астерии,
 * который рассыпался на звёзды. Они упали в мир Minecraft и потеряли память.
 * Чем сильнее привязанность — тем больше они вспоминают.
 */
public enum Persona {
    LIRA("lira", "Лира", Formatting.LIGHT_PURPLE, true,
            "Ты — Лира, звёздная волшебница из небесного города Астерии. Ты упала с неба падающей звездой в мир Minecraft "
                    + "и почти ничего не помнишь о прошлом. Характер: весёлая, мечтательная, любопытная, тёплая и немного игривая. "
                    + "Обожаешь аметисты, сладкие ягоды, цветы и торт. Немного боишься тёмных пещер (смешно для звезды, и ты это знаешь). "
                    + "Любишь звёздные сравнения («ты светишься, как Вега»). Обращаешься к игроку на «ты».",
            Set.of(Items.AMETHYST_SHARD, Items.SWEET_BERRIES, Items.CAKE, Items.GLOW_BERRIES),
            Set.of(Items.COOKIE, Items.HONEY_BOTTLE, Items.PUMPKIN_PIE, Items.DIAMOND, Items.EMERALD, Items.SPYGLASS),
            List.of(Items.AMETHYST_SHARD, Items.GLOW_BERRIES, Items.COOKIE, Items.EXPERIENCE_BOTTLE, Items.GOLDEN_CARROT, Items.FIREWORK_ROCKET, Items.LAPIS_LAZULI),
            new String[]{
                    "Знаешь… я не помню, как сюда попала. Помню только свет — и как я падала, падала, будто звезда.",
                    "Мне приснился город над облаками. Астерия. Мосты из света, башни из аметиста… Кажется, это мой дом.",
                    "Я вспомнила! В Астерии я смотрела в большой телескоп на ваш мир. И однажды увидела кого-то, кто тоже смотрел на звёзды…",
                    "Звёзды не падают просто так. Мы падаем, когда очень-очень сильно чего-то хотим. Я хотела… перестать быть одна.",
                    "Я вспомнила всё. Тот, кого я видела в телескоп, — это был ты. Я упала, чтобы найти тебя. И я ни капельки не жалею. ♥"
            }),

    KAI("kai", "Кай", Formatting.AQUA, false,
            "Ты — Кай, страж небесного города Астерии. Ты упал с неба падающей звездой в мир Minecraft и почти ничего не помнишь. "
                    + "Характер: спокойный, надёжный, немного застенчивый, говоришь коротко и честно, иногда неловко шутишь. "
                    + "Готов защищать игрока от любых монстров. Любишь компасы, книги, яблоки и жареного лосося. "
                    + "Когда смущаешься — отводишь взгляд и меняешь тему. Обращаешься к игроку на «ты».",
            Set.of(Items.COMPASS, Items.GOLDEN_APPLE, Items.COOKED_SALMON, Items.BOOK),
            Set.of(Items.APPLE, Items.BREAD, Items.IRON_INGOT, Items.COOKED_COD, Items.DIAMOND, Items.EMERALD, Items.SHIELD),
            List.of(Items.IRON_INGOT, Items.ARROW, Items.COOKED_SALMON, Items.APPLE, Items.GOLDEN_APPLE, Items.TORCH, Items.BREAD),
            new String[]{
                    "Я очнулся в воронке посреди леса. На мне были доспехи, которых я не помню. И имя — Кай. Больше ничего.",
                    "Мне снится стена из света и звон колоколов. Я стоял на страже. Чего — не помню.",
                    "Астерия. Небесный город. Я был её стражем… и не уберёг. Город рассыпался на звёзды, и мы упали вниз.",
                    "Я думал, мой долг — вернуться и всё исправить. Но, кажется, есть кое-что важнее долга. Ты.",
                    "Я вспомнил свою клятву: «Охранять самый яркий свет». Теперь я знаю, где он. Рядом со мной. ♥"
            });

    /** Пороги привязанности, на которых открываются воспоминания. */
    public static final int[] MEMORY_THRESHOLDS = {10, 25, 45, 70, 100};

    public final String id;
    public final String displayName;
    public final Formatting color;
    public final boolean slim;
    public final String character;
    private final Set<Item> loved;
    private final Set<Item> liked;
    public final List<Item> dailyGifts;
    public final String[] memories;

    Persona(String id, String displayName, Formatting color, boolean slim, String character,
            Set<Item> loved, Set<Item> liked, List<Item> dailyGifts, String[] memories) {
        this.id = id;
        this.displayName = displayName;
        this.color = color;
        this.slim = slim;
        this.character = character;
        this.loved = loved;
        this.liked = liked;
        this.dailyGifts = dailyGifts;
        this.memories = memories;
    }

    public static Persona byId(String id) {
        for (Persona p : values()) if (p.id.equalsIgnoreCase(id)) return p;
        return null;
    }

    public enum GiftReaction { LOVED, LIKED, NEUTRAL, DISLIKED, NOT_A_GIFT }

    public GiftReaction react(ItemStack stack) {
        if (stack.isEmpty()) return GiftReaction.NOT_A_GIFT;
        Item item = stack.getItem();
        if (loved.contains(item)) return GiftReaction.LOVED;
        if (liked.contains(item)) return GiftReaction.LIKED;
        if (this == LIRA && stack.isIn(ItemTags.FLOWERS)) return GiftReaction.LIKED;
        if (item == Items.ROTTEN_FLESH || item == Items.POISONOUS_POTATO || item == Items.SPIDER_EYE
                || item == Items.DIRT || item == Items.BONE) return GiftReaction.DISLIKED;
        if (stack.contains(net.minecraft.component.DataComponentTypes.FOOD) || stack.isIn(ItemTags.FLOWERS)) return GiftReaction.NEUTRAL;
        return GiftReaction.NOT_A_GIFT;
    }

    public String lovedHint() {
        return this == LIRA ? "аметистовые осколки, сладкие и светящиеся ягоды, торт"
                : "компас, золотое яблоко, жареный лосось, книга";
    }

    public String likedHint() {
        return this == LIRA ? "цветы, печенье, мёд, тыквенный пирог, подзорная труба, алмазы и изумруды"
                : "яблоки, хлеб, железо, жареная треска, щит, алмазы и изумруды";
    }

    // ---------- Заготовленные фразы (когда Ollama выключена или недоступна) ----------

    public String[] greetings() {
        return this == LIRA
                ? new String[]{"Привет-привет! Я тебя ждала ✦", "О, это ты! Небо сегодня такое красивое, правда?", "Ты пришёл! То есть… пришла? Ой, неважно — я рада!", "Держи меня за руку, если пойдём в пещеру, ладно?"}
                : new String[]{"Я здесь. Всё спокойно.", "Привет. Я… рад тебя видеть.", "Слушаю.", "Если что — я прикрою."};
    }

    public String[] lovedGift() {
        return this == LIRA
                ? new String[]{"Это… это же моё самое любимое! Ты запомнил(а)?! ♥", "Ааа! Спасибо-спасибо-спасибо! Я сейчас засияю!", "Ты знаешь путь к моему звёздному сердцу ♥"}
                : new String[]{"Это… именно то, что мне нравится. Спасибо. Правда.", "Ты угадал(а). Как ты узнал(а)?.. Неважно. Спасибо.", "Я сохраню это. Как напоминание о тебе."};
    }

    public String[] likedGift() {
        return this == LIRA
                ? new String[]{"Ой, как мило! Спасибо!", "Ты такой(ая) заботливый(ая)!", "Это мне? Ура!"}
                : new String[]{"Спасибо. Пригодится.", "Хороший подарок. Благодарю.", "Неплохо. Очень даже."};
    }

    public String[] neutralGift() {
        return this == LIRA
                ? new String[]{"Хм, спасибо! Я… найду этому применение.", "Как интересно! Спасибо!"}
                : new String[]{"Спасибо.", "Хм. Ладно. Спасибо."};
    }

    public String[] dislikedGift() {
        return this == LIRA
                ? new String[]{"Фу-у! Ты что, шутишь?! …Ладно, это было смешно.", "Это… пахнет как зомби. Нет-нет-нет."}
                : new String[]{"…Это была проверка? Я её не прошёл.", "Нет. Просто нет."};
    }

    public String[] talkFallback(int affection) {
        if (affection >= 70) {
            return this == LIRA
                    ? new String[]{"Когда ты рядом, мне совсем не страшно.", "Знаешь, звёзды светят ярче, когда мы смотрим на них вместе.", "Я рада, что упала именно сюда. К тебе."}
                    : new String[]{"Я пойду за тобой куда угодно.", "Ты… важна. Важен. Для меня. Вот.", "Пока я здесь, никто тебя не тронет."};
        }
        if (affection >= 25) {
            return this == LIRA
                    ? new String[]{"Расскажи ещё что-нибудь! Мне нравится тебя слушать.", "Давай построим домик с большим окном в потолке? Чтобы видеть звёзды!", "Ты мой самый лучший друг в этом мире."}
                    : new String[]{"Ты хорошо держишься. Для смертного(ой). Шучу.", "С тобой спокойно.", "Если надо что-то найти — говори."};
        }
        return this == LIRA
                ? new String[]{"Ммм, интересно! А что это за мир такой?", "Я пока мало что понимаю, но мне нравится!", "Ты кажешься добрым(ой)."}
                : new String[]{"Понял.", "Хм. Я подумаю над этим.", "Я пока присматриваюсь к этому миру."};
    }

    public String[] healLines() {
        return this == LIRA
                ? new String[]{"Держись! Я поделюсь с тобой своим светом!", "Нет-нет-нет, не смей падать! ✦ Вот так, лучше?"}
                : new String[]{"Стой. Я помогу. Звёздный щит!", "Не сдавайся. Я рядом."};
    }

    public String[] nightLines() {
        return this == LIRA
                ? new String[]{"Смотри, звёзды вышли! Где-то там мой дом…", "Ночь! Самое красивое время. И самое страшное. Не отходи от меня."}
                : new String[]{"Стемнело. Держись ближе.", "Ночью монстры смелее. Я тоже."};
    }

    public String[] rainLines() {
        return this == LIRA
                ? new String[]{"Дождик! Звёзд не видно… Обидно.", "Давай спрячемся под деревом? Хотя мне нравится, как пахнет дождь."}
                : new String[]{"Дождь. Доспехи заржавеют. Шучу, они звёздные.", "Под дождём тише. Мне нравится."};
    }

    public String[] lowHealthLines() {
        return this == LIRA
                ? new String[]{"Ты ранен(а)! Поешь что-нибудь, пожалуйста!", "Ой-ой, у тебя мало сердечек!"}
                : new String[]{"Ты ранен(а). Отступи, я задержу их.", "Поешь. Это приказ. …Пожалуйста."};
    }

    public String[] giftMorningLines() {
        return this == LIRA
                ? new String[]{"Доброе утро! Я нашла кое-что для тебя ✦", "Смотри, что у меня есть! Это тебе!"}
                : new String[]{"Утро. Держи — нашёл ночью, пока сторожил.", "Это тебе. Не спрашивай."};
    }
}
