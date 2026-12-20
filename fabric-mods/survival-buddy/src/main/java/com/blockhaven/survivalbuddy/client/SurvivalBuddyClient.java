package com.blockhaven.survivalbuddy.client;

import com.blockhaven.survivalbuddy.Directions;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** HUD в левом верхнем углу: координаты, направление, день и время, биом. Клавиша H. */
public class SurvivalBuddyClient implements ClientModInitializer {
    private static KeyBinding toggleHud;
    private static boolean hudVisible = true;

    @Override
    public void onInitializeClient() {
        toggleHud = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.survivalbuddy.hud", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_H, "category.survivalbuddy"));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleHud.wasPressed()) {
                hudVisible = !hudVisible;
                if (client.player != null) {
                    client.player.sendMessage(Text.literal("HUD " + (hudVisible ? "включён" : "выключен")).formatted(Formatting.GRAY), true);
                }
            }
        });

        HudRenderCallback.EVENT.register((ctx, tickCounter) -> render(ctx));
    }

    private static void render(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!hudVisible || mc.player == null || mc.world == null || mc.options.hudHidden || mc.getDebugHud().shouldShowDebugHud()) return;

        BlockPos pos = mc.player.getBlockPos();
        long tod = mc.world.getTimeOfDay();
        long t = tod % 24000L;
        int hours = (int) ((t / 1000 + 6) % 24);
        int minutes = (int) (t % 1000 * 60 / 1000);
        boolean night = t >= 13000 && t < 23000;
        String biome = mc.world.getBiome(pos).getKey().map(k -> k.getValue().getPath().replace('_', ' ')).orElse("?");

        List<Text> lines = new ArrayList<>();
        lines.add(Text.literal("XYZ: ").formatted(Formatting.GRAY)
                .append(Text.literal(pos.getX() + " " + pos.getY() + " " + pos.getZ()).formatted(Formatting.WHITE)));
        lines.add(Text.literal("➤ ").formatted(Formatting.GRAY)
                .append(Text.literal(Directions.facing(mc.player.getYaw())).formatted(Formatting.AQUA)));
        lines.add(Text.literal(night ? "☾ " : "☀ ").formatted(night ? Formatting.BLUE : Formatting.YELLOW)
                .append(Text.literal(String.format("День %d · %02d:%02d", tod / 24000L + 1, hours, minutes)).formatted(Formatting.WHITE)));
        lines.add(Text.literal("♣ " + biome).formatted(Formatting.GREEN));

        TextRenderer tr = mc.textRenderer;
        int width = 0;
        for (Text l : lines) width = Math.max(width, tr.getWidth(l));
        int x = 4, y = 4, h = lines.size() * 10 + 4;
        ctx.fill(x - 2, y - 2, x + width + 4, y + h - 2, 0x66000000);
        for (Text l : lines) {
            ctx.drawTextWithShadow(tr, l, x + 1, y + 1, 0xFFFFFF);
            y += 10;
        }
    }
}
