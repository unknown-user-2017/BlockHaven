package com.blockhaven.starfall.saga;

import com.blockhaven.heartbound.Lang;
import com.blockhaven.starfall.ModContent;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.RevengeGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.VexEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * Тень Тишины — то, что погасило Сердце-Звезду. Босс Астерии: телепортируется, насылает тьму,
 * призывает духов, бьёт волной тишины. На половине здоровья злится сильнее.
 */
public class ShadowEntity extends HostileEntity {
    private final ServerBossBar bar = new ServerBossBar(Text.literal("Тень Тишины").formatted(Formatting.DARK_PURPLE),
            BossBar.Color.PURPLE, BossBar.Style.NOTCHED_10);
    @Nullable public BlockPos home;
    private int skillCd = 100;
    private boolean enraged;

    public ShadowEntity(EntityType<? extends HostileEntity> type, World world) {
        super(type, world);
        experiencePoints = 200;
        bar.setDarkenSky(true);
        bar.setThickenFog(true);
    }

    public static DefaultAttributeContainer.Builder attributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 320)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 11)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.3)
                .add(EntityAttributes.GENERIC_ARMOR, 8)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.85)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 48)
                .add(EntityAttributes.GENERIC_SCALE, 1.0);
    }

    @Override
    protected void initGoals() {
        goalSelector.add(2, new MeleeAttackGoal(this, 1.15, true));
        goalSelector.add(6, new WanderAroundFarGoal(this, 0.8));
        goalSelector.add(7, new LookAtEntityGoal(this, PlayerEntity.class, 16f));
        goalSelector.add(8, new LookAroundGoal(this));
        targetSelector.add(1, new RevengeGoal(this));
        targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, false));
    }

    @Override
    public void onStartedTrackingBy(ServerPlayerEntity player) {
        super.onStartedTrackingBy(player);
        bar.setName(Text.literal(Lang.tr(player, "saga.shadow.name")).formatted(Formatting.DARK_PURPLE));
        bar.addPlayer(player);
    }

    @Override
    public void onStoppedTrackingBy(ServerPlayerEntity player) {
        super.onStoppedTrackingBy(player);
        bar.removePlayer(player);
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        bar.setPercent(getHealth() / getMaxHealth());
        ServerWorld w = (ServerWorld) getWorld();
        if (!enraged && getHealth() < getMaxHealth() / 2) {
            enraged = true;
            w.playSound(null, getBlockPos(), SoundEvents.ENTITY_WARDEN_ROAR, SoundCategory.HOSTILE, 3f, 0.7f);
            getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED).setBaseValue(0.38);
            for (ServerPlayerEntity p : w.getPlayers(pl -> pl.squaredDistanceTo(this) < 48 * 48)) {
                p.sendMessage(Text.literal(Lang.tr(p, "saga.shadow.enrage")).formatted(Formatting.DARK_PURPLE, Formatting.ITALIC), false);
            }
        }
        // не даём упасть в пустоту — Тень возвращается на площадь
        if (home != null && (getY() < home.getY() - 24 || squaredDistanceTo(Vec3d.ofCenter(home)) > 70 * 70)) {
            teleport(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, true);
            fallDistance = 0;
        }
        if (age % 4 == 0) w.spawnParticles(ParticleTypes.SQUID_INK, getX(), getY() + 1.6, getZ(), 2, 0.4, 0.8, 0.4, 0.01);
        if (--skillCd > 0) return;
        skillCd = (enraged ? 90 : 140) + random.nextInt(40);
        var target = getTarget();
        int r = random.nextInt(enraged ? 4 : 3);
        switch (r) {
            case 0 -> blink(w, target);
            case 1 -> summon(w, enraged ? 3 : 2);
            case 2 -> silenceWave(w);
            default -> { blink(w, target); silenceWave(w); }
        }
    }

    /** Исчезнуть и появиться за спиной у цели, окутав её тьмой. */
    private void blink(ServerWorld w, @Nullable net.minecraft.entity.LivingEntity target) {
        if (target == null) return;
        Vec3d back = target.getRotationVector().multiply(-2.5, 0, -2.5);
        double x = target.getX() + back.x, z = target.getZ() + back.z;
        w.spawnParticles(ParticleTypes.REVERSE_PORTAL, getX(), getY() + 1.5, getZ(), 60, 0.5, 1, 0.5, 0.1);
        if (teleport(x, target.getY(), z, true)) {
            w.playSound(null, getBlockPos(), SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.HOSTILE, 1.5f, 0.5f);
            target.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 120, 0), this);
        }
    }

    /** Призвать духов тишины (досадников). */
    private void summon(ServerWorld w, int n) {
        w.playSound(null, getBlockPos(), SoundEvents.ENTITY_EVOKER_PREPARE_SUMMON, SoundCategory.HOSTILE, 2f, 0.6f);
        for (int i = 0; i < n; i++) {
            VexEntity v = EntityType.VEX.create(w);
            if (v == null) continue;
            v.refreshPositionAndAngles(getX() + random.nextGaussian(), getY() + 2, getZ() + random.nextGaussian(), 0, 0);
            v.setOwner(this);
            v.setLifeTicks(20 * 25);
            v.setTarget(getTarget());
            w.spawnEntity(v);
        }
    }

    /** Волна тишины: урон, замедление и слабость всем рядом. */
    private void silenceWave(ServerWorld w) {
        w.playSound(null, getBlockPos(), SoundEvents.ENTITY_WARDEN_SONIC_BOOM, SoundCategory.HOSTILE, 2f, 0.8f);
        for (int a = 0; a < 24; a++) {
            double ang = a * Math.PI / 12;
            for (double d = 1; d <= 7; d += 1.5) {
                w.spawnParticles(ParticleTypes.SONIC_BOOM, getX() + Math.cos(ang) * d, getY() + 0.5, getZ() + Math.sin(ang) * d, 1, 0, 0, 0, 0);
            }
        }
        for (PlayerEntity p : w.getEntitiesByClass(PlayerEntity.class, new Box(getBlockPos()).expand(7), pl -> !pl.isSpectator() && !pl.isCreative())) {
            p.damage(getDamageSources().mobAttack(this), enraged ? 9 : 6);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 80, 1), this);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, 80, 0), this);
            Vec3d push = p.getPos().subtract(getPos()).normalize().multiply(1.2);
            p.addVelocity(push.x, 0.45, push.z);
            p.velocityModified = true;
        }
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (source.isOf(DamageTypes.FALL) || source.isOf(DamageTypes.IN_WALL) || source.isOf(DamageTypes.DROWN)) return false;
        if (source.getAttacker() instanceof VexEntity) return false;
        return super.damage(source, amount);
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (getWorld() instanceof ServerWorld w) {
            w.spawnParticles(ParticleTypes.END_ROD, getX(), getY() + 1.5, getZ(), 300, 1.5, 2, 1.5, 0.2);
            for (VexEntity v : w.getEntitiesByClass(VexEntity.class, getBoundingBox().expand(48), v -> v.getOwner() == this)) v.discard();
            Saga.onShadowDefeated(w);
        }
        bar.clearPlayers();
    }

    @Override
    protected void dropEquipment(ServerWorld world, DamageSource source, boolean causedByPlayer) {
        super.dropEquipment(world, source, causedByPlayer);
        dropStack(new ItemStack(ModContent.STAR_SHARD, 6));
        dropStack(new ItemStack(ModContent.WISHING_STAR, 2));
        dropStack(new ItemStack(Items.NETHER_STAR, 1));
    }

    @Override
    public boolean cannotDespawn() { return true; }

    /** Босс сюжета остаётся и в мирном режиме, иначе Астерию не спасти. */
    @Override
    protected boolean isDisallowedInPeaceful() { return false; }

    @Override
    public boolean isPushedByFluids() { return false; }

    @Override
    protected SoundEvent getAmbientSound() { return SoundEvents.ENTITY_WARDEN_AMBIENT; }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.ENTITY_WITHER_HURT; }

    @Override
    protected SoundEvent getDeathSound() { return SoundEvents.ENTITY_WITHER_DEATH; }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        if (home != null) nbt.putLong("Home", home.asLong());
        nbt.putBoolean("Enraged", enraged);
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        if (nbt.contains("Home")) home = BlockPos.fromLong(nbt.getLong("Home"));
        enraged = nbt.getBoolean("Enraged");
        if (hasCustomName()) bar.setName(getDisplayName());
    }

    @Override
    public void checkDespawn() { }
}
