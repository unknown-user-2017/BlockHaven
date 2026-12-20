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
