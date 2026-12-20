package com.blockhaven.heartbound;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.*;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class CompanionEntity extends TameableEntity {
    private static final TrackedData<Integer> AFFECTION =
            DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.INTEGER);

    private final Persona persona;
    private int memoriesUnlocked;      // сколько воспоминаний уже рассказано
    private long lastGiftTime = -10000; // время последнего подарка (в тиках мира)
    private long lastTalkBonusTime = -10000;
    private long lastKillBonusTime = -10000;
    private long lastDailyGiftDay = -1;
    private int healCooldown;
    private int ambientCooldown = 2400;
    private boolean ringGiven;
    private boolean waitingForReply;
    /** История разговора для Ollama (не сохраняется между перезапусками). */
    final List<OllamaClient.Message> history = new ArrayList<>();

    public CompanionEntity(EntityType<? extends TameableEntity> type, World world, Persona persona) {
        super(type, world);
        this.persona = persona;
        this.setPersistent();
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 40.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.32)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 5.0)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 32.0)
                .add(EntityAttributes.GENERIC_ARMOR, 6.0);
    }

    public Persona getPersona() { return persona; }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(AFFECTION, 0);
    }

    @Override
    protected void initGoals() {
        this.goalSelector.add(1, new SwimGoal(this));
        this.goalSelector.add(2, new SitGoal(this));
        this.goalSelector.add(3, new MeleeAttackGoal(this, 1.25, true));
        this.goalSelector.add(5, new FollowOwnerGoal(this, 1.15, 6.0f, 2.5f));
        this.goalSelector.add(7, new WanderAroundFarGoal(this, 0.8));
        this.goalSelector.add(8, new LookAtEntityGoal(this, PlayerEntity.class, 8.0f));
        this.goalSelector.add(9, new LookAroundGoal(this));
        this.targetSelector.add(1, new TrackOwnerAttackerGoal(this));
        this.targetSelector.add(2, new AttackWithOwnerGoal(this));
        this.targetSelector.add(3, new ActiveTargetGoal<>(this, HostileEntity.class, 10, true, false,
                e -> !(e instanceof CreeperEntity) && this.isTamed() && !this.isSitting()));
    }

    // ---------------- Привязанность ----------------

    public int getAffection() { return this.dataTracker.get(AFFECTION); }

    public void setAffection(int value) {
        this.dataTracker.set(AFFECTION, Math.max(0, Math.min(100, value)));
        if (!this.getWorld().isClient) checkMemories();
    }

    public void addAffection(int delta) { setAffection(getAffection() + delta); }

    public static String levelName(int a) {
        if (a >= 100) return "Родственные души";
        if (a >= 70) return "Влюблённость";
        if (a >= 45) return "Близкие друзья";
        if (a >= 25) return "Друзья";
        if (a >= 10) return "Знакомые";
        return "Незнакомцы";
    }

    public static String heartsBar(int a) {
        int full = a / 10;
        return "§d" + "❤".repeat(full) + "§8" + "❤".repeat(10 - full);
    }

    public int getMemoriesUnlocked() { return memoriesUnlocked; }

    /** Восстановить отношения (при переносе спутника между измерениями). */
    public void restore(int affection, int memories) {
        this.memoriesUnlocked = memories;
        this.ringGiven = memories >= 5;
        this.dataTracker.set(AFFECTION, Math.max(0, Math.min(100, affection)));
    }

    private void checkMemories() {
        int a = getAffection();
        while (memoriesUnlocked < Persona.MEMORY_THRESHOLDS.length && a >= Persona.MEMORY_THRESHOLDS[memoriesUnlocked]) {
            String memory = persona.memories[memoriesUnlocked];
            memoriesUnlocked++;
            if (getOwner() instanceof ServerPlayerEntity owner) {
                owner.sendMessage(Text.literal("✦ Воспоминание " + memoriesUnlocked + "/5 открыто ✦").formatted(Formatting.GOLD, Formatting.BOLD), false);
                say(owner, memory);
                owner.playSoundToPlayer(SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.NEUTRAL, 1.0f, 1.0f);
            }
            burst(ParticleTypes.END_ROD, 25);
            if (memoriesUnlocked == 5) giveRing();
        }
    }

    private void giveRing() {
        if (ringGiven || !(getOwner() instanceof ServerPlayerEntity owner)) return;
        ringGiven = true;
        ItemStack ring = new ItemStack(Items.GOLD_NUGGET);
        ring.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Звёздное кольцо " + (persona == Persona.LIRA ? "Лиры" : "Кая"))
                .formatted(persona.color, Formatting.BOLD).styled(s -> s.withItalic(false)));
        ring.set(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        ring.set(DataComponentTypes.LORE, new LoreComponent(List.of(
                Text.literal("«Охранять самый яркий свет».").formatted(Formatting.GRAY),
                Text.literal("Подарено с любовью из Астерии ♥").formatted(Formatting.LIGHT_PURPLE))));
        if (!owner.giveItemStack(ring)) owner.dropItem(ring, false);
        owner.sendMessage(Text.literal("♥ " + persona.displayName + " дарит тебе Звёздное кольцо! Вы — родственные души. ♥")
                .formatted(Formatting.LIGHT_PURPLE, Formatting.BOLD), false);
        owner.playSoundToPlayer(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 1.0f, 1.0f);
        burst(ParticleTypes.HEART, 40);
    }

    // ---------------- Речь ----------------

    public MutableText prefix() {
        return Text.literal("[").formatted(Formatting.DARK_GRAY)
                .append(Text.literal("♥ " + persona.displayName).formatted(persona.color))
                .append(Text.literal("] ").formatted(Formatting.DARK_GRAY));
    }

    public void say(PlayerEntity to, String line) {
        to.sendMessage(prefix().append(Text.literal(line).formatted(Formatting.WHITE)), false);
    }

    public void sayRandom(PlayerEntity to, String[] lines) {
        say(to, lines[this.random.nextInt(lines.length)]);
    }

    public boolean isWaitingForReply() { return waitingForReply; }
    public void setWaitingForReply(boolean v) { waitingForReply = v; }

    /** Небольшой бонус к привязанности за разговор (не чаще раза в 90 секунд). */
    public void onTalked() {
        long now = getWorld().getTime();
        if (now - lastTalkBonusTime > 1800) {
            lastTalkBonusTime = now;
            addAffection(1);
        }
    }

    public void burst(ParticleEffect particle, int count) {
        if (getWorld() instanceof ServerWorld sw) {
            sw.spawnParticles(particle, getX(), getBodyY(0.7), getZ(), count, 0.4, 0.5, 0.4, 0.05);
        }
    }

    // ---------------- Взаимодействие ----------------

    @Override
    public ActionResult interactMob(PlayerEntity player, Hand hand) {
        if (hand != Hand.MAIN_HAND) return ActionResult.PASS;
        if (getWorld().isClient) return ActionResult.SUCCESS;
        if (!isTamed() || !isOwner(player)) {
            say(player, persona == Persona.LIRA ? "Ой, ты не мой человек… Но привет!" : "Я служу другому.");
            return ActionResult.SUCCESS;
        }
        ItemStack stack = player.getStackInHand(hand);

        if (player.isSneaking() && stack.isEmpty()) {
            boolean sit = !isSitting();
            setSitting(sit);
            setInSittingPose(sit);
            this.getNavigation().stop();
            this.setTarget(null);
            say(player, sit ? (persona == Persona.LIRA ? "Хорошо, подожду тебя здесь! Не задерживайся ✦" : "Жду здесь.")
                    : (persona == Persona.LIRA ? "Ура, идём!" : "Иду за тобой."));
            return ActionResult.SUCCESS;
        }

        Persona.GiftReaction reaction = persona.react(stack);
        if (reaction != Persona.GiftReaction.NOT_A_GIFT) {
            long now = getWorld().getTime();
            if (now - lastGiftTime < 400) {
                say(player, persona == Persona.LIRA ? "Подожди, я ещё любуюсь прошлым подарком!" : "Не торопись. Одного хватит.");
                return ActionResult.SUCCESS;
            }
            lastGiftTime = now;
            if (!player.isCreative()) stack.decrement(1);
            switch (reaction) {
                case LOVED -> { addAffection(8); sayRandom(player, persona.lovedGift()); burst(ParticleTypes.HEART, 12); heal(10); }
                case LIKED -> { addAffection(4); sayRandom(player, persona.likedGift()); burst(ParticleTypes.HEART, 5); heal(6); }
                case NEUTRAL -> { addAffection(1); sayRandom(player, persona.neutralGift()); heal(4); }
                case DISLIKED -> { addAffection(-3); sayRandom(player, persona.dislikedGift()); burst(ParticleTypes.ANGRY_VILLAGER, 4); }
                default -> {}
            }
            getWorld().playSound(null, getBlockPos(), SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.NEUTRAL, 0.8f, 1.2f);
            return ActionResult.SUCCESS;
        }

        if (stack.isEmpty()) {
            sayRandom(player, persona.greetings());
            player.sendMessage(Text.literal("  Привязанность: " + heartsBar(getAffection()) + " §7" + getAffection() + "/100 — " + levelName(getAffection())), false);
            player.sendMessage(Text.literal("  Напиши в чат «@" + persona.displayName + " текст» или просто обратись по имени.").formatted(Formatting.DARK_GRAY), false);
            burst(ParticleTypes.HEART, 2);
            return ActionResult.SUCCESS;
        }
        return super.interactMob(player, hand);
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient) return super.damage(source, amount);
        LivingEntity owner = getOwner();
        if (owner != null && source.getAttacker() == owner) {
            if (owner instanceof PlayerEntity p) say(p, persona == Persona.LIRA ? "Ай! Эй, это же я!" : "Осторожней. Я на твоей стороне.");
            return false;
        }
        boolean unblockable = source.isOf(DamageTypes.GENERIC_KILL) || source.isOf(DamageTypes.OUT_OF_WORLD);
        if (!unblockable && amount >= getHealth() - 0.5f) {
            // Звёздные дети не умирают — они рассыпаются светом и возвращаются к тебе.
            burst(ParticleTypes.END_ROD, 40);
            setHealth(getMaxHealth());
            setTarget(null);
            if (owner != null && owner.getWorld() == getWorld()) {
                requestTeleport(owner.getX(), owner.getY(), owner.getZ());
                if (owner instanceof PlayerEntity p) say(p, persona == Persona.LIRA
                        ? "Я… чуть не погасла. Но вернулась к тебе. Не бойся ✦"
                        : "Меня почти развеяло. Пустяки. Я снова рядом.");
            }
            return false;
        }
        return super.damage(source, amount);
    }

    @Override
    public boolean canAttackWithOwner(LivingEntity target, LivingEntity owner) {
        if (target instanceof PlayerEntity || target instanceof TameableEntity || target instanceof CreeperEntity) return false;
        return super.canAttackWithOwner(target, owner);
    }

    @Override
    public boolean onKilledOther(ServerWorld world, LivingEntity other) {
        boolean result = super.onKilledOther(world, other);
        long now = getWorld().getTime();
        if (other instanceof HostileEntity && now - lastKillBonusTime > 1200 && getOwner() instanceof PlayerEntity p) {
            lastKillBonusTime = now;
            addAffection(1);
            if (random.nextInt(3) == 0) say(p, persona == Persona.LIRA ? "Мы отличная команда! ✦" : "Чисто.");
        }
        return result;
    }

    // ---------------- Каждый тик ----------------

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient || !(getOwner() instanceof ServerPlayerEntity owner) || owner.getWorld() != getWorld()) return;
        if (healCooldown > 0) healCooldown--;
        if (ambientCooldown > 0) ambientCooldown--;
        if (age % 20 != 0) return;

        double dist = squaredDistanceTo(owner);

        // Лечение хозяина при низком здоровье
        if (healCooldown == 0 && getAffection() >= 40 && owner.getHealth() <= 6.0f && dist < 16 * 16 && owner.isAlive()) {
            owner.heal(8.0f);
            healCooldown = 2400;
            sayRandom(owner, persona.healLines());
            if (owner.getWorld() instanceof ServerWorld sw) {
                sw.spawnParticles(ParticleTypes.HEART, owner.getX(), owner.getBodyY(0.6), owner.getZ(), 8, 0.4, 0.4, 0.4, 0.05);
            }
            getWorld().playSound(null, owner.getBlockPos(), SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.NEUTRAL, 1.0f, 1.3f);
        }

        // Утренний подарок
        long day = getWorld().getTimeOfDay() / 24000L;
        long timeOfDay = getWorld().getTimeOfDay() % 24000L;
        if (getAffection() >= 60 && day != lastDailyGiftDay && timeOfDay < 3000 && dist < 20 * 20) {
            lastDailyGiftDay = day;
            ItemStack gift = new ItemStack(persona.dailyGifts.get(random.nextInt(persona.dailyGifts.size())), 1 + random.nextInt(2));
            sayRandom(owner, persona.giftMorningLines());
            if (!owner.giveItemStack(gift)) owner.dropItem(gift, false);
            burst(ParticleTypes.HEART, 6);
        }

        // Реплики «сами по себе»
        if (HeartboundConfig.get().ambientChatter && ambientCooldown == 0 && dist < 16 * 16 && !waitingForReply) {
            ambientCooldown = 4800 + random.nextInt(4800);
            if (owner.getHealth() <= 8) sayRandom(owner, persona.lowHealthLines());
            else if (getWorld().isRaining() && getWorld().isSkyVisible(getBlockPos())) sayRandom(owner, persona.rainLines());
            else if (timeOfDay > 13000 && timeOfDay < 23000) sayRandom(owner, persona.nightLines());
            else sayRandom(owner, persona.talkFallback(getAffection()));
        }
    }

    // ---------------- Сохранение ----------------

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putInt("HbAffection", getAffection());
        nbt.putInt("HbMemories", memoriesUnlocked);
        nbt.putLong("HbDailyGiftDay", lastDailyGiftDay);
        nbt.putBoolean("HbRing", ringGiven);
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        memoriesUnlocked = nbt.getInt("HbMemories");
        lastDailyGiftDay = nbt.getLong("HbDailyGiftDay");
        ringGiven = nbt.getBoolean("HbRing");
        this.dataTracker.set(AFFECTION, nbt.getInt("HbAffection"));
    }

    // ---------------- Обязательное для TameableEntity ----------------

    @Override
    public boolean isBreedingItem(ItemStack stack) { return false; }

    @Nullable
    @Override
    public PassiveEntity createChild(ServerWorld world, PassiveEntity entity) { return null; }

    @Override
    public boolean canBreedWith(AnimalEntity other) { return false; }

    @Override
    public boolean canImmediatelyDespawn(double distanceSquared) { return false; }

    public void equipDefaultGear() {
        equipStack(EquipmentSlot.MAINHAND, new ItemStack(persona == Persona.LIRA ? Items.AMETHYST_SHARD : Items.IRON_SWORD));
        setEquipmentDropChance(EquipmentSlot.MAINHAND, 0.0f);
    }
}
