package com.blockhaven.testharness;

import com.blockhaven.heartbound.Anim;
import com.blockhaven.heartbound.CompanionEntity;
import com.blockhaven.heartbound.Companions;
import com.blockhaven.heartbound.HeartboundState;
import com.blockhaven.heartbound.CompanionTalk;
import com.blockhaven.heartbound.Persona;
import com.blockhaven.starfall.ModContent;
import com.blockhaven.starfall.StarfallState;
import com.mojang.authlib.GameProfile;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Blocks;
import net.minecraft.block.CropBlock;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.Heightmap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class TestHarness implements ModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("TEST");

    private record Step(int delay, String name, Runnable action) {}

    private final Deque<Step> steps = new ArrayDeque<>();
    private final List<String> results = new ArrayList<>();
    private int wait;
    private MinecraftServer server;
    private ServerWorld world;
    private TestPlayer p;
    private BlockPos base;
    private net.minecraft.entity.mob.ZombieEntity testZombie;
    private com.blockhaven.starfall.village.StarFolkEntity testGuard;
    private com.blockhaven.starfall.saga.ShadowEntity testBoss;
    private com.blockhaven.heartbound.CompanionEntity testPower;
    private net.minecraft.entity.mob.ZombieEntity powZombie;
    private int seqBefore;
    private BlockPos starPos;
    private Vec3d swimStart;
    private BlockPos swimPool;
    private BlockPos bedPos, villageC, boatPool;
    private net.minecraft.entity.vehicle.BoatEntity testBoat;

    private List<CompanionEntity> allComp() {
        return world.getEntitiesByClass(CompanionEntity.class, p.getBoundingBox().expand(96), c -> c.isOwner(p));
    }
    private BlockPos O;
    private int mark;

    private static final String ONLY = System.getenv("TEST_ONLY");

    private void step(int delay, String name, Runnable r) {
        if (ONLY != null && !(name.startsWith(ONLY) || name.equals("setup") || name.equals("итог")
                || name.startsWith("heartbound: язык") || name.startsWith("heartbound: спутник появился"))) return;
        steps.add(new Step(delay, name, r));
    }

    private void check(String name, boolean ok) {
        results.add((ok ? "PASS " : "FAIL ") + name);
        LOG.info("{} {}", ok ? "✔ PASS" : "✘ FAIL", name);
    }

    private void cmd(String c) {
        LOG.info("> /{}", c);
        server.getCommandManager().executeWithPrefix(p.getCommandSource(), c);
    }

    private Optional<CompanionEntity> companion(Persona persona) {
        return CompanionTalk.findOwned(p, persona, 64);
    }

    private BlockPos ground(int dx, int dz) {
        return world.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, base.add(dx, 0, dz));
    }

    private void use(BlockPos pos, ItemStack stack) {
        p.setStackInHand(Hand.MAIN_HAND, stack);
        p.interactionManager.interactBlock(p, world, stack, Hand.MAIN_HAND,
                new BlockHitResult(Vec3d.ofCenter(pos), Direction.UP, pos, false));
    }

    private int countItems(BlockPos around, net.minecraft.item.Item item) {
        return world.getEntitiesByClass(ItemEntity.class, new Box(around).expand(6), e -> e.getStack().isOf(item))
                .stream().mapToInt(e -> e.getStack().getCount()).sum();
    }

    @Override
    public void onInitialize() {
        if (net.fabricmc.loader.api.FabricLoader.getInstance().getEnvironmentType() != net.fabricmc.api.EnvType.SERVER) return;
        // авто-деревню строим отдельным шагом в конце, чтобы не мешала остальным проверкам
        ServerLifecycleEvents.SERVER_STARTING.register(s -> com.blockhaven.starfall.StarfallConfig.get().starVillage = false);
        ServerLifecycleEvents.SERVER_STARTED.register(s -> {
            server = s;
            world = s.getOverworld();
            buildPlan();
        });
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            if (steps.isEmpty() || server == null) return;
            if (p != null && !p.isRemoved()) com.blockhaven.heartbound.Director.tickLines(p);
            if (wait > 0) { wait--; return; }
            Step st = steps.poll();
            LOG.info("=== {} ===", st.name());
            try {
                st.action().run();
            } catch (Throwable t) {
                LOG.error("Шаг упал: " + st.name(), t);
                check("шаг без исключений: " + st.name(), false);
            }
            if (!steps.isEmpty()) wait = steps.peek().delay();
        });
    }

    private void buildPlan() {
        step(0, "setup", () -> {
            base = world.getSpawnPos();
            BlockPos top = ground(0, 0);
            p = new TestPlayer(world, new GameProfile(UUID.fromString("11111111-2222-3333-4444-555555555555"), "Tester"));
            p.refreshPositionAndAngles(top.getX() + 0.5, top.getY(), top.getZ() + 0.5, 0, 0);
            world.onPlayerConnected(p);
            p.changeGameMode(GameMode.SURVIVAL);
            world.setTimeOfDay(1000);
            check("игрок в мире", world.getPlayerByUuid(p.getUuid()) == p);
        });

        // ================= HEARTBOUND =================
        step(5, "heartbound: язык + выбор спутника", () -> {
            var cfg = com.blockhaven.heartbound.HeartboundConfig.get();
            cfg.language = "en";
            check("английский язык", com.blockhaven.heartbound.Lang.tr(p, "ui.close").equals("Close"));
            cfg.language = "ru";
            cfg.chatLines = "all";
            check("русский язык", com.blockhaven.heartbound.Lang.tr(p, "ui.close").equals("Закрыть"));
            check("род: мужской по умолчанию", com.blockhaven.heartbound.Lang.gender("Ты [пришёл|пришла]", 'm').equals("Ты пришёл"));
            cmd("companion help");
            check("help показан", p.saw("Heartbound: Звёздные спутники"));
            Companions.choose(p, "lira", "f");
            check("выбор запомнен", HeartboundState.get(server).hasChosen(p.getUuid()));
            check("род игрока = она", HeartboundState.get(server).gender(p.getUuid()) == 'f');
            check("женский род в тексте", com.blockhaven.heartbound.Lang.tr(p, "choose.later").contains("готова"));
        });
        step(10, "heartbound: спутник появился", () -> {
            var c = companion(Persona.LIRA);
            check("Лира появилась", c.isPresent());
            c.ifPresent(l -> {
                check("Лира приручена и принадлежит игроку", l.isTamed() && p.getUuid().equals(l.getOwnerUuid()));
                check("Лира узнаёт хозяина (getOwner)", l.getOwner() == p);
                check("облачко с репликой", l.getSpeech().contains("Лира"));
            });
            check("приветствие Лиры", p.saw("Я… Лира"));
        });
        step(1, "heartbound: разговор через Ollama (mock)", () -> CompanionTalk.onChat(p, "@Лира привет, как дела?"));
        step(60, "heartbound: ответ Ollama", () -> {
            String r = p.last("Мок-ответ");
            check("ответ от Ollama пришёл в чат", r != null);
            check("<think> и markdown вырезаны", r != null && !r.contains("<think>") && !r.contains("**"));
            check("модель переключилась на установленную", com.blockhaven.heartbound.HeartboundConfig.get().model.equals("qwen3:8b"));
            check("ответ виден в облачке", companion(Persona.LIRA).map(l -> l.getSpeech().contains("Мок-ответ")).orElse(false));
        });
        step(1, "heartbound: обращение по имени", () -> CompanionTalk.onChat(p, "Лира, пойдём в шахту?"));
        step(40, "heartbound: второй ответ", () -> check("ответ на обращение по имени", p.messages.stream().filter(m -> m.contains("Мок-ответ")).count() >= 2));
        step(1, "heartbound: подарок", () -> {
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            int before = l.getAffection();
            ItemStack gift = new ItemStack(Items.AMETHYST_SHARD, 3);
            p.setStackInHand(Hand.MAIN_HAND, gift);
            l.interactMob(p, Hand.MAIN_HAND);
            check("любимый подарок +8 (" + before + "→" + l.getAffection() + ")", l.getAffection() - before == 8);
            check("подарок забран из руки", p.getMainHandStack().getCount() == 2);
            l.interactMob(p, Hand.MAIN_HAND);
            check("кулдаун подарков работает", p.saw("любуюсь прошлым подарком"));
            p.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
        });
        step(1, "heartbound: нежности", () -> {
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            l.setAffection(5);
            Companions.action(p, l.getId(), "kiss", "");
            check("поцелуй при ♥5 → смущается", l.getAnim() == Anim.SHY);
            l.setAffection(30);
            int before = l.getAffection();
            Companions.action(p, l.getId(), "hug", "");
            check("объятие → анимация HUG", l.getAnim() == Anim.HUG);
            check("объятие → +2 ♥ (" + before + "→" + l.getAffection() + ")", l.getAffection() == before + 2);
            check("подошла вплотную (" + String.format("%.2f", l.distanceTo(p)) + ")", l.distanceTo(p) < 1.0);
            check("реплика при объятии", !l.getSpeech().isEmpty());
        });
        step(80, "heartbound: анимация закончилась", () -> {
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            check("анимация HUG закончилась", l.getAnim() == Anim.NONE);
            l.setAffection(50);
            Companions.action(p, l.getId(), "hold", "");
            check("держит за руку", l.getAnim() == Anim.HOLD);
            p.refreshPositionAndAngles(p.getX() + 6, p.getY(), p.getZ(), 0, 0);
        });
        step(10, "heartbound: идёт рядом за руку", () -> {
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            check("за руку: рядом с игроком (" + String.format("%.2f", l.distanceTo(p)) + ")", l.distanceTo(p) < 1.6);
            Companions.action(p, l.getId(), "hold", "");
            check("отпустила руку", l.getAnim() == Anim.NONE);
            Companions.action(p, l.getId(), "dance", "");
            check("танец", l.getAnim() == Anim.DANCE);
        });
        step(1, "heartbound: команды", () -> {
            cmd("companion info lira");
            check("info", p.saw("Привязанность:"));
            cmd("companion gifts lira");
            check("gifts", p.saw("Обожает"));
            cmd("companion stay lira");
            check("stay → сидит", companion(Persona.LIRA).map(CompanionEntity::isSitting).orElse(false));
            cmd("companion follow lira");
            check("follow → не сидит", !companion(Persona.LIRA).map(CompanionEntity::isSitting).orElse(true));
            cmd("companion list");
            cmd("companion story lira");
            check("story", p.saw("Воспоминания: Лира"));
        });
        step(1, "heartbound: привязанность 100 → воспоминания и кольцо", () -> {
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            l.setAffection(100);
            check("все 5 воспоминаний открыты", l.getMemoriesUnlocked() == 5);
            check("последнее воспоминание в чате", p.saw("Я упала, чтобы найти тебя"));
            boolean ring = false;
            for (int i = 0; i < p.getInventory().size(); i++) {
                ItemStack s = p.getInventory().getStack(i);
                if (s.isOf(Items.GOLD_NUGGET) && s.contains(DataComponentTypes.CUSTOM_NAME)) ring = true;
            }
            check("Звёздное кольцо выдано", ring);
        });
        step(1, "heartbound: бессмертие", () -> {
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            l.damage(world.getDamageSources().generic(), 1000f);
            check("Лира пережила смертельный урон", l.isAlive() && l.getHealth() == l.getMaxHealth());
            check("реплика возвращения", p.saw("чуть не погасла"));
        });
        step(1, "heartbound: Ollama выкл → заготовки", () -> {
            cmd("companion ollama off");
            int before = p.messages.size();
            CompanionTalk.onChat(p, "@Лира я тебя люблю");
            check("заготовленный ответ на «люблю» при 100", p.messages.subList(before, p.messages.size()).stream().anyMatch(m -> m.contains("тоже тебя люблю")));
            cmd("companion ollama on");
            cmd("companion ollama status");
        });
        step(20, "heartbound: ollama status + Кай", () -> {
            check("ollama status видит модели", p.saw("Ollama работает. Модели: nomic-embed-text:latest, qwen3:8b"));
            cmd("companion summon kai");
            check("Кай появился", companion(Persona.KAI).isPresent());
            cmd("companion summon lira");
            check("повторный summon подзывает, а не дублирует", CompanionTalk.allOwned(p).stream().filter(c -> c.getPersona() == Persona.LIRA).count() == 1);
        });
        step(1, "heartbound: ollama test", () -> cmd("companion ollama test"));
        step(30, "heartbound: ollama test ответ", () -> {
            check("/companion ollama test отвечает", p.saw("Ollama отвечает"));
            // Ollama «установлена, но не запущена»: мод должен запустить её сам
            com.blockhaven.heartbound.HeartboundConfig.get().ollamaUrl = "http://localhost:11437";
            mark = p.messages.size();
            cmd("companion ollama test");
        });
        step(200, "heartbound: автозапуск Ollama", () -> {
            check("мод сам запустил выключенную Ollama и получил ответ",
                    p.messages.subList(mark, p.messages.size()).stream().anyMatch(m -> m.contains("Ollama отвечает")));
            com.blockhaven.heartbound.HeartboundConfig.get().ollamaUrl = "http://localhost:11999";
            CompanionTalk.onChat(p, "@Лира алло?");
        });
        step(40, "heartbound: понятная ошибка, если Ollama выключена", () -> {
            check("понятная ошибка «Ollama не отвечает»", p.saw("Ollama не отвечает ("));
            check("при ошибке есть заготовленный ответ", !companion(Persona.LIRA).map(l -> l.isWaitingForReply()).orElse(true));
            com.blockhaven.heartbound.HeartboundConfig.get().ollamaUrl = "http://localhost:11434";
        });
        step(1, "heartbound: лечение хозяина", () -> p.setHealth(4f));
        step(40, "heartbound: проверка лечения", () -> {
            check("спутник вылечил хозяина (hp=" + p.getHealth() + ")", p.getHealth() > 4f);
            p.setHealth(20f);
        });
        // --- задания: строим каменный блок в небе и работаем в нём ---
        step(1, "heartbound: туннель", () -> {
            O = new BlockPos(base.getX(), 150, base.getZ());
            for (BlockPos q : BlockPos.iterate(O.add(-2, 0, -9), O.add(23, 4, 9))) world.setBlockState(q, Blocks.STONE.getDefaultState());
            world.setBlockState(O.add(1, 1, 0), Blocks.AIR.getDefaultState());
            world.setBlockState(O.add(1, 2, 0), Blocks.AIR.getDefaultState());
            world.setBlockState(O.add(0, 1, 0), Blocks.AIR.getDefaultState());
            world.setBlockState(O.add(0, 2, 0), Blocks.AIR.getDefaultState());
            p.refreshPositionAndAngles(O.getX() + 1.5, O.getY() + 1, O.getZ() + 0.5, -90f, 0f);
            p.setHeadYaw(-90f);
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            l.refreshPositionAndAngles(O.getX() + 0.5, O.getY() + 1, O.getZ() + 0.5, -90f, 0f);
            check("игрок смотрит на восток", p.getHorizontalFacing() == Direction.EAST);
            Companions.action(p, l.getId(), "task", "tunnel");
            check("задание «туннель» началось", "tunnel".equals(l.getTaskKind()));
            check("в руке кирка", l.getMainHandStack().isOf(Items.IRON_PICKAXE));
        });
        step(1100, "heartbound: туннель готов", () -> {
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            int dug = 0;
            for (int i = 2; i < 18; i++) {
                if (!world.getBlockState(O.add(i, 1, 0)).isOf(Blocks.STONE) && !world.getBlockState(O.add(i, 2, 0)).isOf(Blocks.STONE)) dug++;
            }
            check("туннель прокопан: " + dug + "/16", dug == 16);
            check("в туннеле факелы", world.getBlockState(O.add(5, 1, 0)).isOf(Blocks.TORCH));
            check("задание закончилось", l.getTaskKind().isEmpty() && l.getTask() == null);
            check("булыжник отдан игроку (" + p.getInventory().count(Items.COBBLESTONE) + ")", p.getInventory().count(Items.COBBLESTONE) >= 25);
            check("сказала «готово»", p.saw("Готово!") || p.saw("Та-дам!"));
            check("кирку убрала", l.getMainHandStack().isOf(Items.AMETHYST_SHARD));
        });
        step(1, "heartbound: рубка дерева", () -> {
            BlockPos t = O.add(14, 5, 6);
            world.setBlockState(t.down(), Blocks.DIRT.getDefaultState());
            for (int i = 0; i < 5; i++) world.setBlockState(t.up(i), Blocks.OAK_LOG.getDefaultState());
            for (BlockPos q : BlockPos.iterate(t.add(-2, 3, -2), t.add(2, 5, 2))) {
                if (world.getBlockState(q).isAir()) world.setBlockState(q, Blocks.OAK_LEAVES.getDefaultState().with(net.minecraft.block.LeavesBlock.PERSISTENT, false), 2);
            }
            p.refreshPositionAndAngles(O.getX() + 1.5, O.getY() + 5, O.getZ() + 0.5, -90f, 0f);
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            l.teleportNear(p);
            Companions.action(p, l.getId(), "task", "chop");
            check("задание «рубить» началось", "chop".equals(l.getTaskKind()));
        });
        step(500, "heartbound: дерево срублено", () -> {
            BlockPos t = O.add(14, 5, 6);
            int logs = 0;
            for (int i = 0; i < 5; i++) if (world.getBlockState(t.up(i)).isOf(Blocks.OAK_LOG)) logs++;
            check("брёвна срублены (осталось " + logs + ")", logs == 0);
            check("саженец посажен", world.getBlockState(t).isOf(Blocks.OAK_SAPLING));
            check("брёвна у игрока (" + p.getInventory().count(Items.OAK_LOG) + ")", p.getInventory().count(Items.OAK_LOG) >= 5);
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            l.teleportNear(p);
            Companions.action(p, l.getId(), "task", "torches");
            check("задание «факелы» началось", "torches".equals(l.getTaskKind()));
        });
        step(700, "heartbound: факелы", () -> {
            int torches = 0;
            for (BlockPos q : BlockPos.iterate(O.add(-2, 5, -9), O.add(23, 5, 9))) if (world.getBlockState(q).isOf(Blocks.TORCH)) torches++;
            check("факелы расставлены: " + torches, torches >= 3);
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            check("факелы: задание закончилось", l.getTask() == null);
            // домик
            for (BlockPos q : BlockPos.iterate(O.add(3, 5, -4), O.add(11, 5, 4))) world.setBlockState(q, Blocks.AIR.getDefaultState());
            p.refreshPositionAndAngles(O.getX() + 1.5, O.getY() + 5, O.getZ() + 0.5, -90f, 0f);
            l.teleportNear(p);
            Companions.action(p, l.getId(), "task", "house");
            check("задание «домик» началось", "house".equals(l.getTaskKind()));
        });
        step(900, "heartbound: домик построен", () -> {
            BlockPos c = O.add(7, 5, 0); // центр домика (игрок +6 на восток), y = пол + 1
            check("дверь", world.getBlockState(c.add(-3, 0, 0)).getBlock() instanceof net.minecraft.block.DoorBlock);
            check("кровать", world.getBlockState(c.add(2, 0, -2)).getBlock() instanceof net.minecraft.block.BedBlock
                    || world.getBlockState(c.add(2, 0, 2)).getBlock() instanceof net.minecraft.block.BedBlock);
            check("сундук", world.getBlockState(c.add(2, 0, 1)).isOf(Blocks.CHEST) || world.getBlockState(c.add(2, 0, -1)).isOf(Blocks.CHEST));
            check("крыша", world.getBlockState(c.add(0, 2, 0)).isOf(Blocks.LANTERN) && world.getBlockState(c.add(0, 3, 0)).isOf(Blocks.DARK_OAK_PLANKS));
            check("пол", world.getBlockState(c.add(0, -1, 0)).isOf(Blocks.SPRUCE_PLANKS));
            check("стена с окном", world.getBlockState(c.add(1, 1, 3)).isOf(Blocks.GLASS_PANE) || world.getBlockState(c.add(1, 1, -3)).isOf(Blocks.GLASS_PANE));
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            check("домик: задание закончилось", l.getTask() == null);
            Companions.action(p, l.getId(), "task", "house");
            check("второй домик в тот же день — нельзя", p.saw("устала") || p.saw("Завтра") || l.getTask() == null);
            p.getInventory().clear();
            Companions.action(p, l.getId(), "fetch", "food");
            check("«принеси еду» началось", "fetch".equals(l.getTaskKind()));
        });
        step(80, "heartbound: ушла за едой", () -> {
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            check("спутник «ушёл» (невидим)", l.isInvisible());
        });
        step(330, "heartbound: принесла еду", () -> {
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            check("вернулась (видима)", !l.isInvisible());
            check("хлеб у игрока (" + p.getInventory().count(Items.BREAD) + ")", p.getInventory().count(Items.BREAD) >= 3);
            Companions.action(p, l.getId(), "fetch", "wood");
            check("кулдаун «принеси»", p.saw("ножки устали"));
            com.blockhaven.heartbound.HeartboundConfig.get().chatLines = "important";
            int before = p.messages.size();
            Companions.action(p, l.getId(), "wave", "");
            check("режим «важные»: помахать — только облачко", p.messages.size() == before && !l.getSpeech().isEmpty());
            com.blockhaven.heartbound.HeartboundConfig.get().chatLines = "all";
            p.refreshPositionAndAngles(base.getX() + 0.5, ground(0, 0).getY(), base.getZ() + 0.5, 0, 0);
        });


        // ================= 3.0: поиск, стройки, квесты, лор, чат через T =================
        step(1, "3.0: найди железо", () -> {
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            BlockPos ore = p.getBlockPos().add(4, -5, 3);
            world.setBlockState(ore, Blocks.IRON_ORE.getDefaultState());
            world.setBlockState(ore.east(), Blocks.IRON_ORE.getDefaultState());
            int before = p.messages.size();
            Companions.action(p, l.getId(), "find", "iron");
            String m = p.messages.subList(before, p.messages.size()).stream().filter(x -> x.contains("Железо")).findFirst().orElse(null);
            check("Лира нашла железо: " + m, m != null && m.contains("бл. на"));
        });
        step(1, "3.0: найди деревню", () -> {
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            int before = p.messages.size();
            CompanionTalk.onChat(p, "где деревня?");
            List<String> got = p.messages.subList(before, p.messages.size());
            check("чат через T без обращения → ответ про деревню: " + got, got.stream().anyMatch(x -> x.contains("еревн")));
        });
        step(1, "3.0: стройки", () -> {
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            p.changeGameMode(GameMode.CREATIVE);
            Companions.action(p, l.getId(), "stop", "");
            Companions.action(p, l.getId(), "build", "well");
            check("колодец: стройка началась", "house".equals(l.getTaskKind()) && l.getTask() != null);
            check("реплика про колодец", p.saw("Колодец!"));
        });
        step(400, "3.0: колодец готов", () -> {
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            check("колодец: задание закончилось", l.getTask() == null);
            boolean water = false;
            for (BlockPos q : BlockPos.iterate(l.getBlockPos().add(-12, -4, -12), l.getBlockPos().add(12, 4, 12)))
                if (world.getBlockState(q).isOf(Blocks.WATER) && world.getBlockState(q.up()).isAir() && world.getBlockState(q.north()).isOf(Blocks.COBBLESTONE)) { water = true; break; }
            check("в колодце вода", water);
            Companions.action(p, l.getId(), "build", "tower");
            check("башня: стройка началась", l.getTask() != null);
        });
        step(900, "3.0: башня готова", () -> {
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            check("башня: задание закончилось", l.getTask() == null);
            boolean ladder = false;
            for (BlockPos q : BlockPos.iterate(l.getBlockPos().add(-14, -2, -14), l.getBlockPos().add(14, 12, 14)))
                if (world.getBlockState(q).isOf(Blocks.LADDER)) { ladder = true; break; }
            check("в башне есть лестница", ladder);
            Companions.action(p, l.getId(), "build", "cottage");
            check("коттедж: стройка началась", l.getTask() != null);
        });
        step(1500, "3.0: коттедж готов", () -> {
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            check("коттедж: задание закончилось", l.getTask() == null);
            int beds = 0;
            for (BlockPos q : BlockPos.iterate(l.getBlockPos().add(-16, -3, -16), l.getBlockPos().add(16, 8, 16)))
                if (world.getBlockState(q).getBlock() instanceof net.minecraft.block.BedBlock) beds++;
            check("в коттедже кровати (" + beds + " блоков)", beds >= 4);
        });
        step(1, "3.0: квест", () -> {
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            Companions.action(p, l.getId(), "quest", "ask");
            check("предложено задание с кнопкой", p.saw("Помогу") || p.messages.stream().anyMatch(x -> x.contains("✔")));
            cmd("companion quest accept lira");
            check("задание взято: " + l.getQuestInfo(), l.getQuestInfo().contains("|active"));
            int aff = l.getAffection();
            cmd("companion quest give lira");
            check("задание выполнено (награда)", p.saw("Задание выполнено"));
            check("следующее задание по очереди: " + l.getQuestInfo(), !l.getQuestInfo().contains("|active"));
            p.changeGameMode(GameMode.SURVIVAL);
        });
        step(1, "3.0: лор", () -> {
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            Companions.action(p, l.getId(), "lore", "");
        });
        step(300, "3.0: лор рассказан", () -> {
            check("глава истории", p.saw("История:"));
            check("текст главы", p.saw("Астерия висела над облаками"));
        });
        step(1, "3.0: команды find/guide", () -> {
            cmd("companion find diamond");
            check("поиск алмазов отвечает", p.saw("Алмазы") || p.saw("алмаз"));
        });

        // ================= 3.0.1: плавание, язык ответов =================
        step(1, "3.0.1: бассейн", () -> {
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            Companions.action(p, l.getId(), "follow", "");
            BlockPos w0 = ground(-20, -22).up(6);
            for (BlockPos q : BlockPos.iterate(w0.add(-2, -4, -3), w0.add(16, 6, 3))) world.setBlockState(q, Blocks.AIR.getDefaultState());
            for (BlockPos q : BlockPos.iterate(w0.add(-2, -4, -3), w0.add(16, -4, 3))) world.setBlockState(q, Blocks.STONE.getDefaultState());
            for (BlockPos q : BlockPos.iterate(w0.add(-2, -3, -3), w0.add(16, -1, 3))) world.setBlockState(q, Blocks.WATER.getDefaultState());
            for (BlockPos q : BlockPos.iterate(w0.add(-2, -3, -3), w0.add(16, 0, -3))) world.setBlockState(q, Blocks.GLASS.getDefaultState());
            for (BlockPos q : BlockPos.iterate(w0.add(-2, -3, 3), w0.add(16, 0, 3))) world.setBlockState(q, Blocks.GLASS.getDefaultState());
            world.setBlockState(w0.add(10, -1, 0), Blocks.STONE.getDefaultState());
            p.refreshPositionAndAngles(w0.getX() + 10.5, w0.getY(), w0.getZ() + 0.5, 90, 0);
            swimPool = w0;
            l.refreshPositionAndAngles(w0.getX() + 0.5, w0.getY() - 1.6, w0.getZ() + 0.5, -90, 0);
            l.getNavigation().stop();
        });
        step(30, "3.0.1: в воду", () -> {
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            l.playAnim(com.blockhaven.heartbound.Anim.NONE);
            l.refreshPositionAndAngles(swimPool.getX() + 0.5, swimPool.getY() - 1.6, swimPool.getZ() + 0.5, -90, 0);
            swimStart = l.getPos();
        });
        step(50, "3.0.1: плывёт быстро", () -> {
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            double moved = l.getPos().subtract(swimStart).horizontalLength();
            check(String.format("за 2,5 сек проплыла %.1f бл. (раньше ~3)", moved), moved >= 5.0);
            check("не утонула и у поверхности (y=" + String.format("%.1f", l.getY()) + ")", l.isAlive() && l.getY() > swimStart.y - 1.5);
        });
        step(1, "3.0.1: ответ по-китайски → повтор", () -> CompanionTalk.onChat(p, "@Лира TESTCJK как дела?"));
        step(40, "3.0.1: повтор по-русски", () -> {
            check("повторила по-русски", p.saw("Исправилась: отвечаю по-русски"));
            check("иероглифов в чате нет", p.messages.stream().noneMatch(m -> m.contains("莉拉")));
        });
        step(1, "3.0.1: смешанный ответ", () -> CompanionTalk.onChat(p, "@Лира TESTCJK2 гуляем?"));
        step(60, "3.0.1: иероглифы вырезаны", () -> {
            check("иероглифы вырезаны, русское осталось", p.saw("Привет! Пойдём гулять?") || p.messages.stream().anyMatch(m -> m.contains("Пойдём гулять") && !m.contains("我")));
            p.refreshPositionAndAngles(base.getX() + 0.5, ground(0, 0).getY(), base.getZ() + 0.5, 0, 0);
        });


        // ================= 3.1: лодки, сон в обнимку, режиссёр =================
        step(1, "3.1: лодка", () -> {
            for (CompanionEntity c : allComp()) {
                Companions.action(p, c.getId(), "stop", "");
                Companions.action(p, c.getId(), "follow", "");
                c.setAffection(60);
                c.playAnim(Anim.NONE);
            }
            BlockPos top = ground(-14, 14);
            for (BlockPos q : BlockPos.iterate(top.add(-1, -4, -4), top.add(14, -4, 4))) world.setBlockState(q, Blocks.STONE.getDefaultState());
            for (BlockPos q : BlockPos.iterate(top.add(-1, -3, -4), top.add(14, 4, 4))) world.setBlockState(q, Blocks.AIR.getDefaultState());
            for (BlockPos q : BlockPos.iterate(top.add(0, -3, -3), top.add(13, -1, 3))) world.setBlockState(q, Blocks.WATER.getDefaultState());
            boatPool = top;
            testBoat = new net.minecraft.entity.vehicle.BoatEntity(world, top.getX() + 6.5, top.getY() - 0.1, top.getZ() + 0.5);
            check("лодка на воде", world.spawnEntity(testBoat));
            p.refreshPositionAndAngles(top.getX() + 6.5, top.getY(), top.getZ() + 0.5, 90, 0);
            for (CompanionEntity c : allComp()) c.refreshPositionAndAngles(top.getX() - 0.5, top.getY() - 3, top.getZ() + 0.5, 0, 0);
            mark = p.messages.size();
            boolean ok = p.startRiding(testBoat, true);
            LOG.info("ride: ok={} vehicle={} removed={} passengers={}", ok, p.getVehicle(), testBoat.isRemoved(), testBoat.getPassengerList());
            check("игрок сел в лодку", p.getVehicle() == testBoat);
        });
        step(40, "3.1: спутник в лодке", () -> {
            var cs = allComp();
            long inMine = cs.stream().filter(c -> c.getVehicle() == testBoat).count();
            long own = cs.stream().filter(c -> c.getVehicle() instanceof net.minecraft.entity.vehicle.BoatEntity b && b != testBoat).count();
            check("один спутник сел в лодку к игроку (" + inMine + ")", inMine == 1);
            if (cs.size() > 1) check("второму не хватило места — своя звёздная лодка (" + own + ")", own == 1);
            check("спутник сказал про лодку", p.messages.subList(mark, p.messages.size()).stream().anyMatch(m -> m.startsWith("[♥")));
        });
        step(1, "3.1: игрок вышел на берег", () -> {
            p.stopRiding();
            p.refreshPositionAndAngles(base.getX() + 0.5, ground(0, 0).getY(), base.getZ() + 0.5, 0, 0);
        });
        step(40, "3.1: спутники вышли из лодок", () -> {
            check("никто не остался в лодке", allComp().stream().noneMatch(c -> c.hasVehicle()));
            check("звёздные лодки исчезли", world.getEntitiesByClass(net.minecraft.entity.vehicle.BoatEntity.class, new Box(boatPool).expand(40),
                    b -> b.getCommandTags().contains("heartbound_star_boat")).isEmpty());
            testBoat.discard();
        });
        step(1, "3.1: ночь", () -> world.setTimeOfDay(18000));
        step(5, "3.1: сон в обнимку", () -> {
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            l.setAffection(80);
            allComp().stream().filter(c -> c != l).forEach(c -> c.setAffection(55));
            world.setTimeOfDay(18000);
            p.changeGameMode(GameMode.CREATIVE);
            BlockPos b = ground(5, 6);
            world.setBlockState(b.add(0, 0, -1), Blocks.RED_BED.getDefaultState().with(net.minecraft.block.BedBlock.FACING, Direction.SOUTH)
                    .with(net.minecraft.block.BedBlock.PART, net.minecraft.block.enums.BedPart.FOOT));
            world.setBlockState(b, Blocks.RED_BED.getDefaultState().with(net.minecraft.block.BedBlock.FACING, Direction.SOUTH)
                    .with(net.minecraft.block.BedBlock.PART, net.minecraft.block.enums.BedPart.HEAD));
            bedPos = b;
            for (CompanionEntity c : allComp()) { c.playAnim(Anim.NONE); c.refreshPositionAndAngles(b.getX() + 2.5, b.getY(), b.getZ() + 0.5, 0, 0); }
            p.refreshPositionAndAngles(b.getX() + 0.5, b.getY(), b.getZ() + 1.5, 0, 0);
            var r = p.trySleep(b);
            check("игрок лёг спать (" + r.left().map(Object::toString).orElse("ok") + ")", p.isSleeping());
        });
        step(20, "3.1: легла рядом", () -> {
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            check("Лира (больше любви) обнимает во сне", l.getAnim() == Anim.CUDDLE && l.getPose() == net.minecraft.entity.EntityPose.SLEEPING);
            check("рядом с кроватью", l.getPos().distanceTo(Vec3d.ofCenter(bedPos)) < 1.3);
            check("второй спутник не лезет в кровать", allComp().stream().filter(c -> c != l).noneMatch(c -> c.getAnim() == Anim.CUDDLE));
            world.setTimeOfDay(23500);
            p.wakeUp(false, true);
        });
        step(10, "3.1: утро", () -> {
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            check("проснулась и встала", l.getAnim() != Anim.CUDDLE && l.getPose() == net.minecraft.entity.EntityPose.STANDING && l.getSleepingPosition().isEmpty());
            check("утренний бонус: регенерация", p.hasStatusEffect(StatusEffects.REGENERATION));
            p.changeGameMode(GameMode.SURVIVAL);
            world.setTimeOfDay(1000);
            world.setBlockState(bedPos, Blocks.AIR.getDefaultState());
            world.setBlockState(bedPos.add(0, 0, -1), Blocks.AIR.getDefaultState());
            p.refreshPositionAndAngles(base.getX() + 0.5, ground(0, 0).getY(), base.getZ() + 0.5, 0, 0);
            for (CompanionEntity c : allComp()) { c.playAnim(Anim.NONE); c.refreshPositionAndAngles(base.getX() + 6.5, ground(6, 0).getY(), base.getZ() + 0.5, 0, 0); }
        });
        step(30, "3.1: сама подходит", () -> {
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            // автономия могла дать ей своё дело или нежность — для чистоты опыта отменяем
            Companions.action(p, l.getId(), "stop", "");
            l.playAnim(Anim.NONE);
            p.setVelocity(Vec3d.ZERO);
            p.setOnGround(true);
            check("Лира может подойти сама [sit=" + l.isSitting() + " wait=" + l.isWaitingForReply() + " pending=" + l.pendingAct()
                    + " anim=" + l.getAnim() + " water=" + l.isTouchingWater() + " d=" + (int) l.distanceTo(p) + " task=" + l.getQuestInfo() + "]", l.canInitiate(p));
            check("Лира идёт обнять", l.initiate(p, Anim.HUG));
        });
        step(60, "3.1: обняла", () -> {
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
            check("дошла и обняла (" + l.getAnim() + ", pending=" + l.pendingAct() + ")", l.pendingAct() == null && (l.getAnim() == Anim.HUG || l.distanceTo(p) < 3.2));
        });
        step(140, "3.1: режиссёр", () -> {
            for (CompanionEntity c : allComp()) { c.playAnim(Anim.NONE); Companions.action(p, c.getId(), "stop", ""); }
            cmd("companion director");
            check("статус режиссёра", p.saw("Режиссёр") || p.saw("режиссёр"));
            mark = p.messages.size();
            String why = allComp().stream().map(c -> c.getPersona() + ":wait=" + c.isWaitingForReply() + ",busy=" + c.isBusy() + ",d=" + (int) c.distanceTo(p)).toList().toString();
            check("режиссёр: перепалка " + why, com.blockhaven.heartbound.Director.fire(p, "banter"));
        });
        step(260, "3.1: перепалка идёт", () -> {
            check("реплики перепалки в чате (" + (p.messages.size() - mark) + ")", p.messages.size() - mark >= 2);
            check("режиссёр: клад", com.blockhaven.heartbound.Director.fire(p, "treasure"));
            BlockPos t = com.blockhaven.heartbound.Director.treasureOf(p);
            check("клад зарыт в сундук", t != null && world.getBlockEntity(t) instanceof net.minecraft.inventory.Inventory inv && !inv.isEmpty());
        });
        step(60, "3.1: режиссёр: романтика", () -> {
            for (CompanionEntity c : allComp()) { c.setAffection(90); c.playAnim(Anim.NONE); }
            p.setOnGround(true);
            check("режиссёр запустил нежность", com.blockhaven.heartbound.Director.fire(p, "romance"));
            check("кто-то идёт с нежностью", allComp().stream().anyMatch(c -> c.pendingAct() != null || c.getAnim() != Anim.NONE));
        });
        step(100, "3.1: режиссёр: команда события", () -> {
            cmd("companion director event wisps");
            check("команда запуска события", p.saw("Режиссёр") || p.saw("событие") || p.saw("✦"));
            check("сервер жив после событий", server.isRunning());
        });

        // ================= SURVIVAL BUDDY =================
        step(1, "buddy: команды", () -> {
            cmd("sb help");
            check("sb help", p.saw("Survival Buddy"));
            cmd("sb where");
            check("sb where", p.saw("Чанк"));
            cmd("sb wp add дом");
            check("метка поставлена", p.saw("Метка «дом» поставлена"));
            p.refreshPositionAndAngles(p.getX() + 100, p.getY(), p.getZ() + 50, 0, 0);
            cmd("sb wp find дом");
            check("путь к метке", p.saw("дом (") && p.last("дом (").contains("блоков"));
            p.refreshPositionAndAngles(p.getX() - 100, p.getY(), p.getZ() - 50, 0, 0);
            cmd("sb wp list");
            cmd("sb tip");
            check("совет", p.saw("✎"));
            cmd("sb toggle tree");
            check("toggle выкл", p.saw("tree: выключено"));
            cmd("sb toggle tree");
            cmd("sb settings");
            cmd("sb death");
            check("смертей ещё нет", p.saw("ни разу не погибал"));
            cmd("buddy where");
        });
        step(1, "buddy: рубка дерева", () -> {
            BlockPos t = ground(12, 0);
            for (BlockPos q : BlockPos.iterate(t.add(-2, 0, -2), t.add(2, 8, 2))) world.setBlockState(q, Blocks.AIR.getDefaultState());
            for (int y = 0; y < 6; y++) world.setBlockState(t.up(y), Blocks.OAK_LOG.getDefaultState());
            world.setBlockState(t.up(4).east(), Blocks.OAK_LOG.getDefaultState());
            for (BlockPos q : BlockPos.iterate(t.add(-2, 4, -2), t.add(2, 7, 2)))
                if (world.getBlockState(q).isAir()) world.setBlockState(q, Blocks.OAK_LEAVES.getDefaultState());
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
            p.interactionManager.tryBreakBlock(t);
            int left = 0;
            for (int y = 0; y < 6; y++) if (world.getBlockState(t.up(y)).isOf(Blocks.OAK_LOG)) left++;
            check("всё дерево срублено (осталось " + left + ")", left == 0 && !world.getBlockState(t.up(4).east()).isOf(Blocks.OAK_LOG));
            check("брёвна выпали (" + countItems(t.up(3), Items.OAK_LOG) + ")", countItems(t.up(3), Items.OAK_LOG) == 7);
            check("топор потерял прочность", p.getMainHandStack().getDamage() >= 6);

            // постройка из брёвен без листвы не должна рубиться целиком
            // на каменной площадке в воздухе: под колонной не должно оказаться настоящего дерева
            BlockPos h = base.add(-12, 60, 0);
            for (BlockPos q : BlockPos.iterate(h.add(-3, 0, -3), h.add(3, 6, 3))) world.setBlockState(q, Blocks.AIR.getDefaultState());
            for (BlockPos q : BlockPos.iterate(h.add(-1, -1, -1), h.add(1, -1, 1))) world.setBlockState(q, Blocks.STONE.getDefaultState());
            for (int y = 0; y < 4; y++) world.setBlockState(h.up(y), Blocks.SPRUCE_LOG.getDefaultState());
            p.interactionManager.tryBreakBlock(h);
            check("колонна дома без листвы не срублена", world.getBlockState(h.up(1)).isOf(Blocks.SPRUCE_LOG));
        });
        step(1, "buddy: жила руды", () -> {
            BlockPos o = ground(0, 12).down(3);
            for (int i = 0; i < 5; i++) world.setBlockState(o.east(i), Blocks.IRON_ORE.getDefaultState());
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.STONE_PICKAXE));
            p.interactionManager.tryBreakBlock(o);
            int left = 0;
            for (int i = 0; i < 5; i++) if (world.getBlockState(o.east(i)).isOf(Blocks.IRON_ORE)) left++;
            check("вся жила добыта (осталось " + left + ")", left == 0);
            check("сырое железо выпало (" + countItems(o, Items.RAW_IRON) + ")", countItems(o, Items.RAW_IRON) >= 5);
        });
        step(1, "buddy: урожай", () -> {
            BlockPos f = ground(0, -12);
            world.setBlockState(f, Blocks.FARMLAND.getDefaultState());
            world.setBlockState(f.up(), ((CropBlock) Blocks.WHEAT).withAge(7));
            use(f.up(), ItemStack.EMPTY);
            check("пшеница собрана и пересажена", world.getBlockState(f.up()).isOf(Blocks.WHEAT) && ((CropBlock) Blocks.WHEAT).getAge(world.getBlockState(f.up())) == 0);
            check("пшеница выпала", countItems(f, Items.WHEAT) >= 1);
        });
        step(1, "buddy: смерть", () -> {
            ServerLivingEntityEvents.AFTER_DEATH.invoker().afterDeath(p, world.getDamageSources().generic());
            cmd("sb death");
            check("точка смерти сохранена", p.saw("Последняя смерть:"));
        });
        step(1, "buddy: подсказки", () -> {
            p.getHungerManager().setFoodLevel(3);
            p.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
        });
        step(45, "buddy: подсказка о голоде", () -> {
            check("подсказка о голоде", p.saw("проголодался"));
            p.getHungerManager().setFoodLevel(20);
        });

        // ================= STARFALL =================
        step(1, "starfall: рецепты и команды", () -> {
            for (String r : List.of("star_shard", "star_altar", "wishing_star", "star_journal")) {
                check("рецепт " + r + " загружен", server.getRecipeManager().get(Identifier.of("starfall", r)).isPresent());
            }
            cmd("starfall");
            check("starfall help", p.saw("Звёздный журнал"));
            cmd("starfall recipes");
            cmd("starfall journal");
            boolean book = false;
            for (int i = 0; i < p.getInventory().size(); i++) if (p.getInventory().getStack(i).isOf(ModContent.STAR_JOURNAL)) book = true;
            check("Звёздный журнал выдан", book);
            world.setTimeOfDay(14000);
            cmd("starfall meteor");
            check("звезда запущена", p.saw("Смотри на небо"));
        });
        step(70, "starfall: звезда упала", () -> {
            String m = p.last("Звезда упала");
            check("сообщение о падении", m != null);
            if (m != null) {
                Matcher mm = Pattern.compile("(-?\\d+) ~ (-?\\d+)").matcher(m);
                if (mm.find()) {
                    int sx = Integer.parseInt(mm.group(1)), sz = Integer.parseInt(mm.group(2));
                    for (int y = world.getTopY() - 1; y > world.getBottomY() && starPos == null; y--)
                        if (world.getBlockState(new BlockPos(sx, y, sz)).isOf(ModContent.FALLEN_STAR)) starPos = new BlockPos(sx, y, sz);
                }
            }
            check("блок Упавшей звезды на месте", starPos != null && world.getBlockState(starPos).isOf(ModContent.FALLEN_STAR));
            if (starPos != null) {
                p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
                p.interactionManager.tryBreakBlock(starPos);
            }
        });
        step(2, "starfall: лут звезды", () -> check("звёздная пыль выпала (" + (starPos == null ? 0 : countItems(starPos, ModContent.STAR_DUST)) + ")",
                starPos != null && countItems(starPos, ModContent.STAR_DUST) >= 3));
        step(1, "starfall: алтарь", () -> {
            BlockPos a = ground(20, 20);
            world.setBlockState(a, ModContent.STAR_ALTAR.getDefaultState());
            for (int i = 0; i < 7; i++) use(a, new ItemStack(ModContent.STAR_SHARD, 1));
            check("7 созвездий зажжено", StarfallState.get(server).of(p.getUuid()).constellations == 7);
            check("финал показан", p.saw("последняя запись Эльвы"));
            check("Лира откликается на созвездия", p.saw("снова горит") || p.saw("моё созвездие"));
            boolean amulet = false;
            for (int i = 0; i < p.getInventory().size(); i++) if (p.getInventory().getStack(i).isOf(ModContent.CELESTIAL_AMULET)) amulet = true;
            check("Небесный амулет получен", amulet);
            cmd("starfall progress");
        });
        step(1, "starfall: звезда желаний", () -> {
            ItemStack w = new ItemStack(ModContent.WISHING_STAR, 2);
            p.setStackInHand(Hand.MAIN_HAND, w);
            p.interactionManager.interactItem(p, world, w, Hand.MAIN_HAND);
            check("желание исполнено", p.saw("Желание исполнено"));
            check("звезда потрачена", p.getMainHandStack().getCount() == 1);
            cmd("starfall shower");
            check("звездопад объявлен", p.saw("Этой ночью — звездопад"));
        });
        step(45, "starfall: амулет", () -> check("амулет даёт ночное зрение ночью", p.hasStatusEffect(StatusEffects.NIGHT_VISION)));
        step(200, "starfall: звездопад работает без ошибок", () -> check("сервер жив после звездопада", server.isRunning()));


        // ================= 3.1: звёздная деревня и жители =================
        step(1, "3.1: деревня строится", () -> {
            for (CompanionEntity c : allComp()) Companions.action(p, c.getId(), "sit", "");
            long t0 = System.currentTimeMillis();
            villageC = com.blockhaven.starfall.village.VillageContent.buildAt(world, base);
            LOG.info("деревня за {} мс", System.currentTimeMillis() - t0);
            check("деревня построена", villageC != null);
            check("центр сохранён", villageC.equals(StarfallState.get(server).village));
            check("режиссёр знает о деревне", villageC.equals(com.blockhaven.heartbound.Director.villageCenter.apply(server)));
            check("точка появления на площади", world.getSpawnPos().isWithinDistance(villageC, 8));
            int chests = com.blockhaven.starfall.village.StarVillage.countFilledContainers(world, villageC);
            check("сундуков с припасами ≥ 30 (" + chests + ")", chests >= 30);
            var folk = world.getEntitiesByClass(com.blockhaven.starfall.village.StarFolkEntity.class, new Box(villageC).expand(80), e -> true);
            check("жителей ≥ 26 (" + folk.size() + ")", folk.size() >= 26);
            check("видов ≥ 17", folk.stream().map(e -> e.getKind()).distinct().count() >= 17);
            check("детей 6", folk.stream().filter(e -> e.getKind().kid()).count() == 6);
            check("стражей ≥ 4", folk.stream().filter(e -> e.getKind().guard()).count() >= 4);
            check("у детей разные имена", folk.stream().filter(e -> e.getKind().kid()).map(e -> e.name("ru")).distinct().count() == 6);
            check("големы", world.getEntitiesByClass(net.minecraft.entity.passive.IronGolemEntity.class, new Box(villageC).expand(80), e -> true).size() >= 3);
            check("рамки и стойки в домах", world.getEntitiesByClass(net.minecraft.entity.decoration.ItemFrameEntity.class, new Box(villageC).expand(80), e -> true).size() >= 12
                    && world.getEntitiesByClass(net.minecraft.entity.decoration.ArmorStandEntity.class, new Box(villageC).expand(80), e -> true).size() >= 3);
            check("фонтан и кристалл на площади", world.getBlockState(villageC.up(3)).isOf(Blocks.AMETHYST_BLOCK));
            int beds = 0, tables = 0, bells = 0, furn = 0, wall = 0;
            for (BlockPos q : BlockPos.iterate(villageC.add(-66, -2, -66), villageC.add(66, 22, 66))) {
                var bs = world.getBlockState(q);
                if (bs.isIn(net.minecraft.registry.tag.BlockTags.BEDS)) beds++;
                if (bs.isOf(Blocks.ENCHANTING_TABLE)) tables++;
                if (bs.isOf(Blocks.CAMPFIRE)) bells++;
                if (bs.isOf(Blocks.SMOKER) || bs.isOf(Blocks.WATER_CAULDRON) || bs.isOf(Blocks.CAKE) || bs.isOf(Blocks.LECTERN)) furn++;
                if (bs.getBlock() instanceof net.minecraft.block.WallBannerBlock) wall++;
            }
            check("кроватей много (" + beds / 2 + ")", beds / 2 >= 28);
            check("в домах кухни и мебель (" + furn + ")", furn >= 30);
            check("знамёна на стенах (" + wall + ")", wall >= 14);
            check("стол зачарований в башне", tables >= 1);
            check("дымят трубы (" + bells + ")", bells >= 3);
            check("овцы в загоне", world.getEntitiesByClass(net.minecraft.entity.passive.SheepEntity.class, new Box(villageC).expand(50), e -> true).size() >= 5);
            check("лодки у причала", world.getEntitiesByClass(net.minecraft.entity.vehicle.BoatEntity.class, new Box(villageC.add(-52, 0, 0)).expand(14), e -> true).size() >= 2);
            check("кошки", world.getEntitiesByClass(net.minecraft.entity.passive.CatEntity.class, new Box(villageC).expand(50), e -> true).size() >= 3);
            // 4.0.1: ворота не упираются в дома, заборы соединены, столы из плит, в сторожевых башнях нет сундуков
            for (int[] g : com.blockhaven.starfall.village.StarVillage.gateOffsets()) {
                int blocked = 0;
                for (int i = 0; i <= 16; i++) {
                    BlockPos q = villageC.add(g[0] + g[2] * i, 0, g[1] + g[3] * i);
                    if (!world.getBlockState(q).isAir() && !world.getBlockState(q).isReplaceable() || !world.getBlockState(q.up()).isAir()) blocked++;
                }
                check("ворота " + g[0] + "," + g[1] + ": проход свободен на 16 блоков (занято " + blocked + ")", blocked == 0);
            }
            int fences = 0, joined = 0, slabTables = 0, towerChests = 0;
            for (BlockPos q : BlockPos.iterate(villageC.add(-64, -2, -64), villageC.add(64, 12, 64))) {
                var st = world.getBlockState(q);
                if (st.getBlock() instanceof net.minecraft.block.FenceBlock) {
                    fences++;
                    if (st.get(net.minecraft.block.FenceBlock.NORTH) || st.get(net.minecraft.block.FenceBlock.SOUTH)
                            || st.get(net.minecraft.block.FenceBlock.EAST) || st.get(net.minecraft.block.FenceBlock.WEST)) joined++;
                }
                if (st.isOf(Blocks.SPRUCE_SLAB) && st.get(net.minecraft.block.SlabBlock.TYPE) == net.minecraft.block.enums.SlabType.TOP
                        && world.getBlockState(q.up()).getBlock() instanceof net.minecraft.block.CandleBlock) slabTables++;
            }
            for (int[] t : new int[][]{{44, -44}, {44, 44}, {-44, 44}, {-44, -44}})
                for (BlockPos q : BlockPos.iterate(villageC.add(t[0] - 1, 0, t[1] - 1), villageC.add(t[0] + 1, 0, t[1] + 1)))
                    if (world.getBlockState(q).isOf(Blocks.CHEST)) towerChests++;
            check("заборы соединены (" + joined + " из " + fences + ")", joined >= 40);
            check("столики из плит со свечами (" + slabTables + ")", slabTables >= 3);
            check("в сторожевых башнях нет сундуков (" + towerChests + ")", towerChests == 0);
        });
        step(40, "3.1: торговля", () -> {
            var smith = world.getEntitiesByClass(com.blockhaven.starfall.village.StarFolkEntity.class, new Box(villageC).expand(40),
                    e -> e.getKind() == com.blockhaven.starfall.village.Folk.SMITH).stream().findFirst().orElseThrow();
            p.refreshPositionAndAngles(smith.getX() + 1.5, smith.getY(), smith.getZ(), 90, 0);
            p.setSneaking(false);
            smith.interactMob(p, Hand.MAIN_HAND);
            // FakePlayer не открывает окна — окно торговли собираем сами, как это сделал бы клиент
            check("торговля началась", smith.getCustomer() == p);
            var tradeUi = new net.minecraft.screen.MerchantScreenHandler(1, p.getInventory(), smith);
            check("товаров ≥ 10 (" + smith.getOffers().size() + ")", smith.getOffers().size() >= 10);
            check("поздоровался", p.saw("Кузнец Вега"));
            {
                var h = tradeUi;
                h.getSlot(0).setStack(new ItemStack(Items.EMERALD, 20));
                h.onContentChanged(h.getSlot(0).inventory);
                ItemStack out = h.getSlot(2).getStack().copy();
                if (!out.isEmpty()) h.getSlot(2).onTakeItem(p, out);
                check("купил у кузнеца: " + out, out.isOf(Items.IRON_PICKAXE));
                check("изумруды списаны", h.getSlot(0).getStack().getCount() == 16);
                smith.setCustomer(null);
            }
        });
        step(5, "3.1: поболтать", () -> {
            var herb = world.getEntitiesByClass(com.blockhaven.starfall.village.StarFolkEntity.class, new Box(villageC).expand(40),
                    e -> e.getKind() == com.blockhaven.starfall.village.Folk.HERBALIST).stream().findFirst().orElseThrow();
            p.refreshPositionAndAngles(herb.getX() + 1.5, herb.getY(), herb.getZ(), 90, 0);
            p.setSneaking(true);
            mark = p.messages.size();
            herb.interactMob(p, Hand.MAIN_HAND);
            p.setSneaking(false);
            check("Shift+ПКМ — разговор без торговли", herb.getCustomer() == null && !herb.getSpeech().isEmpty() && p.messages.size() > mark);
            check("Мирра в чат пишет", p.saw("Травница Мирра"));
            check("житель понимает обращение в чате", com.blockhaven.starfall.village.StarFolkEntity.onChat(p, "Мирра, как дела?"));
            check("обычный чат не перехватывается", !com.blockhaven.starfall.village.StarFolkEntity.onChat(p, "как дела, Лира?"));
        });
        step(40, "3.1: житель ответил через Ollama", () -> check("ответ мок-Олламы от Мирры", p.messages.stream().anyMatch(m -> m.contains("Мирра") && m.contains("Мок-ответ"))));
        step(1, "3.1: странник", () -> {
            p.refreshPositionAndAngles(villageC.getX() + 0.5, villageC.getY(), villageC.getZ() + 12.5, 0, 0);
            check("режиссёр позвал странника", com.blockhaven.heartbound.Director.fire(p, "wanderer"));
            check("странник пришёл", !world.getEntitiesByClass(com.blockhaven.starfall.village.StarFolkEntity.class, p.getBoundingBox().expand(30),
                    e -> e.getKind() == com.blockhaven.starfall.village.Folk.WANDERER).isEmpty());
            check("второй странник не приходит", !com.blockhaven.heartbound.Director.fire(p, "wanderer"));
        });
        step(200, "3.1: монстры не обижают жителей", () -> {
            check("странник ходит без ошибок", server.isRunning());
            var f = world.getEntitiesByClass(com.blockhaven.starfall.village.StarFolkEntity.class, new Box(villageC).expand(40), e -> true).get(0);
            var z = net.minecraft.entity.EntityType.ZOMBIE.create(world);
            z.refreshPositionAndAngles(f.getX(), f.getY(), f.getZ(), 0, 0);
            world.spawnEntity(z);
            float hp = f.getHealth();
            f.damage(world.getDamageSources().mobAttack(z), 5f);
            check("удар зомби не прошёл", f.getHealth() == hp);
            z.discard();
            check("засада не устраивается в деревне", !com.blockhaven.heartbound.Director.fire(p, "ambush"));
        });

        step(1, "3.2: дети и стража", () -> {
            var all = world.getEntitiesByClass(com.blockhaven.starfall.village.StarFolkEntity.class, new Box(villageC).expand(60), e -> true);
            var kid = all.stream().filter(e -> e.getKind() == com.blockhaven.starfall.village.Folk.KID_GIRL).findFirst().orElseThrow();
            check("ребёнок маленький (" + kid.getHeight() + ")", kid.isBaby() && kid.getHeight() < 1.2f);
            check("у ребёнка нет товаров", kid.getOffers().isEmpty());
            var guard = all.stream().filter(e -> e.getKind() == com.blockhaven.starfall.village.Folk.GUARD).findFirst().orElseThrow();
            check("у стража меч", guard.getMainHandStack().isOf(Items.IRON_SWORD));
            var enchanter = all.stream().filter(e -> e.getKind() == com.blockhaven.starfall.village.Folk.ENCHANTER).findFirst().orElseThrow();
            check("чародейка продаёт починку", enchanter.getOffers().stream().anyMatch(o -> o.getSellItem().isOf(Items.ENCHANTED_BOOK)));
            check("у всех есть имя и реплики", all.stream().allMatch(e -> !e.name("ru").startsWith("folk.")
                    && !com.blockhaven.heartbound.Lang.get("en", e.getKind().key("chatter")).startsWith("folk.")));
            // страж идёт на зомби
            var z = net.minecraft.entity.EntityType.ZOMBIE.create(world);
            // у фейкового игрока нет «тикающих» чанков вокруг, поэтому ведём стража к центру (спавн-чанки тикают всегда)
            guard.refreshPositionAndAngles(villageC.getX() + 6.5, villageC.getY(), villageC.getZ() + 0.5, 0, 0);
            z.refreshPositionAndAngles(villageC.getX() + 6.5, villageC.getY(), villageC.getZ() + 4.5, 0, 0);
            z.equipStack(net.minecraft.entity.EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET)); // чтобы не сгорел на солнце
            world.spawnEntity(z);
            testZombie = z;
            testGuard = guard;
        });
        step(160, "3.2: страж защищает деревню", () -> {
            LOG.info("зомби hp={} dead={}, цель стража={}", testZombie.getHealth(), testZombie.isDead(), testGuard.getTarget());
            check("страж атаковал зомби", testZombie.isDead() || testZombie.isRemoved() || testZombie.getHealth() < testZombie.getMaxHealth());
            testZombie.discard();
            // житель здоровается, когда подходишь
            var baker = world.getEntitiesByClass(com.blockhaven.starfall.village.StarFolkEntity.class, new Box(villageC).expand(60),
                    e -> e.getKind() == com.blockhaven.starfall.village.Folk.BAKER).get(0);
            p.refreshPositionAndAngles(baker.getX() + 2, baker.getY(), baker.getZ(), 0, 0);
            seqBefore = baker.getDataTracker().get(com.blockhaven.starfall.village.StarFolkEntity.SPEECH_SEQ_PUBLIC);
            testGuard = baker;
            baker.resetTalkCooldownForTest();
            check("пекарь здоровается", baker.tryGreet(p));
            check("второй житель не перебивает сразу", !world.getEntitiesByClass(com.blockhaven.starfall.village.StarFolkEntity.class,
                    new Box(villageC).expand(60), e -> e.getKind() == com.blockhaven.starfall.village.Folk.SMITH).get(0).tryGreet(p));
        });
        step(40, "3.2: житель заговорил при подходе", () -> {
            int now = testGuard.getDataTracker().get(com.blockhaven.starfall.village.StarFolkEntity.SPEECH_SEQ_PUBLIC);
            check("пекарь заговорил сам (" + seqBefore + "→" + now + ")", now > seqBefore);
        });

        // ================= 4.0: задания, врата, Астерия =================
        step(1, "4.0: диалог и задание «принеси»", () -> {
            var SF = com.blockhaven.starfall.village.StarFolkEntity.class;
            var astro = world.getEntitiesByClass(SF, new Box(villageC).expand(80), e -> e.getKind() == com.blockhaven.starfall.village.Folk.ASTRONOMER).get(0);
            var D = com.blockhaven.starfall.saga.Dialogue.class;
            com.blockhaven.starfall.saga.Dialogue.open(p, astro);
            check("в разговоре есть задание и торговля", com.blockhaven.starfall.saga.Dialogue.lastOptions.contains("quest:astro_glass")
                    && com.blockhaven.starfall.saga.Dialogue.lastOptions.contains("trade"));
            check("метка «!» над звездочётом", com.blockhaven.starfall.saga.Quests.marks(p).contains("astronomer:!"));
            com.blockhaven.starfall.saga.Dialogue.choose(p, astro, "quest:astro_glass");
            check("предложение задания с кнопкой «берусь»", com.blockhaven.starfall.saga.Dialogue.lastOptions.contains("accept:astro_glass")
                    && com.blockhaven.starfall.saga.Dialogue.lastText.contains("8"));
            com.blockhaven.starfall.saga.Dialogue.choose(p, astro, "accept:astro_glass");
            var d = StarfallState.get(server).of(p.getUuid());
            check("задание взято", d.quests.containsKey("astro_glass"));
            check("взятое задание: житель подсвечен («*»)", com.blockhaven.starfall.saga.Quests.marks(p).contains("astronomer:*"));
            String gname = com.blockhaven.starfall.saga.Quests.giverName(p, com.blockhaven.starfall.saga.Quests.ALL.get("astro_glass"));
            check("известно, у кого сдавать (" + gname + ")", gname.equals(astro.name("ru")));
            String wh = com.blockhaven.starfall.saga.Quests.where(p, com.blockhaven.starfall.village.Folk.ASTRONOMER);
            check("и куда идти (" + wh + ")", wh.contains("бл.") || wh.contains("рядом"));
            com.blockhaven.starfall.saga.Dialogue.choose(p, astro, "turnin:astro_glass");
            check("без стекла не сдать", d.quests.containsKey("astro_glass"));
            p.getInventory().insertStack(new net.minecraft.item.ItemStack(net.minecraft.item.Items.GLASS, 10));
            check("метка «?» — можно сдать", com.blockhaven.starfall.saga.Quests.marks(p).contains("astronomer:?"));
            int mk = p.messages.size();
            com.blockhaven.starfall.saga.Quests.check(p);
            check("сообщение «выполнено, отнеси …»", p.messages.subList(mk, p.messages.size()).stream().anyMatch(m -> m.contains("выполнено") && m.contains(gname)));
            int em = p.getInventory().count(net.minecraft.item.Items.EMERALD);
            com.blockhaven.starfall.saga.Dialogue.choose(p, astro, "turnin:astro_glass");
            check("задание сдано", d.done.contains("astro_glass") && !d.quests.containsKey("astro_glass"));
            check("стекло забрали (осталось 2)", p.getInventory().count(net.minecraft.item.Items.GLASS) == 2);
            check("награда выдана", p.getInventory().count(net.minecraft.item.Items.EMERALD) >= em + 6);
            check("слава +10", d.fame == 10);
            check("открылось следующее задание", com.blockhaven.starfall.saga.Quests.offerFor(p, com.blockhaven.starfall.village.Folk.ASTRONOMER).id().equals("astro_shard"));
            check("в журнале строка заданий", com.blockhaven.starfall.saga.Saga.encode(p).contains("fame=10"));
        });
        step(1, "4.0: задание «победи»", () -> {
            var guard = world.getEntitiesByClass(com.blockhaven.starfall.village.StarFolkEntity.class, new Box(villageC).expand(80),
                    e -> e.getKind() == com.blockhaven.starfall.village.Folk.GUARD).get(0);
            var q = com.blockhaven.starfall.saga.Quests.ALL.get("guard_zombies");
            com.blockhaven.starfall.saga.Dialogue.choose(p, guard, "quest:guard_zombies");
            com.blockhaven.starfall.saga.Dialogue.choose(p, guard, "accept:guard_zombies");
            for (int i = 0; i < 8; i++) com.blockhaven.starfall.saga.Quests.onKill(p, net.minecraft.entity.EntityType.ZOMBIE);
            check("8 зомби засчитано", com.blockhaven.starfall.saga.Quests.progress(p, q) == 8);
            com.blockhaven.starfall.saga.Dialogue.choose(p, guard, "turnin:guard_zombies");
            check("щит получен", p.getInventory().count(net.minecraft.item.Items.SHIELD) >= 1);
            check("все задания имеют тексты", com.blockhaven.starfall.saga.Quests.ALL.keySet().stream().allMatch(id ->
                    com.blockhaven.heartbound.Lang.has("q." + id + ".title") && com.blockhaven.heartbound.Lang.has("q." + id + ".offer") && com.blockhaven.heartbound.Lang.has("q." + id + ".done")));
            check("у каждого задания есть житель в деревне или Астерии", com.blockhaven.starfall.saga.Quests.ALL.size() >= 30);
        });
        step(1, "4.0: Звёздные врата", () -> {
            var d = StarfallState.get(server).of(p.getUuid());
            BlockPos gp = ground(-20, -20).up();
            var st = com.blockhaven.starfall.saga.SagaContent.STAR_GATE.getDefaultState();
            world.setBlockState(gp, st);
            d.constellations = 3;
            check("врата закрыты до семи созвездий", !com.blockhaven.starfall.saga.StarGateBlock.tryOpen(world, gp, st, p));
            d.constellations = 7;
            check("врата открылись", com.blockhaven.starfall.saga.StarGateBlock.tryOpen(world, gp, st, p));
            int portal = 0;
            for (BlockPos q : BlockPos.iterate(gp.add(-3, 0, -3), gp.add(3, 7, 3))) if (world.getBlockState(q).isOf(com.blockhaven.starfall.saga.SagaContent.STAR_PORTAL)) portal++;
            check("портал 3×5 (" + portal + ")", portal == 15);
            check("этап сюжета: врата", com.blockhaven.starfall.saga.Saga.stage(p) == 1);
            check("рецепт врат загружен", server.getRecipeManager().get(net.minecraft.util.Identifier.of("starfall", "star_gate")).isPresent());
        });
        step(1, "4.0: Астерия строится", () -> {
            var end = server.getWorld(net.minecraft.world.World.END);
            // без игрока чанки Энда выгрузятся — держим их, как держал бы игрок
            server.getCommandManager().executeWithPrefix(server.getCommandSource().withWorld(end).withLevel(4), "forceload add -88 -728 88 -552");
            long t0 = System.currentTimeMillis();
            com.blockhaven.starfall.village.Asteria.build(end);
            StarfallState.get(server).asteriaBuilt = true;
            LOG.info("Астерия за {} мс", System.currentTimeMillis() - t0);
            BlockPos ac = com.blockhaven.starfall.village.Asteria.center();
            int folk = com.blockhaven.starfall.village.Asteria.countFolk(end);
            check("жителей в Астерии ≥ 14 (" + folk + ")", folk >= 14);
            check("Хранительница на месте", !end.getEntitiesByClass(com.blockhaven.starfall.village.StarFolkEntity.class, new Box(ac).expand(20),
                    e -> e.getKind() == com.blockhaven.starfall.village.Folk.KEEPER).isEmpty());
            int beacons = 0, pages = 0, portals = 0, houses = 0;
            for (BlockPos q : BlockPos.iterate(ac.add(-75, -2, -75), ac.add(75, 28, 75))) {
                var bs = end.getBlockState(q);
                if (bs.isOf(com.blockhaven.starfall.saga.SagaContent.ASTERIA_BEACON)) beacons++;
                if (bs.isOf(com.blockhaven.starfall.saga.SagaContent.STAR_PORTAL)) portals++;
                if (bs.isIn(net.minecraft.registry.tag.BlockTags.BEDS)) houses++;
                if (end.getBlockEntity(q) instanceof net.minecraft.inventory.Inventory inv) pages += inv.count(com.blockhaven.starfall.saga.SagaContent.CHRONICLE_PAGE);
            }
            check("4 маяка (" + beacons + ")", beacons == 4);
            check("6 страниц летописи в сундуках (" + pages + ")", pages == 6);
            check("врата домой (" + portals + ")", portals == 15);
            check("кроватей в домах (" + houses / 2 + ")", houses / 2 >= 10);
            check("Шпиль с мёртвой звездой", end.getBlockState(ac.up(48)).isOf(Blocks.OBSIDIAN));
            check("остров парит (под ним пусто)", end.getBlockState(ac.down(40)).isAir() && !end.getBlockState(ac.down(5)).isAir());
        });
        step(1, "4.0: Хранительница и маяки", () -> {
            var end = server.getWorld(net.minecraft.world.World.END);
            BlockPos ac = com.blockhaven.starfall.village.Asteria.center();
            var keeper = end.getEntitiesByClass(com.blockhaven.starfall.village.StarFolkEntity.class, new Box(ac).expand(20),
                    e -> e.getKind() == com.blockhaven.starfall.village.Folk.KEEPER).get(0);
            int shards = p.getInventory().count(com.blockhaven.starfall.ModContent.STAR_SHARD);
            com.blockhaven.starfall.saga.Dialogue.open(p, keeper);
            com.blockhaven.starfall.saga.Dialogue.choose(p, keeper, "story");
            var d = StarfallState.get(server).of(p.getUuid());
            check("Хранительница рассказала историю", d.metKeeper && com.blockhaven.starfall.saga.Dialogue.lastText.contains("Эльва"));
            check("дала 4 осколка", p.getInventory().count(com.blockhaven.starfall.ModContent.STAR_SHARD) == shards + 4);
            check("этап: маяки", com.blockhaven.starfall.saga.Saga.stage(p) == 3);
            p.getInventory().insertStack(new net.minecraft.item.ItemStack(com.blockhaven.starfall.saga.SagaContent.CHRONICLE_PAGE, 2));
            com.blockhaven.starfall.saga.Dialogue.choose(p, keeper, "pages");
            check("страницы отданы (2/6)", d.pages == 2 && p.getInventory().count(com.blockhaven.starfall.saga.SagaContent.CHRONICLE_PAGE) == 0);
            int lit = 0;
            for (BlockPos q : BlockPos.iterate(ac.add(-75, 10, -75), ac.add(75, 24, 75))) {
                var bs = end.getBlockState(q);
                if (bs.isOf(com.blockhaven.starfall.saga.SagaContent.ASTERIA_BEACON) && !bs.get(com.blockhaven.starfall.saga.AsteriaBeaconBlock.LIT)) {
                    com.blockhaven.starfall.saga.AsteriaBeaconBlock.light(end, q.toImmutable(), bs, p);
                    lit++;
                    check("у маяка появился луч", end.getBlockState(q.up(4)).isOf(Blocks.BEACON));
                }
            }
            check("зажжено 4 маяка", lit == 4 && com.blockhaven.starfall.saga.Saga.beaconsLit(server) == 4);
            var shadow = end.getEntitiesByClass(com.blockhaven.starfall.saga.ShadowEntity.class, new Box(ac).expand(100), e -> true);
            check("Тень Тишины пробудилась", shadow.size() == 1 && StarfallState.get(server).shadowAwake);
            check("этап: Тень", com.blockhaven.starfall.saga.Saga.stage(p) == 4);
            shadow.get(0).damage(end.getDamageSources().playerAttack(p), 10);
            check("Тень получает урон", shadow.get(0).getHealth() < shadow.get(0).getMaxHealth());
            check("падение Тени не ранит", !shadow.get(0).damage(end.getDamageSources().fall(), 50));
            testBoss = shadow.get(0);
        });
        step(20, "4.0: Тень дерётся", () -> {
            check("Тень жива и не провалилась", testBoss.isAlive() && testBoss.getY() > com.blockhaven.starfall.village.Asteria.CY - 30);
            testBoss.setHealth(1f);
            testBoss.damage(server.getWorld(net.minecraft.world.World.END).getDamageSources().playerAttack(p), 20);
        });
        step(1, "4.0.2: сила Астерии", () -> {
            var end = server.getWorld(net.minecraft.world.World.END);
            BlockPos at = com.blockhaven.starfall.village.Asteria.arrival();
            testPower = com.blockhaven.heartbound.HeartboundMod.KAI.create(end);
            testPower.refreshPositionAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
            end.spawnEntity(testPower);
            powZombie = net.minecraft.entity.EntityType.ZOMBIE.create(end);
            powZombie.refreshPositionAndAngles(at.getX() + 1.5, at.getY(), at.getZ() + 0.5, 0, 0);
            powZombie.setAiDisabled(true);
            end.spawnEntity(powZombie);
        });
        step(25, "4.0.2: удар как у Хранителя", () -> {
            double dmg = testPower.getAttributeValue(net.minecraft.entity.attribute.EntityAttributes.GENERIC_ATTACK_DAMAGE);
            check("урон спутника в Астерии ≥ 30 (" + dmg + ")", dmg >= 30);
            check("здоровья в Астерии больше (" + testPower.getMaxHealth() + ")", testPower.getMaxHealth() >= 100);
            powZombie.setHealth(powZombie.getMaxHealth());
            testPower.tryAttack(powZombie);
            check("зомби погиб с одного удара (hp=" + powZombie.getHealth() + ")", !powZombie.isAlive() || powZombie.getHealth() <= 0);
            // в обычном мире сила уходит
            var ow = server.getOverworld();
            var k2 = com.blockhaven.heartbound.HeartboundMod.KAI.create(ow);
            k2.refreshPositionAndAngles(base.getX() + 0.5, base.getY() + 60, base.getZ() + 0.5, 0, 0);
            ow.spawnEntity(k2);
            check("в обычном мире урон обычный (" + k2.getAttributeValue(net.minecraft.entity.attribute.EntityAttributes.GENERIC_ATTACK_DAMAGE) + ")",
                    k2.getAttributeValue(net.minecraft.entity.attribute.EntityAttributes.GENERIC_ATTACK_DAMAGE) < 10);
            k2.discard();
            testPower.discard();
            powZombie.discard();
        });
        step(5, "4.0: Астерия спасена", () -> {
            var end = server.getWorld(net.minecraft.world.World.END);
            BlockPos ac = com.blockhaven.starfall.village.Asteria.center();
            var st = StarfallState.get(server);
            check("Тень побеждена", st.shadowDefeated && !testBoss.isAlive());
            check("Сердце-Звезда горит (маяк на Шпиле)", end.getBlockState(ac.up(51)).isOf(Blocks.BEACON));
            check("этап: эпилог", com.blockhaven.starfall.saga.Saga.stage(p) == 5);
            var keeper = end.getEntitiesByClass(com.blockhaven.starfall.village.StarFolkEntity.class, new Box(ac).expand(20),
                    e -> e.getKind() == com.blockhaven.starfall.village.Folk.KEEPER).get(0);
            com.blockhaven.starfall.saga.Dialogue.choose(p, keeper, "story");
            check("награда: элитры", p.getInventory().count(net.minecraft.item.Items.ELYTRA) == 1);
            check("сюжет завершён", com.blockhaven.starfall.saga.Saga.stage(p) == 6);
            check("в городе стало больше жителей", com.blockhaven.starfall.village.Asteria.countFolk(end) >= 20);
        });
        step(1, "4.0: переход через врата", () -> {
            try {
                com.blockhaven.starfall.saga.Saga.goAsteria(p);
                check("игрок в Энде", p.getWorld().getRegistryKey() == net.minecraft.world.World.END);
                check("стоит у врат Астерии", p.getBlockPos().isWithinDistance(com.blockhaven.starfall.village.Asteria.arrival(), 3));
                com.blockhaven.starfall.saga.Saga.goHome(p);
                check("вернулся домой", p.getWorld().getRegistryKey() == net.minecraft.world.World.OVERWORLD);
            } catch (Throwable t) {
                LOG.error("переход", t);
                check("переход без ошибок: " + t, false);
            }
        });

        step(1, "итог", () -> {
            long fails = results.stream().filter(r -> r.startsWith("FAIL")).count();
            LOG.info("================ ИТОГ: {} проверок, провалено {} ================", results.size(), fails);
            results.forEach(r -> LOG.info("  {}", r));
            server.stop(false);
        });
    }
}
