package com.blockhaven.heartbound;

import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.BiomeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;

import java.util.ArrayDeque;
import java.util.List;

/**
 * «Своя жизнь» спутника: мысли вслух, истории о звёздах (лор по главам),
 * самостоятельные дела (подарки, походы за ресурсами, маленькие постройки) и задания.
 */
final class Life {
    private final CompanionEntity c;
    int autoCd = 4800;
    int thoughtCd = 1800;
    int loreCd = 2400;
    /** Следующая глава истории. */
    int loreIndex;
    long lastLoreDay = -1;
    /** Реплики, которые надо сказать по очереди (глава истории). */
    private final ArrayDeque<String> queue = new ArrayDeque<>();
    // задания
    int questIndex;
    String questState = "";
    int questTimer;
    int questCd = 3600;
    private int queueDelay;

    Life(CompanionEntity c) {
        this.c = c;
    }

    boolean telling() { return !queue.isEmpty(); }

    void hush() { queue.clear(); }

    /** Каждый тик, пока спутник свободен и рядом с хозяином. */
    void tick(ServerPlayerEntity owner) {
        if (!queue.isEmpty()) {
            if (--queueDelay <= 0) {
                String line = queue.poll();
                c.speak(owner, line, true);
                c.getLookControl().lookAt(owner, 30f, 30f);
                queueDelay = Math.min(260, 70 + line.length() * 2);
            }
            return;
        }
        if (autoCd > 0) autoCd--;
        if (thoughtCd > 0) thoughtCd--;
        if (loreCd > 0) loreCd--;
        if (c.age % 20 != 0) return;
        HeartboundConfig cfg = HeartboundConfig.get();
        double dist = c.squaredDistanceTo(owner);
        if (dist > 16 * 16 || owner.isSleeping() || c.isWaitingForReply()) return;
        boolean danger = !c.getWorld().getEntitiesByClass(HostileEntity.class, new Box(c.getBlockPos()).expand(12), e -> true).isEmpty();
        if (danger) return;
        int a = c.getAffection();
        long timeOfDay = c.getWorld().getTimeOfDay() % 24000L;
        boolean night = timeOfDay > 13000 && timeOfDay < 23000;

        // Истории о звёздах — ночью, когда рядом и спокойно (не чаще раза в игровой день)
        if (cfg.loreStories && loreCd == 0 && night && dist < 8 * 8 && c.getAnim() == Anim.NONE) {
            loreCd = 1200;
            long day = c.getWorld().getTimeOfDay() / 24000L;
            if (day != lastLoreDay && canTellNext() && c.getRandom().nextInt(3) == 0) {
                lastLoreDay = day;
                tellLore(owner, true);
                return;
            }
        }

        // Мысли вслух
        if (cfg.ambientChatter && thoughtCd == 0) {
            thoughtCd = 3000 + c.getRandom().nextInt(4200);
            c.think(owner, Lang.line(owner, c.getRandom(), c.getPersona().key("thought." + context(night))));
            return;
        }

        // Задания
        if (cfg.quests && Quests.tick(owner, c)) return;

        // Самостоятельность
        if (cfg.autonomy && autoCd == 0 && a >= 40 && c.getAnim() == Anim.NONE && !c.isSitting() && !c.isBusy()) {
            autoCd = Math.max(3600, 12000 - a * 70) + c.getRandom().nextInt(3600);
            doSomething(owner, a);
        }
    }

    private String context(boolean night) {
        World w = c.getWorld();
        var biome = w.getBiome(c.getBlockPos());
        if (w.getRegistryKey() == World.NETHER) return "nether";
        if (w.getRegistryKey() == World.END) return "end";
        if (!w.isSkyVisible(c.getBlockPos()) && c.getY() < 50) return "cave";
        if (w.isRaining()) return "rain";
        if (night) return "night";
        if (biome.isIn(BiomeTags.IS_OCEAN) || biome.isIn(BiomeTags.IS_BEACH)) return "sea";
        if (biome.isIn(BiomeTags.IS_FOREST) || biome.isIn(BiomeTags.IS_TAIGA) || biome.isIn(BiomeTags.IS_JUNGLE)) return "forest";
        if (biome.isIn(BiomeTags.IS_MOUNTAIN) || biome.isIn(BiomeTags.IS_HILL)) return "mountain";
        if (biome.value().getTemperature() < 0.15f) return "snow";
        if (biome.value().getTemperature() > 1.5f) return "hot";
        return "day";
    }

