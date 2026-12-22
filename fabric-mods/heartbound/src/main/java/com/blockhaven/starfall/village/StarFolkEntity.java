package com.blockhaven.starfall.village;

import com.blockhaven.heartbound.HeartboundConfig;
import com.blockhaven.heartbound.Lang;
import com.blockhaven.heartbound.OllamaClient;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.*;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.passive.MerchantEntity;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.village.TradeOffer;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Житель звёздной деревни. ПКМ — торговля (и приветствие), Shift+ПКМ — поболтать.
 * В чате можно обратиться по имени («Орион, как дела?») — ответит через Ollama или своими фразами.
 */
public class StarFolkEntity extends MerchantEntity {
    private static final TrackedData<Integer> KIND = DataTracker.registerData(StarFolkEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<String> SPEECH = DataTracker.registerData(StarFolkEntity.class, TrackedDataHandlerRegistry.STRING);
    private static final TrackedData<Integer> SPEECH_SEQ = DataTracker.registerData(StarFolkEntity.class, TrackedDataHandlerRegistry.INTEGER);

    @Nullable private BlockPos home;
    private int talkCd = 200;
    private long restockDay = -1;
    /** Странник уходит через столько тиков (-1 — живёт здесь). */
    private int leaveIn = -1;
    private boolean waiting;
    /** Клиент: когда началась реплика. */
    public int clientSpeechStart = -10000;

    public StarFolkEntity(EntityType<? extends MerchantEntity> type, World world) {
        super(type, world);
        setPersistent();
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 30.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.5)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 24.0);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(KIND, 0);
        b.add(SPEECH, "");
        b.add(SPEECH_SEQ, 0);
    }

    @Override
    public void onTrackedDataSet(TrackedData<?> data) {
        super.onTrackedDataSet(data);
        if (SPEECH_SEQ.equals(data) && getWorld() != null && getWorld().isClient) clientSpeechStart = age;
    }

    public Folk getKind() { return Folk.byId(dataTracker.get(KIND)); }

    public void setKind(Folk f) {
        dataTracker.set(KIND, f.ordinal());
        offers = null; // пересоберём товары
    }

    public String getSpeech() { return dataTracker.get(SPEECH); }

    public void setHome(BlockPos p) { home = p.toImmutable(); }

    @Nullable public BlockPos getHome() { return home; }

    /** Имя на языке игрока. */
    public String name(String lang) {
        return Lang.get(lang, getKind().key("name"));
    }

    @Override
    protected void initGoals() {
        goalSelector.add(0, new SwimGoal(this));
        goalSelector.add(1, new StopFollowingCustomerGoal(this));
        goalSelector.add(1, new LookAtCustomerGoal(this));
        goalSelector.add(2, new FleeEntityGoal<>(this, ZombieEntity.class, 8f, 0.6, 0.7));
        goalSelector.add(3, new LookAtEntityGoal(this, PlayerEntity.class, 6f, 0.04f));
        goalSelector.add(5, new WanderAroundGoal(this, 0.45, 160) {
            @Override public boolean canStart() { return !waiting && super.canStart(); }
            @Nullable @Override protected Vec3d getWanderTarget() {
                // гуляем у своего дома
                if (home != null && squaredDistanceTo(Vec3d.ofCenter(home)) > 10 * 10) return Vec3d.ofBottomCenter(home);
                return super.getWanderTarget();
            }
        });
        goalSelector.add(6, new LookAtEntityGoal(this, MobEntity.class, 6f));
        goalSelector.add(7, new LookAroundGoal(this));
    }

    // ------------------------------------------------------------------ торговля и разговор

    @Override
    protected void fillRecipes() {
        if (offers == null) offers = new net.minecraft.village.TradeOfferList();
        offers.addAll(getKind().trades());
    }

    @Override
    public net.minecraft.village.TradeOfferList getOffers() {
        if (offers == null) {
            offers = new net.minecraft.village.TradeOfferList();
            fillRecipes();
        }
        return offers;
    }

    @Override
    protected void afterUsing(TradeOffer offer) {
        if (getWorld() instanceof ServerWorld sw) {
            sw.spawnParticles(ParticleTypes.END_ROD, getX(), getBodyY(0.8), getZ(), 6, 0.3, 0.3, 0.3, 0.02);
        }
        if (getCustomer() instanceof ServerPlayerEntity p && random.nextInt(3) == 0) say(p, "thanks");
    }

    @Override
    public boolean isLeveledMerchant() { return false; }

    @Override
    public ActionResult interactMob(PlayerEntity player, Hand hand) {
        if (hand != Hand.MAIN_HAND || !isAlive() || hasCustomer()) return super.interactMob(player, hand);
        if (getWorld().isClient) return ActionResult.SUCCESS;
        ServerPlayerEntity sp = (ServerPlayerEntity) player;
        getLookControl().lookAt(player, 30f, 30f);
        if (player.isSneaking() || getOffers().isEmpty()) {
            say(sp, "talk");
            return ActionResult.CONSUME;
        }
        say(sp, "greet");
        setCustomer(player);
        sendOffers(player, Text.literal(name(Lang.of(sp))).withColor(getKind().rgb), 1);
        return ActionResult.CONSUME;
    }

    /** Сказать фразу из списка folk.<вид>.<ключ>. */
    public void say(ServerPlayerEntity to, String key, Object... args) {
        speak(to, Lang.format(Lang.line(to, random, getKind().key(key)), args));
    }

    public void speak(ServerPlayerEntity to, String text) {
        dataTracker.set(SPEECH, text);
        dataTracker.set(SPEECH_SEQ, dataTracker.get(SPEECH_SEQ) + 1);
        to.sendMessage(Text.literal("✦ " + name(Lang.of(to)) + ": ").withColor(getKind().rgb)
                .append(Text.literal(text).formatted(Formatting.WHITE)), false);
        talkCd = Math.max(talkCd, 600);
    }

    @Override
    public SoundEvent getYesSound() { return SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME; }

    @Override
    protected SoundEvent getTradingSound(boolean sold) {
        return sold ? SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME : SoundEvents.BLOCK_AMETHYST_CLUSTER_HIT;
    }

    @Nullable
    @Override
    public PassiveEntity createChild(ServerWorld world, PassiveEntity entity) { return null; }

    @Override
    public boolean canImmediatelyDespawn(double d) { return false; }

    /** Звёздный народ не трогают монстры (их хранит свет звёзд). */
    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (source.getAttacker() instanceof HostileEntity) return true;
        return super.isInvulnerableTo(source);
    }

    // ------------------------------------------------------------------ жизнь

    @Override
    protected void mobTick() {
        super.mobTick();
        if (!(getWorld() instanceof ServerWorld sw)) return;
        if (talkCd > 0) talkCd--;
        if (age % 100 == 0 && getHealth() < getMaxHealth()) heal(2f);
        long day = sw.getTimeOfDay() / 24000L;
        if (day != restockDay) {
            restockDay = day;
            if (offers != null) offers.forEach(TradeOffer::resetUses);
        }
        if (leaveIn > 0 && --leaveIn == 0) {
            sw.spawnParticles(ParticleTypes.END_ROD, getX(), getBodyY(0.5), getZ(), 30, 0.4, 0.8, 0.4, 0.05);
            sw.playSound(null, getBlockPos(), SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.NEUTRAL, 1f, 1.4f);
            discard();
            return;
        }
        // сами заговаривают с теми, кто рядом
        if (talkCd == 0 && age % 20 == 0 && !hasCustomer()) {
            PlayerEntity p = sw.getClosestPlayer(this, 5);
            if (p instanceof ServerPlayerEntity sp && !sp.isSpectator()) {
                talkCd = 2400 + random.nextInt(2400);
                getLookControl().lookAt(p, 30f, 30f);
                var cs = sw.getEntitiesByClass(com.blockhaven.heartbound.CompanionEntity.class, getBoundingBox().expand(8), c -> c.isOwner(sp));
                if (!cs.isEmpty() && random.nextInt(3) == 0) {
                    var c = cs.get(random.nextInt(cs.size()));
                    say(sp, c.getPersona().id);
                } else {
                    say(sp, "talk");
                }
            }
        }
        // странник подходит к игроку
        if (waiting && age % 20 == 0) {
            PlayerEntity p = sw.getClosestPlayer(this, 24);
            if (p != null && squaredDistanceTo(p) > 3 * 3) getNavigation().startMovingTo(p, 0.6);
            else waiting = false;
        }
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putString("Folk", getKind().id());
        if (home != null) nbt.putLong("Home", home.asLong());
        nbt.putInt("LeaveIn", leaveIn);
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        Folk f = Folk.byName(nbt.getString("Folk"));
        if (f != null) dataTracker.set(KIND, f.ordinal());
        super.readCustomDataFromNbt(nbt);
        if (nbt.contains("Home")) home = BlockPos.fromLong(nbt.getLong("Home"));
        leaveIn = nbt.contains("LeaveIn") ? nbt.getInt("LeaveIn") : -1;
    }

    // ------------------------------------------------------------------ появление

    public static StarFolkEntity spawn(ServerWorld w, Folk kind, BlockPos at, @Nullable BlockPos home) {
        StarFolkEntity e = VillageContent.STAR_FOLK.create(w);
        if (e == null) return null;
        e.setKind(kind);
        e.refreshPositionAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, w.random.nextFloat() * 360f, 0);
        e.setHome(home != null ? home : at);
        w.spawnEntity(e);
        return e;
    }

    /** Режиссёр: странник приходит к игроку на несколько минут. */
    public static boolean spawnWanderer(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        if (!w.getEntitiesByClass(StarFolkEntity.class, p.getBoundingBox().expand(64), e -> e.getKind() == Folk.WANDERER).isEmpty()) return false;
        var r = p.getRandom();
        for (int i = 0; i < 12; i++) {
            double ang = r.nextDouble() * Math.PI * 2, d = 9 + r.nextDouble() * 5;
            BlockPos top = w.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES,
                    BlockPos.ofFloored(p.getX() + Math.cos(ang) * d, 0, p.getZ() + Math.sin(ang) * d));
            if (Math.abs(top.getY() - p.getBlockY()) > 5 || !w.getFluidState(top.down()).isEmpty()) continue;
            StarFolkEntity e = spawn(w, Folk.WANDERER, top, null);
            if (e == null) return false;
            e.leaveIn = 6000;
            e.waiting = true;
            w.spawnParticles(ParticleTypes.END_ROD, e.getX(), e.getBodyY(0.5), e.getZ(), 30, 0.4, 0.8, 0.4, 0.05);
            p.sendMessage(Text.literal(Lang.tr(p, "folk.wanderer.arrive")).formatted(Formatting.GOLD, Formatting.ITALIC), false);
            e.say(p, "greet");
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ разговор в чате

    /** «Орион, привет» / «@Мирра …» рядом с жителем. true — сообщение для жителя. */
    public static boolean onChat(ServerPlayerEntity p, String msg) {
        String m = msg.trim();
        String low = m.toLowerCase(Locale.ROOT);
        List<StarFolkEntity> near = p.getServerWorld().getEntitiesByClass(StarFolkEntity.class, p.getBoundingBox().expand(12), e -> true);
        for (StarFolkEntity e : near) {
            for (String lang : List.of(Lang.of(p), "ru", "en")) {
                for (String nm : names(e, lang)) {
                    String n = nm.toLowerCase(Locale.ROOT);
                    String rest = null;
                    if (low.startsWith("@" + n)) rest = m.substring(n.length() + 1);
                    else if (low.startsWith(n + ",") || low.startsWith(n + " ") || low.equals(n)) rest = m.substring(n.length());
                    if (rest != null) {
                        rest = rest.replaceFirst("^[\\s,:!]+", "").trim();
                        e.chat(p, rest.isEmpty() ? m : rest);
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Полное имя («Звездочёт Орион») и короткое («Орион»). */
    private static List<String> names(StarFolkEntity e, String lang) {
        List<String> l = new ArrayList<>();
        String full = e.name(lang);
        l.add(full);
        String[] parts = full.split(" ");
        if (parts.length > 1) l.add(parts[parts.length - 1]);
        return l;
    }

    private void chat(ServerPlayerEntity p, String text) {
        getLookControl().lookAt(p, 30f, 30f);
        HeartboundConfig cfg = HeartboundConfig.get();
        if (!cfg.ollamaEnabled || waitingReply) {
            say(p, "talk");
            return;
        }
        String lang = Lang.of(p);
        List<OllamaClient.Message> msgs = new ArrayList<>();
        msgs.add(new OllamaClient.Message("system", Lang.get(lang, getKind().key("character")) + "\n\n"
                + Lang.format(Lang.get(lang, "folk.rules"), name(lang))));
        msgs.add(new OllamaClient.Message("user", text + "\n\n" + Lang.get(lang, "prompt.langremind")));
        waitingReply = true;
        speakQuiet("…");
        var server = p.getServer();
        OllamaClient.chat(msgs).whenComplete((reply, err) -> server.execute(() -> {
            waitingReply = false;
            if (!isAlive() || p.isDisconnected()) return;
            String r = reply;
            if (err != null || r == null || r.isBlank()) { say(p, "talk"); return; }
            if (OllamaClient.foreignScript(r)) r = OllamaClient.stripForeign(r);
            if (r.codePoints().filter(Character::isLetter).count() < 4) { say(p, "talk"); return; }
            speak(p, r);
        }));
    }

    private boolean waitingReply;

    private void speakQuiet(String text) {
        dataTracker.set(SPEECH, text);
        dataTracker.set(SPEECH_SEQ, dataTracker.get(SPEECH_SEQ) + 1);
    }
}
