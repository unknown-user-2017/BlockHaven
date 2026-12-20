package com.blockhaven.heartbound.client;

import com.blockhaven.heartbound.HeartboundMod;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class HeartboundClient implements ClientModInitializer {
    private static KeyBinding openMenu;

    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(HeartboundMod.LIRA,
                ctx -> new CompanionRenderer(ctx, true, Identifier.of(HeartboundMod.MOD_ID, "textures/entity/lira.png")));
        EntityRendererRegistry.register(HeartboundMod.KAI,
                ctx -> new CompanionRenderer(ctx, false, Identifier.of(HeartboundMod.MOD_ID, "textures/entity/kai.png")));

        // Кнопка на главном экране и в меню паузы
        MenuButton.register(Text.literal("♥ Спутники и Ollama"), Text.literal("♥ Ollama"), parent ->
                MinecraftClient.getInstance().world != null ? new CompanionMenuScreen(parent) : new OllamaSettingsScreen(parent));

        openMenu = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.heartbound.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_J, "category.heartbound"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openMenu.wasPressed()) {
                if (client.currentScreen == null) client.setScreen(new CompanionMenuScreen(null));
            }
        });
    }
}
