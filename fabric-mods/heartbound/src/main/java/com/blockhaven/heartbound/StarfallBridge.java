package com.blockhaven.heartbound;

import com.blockhaven.starfall.Constellations;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;

/** Связь Звездопада со спутниками: Лира и Кай радуются каждому зажжённому созвездию. */
public final class StarfallBridge {
    private StarfallBridge() {}

    public static void onConstellation(ServerPlayerEntity player, int index, boolean last) {
        String id = Constellations.ALL.get(index).id();
        String name = Lang.tr(player, "sf.const." + id + ".name");
        CompanionTalk.findOwned(player, null, 48).ifPresent(c -> {
            c.getLookControl().lookAt(player, 30f, 30f);
            if (last) {
                c.addAffection(10);
                c.playAnim(Anim.SKY);
                c.sayKeyImportant(player, "sf.finale");
                c.burst(ParticleTypes.HEART, 20);
            } else {
                String key = c.getPersona().key("sf.lit." + id);
                c.playAnim(Anim.CHEER);
                if (Lang.has(key)) c.sayKeyImportant(player, "sf.lit." + id);
                else c.sayKeyImportant(player, "sf.lit", name);
                c.addAffection(2);
                c.burst(ParticleTypes.END_ROD, 15);
            }
        });
        // второй спутник тоже
        for (CompanionEntity other : CompanionTalk.allOwned(player)) {
            if (other.getWorld() != player.getWorld() || other.squaredDistanceTo(player) > 48 * 48) continue;
            if (CompanionTalk.findOwned(player, null, 48).map(c -> c == other).orElse(false)) continue;
            other.playAnim(last ? Anim.SKY : Anim.CHEER);
            if (last) other.addAffection(10);
        }
    }
}
