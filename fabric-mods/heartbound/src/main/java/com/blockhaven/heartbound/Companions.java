package com.blockhaven.heartbound;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/** Появление спутников, выбор спутника при первом входе, действия из окна. */
public final class Companions {
    private Companions() {}

    /** Через сколько тиков после входа показать окно выбора. */
    private static final Map<UUID, Integer> PENDING_CHOICE = new HashMap<>();

    /** Позвать (или подозвать) спутника. */
    public static CompanionEntity summon(ServerPlayerEntity player, Persona p) {
        ServerWorld world = player.getServerWorld();
        Vec3d look = Vec3d.fromPolar(0, player.getYaw()).multiply(2.2);
        double x = player.getX() + look.x, z = player.getZ() + look.z;
        if (p == Persona.KAI) { x += look.z * 0.6; z -= look.x * 0.6; }
        BlockPos at = BlockPos.ofFloored(x, player.getY(), z);
        if (!world.getBlockState(at).getCollisionShape(world, at).isEmpty()) { x = player.getX(); z = player.getZ(); }

        for (CompanionEntity c : CompanionTalk.allOwned(player)) {
            if (c.getPersona() != p) continue;
            if (c.getWorld() == world) {
                c.setSitting(false);
                c.setInSittingPose(false);
                c.requestTeleport(x, player.getY(), z);
                c.burst(ParticleTypes.END_ROD, 20);
                c.sayKey(player, "summoned");
                c.playAnim(Anim.WAVE);
                return c;
            }
            c.discard(); // спутник был в другом измерении — переносим его (привязанность сохраняем)
            CompanionEntity moved = spawn(player, p, x, z, c.getAffection(), c.getMemoriesUnlocked());
            if (moved != null) moved.sayKey(player, "dimension");
            return moved;
        }
        CompanionEntity fresh = spawn(player, p, x, z, 0, 0);
        if (fresh != null) {
            fresh.sayKeyImportant(player, "intro");
            fresh.playAnim(Anim.WAVE);
        }
        return fresh;
    }

    private static CompanionEntity spawn(ServerPlayerEntity player, Persona p, double x, double z, int affection, int memories) {
        ServerWorld world = player.getServerWorld();
        CompanionEntity c = HeartboundMod.typeOf(p).create(world);
        if (c == null) return null;
        c.refreshPositionAndAngles(x, player.getY(), z, player.getYaw() + 180f, 0f);
        c.setHeadYaw(player.getYaw() + 180f);
        c.setBodyYaw(player.getYaw() + 180f);
        c.setOwner(player);
        c.setTamed(true, true);
        c.equipDefaultGear();
        c.restore(affection, memories);
        world.spawnEntity(c);
        // Падающая звезда!
        world.spawnParticles(ParticleTypes.END_ROD, x, player.getY() + 1, z, 60, 0.3, 1.2, 0.3, 0.08);
        world.spawnParticles(ParticleTypes.FIREWORK, x, player.getY() + 4, z, 30, 0.2, 2.0, 0.2, 0.05);
        world.playSound(null, c.getBlockPos(), SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.NEUTRAL, 1.5f, 1.0f);
        HeartboundState.get(player.getServer()).setChosen(player.getUuid(), true);
        return c;
    }

    /** Игрок выбрал спутника в окне (или в настройках заранее). */
    public static void choose(ServerPlayerEntity player, String who, String gender) {
        HeartboundState state = HeartboundState.get(player.getServer());
        if (gender != null && !gender.isEmpty()) state.setGender(player.getUuid(), gender.charAt(0));
        if ("later".equals(who)) {
            player.sendMessage(Text.literal(Lang.tr(player, "choose.later")).formatted(Formatting.GRAY), false);
            return;
        }
        boolean any = false;
        if ("lira".equals(who) || "both".equals(who)) any |= summon(player, Persona.LIRA) != null;
        if ("kai".equals(who) || "both".equals(who)) any |= summon(player, Persona.KAI) != null;
        if (any) {
            state.setChosen(player.getUuid(), true);
            player.sendMessage(Text.literal(Lang.tr(player, "hint.after.summon")).formatted(Formatting.DARK_GRAY), false);
        }
    }

    /** При входе: через 3 секунды предложить выбрать спутника (если ещё не выбран). */
    public static void onJoin(ServerPlayerEntity player) {
        OllamaClient.warmup();
        HeartboundState state = HeartboundState.get(player.getServer());
        if (!state.hasChosen(player.getUuid()) && !CompanionTalk.allOwned(player).isEmpty()) {
            state.setChosen(player.getUuid(), true); // мир из версии 1.0
        }
        if (!state.hasChosen(player.getUuid())) PENDING_CHOICE.put(player.getUuid(), 60);
    }

    public static void tick(MinecraftServer server) {
        Iterator<Map.Entry<UUID, Integer>> it = PENDING_CHOICE.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            int left = e.getValue() - 1;
            if (left > 0) { e.setValue(left); continue; }
            it.remove();
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(e.getKey());
            if (p != null) offerChoice(p);
        }
    }

    public static void offerChoice(ServerPlayerEntity player) {
        if (HeartboundState.get(player.getServer()).hasChosen(player.getUuid())) return;
        player.sendMessage(Text.literal(Lang.tr(player, "join.fell")).formatted(Formatting.GOLD, Formatting.ITALIC), false);
        if (ServerPlayNetworking.canSend(player, Net.OpenChoicePayload.ID)) {
            ServerPlayNetworking.send(player, new Net.OpenChoicePayload(true));
        } else {
            // Игрок без мода на клиенте — подсказка в чат.
            player.sendMessage(Text.literal(Lang.tr(player, "join.nomod")).formatted(Formatting.GRAY), false);
        }
    }

    /** Действие из окна взаимодействий. */
    public static void action(ServerPlayerEntity player, int entityId, String action, String arg) {
        if (action.equals("summon")) {
            Persona p = Persona.byId(arg);
            if (p != null) summon(player, p);
            return;
        }
        if (action.equals("choose")) {
            Companions.offerChoiceForce(player);
            return;
        }
        Entity e = player.getServerWorld().getEntityById(entityId);
        if (!(e instanceof CompanionEntity c) || !c.isAlive() || c.squaredDistanceTo(player) > 64 * 64) {
            player.sendMessage(Text.literal(Lang.tr(player, "nocompanion")).formatted(Formatting.GRAY), true);
            return;
        }
        c.handleAction(player, action, arg);
    }

    private static void offerChoiceForce(ServerPlayerEntity player) {
        if (ServerPlayNetworking.canSend(player, Net.OpenChoicePayload.ID)) ServerPlayNetworking.send(player, new Net.OpenChoicePayload(false));
    }
}
