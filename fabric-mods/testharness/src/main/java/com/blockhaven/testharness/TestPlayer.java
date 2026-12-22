package com.blockhaven.testharness;

import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/** «Виртуальный игрок», который запоминает все сообщения, пришедшие ему в чат. */
public class TestPlayer extends FakePlayer {
    public final List<String> messages = new ArrayList<>();

    public TestPlayer(ServerWorld world, GameProfile profile) {
        super(world, profile);
    }

    @Override
    public void sendMessageToClient(Text message, boolean overlay) {
        String s = message.getString();
        messages.add(s);
        TestHarness.LOG.info("[CHAT{}] {}", overlay ? "/bar" : "", s);
    }

    // FakePlayer глушит посадку и сон; для проверок лодок и сна в обнимку повторяем логику ванильных методов.
    @Override
    public boolean startRiding(net.minecraft.entity.Entity entity, boolean force) {
        try {
            if (hasVehicle()) stopRiding();
            setPose(net.minecraft.entity.EntityPose.STANDING);
            var vf = net.minecraft.entity.Entity.class.getDeclaredField("vehicle");
            vf.setAccessible(true);
            vf.set(this, entity);
            var ap = net.minecraft.entity.Entity.class.getDeclaredMethod("addPassenger", net.minecraft.entity.Entity.class);
            ap.setAccessible(true);
            ap.invoke(entity, this);
            return true;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public void sleep(net.minecraft.util.math.BlockPos pos) {
        if (hasVehicle()) stopRiding();
        var bs = getWorld().getBlockState(pos);
        if (bs.getBlock() instanceof net.minecraft.block.BedBlock) getWorld().setBlockState(pos, bs.with(net.minecraft.block.BedBlock.OCCUPIED, true), 3);
        setPose(net.minecraft.entity.EntityPose.SLEEPING);
        setPosition(pos.getX() + 0.5, pos.getY() + 0.6875, pos.getZ() + 0.5);
        setSleepingPosition(pos);
        setVelocity(net.minecraft.util.math.Vec3d.ZERO);
    }

    @Override
    public int getPermissionLevel() {
        return 4;
    }

    public boolean saw(String part) {
        return messages.stream().anyMatch(m -> m.contains(part));
    }

    public String last(String part) {
        for (int i = messages.size() - 1; i >= 0; i--) if (messages.get(i).contains(part)) return messages.get(i);
        return null;
    }
}
