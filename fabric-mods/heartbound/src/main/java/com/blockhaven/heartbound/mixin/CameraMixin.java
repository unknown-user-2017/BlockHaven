package com.blockhaven.heartbound.mixin;

import com.blockhaven.heartbound.client.Cutscene;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Камера кат-сцены. */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow private boolean thirdPerson;

    @Shadow protected abstract void setPos(Vec3d pos);

    @Shadow protected abstract void setRotation(float yaw, float pitch);

    @Shadow public abstract Vec3d getPos();

    @Shadow public abstract float getYaw();

    @Shadow public abstract float getPitch();

    @Inject(method = "update", at = @At("TAIL"))
    private void heartbound$cutscene(BlockView area, Entity focusedEntity, boolean thirdPerson, boolean inverseView,
                                     float tickDelta, CallbackInfo ci) {
        double[] c = Cutscene.camera(MinecraftClient.getInstance(), getPos(), getYaw(), getPitch(), tickDelta);
        if (c == null) return;
        this.thirdPerson = true;
        setRotation((float) c[3], (float) c[4]);
        setPos(new Vec3d(c[0], c[1], c[2]));
    }
}
