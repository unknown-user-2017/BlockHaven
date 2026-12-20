package com.blockhaven.testharness;

import com.blockhaven.heartbound.CompanionEntity;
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
    private BlockPos starPos;

    private void step(int delay, String name, Runnable r) { steps.add(new Step(delay, name, r)); }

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
        ServerLifecycleEvents.SERVER_STARTED.register(s -> {
            server = s;
            world = s.getOverworld();
            buildPlan();
        });
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            if (steps.isEmpty() || server == null) return;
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
        step(5, "heartbound: help + summon", () -> {
            cmd("companion help");
            check("help показан", p.saw("Heartbound: Звёздные спутники"));
            cmd("companion summon lira");
        });
        step(10, "heartbound: спутник появился", () -> {
            var c = companion(Persona.LIRA);
            check("Лира появилась", c.isPresent());
            c.ifPresent(l -> {
                check("Лира приручена и принадлежит игроку", l.isTamed() && p.getUuid().equals(l.getOwnerUuid()));
                check("Лира узнаёт хозяина (getOwner)", l.getOwner() == p);
            });
            check("приветствие Лиры", p.saw("Я… Лира"));
        });
        step(1, "heartbound: разговор через Ollama (mock)", () -> CompanionTalk.onChat(p, "@Лира привет, как дела?"));
        step(60, "heartbound: ответ Ollama", () -> {
            String r = p.last("Мок-ответ");
            check("ответ от Ollama пришёл в чат", r != null);
            check("<think> и markdown вырезаны", r != null && !r.contains("<think>") && !r.contains("**"));
            check("модель переключилась на установленную", com.blockhaven.heartbound.HeartboundConfig.get().model.equals("testmodel:latest"));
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
        });
        step(1, "heartbound: команды", () -> {
            cmd("companion info");
            check("info", p.saw("Привязанность:"));
            cmd("companion gifts");
            check("gifts", p.saw("Обожает"));
            cmd("companion stay");
            check("stay → сидит", companion(Persona.LIRA).map(CompanionEntity::isSitting).orElse(false));
            cmd("companion follow");
            check("follow → не сидит", !companion(Persona.LIRA).map(CompanionEntity::isSitting).orElse(true));
            cmd("companion list");
            cmd("companion story");
            check("story", p.saw("Воспоминания: Лира"));
        });
        step(1, "heartbound: привязанность 100 → воспоминания и кольцо", () -> {
            cmd("companion affection 100");
            CompanionEntity l = companion(Persona.LIRA).orElseThrow();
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
            check("ollama status видит модели", p.saw("Ollama работает. Модели: testmodel:latest"));
            cmd("companion summon kai");
            check("Кай появился", companion(Persona.KAI).isPresent());
            cmd("companion summon lira");
            check("повторный summon подзывает, а не дублирует", CompanionTalk.allOwned(p).stream().filter(c -> c.getPersona() == Persona.LIRA).count() == 1);
        });
        step(1, "heartbound: лечение хозяина", () -> {
            p.setHealth(4f);
        });
        step(40, "heartbound: проверка лечения", () -> check("спутник вылечил хозяина (hp=" + p.getHealth() + ")", p.getHealth() > 4f));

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
            BlockPos h = ground(-12, 0);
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
            for (String r : List.of("star_shard", "star_altar", "wishing_star")) {
                check("рецепт " + r + " загружен", server.getRecipeManager().get(Identifier.of("starfall", r)).isPresent());
            }
            cmd("starfall");
            check("starfall help", p.saw("Звёздный журнал"));
            cmd("starfall recipes");
            cmd("starfall book");
            boolean book = false;
            for (int i = 0; i < p.getInventory().size(); i++) if (p.getInventory().getStack(i).isOf(Items.WRITTEN_BOOK)) book = true;
            check("дневник выдан", book);
            world.setTimeOfDay(14000);
            cmd("starfall meteor");
            check("звезда запущена", p.saw("Смотри на небо"));
        });
        step(70, "starfall: звезда упала", () -> {
            String m = p.last("Звезда упала");
            check("сообщение о падении", m != null);
            if (m != null) {
                Matcher mm = Pattern.compile("\\((-?\\d+) (-?\\d+) (-?\\d+)\\)").matcher(m);
                if (mm.find()) starPos = new BlockPos(Integer.parseInt(mm.group(1)), Integer.parseInt(mm.group(2)), Integer.parseInt(mm.group(3)));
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

        step(1, "итог", () -> {
            long fails = results.stream().filter(r -> r.startsWith("FAIL")).count();
            LOG.info("================ ИТОГ: {} проверок, провалено {} ================", results.size(), fails);
            results.forEach(r -> LOG.info("  {}", r));
            server.stop(false);
        });
    }
}