    /** Сам решил что-то сделать для тебя. */
    private void doSomething(ServerPlayerEntity owner, int a) {
        var r = c.getRandom();
        int roll = r.nextInt(100);
        if (a >= 70 && roll < 30) {
            String kind = Builds.DECOR.get(r.nextInt(Builds.DECOR.size()));
            CompanionTask t = Builds.decor(kind, c, owner);
            if (t != null) {
                c.startOwnTask(t, "house");
                c.sayKey(owner, "auto.build." + kind);
                return;
            }
        }
        if (a >= 50 && roll < 65) {
            List<String> cats = a >= 60 ? List.of("food", "wood", "stone", "ore", "flowers", "surprise", "torches")
                    : List.of("food", "wood", "flowers", "torches");
            String cat = cats.get(r.nextInt(cats.size()));
            c.startOwnTask(new Tasks.Fetch(c, owner, cat), "fetch");
            c.sayKey(owner, "auto.errand." + cat);
            return;
        }
        // маленький подарок просто так
        List<net.minecraft.item.Item> pool = c.getPersona().dailyGifts;
        ItemStack gift = new ItemStack(pool.get(r.nextInt(pool.size())), 1 + r.nextInt(2));
        c.getLookControl().lookAt(owner, 30f, 30f);
        c.playAnim(Anim.GIFT);
        c.sayKey(owner, "auto.gift");
        if (!owner.giveItemStack(gift)) owner.dropItem(gift, false);
        c.burst(ParticleTypes.HEART, 5);
        owner.playSoundToPlayer(SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.NEUTRAL, 0.7f, 1.3f);
    }

    // ---------------- Истории ----------------

    static int loreNeed(int chapter) {
        return Math.min(95, chapter * 8);
    }

    int chapters(String lang) {
        return Lang.list(lang, c.getPersona().key("lore")).size();
    }

    boolean canTellNext() {
        return loreIndex < chapters("en") && c.getAffection() >= loreNeed(loreIndex);
    }

    /** Рассказать следующую главу (или напомнить последнюю). auto — сам начал разговор. */
    void tellLore(ServerPlayerEntity owner, boolean auto) {
        String lang = Lang.of(owner);
        List<String> lore = Lang.list(lang, c.getPersona().key("lore"));
        int idx;
        if (canTellNext()) {
            idx = loreIndex++;
        } else if (loreIndex < lore.size()) {
            c.sayKey(owner, "lore.later", loreNeed(loreIndex));
            return;
        } else {
            c.sayKey(owner, "lore.end");
            return;
        }
        String chapter = Lang.gender(lore.get(idx), Lang.genderOf(owner));
        String[] parts = chapter.split("\\s*\\|\\|\\s*");
        String title = parts[0];
        owner.sendMessage(Text.literal("✦ " + Lang.tr(owner, "lore.title", c.getPersona().name(lang), idx + 1, lore.size()) + " — " + title)
                .formatted(Formatting.GOLD, Formatting.ITALIC), false);
        if (auto) queue.add(Lang.line(owner, c.getRandom(), c.getPersona().key("lore.start")));
        for (int i = 1; i < parts.length; i++) queue.add(parts[i]);
        queueDelay = 10;
        if (!c.isSitting()) c.getNavigation().stop();
        c.playAnim(Anim.SKY);
        c.burst(ParticleTypes.END_ROD, 12);
        c.onTalked();
    }

    void writeNbt(NbtCompound nbt) {
        nbt.putInt("HbLore", loreIndex);
        nbt.putLong("HbLoreDay", lastLoreDay);
        nbt.putInt("HbQuest", questIndex);
        nbt.putString("HbQuestState", questState.equals("active") ? "active" : "");
    }

    void readNbt(NbtCompound nbt) {
        loreIndex = nbt.getInt("HbLore");
        lastLoreDay = nbt.contains("HbLoreDay") ? nbt.getLong("HbLoreDay") : -1;
        questIndex = nbt.getInt("HbQuest");
        questState = nbt.getString("HbQuestState");
    }
}
