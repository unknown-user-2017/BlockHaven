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
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class CompanionEntity extends TameableEntity {
    private static final TrackedData<Integer> AFFECTION = DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> MEMORIES = DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> ANIM = DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> ANIM_SEQ = DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<String> SPEECH = DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.STRING);
    private static final TrackedData<Integer> SPEECH_SEQ = DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<String> TASK = DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.STRING);
    private static final TrackedData<String> QUEST = DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.STRING);

    /** Минимальная привязанность для нежностей. */
    /** С какой привязанности доступно действие. */
    public static final Map<String, Integer> ACT_MIN = Map.ofEntries(
            Map.entry("wave", 0), Map.entry("handshake", 0), Map.entry("high_five", 0), Map.entry("laugh", 0),
            Map.entry("dance", 10), Map.entry("boop", 15), Map.entry("twirl", 20), Map.entry("hug", 25),
            Map.entry("tickle", 30), Map.entry("pat", 35), Map.entry("sit_together", 35), Map.entry("hold", 45),
            Map.entry("stargaze", 45), Map.entry("cheek_kiss", 50), Map.entry("hug_behind", 55),
            Map.entry("slow_dance", 60), Map.entry("slap", 60), Map.entry("kiss", 70),
            Map.entry("head_rest", 50), Map.entry("forehead_kiss", 55), Map.entry("waist_hug", 65));

    private final Persona persona;
    /** Мысли, истории, самостоятельность, задания. */
    final Life life = new Life(this);
    private int memoriesUnlocked;
    private long lastGiftTime = -10000;
    private long lastTalkBonusTime = -10000;
    private long lastKillBonusTime = -10000;
    private long lastTenderTime = -10000;
    private long lastFetchTime = -100000;
    private long lastFoodTime = -100000;
    private long lastHouseDay = -1;
    private long lastBuildTime = -100000;
    private long lastDailyGiftDay = -1;
    private int healCooldown;
    private int ambientCooldown = 2400;
    private int idleCooldown = 900;
    private int animTicks;
    private boolean ringGiven;
    private boolean waitingForReply;
    private CompanionTask task;
    /** Где стоять и куда смотреть во время парной анимации. */
    private Vec3d layoutPos;
    private float layoutYaw;
    /** История разговора для Ollama (не сохраняется между перезапусками). */
    final List<OllamaClient.Message> history = new ArrayList<>();

    // --- только на клиенте ---
    /** Время (age) начала текущей анимации и реплики. */
    public int clientAnimStart, clientSpeechStart = -10000;
    /** Прошлая анимация (для плавного перехода) и жесты в покое. */
    public Anim clientPrevAnim = Anim.NONE, clientCurAnim = Anim.NONE;
    public float clientPrevAnimStart, clientAnimSwitch = -1000;
    public String clientGesture;
    public float clientGestureStart, clientNextGesture = 100;
    /** Последние реплики (для вкладки «Разговор»). me = это сказал игрок. */
    public record ChatLine(boolean me, String text) {}
    public final List<ChatLine> clientLog = new ArrayList<>();
    /** Клиент: озвучка новой реплики (ставит HeartboundClient). thought — мысль вслух. */
    public static TriConsumer clientSpeechHook = (e, s, t) -> {};
    public interface TriConsumer { void accept(CompanionEntity e, String text, boolean thought); }

    public CompanionEntity(EntityType<? extends TameableEntity> type, World world, Persona persona) {
        super(type, world);
        this.persona = persona;
        this.setPersistent();
        // вода — не препятствие: идут за игроком вплавь, а не ищут обход
        this.setPathfindingPenalty(net.minecraft.entity.ai.pathing.PathNodeType.WATER, 0f);
        this.setPathfindingPenalty(net.minecraft.entity.ai.pathing.PathNodeType.WATER_BORDER, 0f);
    }

    /** Для отладки: какие цели ИИ сейчас работают. */
    public List<String> runningGoals() {
        return goalSelector.getGoals().stream().filter(g -> g.isRunning()).map(g -> g.getGoal().getClass().getSimpleName()).toList();
    }

    /** Клиент: насколько спутник сейчас «плывёт» (0…1) — для позы и гребков. */
    public float clientSwim, clientSwimPrev;
    private double swimLastX, swimLastZ;

    /** Плавают как игрок: быстро и у поверхности, а не медленно барахтаются, как обычные мобы. */
    @Override
    public void travel(Vec3d movementInput) {
        if (isLogicalSideForUpdatingMovement() && isTouchingWater() && !hasVehicle() && getAnim() == Anim.NONE) {
            float speed = getMovementSpeed() * 0.16f;
            if (getOwner() != null && squaredDistanceTo(getOwner()) > 12 * 12) speed *= 1.35f; // догоняет
            updateVelocity(speed, movementInput);
            move(net.minecraft.entity.MovementType.SELF, getVelocity());
            Vec3d v = getVelocity().multiply(0.88, 0.8, 0.88);
            // держимся у поверхности: всплываем, если с головой под водой
            if (isSubmergedInWater()) v = v.add(0, 0.025, 0);
            else if (getFluidHeight(net.minecraft.registry.tag.FluidTags.WATER) < 0.9) v = v.add(0, -0.01, 0);
            if (horizontalCollision && isSubmergedInWater() == false) v = new Vec3d(v.x, 0.3, v.z); // выбраться на берег
            setVelocity(v);
            updateLimbs(false);
            return;
        }
        super.travel(movementInput);
    }

    // ---------- сила Астерии: в Крае звёзды дома, и спутники бьют как Хранитель (Варден) ----------
    private static final net.minecraft.util.Identifier POWER = net.minecraft.util.Identifier.of("heartbound", "asteria_power");
    /** Урон Хранителя на обычной сложности — 30 (15 сердец). Базовый урон спутника 5, добавляем 25. */
    public static final double POWER_DAMAGE = 25.0, POWER_HEALTH = 60.0, POWER_ARMOR = 8.0;

    public boolean empowered() {
        return getWorld().getRegistryKey() == World.END;
    }

    private void asteriaPower() {
        boolean on = empowered();
        var dmg = getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE);
        if (dmg == null || dmg.hasModifier(POWER) == on) return;
        var hp = getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);
        var armor = getAttributeInstance(EntityAttributes.GENERIC_ARMOR);
        var kb = getAttributeInstance(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE);
        if (on) {
            var op = net.minecraft.entity.attribute.EntityAttributeModifier.Operation.ADD_VALUE;
            dmg.addPersistentModifier(new net.minecraft.entity.attribute.EntityAttributeModifier(POWER, POWER_DAMAGE, op));
            if (hp != null) hp.addPersistentModifier(new net.minecraft.entity.attribute.EntityAttributeModifier(POWER, POWER_HEALTH, op));
            if (armor != null) armor.addPersistentModifier(new net.minecraft.entity.attribute.EntityAttributeModifier(POWER, POWER_ARMOR, op));
            if (kb != null) kb.addPersistentModifier(new net.minecraft.entity.attribute.EntityAttributeModifier(POWER, 0.8, op));
            setHealth(getMaxHealth());
            burst(ParticleTypes.END_ROD, 30);
            getWorld().playSound(null, getBlockPos(), SoundEvents.BLOCK_BEACON_POWER_SELECT, SoundCategory.NEUTRAL, 1f, 1.2f);
            if (getOwner() instanceof ServerPlayerEntity o && squaredDistanceTo(o) < 64 * 64) sayKeyImportant(o, "sf.saga.power");
        } else {
            dmg.removeModifier(POWER);
            if (hp != null) hp.removeModifier(POWER);
            if (armor != null) armor.removeModifier(POWER);
            if (kb != null) kb.removeModifier(POWER);
            if (getHealth() > getMaxHealth()) setHealth(getMaxHealth());
        }
    }

    @Override
    public boolean tryAttack(net.minecraft.entity.Entity target) {
        boolean hit = super.tryAttack(target);
        if (hit && empowered() && getWorld() instanceof ServerWorld sw) {
            // удар звёздной силы: звук и волна, как у Хранителя, и сильный отброс
            sw.playSound(null, target.getBlockPos(), SoundEvents.ENTITY_WARDEN_ATTACK_IMPACT, SoundCategory.NEUTRAL, 1f, 1f);
            sw.spawnParticles(ParticleTypes.SONIC_BOOM, target.getX(), target.getBodyY(0.5), target.getZ(), 1, 0, 0, 0, 0);
            sw.spawnParticles(ParticleTypes.END_ROD, target.getX(), target.getBodyY(0.5), target.getZ(), 12, 0.4, 0.5, 0.4, 0.08);
            if (target instanceof LivingEntity le) {
                Vec3d push = target.getPos().subtract(getPos()).multiply(1, 0, 1);
                if (push.lengthSquared() > 1e-4) le.takeKnockback(1.2, -push.x, -push.z);
            }
        }
        return hit;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 40.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.32)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 5.0)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 32.0)
                .add(EntityAttributes.GENERIC_ARMOR, 6.0)
                .add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.0);
    }

    public Persona getPersona() { return persona; }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(AFFECTION, 0);
        builder.add(MEMORIES, 0);
        builder.add(ANIM, 0);
        builder.add(ANIM_SEQ, 0);
        builder.add(SPEECH, "");
        builder.add(SPEECH_SEQ, 0);
        builder.add(TASK, "");
        builder.add(QUEST, "");
    }

    @Override
    public void onTrackedDataSet(TrackedData<?> data) {
        super.onTrackedDataSet(data);
        if (getWorld() != null && getWorld().isClient) {
            if (ANIM_SEQ.equals(data)) {
                clientPrevAnim = clientCurAnim;
                clientPrevAnimStart = clientAnimStart;
                clientAnimSwitch = this.age;
                clientAnimStart = this.age;
                clientCurAnim = getAnim();
                clientGesture = null;
            }
            if (SPEECH_SEQ.equals(data)) {
                clientSpeechStart = this.age;
                String s = getSpeech();
                if (!s.isEmpty() && !"…".equals(s)) {
                    boolean thought = isThought(s);
                    String shown = speechText(s);
                    clientLog.add(new ChatLine(false, thought ? "(" + shown + ")" : shown));
                    while (clientLog.size() > 30) clientLog.remove(0);
                    if (this.age > 5) clientSpeechHook.accept(this, shown, thought);
                }
            }
        }
    }

    /** Цель, которая не работает, пока спутник занят (задание, держит за руку, анимация). */
    private boolean free() {
        return task == null && getAnim() != Anim.HOLD && getAnim() != Anim.CUDDLE && animTicks <= 0 && pendingAct == null;
    }

    @Override
    protected void initGoals() {
        this.goalSelector.add(1, new SwimGoal(this));
        this.goalSelector.add(2, new SitGoal(this));
        this.goalSelector.add(3, new MeleeAttackGoal(this, 1.25, true) {
            @Override public boolean canStart() { return task == null && super.canStart(); }
            @Override public boolean shouldContinue() { return task == null && super.shouldContinue(); }
        });
        this.goalSelector.add(5, new FollowOwnerGoal(this, 1.15, 5.0f, 2.2f) {
            @Override public boolean canStart() { return free() && super.canStart(); }
            @Override public boolean shouldContinue() { return free() && super.shouldContinue(); }
        });
        this.goalSelector.add(7, new WanderAroundFarGoal(this, 0.8) {
            @Override public boolean canStart() { return free() && super.canStart(); }
        });
        this.goalSelector.add(8, new LookAtEntityGoal(this, PlayerEntity.class, 10.0f, 0.25f) {
            @Override public boolean canStart() { return animTicks <= 0 && super.canStart(); }
        });
        this.goalSelector.add(9, new LookAroundGoal(this));
        this.targetSelector.add(1, new TrackOwnerAttackerGoal(this));
        this.targetSelector.add(2, new AttackWithOwnerGoal(this));
        this.targetSelector.add(3, new ActiveTargetGoal<>(this, HostileEntity.class, 10, true, false,
                e -> !(e instanceof CreeperEntity) && this.isTamed() && !this.isSitting() && task == null));
    }

    // ---------------- Имя ----------------

    @Override
    public Text getName() {
        if (hasCustomName()) return super.getName();
        return Text.translatable(getType().getTranslationKey()).formatted(persona.color);
    }

    @Override
    public boolean shouldRenderName() { return true; }

    // ---------------- Привязанность ----------------

    public int getAffection() { return this.dataTracker.get(AFFECTION); }

    public void setAffection(int value) {
        this.dataTracker.set(AFFECTION, Math.max(0, Math.min(100, value)));
        if (!this.getWorld().isClient) checkMemories();
    }

    public void addAffection(int delta) {
        setAffection(getAffection() + delta);
    }

    /** 0..5 — номер уровня отношений. */
    public static int level(int a) {
        if (a >= 100) return 5;
        if (a >= 70) return 4;
        if (a >= 45) return 3;
        if (a >= 25) return 2;
        if (a >= 10) return 1;
        return 0;
    }

    public static String levelName(String lang, int a) {
        return Lang.list(lang, "level").get(level(a));
    }

    public static String heartsBar(int a) {
        int full = a / 10;
        return "§d" + "❤".repeat(full) + "§8" + "❤".repeat(10 - full);
    }

    public int getMemoriesUnlocked() {
        return getWorld().isClient ? dataTracker.get(MEMORIES) : memoriesUnlocked;
    }

    /** Восстановить отношения (при переносе спутника между измерениями). */
    public void restore(int affection, int memories) {
        this.memoriesUnlocked = memories;
        this.ringGiven = memories >= 5;
        this.dataTracker.set(MEMORIES, memories);
        this.dataTracker.set(AFFECTION, Math.max(0, Math.min(100, affection)));
    }

    private void checkMemories() {
        int a = getAffection();
        while (memoriesUnlocked < Persona.MEMORY_THRESHOLDS.length && a >= Persona.MEMORY_THRESHOLDS[memoriesUnlocked]) {
            int index = memoriesUnlocked;
            memoriesUnlocked++;
            dataTracker.set(MEMORIES, memoriesUnlocked);
            if (getOwner() instanceof ServerPlayerEntity owner) {
                owner.sendMessage(Text.literal(Lang.tr(owner, "memory.unlocked", memoriesUnlocked)).formatted(Formatting.GOLD, Formatting.BOLD), false);
                speak(owner, Lang.gender(Lang.list(Lang.of(owner), persona.key("memories")).get(index), Lang.genderOf(owner)), true);
                owner.playSoundToPlayer(SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.NEUTRAL, 1.0f, 1.0f);
            }
            burst(ParticleTypes.END_ROD, 25);
            if (memoriesUnlocked == 5) giveRing();
        }
    }

    private void giveRing() {
        if (ringGiven || !(getOwner() instanceof ServerPlayerEntity owner)) return;
        ringGiven = true;
        String lang = Lang.of(owner);
        ItemStack ring = new ItemStack(Items.GOLD_NUGGET);
        ring.set(DataComponentTypes.CUSTOM_NAME, Text.literal(Lang.tr(owner, "ring.name", persona.name(lang)))
                .formatted(persona.color, Formatting.BOLD).styled(s -> s.withItalic(false)));
        ring.set(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        ring.set(DataComponentTypes.LORE, new LoreComponent(List.of(
                Text.literal(Lang.tr(owner, "ring.lore1")).formatted(Formatting.GRAY),
                Text.literal(Lang.tr(owner, "ring.lore2")).formatted(Formatting.LIGHT_PURPLE))));
        if (!owner.giveItemStack(ring)) owner.dropItem(ring, false);
        owner.sendMessage(Text.literal(Lang.tr(owner, "ring.given", persona.name(lang))).formatted(Formatting.LIGHT_PURPLE, Formatting.BOLD), false);
        owner.playSoundToPlayer(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 1.0f, 1.0f);
        burst(ParticleTypes.HEART, 40);
    }

    // ---------------- Речь ----------------

    public String getSpeech() { return dataTracker.get(SPEECH); }

    /** Мысли передаются с «~» в начале. */
    public static boolean isThought(String speech) { return speech.startsWith("~"); }

    public static String speechText(String speech) { return isThought(speech) ? speech.substring(1) : speech; }

    public int getSpeechSeq() { return dataTracker.get(SPEECH_SEQ); }

    public MutableText prefix(String lang) {
        return Text.literal("[").formatted(Formatting.DARK_GRAY)
                .append(Text.literal("♥ " + persona.name(lang)).formatted(persona.color))
                .append(Text.literal("] ").formatted(Formatting.DARK_GRAY));
    }

    /**
     * Сказать фразу: облачко над головой и (в зависимости от настройки) сообщение в чат.
     * important — разговор, воспоминания: в режиме «важные» идут и в чат.
     */
    public void speak(PlayerEntity to, String line, boolean important) {
        dataTracker.set(SPEECH, line.length() > 400 ? line.substring(0, 400) + "…" : line);
        dataTracker.set(SPEECH_SEQ, getSpeechSeq() + 1);
        String mode = HeartboundConfig.get().chatLines;
        boolean chat = "all".equals(mode) || ("important".equals(mode) && important);
        if (chat && to != null) {
            String lang = to instanceof ServerPlayerEntity sp ? Lang.of(sp) : "en";
            to.sendMessage(prefix(lang).append(Text.literal(line).formatted(Formatting.WHITE)), false);
        }
    }

    /** Мысль вслух: облачко-мысль (курсивом), тихий голос; в чат — только в режиме «все». */
    public void think(PlayerEntity to, String line) {
        dataTracker.set(SPEECH, "~" + (line.length() > 400 ? line.substring(0, 400) + "…" : line));
        dataTracker.set(SPEECH_SEQ, getSpeechSeq() + 1);
        if (to != null && "all".equals(HeartboundConfig.get().chatLines)) {
            String lang = to instanceof ServerPlayerEntity sp ? Lang.of(sp) : "en";
            to.sendMessage(prefix(lang).append(Text.literal("(" + line + ")").formatted(Formatting.GRAY, Formatting.ITALIC)), false);
        }
    }

    public void thinkKey(ServerPlayerEntity to, String key, Object... args) {
        think(to, Lang.line(to, this.random, persona.key(key), args));
    }

    /** Показать «…» над головой (думает). */
    public void thinking(boolean on) {
        dataTracker.set(SPEECH, on ? "…" : "");
        dataTracker.set(SPEECH_SEQ, getSpeechSeq() + 1);
    }

    /** Случайная реплика по ключу (lira.greet / kai.greet…). */
    public void sayKey(ServerPlayerEntity to, String key, Object... args) {
        speak(to, Lang.line(to, this.random, persona.key(key), args), false);
    }

    public void sayKeyImportant(ServerPlayerEntity to, String key, Object... args) {
        speak(to, Lang.line(to, this.random, persona.key(key), args), true);
    }

    public boolean isWaitingForReply() { return waitingForReply; }

    public void setWaitingForReply(boolean v) {
        waitingForReply = v;
        thinking(v);
        if (v) playAnim(Anim.THINK);
        else if (getAnim() == Anim.THINK) playAnim(Anim.NONE);
    }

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

    // ---------------- Анимации ----------------

    public Anim getAnim() { return Anim.byId(dataTracker.get(ANIM)); }

    public void playAnim(Anim a) {
        dataTracker.set(ANIM, a.ordinal());
        dataTracker.set(ANIM_SEQ, dataTracker.get(ANIM_SEQ) + 1);
        animTicks = a.duration;
        if (a != Anim.NONE && a != Anim.THINK) getNavigation().stop();
    }

    /** Задание для окна: "id|state|count|item" или "". */
    public String getQuestInfo() { return dataTracker.get(QUEST); }

    void setQuestInfo(String s) { dataTracker.set(QUEST, s); }

    /** Рассказать историю (кнопка / чат). */
    public void tellStory(ServerPlayerEntity player) { life.tellLore(player, false); }

    public int loreIndex() { return life.loreIndex; }

    /** Чем занят: "" — ничем, иначе вид задания. */
    public String getTaskKind() { return dataTracker.get(TASK); }

    public boolean isBusy() { return task != null; }

    /** Встать перед игроком лицом к нему на заданном расстоянии. */
    private void faceOwner(PlayerEntity owner, double distance) {
        Vec3d look = Vec3d.fromPolar(0, owner.getYaw());
        Vec3d pos = owner.getPos().add(look.multiply(distance));
        float yaw = owner.getYaw() + 180f;
        refreshPositionAndAngles(pos.x, owner.getY(), pos.z, yaw, 0f);
        setBodyYaw(yaw);
        setHeadYaw(yaw);
        getNavigation().stop();
    }

    /** Телепортироваться рядом с игроком (чуть позади). */
    public void teleportNear(PlayerEntity owner) {
        Vec3d back = Vec3d.fromPolar(0, owner.getYaw()).multiply(-1.5);
        BlockPos p = BlockPos.ofFloored(owner.getPos().add(back));
        if (!getWorld().getBlockState(p).getCollisionShape(getWorld(), p).isEmpty()) p = owner.getBlockPos();
        refreshPositionAndAngles(p.getX() + 0.5, owner.getY(), p.getZ() + 0.5, owner.getYaw(), 0f);
        getNavigation().stop();
    }

    // ---------------- Действия из окна взаимодействий ----------------

    /** Обработать действие от игрока (окно на клавишу R). */
    public void handleAction(ServerPlayerEntity player, String action, String arg) {
        if (!isOwner(player)) {
            speak(player, Lang.line(player, random, persona.key("notowner")), true);
            return;
        }
        if (task != null && task.isAway() && !action.equals("stop")) return; // ушла за вещами
        switch (action) {
            case "stop_anim" -> {
                if (getAnim() != Anim.NONE && getAnim() != Anim.THINK) playAnim(Anim.NONE);
            }
            case "gift" -> gift(player, player.getMainHandStack());
            case "sit" -> setWaiting(player, true);
            case "follow" -> setWaiting(player, false);
            case "task" -> startTask(player, arg);
            case "stop" -> { stopTask(player, true); life.hush(); }
            case "fetch" -> fetch(player, arg);
            case "find" -> Locator.find(player, this, arg);
            case "guide" -> guide(player);
            case "build" -> startTask(player, arg);
            case "quest" -> Quests.action(player, this, arg);
            case "lore" -> tellStory(player);
            case "talk" -> {
                if (!arg.isBlank()) CompanionTalk.talk(player, this, arg.trim());
            }
            default -> {
                if (ACT_MIN.containsKey(action)) tender(player, action);
            }
        }
    }

    /** Встать для парной анимации: лицом, спиной, рядом или сзади игрока. */
    private void placeFor(PlayerEntity owner, Anim a) {
        float py = owner.getYaw();
        Vec3d look = Vec3d.fromPolar(0, py);
        Vec3d pos;
        float yaw;
        switch (a.layout) {
            case FACE -> { pos = owner.getPos().add(look.multiply(a.distance)); yaw = py + 180f; }
            case BEHIND -> { pos = owner.getPos().add(look.multiply(a.distance)); yaw = py; }
            case BESIDE -> { pos = owner.getPos().add(Vec3d.fromPolar(0, py + 90f).multiply(a.distance)); yaw = py; }
            case BACK -> { pos = owner.getPos().add(look.multiply(-a.distance)); yaw = py; }
            default -> { return; }
        }
        BlockPos bp = BlockPos.ofFloored(pos.x, owner.getY() + 0.5, pos.z);
        if (!getWorld().getBlockState(bp).getCollisionShape(getWorld(), bp).isEmpty()
                || !getWorld().getBlockState(bp.up()).getCollisionShape(getWorld(), bp.up()).isEmpty()) {
            // упёрлись в стену — встаём с другой стороны игрока
            pos = owner.getPos().multiply(2).subtract(pos.x, owner.getY(), pos.z);
            pos = new Vec3d(pos.x, owner.getY(), pos.z);
            yaw += 180f;
            if (a.layout == Anim.Layout.FACE) yaw = (float) Math.toDegrees(Math.atan2(-(owner.getX() - pos.x), owner.getZ() - pos.z));
        }
        layoutPos = new Vec3d(pos.x, owner.getY(), pos.z);
        layoutYaw = yaw;
        refreshPositionAndAngles(layoutPos.x, layoutPos.y, layoutPos.z, yaw, 0f);
        setBodyYaw(yaw);
        setHeadYaw(yaw);
        setVelocity(Vec3d.ZERO);
        getNavigation().stop();
    }

    private void holdLayout(PlayerEntity owner) {
        Anim a = getAnim();
        if (layoutPos == null || a.layout == Anim.Layout.NONE || animTicks <= 0) return;
        if (owner.squaredDistanceTo(layoutPos) > 3.5 * 3.5) { // игрок ушёл — сцена прервана
            playAnim(Anim.NONE);
            return;
        }
        float yaw = layoutYaw;
        if (a.layout == Anim.Layout.FACE) {
            yaw = (float) Math.toDegrees(Math.atan2(-(owner.getX() - layoutPos.x), owner.getZ() - layoutPos.z));
        }
        refreshPositionAndAngles(layoutPos.x, layoutPos.y, layoutPos.z, yaw, 0f);
        setBodyYaw(yaw);
        setHeadYaw(yaw);
        setVelocity(Vec3d.ZERO);
        getNavigation().stop();
    }

    private void tender(ServerPlayerEntity player, String action) {
        tender(player, action, false);
    }

    /** own — спутник сам решил (режиссёр), реплики «init.*». */
    private void tender(ServerPlayerEntity player, String action, boolean own) {
        int need = ACT_MIN.getOrDefault(action, 0);
        if (!own && getAffection() < need) {
            playAnim(Anim.SHY);
            sayKey(player, "act.shy");
            return;
        }
        if (task != null) stopTask(player, false);
        if (isSitting()) { setSitting(false); setInSittingPose(false); }
        if (action.equals("hold") && getAnim() == Anim.HOLD) {
            playAnim(Anim.NONE);
            sayKey(player, "act.holdend");
            return;
        }
        Anim a = Anim.byName(action);
        if (a == null) return;
        if (squaredDistanceTo(player) > 10 * 10) teleportNear(player);
        layoutPos = null;
        if (a.layout != Anim.Layout.NONE) placeFor(player, a);
        else if (a.distance > 0) faceOwner(player, a.distance);
        else if (a == Anim.HOLD) holdStep(player);
        else getLookControl().lookAt(player, 60f, 60f);
        playAnim(a);
        sayKey(player, (own ? "init." : "act.") + action);
        if (own && a == Anim.HOLD) autoHoldTicks = 500 + random.nextInt(300);
        if (action.equals("stargaze")) Quests.onEvent(player, this, "stargaze");
        long now = getWorld().getTime();
        if (now - lastTenderTime > 1200 && !action.equals("wave")) {
            lastTenderTime = now;
            addAffection(switch (action) {
                case "kiss", "slow_dance", "waist_hug" -> 3;
                case "handshake", "high_five", "boop", "laugh", "slap", "slap_player" -> 1;
                default -> 2;
            });
        }
        ParticleEffect p = switch (action) {
            case "kiss", "hug", "hold", "cheek_kiss", "hug_behind", "slow_dance", "sit_together",
                 "head_rest", "forehead_kiss", "waist_hug", "slap_player" -> ParticleTypes.HEART;
            case "dance", "twirl" -> ParticleTypes.NOTE;
            case "stargaze" -> ParticleTypes.END_ROD;
            case "slap" -> ParticleTypes.ANGRY_VILLAGER;
            default -> ParticleTypes.HAPPY_VILLAGER;
        };
        burst(p, action.equals("kiss") ? 10 : 5);
        var sound = switch (action) {
            case "dance", "twirl", "slow_dance" -> SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value();
            case "slap", "slap_player", "high_five" -> SoundEvents.ENTITY_PLAYER_ATTACK_WEAK;
            case "tickle", "laugh" -> SoundEvents.ENTITY_ALLAY_AMBIENT_WITHOUT_ITEM;
            default -> SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME;
        };
        getWorld().playSound(null, getBlockPos(), sound, SoundCategory.NEUTRAL, 0.8f, 1.2f + random.nextFloat() * 0.3f);
    }

    /** Держаться за руку: идти справа от игрока. */
    private void holdStep(PlayerEntity owner) {
        float yaw = owner.getYaw();
        Vec3d right = Vec3d.fromPolar(0, yaw + 90f).multiply(0.75);
        Vec3d target = owner.getPos().add(right);
        double dy = owner.getY() - getY();
        if (target.squaredDistanceTo(getPos()) > 9 || Math.abs(dy) > 1.5) {
            refreshPositionAndAngles(target.x, owner.getY(), target.z, yaw, 0f);
        } else {
            Vec3d move = target.subtract(getPos());
            setPosition(getX() + move.x * 0.6, owner.getY() > getY() + 0.5 ? owner.getY() : getY(), getZ() + move.z * 0.6);
            setYaw(yaw);
        }
        setBodyYaw(yaw);
        setHeadYaw(yaw + net.minecraft.util.math.MathHelper.clamp(net.minecraft.util.math.MathHelper.wrapDegrees(owner.getHeadYaw() - yaw), -60f, 60f));
        getNavigation().stop();
    }

    public void setWaiting(ServerPlayerEntity player, boolean sit) {
        if (task != null) stopTask(player, false);
        if (getAnim() == Anim.HOLD) playAnim(Anim.NONE);
        setSitting(sit);
        setInSittingPose(sit);
        getNavigation().stop();
        setTarget(null);
        sayKey(player, sit ? "sit" : "follow");
    }

    private void startTask(ServerPlayerEntity player, String kind) {
        if (task != null) task.cancel();
        task = null;
        if (isSitting()) { setSitting(false); setInSittingPose(false); }
        if (getAnim() == Anim.HOLD) playAnim(Anim.NONE);
        CompanionTask t;
        switch (kind) {
            case "tunnel" -> t = new Tasks.Dig(this, player, false);
            case "stairs" -> t = new Tasks.Dig(this, player, true);
            case "chop" -> {
                Tasks.Chop chop = new Tasks.Chop(this, player);
                if (!chop.hasTrees()) { sayKey(player, "task.notrees"); return; }
                t = chop;
            }
            case "torches" -> {
                Tasks.Torches torches = new Tasks.Torches(this, player);
                if (!torches.hasSpots()) { sayKey(player, "task.nodark"); return; }
                t = torches;
            }
            default -> {
                if (!Builds.KINDS.contains(kind)) return;
                int need = Builds.min(kind);
                if (getAffection() < need) { playAnim(Anim.SHY); sayKey(player, "task.houselow", need); return; }
                long now = getWorld().getTime();
                if (now - lastBuildTime < 2400 && !player.isCreative()) { sayKey(player, "task.housecd"); return; }
                lastBuildTime = now;
                t = Builds.create(kind, this, player);
            }
        }
        task = t;
        dataTracker.set(TASK, Builds.KINDS.contains(kind) ? "house" : kind);
        if (squaredDistanceTo(player) > 12 * 12) teleportNear(player);
        t.start();
        playAnim(Anim.CHEER);
        animTicks = 0; // не задерживаем работу
        sayKey(player, Builds.KINDS.contains(kind) && !kind.equals("house") ? "build." + kind : "task." + kind);
    }

    public void stopTask(ServerPlayerEntity player, boolean say) {
        if (task == null) {
            if (say) sayKey(player, "task.stop");
            return;
        }
        task.cancel();
        task = null;
        dataTracker.set(TASK, "");
        if (say) sayKey(player, "task.stop");
    }

    /** Проводить до ближайшей деревни. */
    public void guide(ServerPlayerEntity player) {
        BlockPos v = Locator.village(player.getServerWorld(), player.getBlockPos());
        if (v == null) { playAnim(Anim.SHY); sayKeyImportant(player, "find.novillage"); return; }
        double dx = v.getX() - player.getX(), dz = v.getZ() - player.getZ();
        if (dx * dx + dz * dz < 30 * 30) { sayKey(player, "guide.here"); return; }
        if (task != null) stopTask(player, false);
        if (isSitting()) { setSitting(false); setInSittingPose(false); }
        if (getAnim() == Anim.HOLD) playAnim(Anim.NONE);
        String lang = Lang.of(player);
        Locator.mark(player, Lang.get(lang, "find.name.village"), v, "village");
        task = new Locator.Guide(this, player, v);
        dataTracker.set(TASK, "guide");
        if (squaredDistanceTo(player) > 12 * 12) teleportNear(player);
        task.start();
        sayKeyImportant(player, "guide.start", Locator.where(lang, player.getBlockPos(), v, false));
    }

    /** Самостоятельно начать дело (из Autonomy). */
    public void startOwnTask(CompanionTask t, String kind) {
        if (task != null) return;
        task = t;
        dataTracker.set(TASK, kind);
        t.start();
    }

    private void fetch(ServerPlayerEntity player, String category) {
        if (!Tasks.FETCH.contains(category)) return;
        int need = Tasks.fetchMin(category);
        if (getAffection() < need) { playAnim(Anim.SHY); sayKey(player, "fetch.low", need); return; }
        long now = getWorld().getTime();
        long left = 2400 - (now - lastFetchTime);
        if (left > 0) { sayKey(player, "fetch.cooldown", (left + 19) / 20); return; }
        if (task != null) stopTask(player, false);
        if (isSitting()) { setSitting(false); setInSittingPose(false); }
        lastFetchTime = now;
        task = new Tasks.Fetch(this, player, category);
        dataTracker.set(TASK, "fetch");
        task.start();
        sayKey(player, "fetch.go");
    }

    // ---------------- Подарки и ПКМ ----------------

    private void gift(ServerPlayerEntity player, ItemStack stack) {
        Persona.GiftReaction reaction = persona.react(stack);
        if (reaction == Persona.GiftReaction.NOT_A_GIFT) {
            sayKey(player, "greet");
            return;
        }
        long now = getWorld().getTime();
        if (now - lastGiftTime < 400) {
            sayKey(player, "giftcooldown");
            return;
        }
        lastGiftTime = now;
        if (!player.isCreative()) stack.decrement(1);
        getLookControl().lookAt(player, 60f, 60f);
        switch (reaction) {
            case LOVED -> { addAffection(8); sayKey(player, "loved"); burst(ParticleTypes.HEART, 12); heal(10); playAnim(Anim.CHEER); jump(); }
            case LIKED -> { addAffection(4); sayKey(player, "liked"); burst(ParticleTypes.HEART, 5); heal(6); playAnim(Anim.CHEER); }
            case NEUTRAL -> { addAffection(1); sayKey(player, "neutral"); heal(4); }
            case DISLIKED -> { addAffection(-3); sayKey(player, "disliked"); burst(ParticleTypes.ANGRY_VILLAGER, 4); playAnim(Anim.SHY); }
            default -> { }
        }
        getWorld().playSound(null, getBlockPos(), SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.NEUTRAL, 0.8f, 1.2f);
    }

    @Override
    public ActionResult interactMob(PlayerEntity player, Hand hand) {
        if (hand != Hand.MAIN_HAND) return ActionResult.PASS;
        if (getWorld().isClient) return ActionResult.SUCCESS;
        if (!(player instanceof ServerPlayerEntity sp)) return ActionResult.PASS;
        if (!isTamed() || !isOwner(player)) {
            speak(player, Lang.line(sp, random, persona.key("notowner")), true);
            return ActionResult.SUCCESS;
        }
        ItemStack stack = player.getStackInHand(hand);
        if (player.isSneaking() && stack.isEmpty()) {
            setWaiting(sp, !isSitting());
            return ActionResult.SUCCESS;
        }
        if (persona.react(stack) != Persona.GiftReaction.NOT_A_GIFT) {
            gift(sp, stack);
            return ActionResult.SUCCESS;
        }
        if (stack.isEmpty()) {
            getLookControl().lookAt(player, 60f, 60f);
            playAnim(Anim.WAVE);
            sayKey(sp, "greet");
            player.sendMessage(Text.literal(Lang.tr(sp, "hint.rmb")).formatted(Formatting.DARK_GRAY), true);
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
            if (owner instanceof ServerPlayerEntity p) { sayKey(p, "ownerhit"); playAnim(Anim.SHY); }
            return false;
        }
        if (task != null && task.isAway()) return false;
        boolean unblockable = source.isOf(DamageTypes.GENERIC_KILL) || source.isOf(DamageTypes.OUT_OF_WORLD);
        if (!unblockable && (source.isOf(DamageTypes.IN_WALL) || source.isOf(DamageTypes.FALL) && task != null)) return false;
        if (!unblockable && amount >= getHealth() - 0.5f) {
            // Звёздные дети не умирают — они рассыпаются светом и возвращаются к тебе.
            burst(ParticleTypes.END_ROD, 40);
            setHealth(getMaxHealth());
            setTarget(null);
            if (owner != null && owner.getWorld() == getWorld()) {
                requestTeleport(owner.getX(), owner.getY(), owner.getZ());
                if (owner instanceof ServerPlayerEntity p) sayKey(p, "revived");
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
        if (other instanceof HostileEntity && now - lastKillBonusTime > 1200 && getOwner() instanceof ServerPlayerEntity p) {
            lastKillBonusTime = now;
            addAffection(1);
            if (random.nextInt(3) == 0) { sayKey(p, "teamwork"); playAnim(Anim.CHEER); }
        }
        return result;
    }

    // ---------------- Каждый тик ----------------

    @Override
    public void tick() {
        if (getWorld().isClient) {
            clientSwimPrev = clientSwim;
            double dx = getX() - swimLastX, dz = getZ() - swimLastZ;
            swimLastX = getX(); swimLastZ = getZ();
            boolean swim = isTouchingWater() && !isOnGround() && dx * dx + dz * dz > 0.0025 && getAnim() == Anim.NONE && !hasVehicle();
            clientSwim = net.minecraft.util.math.MathHelper.clamp(clientSwim + (swim ? 0.15f : -0.15f), 0f, 1f);
        }
        if (isSubmergedInWater() && getAir() < getMaxAir()) setAir(getMaxAir()); // звёздные дети не тонут
        super.tick();
        if (getWorld().isClient) return;
        if (animTicks > 0 && --animTicks == 0 && getAnim() != Anim.HOLD && getAnim() != Anim.THINK) playAnim(Anim.NONE);
        if (getAnim() == Anim.DANCE) {
            setYaw(getYaw() + 12f);
            setBodyYaw(getYaw());
            if (age % 20 == 0 && isOnGround()) jump();
        }
        if (getAnim() == Anim.CHEER && animTicks == Anim.CHEER.duration - 1 && isOnGround()) jump();

        if (age % 20 == 0) asteriaPower();
        if (!(getOwner() instanceof ServerPlayerEntity owner)) return;
        if (cuddleCd > 0) cuddleCd--;
        if (sleepTick(owner)) return;
        if (task == null && boatTick(owner)) return;
        if (task != null) {
            if (task.tick()) {
                task = null;
                dataTracker.set(TASK, "");
            }
            return;
        }
        if (owner.getWorld() != getWorld()) return;
        if (getAnim() == Anim.HOLD) {
            if (owner.isSneaking() || owner.squaredDistanceTo(this) > 16 * 16 || owner.isSleeping() || owner.hasVehicle()) {
                playAnim(Anim.NONE);
                sayKey(owner, "act.holdend");
            } else {
                holdStep(owner);
            }
        }
        if (getAnim().partner && getAnim() != Anim.HOLD && animTicks > 0 && getAnim().layout != Anim.Layout.NONE) {
            holdLayout(owner);
        } else if (getAnim().partner && getAnim() != Anim.HOLD && animTicks > 0 && getAnim().distance > 0) {
            getLookControl().lookAt(owner, 60f, 60f);
        }

        if (pendingAct != null) { pendingTick(owner); return; }
        if (autoHoldTicks > 0 && --autoHoldTicks == 0 && getAnim() == Anim.HOLD) {
            playAnim(Anim.NONE);
            sayKey(owner, "init.holdend");
        }

        life.tick(owner);
        if (life.telling()) return;

        if (healCooldown > 0) healCooldown--;
        if (ambientCooldown > 0) ambientCooldown--;
        if (idleCooldown > 0) idleCooldown--;
        if (age % 20 != 0) return;

        double dist = squaredDistanceTo(owner);
        long timeOfDay = getWorld().getTimeOfDay() % 24000L;

        // Лечение хозяина при низком здоровье
        if (healCooldown == 0 && getAffection() >= 40 && owner.getHealth() <= 6.0f && dist < 16 * 16 && owner.isAlive()) {
            owner.heal(8.0f);
            healCooldown = 2400;
            sayKey(owner, "heal");
            playAnim(Anim.GIFT);
            if (owner.getWorld() instanceof ServerWorld sw) {
                sw.spawnParticles(ParticleTypes.HEART, owner.getX(), owner.getBodyY(0.6), owner.getZ(), 8, 0.4, 0.4, 0.4, 0.05);
            }
            getWorld().playSound(null, owner.getBlockPos(), SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.NEUTRAL, 1.0f, 1.3f);
        }

        // Голоден? Принесу поесть.
        long now = getWorld().getTime();
        if (getAffection() >= 20 && owner.getHungerManager().getFoodLevel() <= 6 && now - lastFoodTime > 6000 && dist < 12 * 12 && !isSitting()) {
            lastFoodTime = now;
            ItemStack food = new ItemStack(persona == Persona.LIRA ? Items.COOKIE : Items.BREAD, persona == Persona.LIRA ? 4 : 2);
            if (!owner.giveItemStack(food)) owner.dropItem(food, false);
            sayKey(owner, "hungry");
            playAnim(Anim.GIFT);
        }

        // Утренний подарок
        long day = getWorld().getTimeOfDay() / 24000L;
        if (getAffection() >= 60 && day != lastDailyGiftDay && timeOfDay < 3000 && dist < 20 * 20) {
            lastDailyGiftDay = day;
            ItemStack gift = new ItemStack(persona.dailyGifts.get(random.nextInt(persona.dailyGifts.size())), 1 + random.nextInt(2));
            sayKey(owner, "morning");
            playAnim(Anim.GIFT);
            if (!owner.giveItemStack(gift)) owner.dropItem(gift, false);
            burst(ParticleTypes.HEART, 6);
        }

        // Живость: сами что-то делают, пока ты рядом
        if (idleCooldown == 0 && dist < 12 * 12 && !waitingForReply && getAnim() == Anim.NONE && !isSitting() && getTarget() == null) {
            // Спокойные мелочи и не чаще раза в 2–4 минуты. Танцуют только по просьбе.
            idleCooldown = 2400 + random.nextInt(2400);
            boolean night = timeOfDay > 13000 && timeOfDay < 23000;
            int roll = random.nextInt(4);
            if (night && getWorld().isSkyVisible(getBlockPos()) && roll < 2) { playAnim(Anim.SKY); sayKey(owner, "idle.sky"); }
            else if (roll == 1) { playAnim(Anim.STRETCH); sayKey(owner, "idle.stretch"); }
            else if (roll == 2 && dist > 4 * 4) { getLookControl().lookAt(owner, 60f, 60f); playAnim(Anim.WAVE); sayKey(owner, "idle.wave"); }
            else getLookControl().lookAt(owner, 60f, 60f);
        }

        // Реплики «сами по себе»
        if (HeartboundConfig.get().ambientChatter && ambientCooldown == 0 && dist < 16 * 16 && !waitingForReply) {
            ambientCooldown = 4800 + random.nextInt(4800);
            if (owner.getHealth() <= 8) sayKey(owner, "lowhp");
            else if (getWorld().isRaining() && getWorld().isSkyVisible(getBlockPos())) sayKey(owner, "rain");
            else if (timeOfDay > 13000 && timeOfDay < 23000) sayKey(owner, "night");
            else sayKey(owner, talkKey(getAffection()));
        }
    }

    // ---------------- Сами проявляют нежность ----------------

    private Anim pendingAct;
    private int pendingTicks, autoHoldTicks, cuddleCd;

    /** Можно ли сейчас подойти к хозяину с нежностью (свободен, на ногах, рядом). */
    public boolean canInitiate(ServerPlayerEntity owner) {
        return free() && !isSitting() && !hasVehicle() && !isWaitingForReply() && getAnim() == Anim.NONE && !life.telling()
                && getWorld() == owner.getWorld() && squaredDistanceTo(owner) < 20 * 20 && !isTouchingWater();
    }

    /** Хозяин сейчас «свободен» для объятий: стоит на земле, не в бою, не в меню, не спит. */
    public static boolean ownerFree(ServerPlayerEntity o) {
        return o.isAlive() && o.isOnGround() && !o.hasVehicle() && !o.isSleeping() && !o.isTouchingWater() && !o.isFallFlying()
                && !o.isSpectator() && o.hurtTime == 0 && o.currentScreenHandler == o.playerScreenHandler && !o.isUsingItem();
    }

    /** Спутник сам подходит и делает нежность a. */
    public boolean initiate(ServerPlayerEntity owner, Anim a) {
        if (!canInitiate(owner) || !ownerFree(owner)) return false;
        pendingAct = a;
        pendingTicks = 320;
        return true;
    }

    public Anim pendingAct() { return pendingAct; }

    private void pendingTick(ServerPlayerEntity owner) {
        if (--pendingTicks <= 0 || getWorld() != owner.getWorld() || squaredDistanceTo(owner) > 32 * 32 || task != null || isSitting()) {
            pendingAct = null;
            return;
        }
        double d = squaredDistanceTo(owner);
        if (d > 2.3 * 2.3) {
            if (pendingTicks % 10 == 0) getNavigation().startMovingTo(owner, 1.15);
            getLookControl().lookAt(owner, 30f, 30f);
            return;
        }
        if (!ownerFree(owner)) {
            if (pendingTicks < 200) pendingAct = null; // подождём чуть-чуть, потом передумаем
            return;
        }
        Anim a = pendingAct;
        pendingAct = null;
        getNavigation().stop();
        tender(owner, a.id(), true);
    }

    // ---------------- Сон в обнимку ----------------

    private Vec3d cuddlePos;

    private boolean sleepTick(ServerPlayerEntity owner) {
        if (getAnim() == Anim.CUDDLE) {
            if (!owner.isSleeping() || getSleepingPosition().isEmpty() || owner.getWorld() != getWorld()) {
                endCuddle(owner);
            } else if (cuddlePos != null) {
                setPosition(cuddlePos);
                setVelocity(Vec3d.ZERO);
                if (age % 60 == 0) burst(ParticleTypes.HEART, 1);
            }
            return true;
        }
        if (!owner.isSleeping() || cuddleCd > 0 || task != null || hasVehicle() || owner.getWorld() != getWorld()
                || squaredDistanceTo(owner) > 24 * 24 || !HeartboundConfig.get().sleepTogether || getAffection() < 50) return false;
        // в кровать ложится тот, кто ближе сердцем; второй остаётся рядом
        for (CompanionEntity other : getWorld().getEntitiesByClass(CompanionEntity.class, getBoundingBox().expand(32), o -> o != this && o.isOwner(owner))) {
            if (other.getAnim() == Anim.CUDDLE || other.getAffection() > getAffection()
                    || (other.getAffection() == getAffection() && other.getId() < getId())) return false;
        }
        startCuddle(owner);
        return true;
    }

    private void startCuddle(ServerPlayerEntity owner) {
        BlockPos bed = owner.getSleepingPosition().orElse(null);
        if (bed == null) return;
        var bs = getWorld().getBlockState(bed);
        if (!bs.contains(net.minecraft.block.HorizontalFacingBlock.FACING)) return;
        net.minecraft.util.math.Direction f = bs.get(net.minecraft.block.HorizontalFacingBlock.FACING);
        // справа от игрока, если смотреть на лежащего: ось «вверх × направление к изголовью»
        Vec3d right = new Vec3d(f.getOffsetZ(), 0, -f.getOffsetX());
        BlockPos sideBed = bed.add((int) right.x, 0, (int) right.z);
        double off = getWorld().getBlockState(sideBed).isIn(net.minecraft.registry.tag.BlockTags.BEDS) ? 0.72 : 0.42;
        cuddlePos = new Vec3d(bed.getX() + 0.5 + right.x * off, bed.getY() + 0.6875, bed.getZ() + 0.5 + right.z * off);
        if (task != null) { task.cancel(); task = null; dataTracker.set(TASK, ""); }
        pendingAct = null;
        setSitting(false);
        setInSittingPose(false);
        getNavigation().stop();
        setTarget(null);
        setSleepingPosition(bed);
        setPose(net.minecraft.entity.EntityPose.SLEEPING);
        setPosition(cuddlePos);
        setVelocity(Vec3d.ZERO);
        playAnim(Anim.CUDDLE);
        burst(ParticleTypes.HEART, 6);
        sayKey(owner, "sleep.start");
    }

    private void endCuddle(ServerPlayerEntity owner) {
        clearSleepingPosition();
        setPose(net.minecraft.entity.EntityPose.STANDING);
        cuddlePos = null;
        cuddleCd = 100;
        if (owner.getWorld() == getWorld()) teleportNear(owner);
        long t = getWorld().getTimeOfDay() % 24000L;
        boolean morning = t < 2000 || t > 23000;
        playAnim(Anim.STRETCH);
        if (morning) {
            sayKey(owner, "sleep.morning");
            addAffection(2);
            owner.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.REGENERATION, 600, 0));
            burst(ParticleTypes.HEART, 5);
        } else {
            sayKey(owner, "sleep.woke");
        }
    }

    // ---------------- Лодки ----------------

    private static final String STAR_BOAT = "heartbound_star_boat";
    private int boatCd;

    /** Хозяин в лодке — садимся к нему или плывём рядом на своей звёздной лодке. true — тик занят лодкой. */
    private boolean boatTick(ServerPlayerEntity owner) {
        if (boatCd > 0) boatCd--;
        boolean ownerBoat = owner.getVehicle() instanceof net.minecraft.entity.vehicle.BoatEntity;
        if (getVehicle() instanceof net.minecraft.entity.vehicle.BoatEntity b) {
            boolean mine = b.getCommandTags().contains(STAR_BOAT);
            if (!mine) {
                // сидим в чужой лодке: хозяин вышел — выходим следом
                if (b != owner.getVehicle()) {
                    stopRiding();
                    if (squaredDistanceTo(owner) > 4 * 4 || isTouchingWater()) teleportNear(owner);
                    boatCd = 40;
                }
                return true;
            }
            steerStarBoat(owner, b, ownerBoat);
            return true;
        }
        if (!ownerBoat || isSitting() || getAnim() != Anim.NONE || boatCd > 0 || !HeartboundConfig.get().companionBoats) return false;
        var ob = (net.minecraft.entity.vehicle.BoatEntity) owner.getVehicle();
        double d = squaredDistanceTo(owner);
        // свободное место в лодке хозяина
        if (d < 10 * 10 && ob.getPassengerList().size() < (ob instanceof net.minecraft.entity.vehicle.ChestBoatEntity ? 1 : 2)) {
            if (startRiding(ob)) {
                burst(ParticleTypes.END_ROD, 6);
                sayKey(owner, "boat.join");
                return true;
            }
        }
        // места нет — своя лодка
        if (d > 3.5 * 3.5 || isTouchingWater()) {
            BlockPos water = findWaterNear(owner.getBlockPos(), 5);
            if (water == null) return false;
            var boat = new net.minecraft.entity.vehicle.BoatEntity(getWorld(), water.getX() + 0.5, water.getY() + 0.9, water.getZ() + 0.5);
            boat.setVariant(persona == Persona.LIRA ? net.minecraft.entity.vehicle.BoatEntity.Type.CHERRY : net.minecraft.entity.vehicle.BoatEntity.Type.DARK_OAK);
            boat.setYaw(owner.getYaw());
            boat.addCommandTag(STAR_BOAT);
            getWorld().spawnEntity(boat);
            refreshPositionAndAngles(boat.getX(), boat.getY(), boat.getZ(), owner.getYaw(), 0);
            if (startRiding(boat, true)) {
                burst(ParticleTypes.END_ROD, 14);
                getWorld().playSound(null, getBlockPos(), SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.NEUTRAL, 1f, 1.2f);
                sayKey(owner, "boat.own");
            } else {
                boat.discard();
                boatCd = 100;
            }
            return true;
        }
        return false;
    }

    /** Ведём свою лодку за хозяином; он вышел на берег — причаливаем, лодка рассыпается звёздами. */
    private void steerStarBoat(ServerPlayerEntity owner, net.minecraft.entity.vehicle.BoatEntity b, boolean ownerBoat) {
        Vec3d target = owner.getPos();
        if (ownerBoat) target = target.add(Vec3d.fromPolar(0, owner.getYaw() + (persona == Persona.LIRA ? 140 : -140)).multiply(2.6));
        Vec3d to = target.subtract(b.getPos());
        double dist = Math.sqrt(to.x * to.x + to.z * to.z);
        boolean onLand = !b.isTouchingWater() && b.isOnGround();
        if (!ownerBoat && (dist < 3.2 || onLand || owner.squaredDistanceTo(this) > 40 * 40)) {
            stopRiding();
            burst(ParticleTypes.END_ROD, 12);
            b.discard();
            if (squaredDistanceTo(owner) > 6 * 6 || isTouchingWater()) teleportNear(owner);
            boatCd = 60;
            return;
        }
        if (dist > 48) { // совсем отстала — догоняем «звёздным прыжком»
            BlockPos w = findWaterNear(owner.getBlockPos(), 6);
            if (w != null) b.refreshPositionAndAngles(w.getX() + 0.5, w.getY() + 0.9, w.getZ() + 0.5, owner.getYaw(), 0);
            return;
        }
        float want = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
        float yaw = b.getYaw() + net.minecraft.util.math.MathHelper.clamp(net.minecraft.util.math.MathHelper.wrapDegrees(want - b.getYaw()), -6f, 6f);
        b.setYaw(yaw);
        setYaw(yaw);
        setBodyYaw(yaw);
        if (dist > 2.5) {
            double push = dist > 10 ? 0.055 : 0.035;
            float turn = Math.abs(net.minecraft.util.math.MathHelper.wrapDegrees(want - yaw));
            if (turn < 60) b.setVelocity(b.getVelocity().add(Vec3d.fromPolar(0, yaw).multiply(push)));
        }
    }

    @Nullable
    private BlockPos findWaterNear(BlockPos c, int r) {
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.iterate(c.add(-r, -2, -r), c.add(r, 1, r))) {
            if (!getWorld().getFluidState(p).isIn(net.minecraft.registry.tag.FluidTags.WATER)) continue;
            if (!getWorld().getBlockState(p.up()).isAir()) continue;
            if (!getWorld().getEntitiesByClass(net.minecraft.entity.vehicle.BoatEntity.class, new net.minecraft.util.math.Box(p).expand(0.8, 1, 0.8), e -> true).isEmpty()) continue;
            double dd = p.getSquaredDistance(c);
            if (dd < bd && dd > 2) { bd = dd; best = p.toImmutable(); }
        }
        return best;
    }

    public static String talkKey(int a) {
        return a >= 45 ? "talk.high" : a >= 15 ? "talk.mid" : "talk.low";
    }

    // ---------------- Сохранение ----------------

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putInt("HbAffection", getAffection());
        nbt.putInt("HbMemories", memoriesUnlocked);
        nbt.putLong("HbDailyGiftDay", lastDailyGiftDay);
        nbt.putLong("HbHouseDay", lastHouseDay);
        nbt.putBoolean("HbRing", ringGiven);
        life.writeNbt(nbt);
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        memoriesUnlocked = nbt.getInt("HbMemories");
        lastDailyGiftDay = nbt.getLong("HbDailyGiftDay");
        lastHouseDay = nbt.contains("HbHouseDay") ? nbt.getLong("HbHouseDay") : -1;
        ringGiven = nbt.getBoolean("HbRing");
        life.readNbt(nbt);
        Quests.sync(this);
        this.dataTracker.set(AFFECTION, nbt.getInt("HbAffection"));
        this.dataTracker.set(MEMORIES, memoriesUnlocked);
        // В версии 1.0 имя было записано как custom name — теперь имя зависит от языка.
        if (hasCustomName()) {
            String n = getCustomName().getString();
            if (n.equals(persona.name("ru")) || n.equals(persona.name("en"))) setCustomName(null);
        }
        setInvisible(false);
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

    @Override
    public boolean shouldTryTeleportToOwner() {
        return task == null && getAnim() != Anim.HOLD && getAnim() != Anim.CUDDLE && pendingAct == null && !hasVehicle() && super.shouldTryTeleportToOwner();
    }

    public void equipDefaultGear() {
        equipStack(EquipmentSlot.MAINHAND, new ItemStack(persona == Persona.LIRA ? Items.AMETHYST_SHARD : Items.IRON_SWORD));
        setEquipmentDropChance(EquipmentSlot.MAINHAND, 0.0f);
    }

    /** Для тестов. */
    public CompanionTask getTask() { return task; }

    /** Прогресс анимации на клиенте (в тиках с начала). */
    public float animTime(float tickDelta) {
        return this.age - clientAnimStart + tickDelta;
    }
}
