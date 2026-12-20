package com.blockhaven.survivalbuddy;

import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.world.LightType;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Мягкие напоминания над хотбаром: голод, здоровье, темнота, полный инвентарь, ломающийся инструмент, закат. */
public final class Warnings {
    private static final Map<String, Long> COOLDOWNS = new HashMap<>();
    private static final Map<UUID, Long> DUSK_DAY = new HashMap<>();

    private Warnings() {}

    private static boolean ready(UUID id, String key, long now, long cooldown) {
        String k = id + key;
        Long last = COOLDOWNS.get(k);
        if (last != null && now - last < cooldown) return false;
        COOLDOWNS.put(k, now);
        return true;
    }

    public static void tick(MinecraftServer server) {
        long now = server.getTicks();
        if (now % 20 != 0 || !BuddyConfig.get().warnings) return;
        BuddyState state = BuddyState.get(server);
        for (ServerPlayerEntity p : players(server)) {
            if (p.isCreative() || p.isSpectator() || !p.isAlive()) continue;
            if (!state.of(p.getUuid()).warnings) continue;
            UUID id = p.getUuid();
            World w = p.getWorld();

            // Закат — один раз за игровой день
            if (w.getRegistryKey() == World.OVERWORLD) {
                long t = w.getTimeOfDay() % 24000L;
                long day = w.getTimeOfDay() / 24000L;
                if (t >= 11600 && t < 12400 && DUSK_DAY.getOrDefault(id, -1L) != day) {
                    DUSK_DAY.put(id, day);
                    p.sendMessage(Text.literal("☀ Солнце садится. Скоро ночь — найди укрытие или поставь кровать.").formatted(Formatting.GOLD), false);
                }
            }

            if (p.getHealth() <= 6 && ready(id, "hp", now, 600)) {
                p.sendMessage(Text.literal("❤ Мало здоровья! Отойди в безопасное место и поешь.").formatted(Formatting.RED), true);
            } else if (p.getHungerManager().getFoodLevel() <= 6 && ready(id, "food", now, 1200)) {
                p.sendMessage(Text.literal("♨ Ты проголодался — пора перекусить.").formatted(Formatting.YELLOW), true);
            } else if (isDark(p) && ready(id, "dark", now, 1800)) {
                p.sendMessage(Text.literal("☼ Здесь совсем темно — тут могут появиться монстры. Поставь факел!").formatted(Formatting.GRAY), true);
            } else if (p.getInventory().getEmptySlot() == -1 && ready(id, "inv", now, 2400)) {
                p.sendMessage(Text.literal("▣ Инвентарь заполнен — новые предметы не подберутся.").formatted(Formatting.AQUA), true);
            } else {
                ItemStack tool = p.getMainHandStack();
                if (tool.isDamageable() && tool.getMaxDamage() - tool.getDamage() <= 10 && ready(id, "tool", now, 1200)) {
                    p.sendMessage(Text.literal("⚠ " + tool.getName().getString() + " скоро сломается (" + (tool.getMaxDamage() - tool.getDamage()) + " прочности)").formatted(Formatting.GOLD), true);
                }
            }
        }
    }

    private static java.util.List<ServerPlayerEntity> players(MinecraftServer server) {
        java.util.List<ServerPlayerEntity> list = new java.util.ArrayList<>();
        for (var w : server.getWorlds()) list.addAll(w.getPlayers());
        return list;
    }

    private static boolean isDark(ServerPlayerEntity p) {
        var pos = p.getBlockPos();
        World w = p.getWorld();
        return w.getLightLevel(LightType.BLOCK, pos) == 0 && w.getLightLevel(LightType.SKY, pos) == 0 && w.getDimension().hasSkyLight();
    }

    public static void forget(UUID id) {
        COOLDOWNS.keySet().removeIf(k -> k.startsWith(id.toString()));
        DUSK_DAY.remove(id);
    }
}
