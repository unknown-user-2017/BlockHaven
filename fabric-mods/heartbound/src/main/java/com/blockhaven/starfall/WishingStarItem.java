package com.blockhaven.starfall;

import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

/** Звезда желаний: ПКМ — случайное доброе желание. */
public class WishingStarItem extends Item {
    public WishingStarItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (world.isClient) return TypedActionResult.success(stack);
        ServerPlayerEntity p = (ServerPlayerEntity) user;
        ServerWorld sw = (ServerWorld) world;
        String wish;
        switch (world.getRandom().nextInt(7)) {
            case 0 -> {
                sw.setWeather(12000, 0, false, false);
                wish = "Ясное небо — тучи разошлись";
            }
            case 1 -> {
                p.setHealth(p.getMaxHealth());
                p.getHungerManager().add(20, 1.0f);
                wish = "Исцеление — ты полон(а) сил";
            }
            case 2 -> {
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.LUCK, 6000, 1));
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.HASTE, 2400, 1));
                wish = "Удача — копать легко, а сундуки щедрее";
            }
            case 3 -> {
                ItemStack[] gifts = {new ItemStack(Items.DIAMOND, 2), new ItemStack(Items.EMERALD, 5), new ItemStack(Items.GOLDEN_APPLE, 2),
                        new ItemStack(Items.AMETHYST_SHARD, 8), new ItemStack(ModContent.STAR_DUST, 6)};
                ItemStack g = gifts[world.getRandom().nextInt(gifts.length)];
                wish = "Звёздный дар — " + g.getCount() + " × " + g.getName().getString();
                if (!p.giveItemStack(g)) p.dropItem(g, false);
            }
            case 4 -> {
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.LEVITATION, 50, 1));
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 400, 0));
                wish = "Полёт звезды — держись крепче!";
            }
            case 5 -> {
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 6000, 0));
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 2400, 1));
                wish = "Звёздные глаза — видишь в темноте и бежишь быстрее";
            }
            default -> {
                p.addExperienceLevels(3);
                wish = "Мудрость звёзд — +3 уровня опыта";
            }
        }
        StarfallState st = StarfallState.get(sw.getServer());
        st.of(p.getUuid()).wishes++;
        st.markDirty();
        sw.spawnParticles(ParticleTypes.FIREWORK, p.getX(), p.getBodyY(0.6), p.getZ(), 40, 0.5, 0.8, 0.5, 0.1);
        sw.spawnParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 2.2, p.getZ(), 20, 0.3, 0.3, 0.3, 0.05);
        world.playSound(null, p.getBlockPos(), SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 1.5f, 1.5f);
        world.playSound(null, p.getBlockPos(), SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.6f, 1.8f);
        p.sendMessage(Text.literal("✦ Желание исполнено: ").formatted(Formatting.GOLD).append(Text.literal(wish).formatted(Formatting.YELLOW)), false);
        if (!p.isCreative()) stack.decrement(1);
        p.getItemCooldownManager().set(this, 20);
        return TypedActionResult.success(stack);
    }
}
