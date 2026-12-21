package com.blockhaven.heartbound.client;

import com.blockhaven.heartbound.Lang;
import com.blockhaven.heartbound.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Метка, которую показал спутник (руда, деревня): ромбик прямо на месте (виден сквозь стены),
 * а если он за спиной — стрелка у края экрана. Расстояние и высота подписаны.
 */
public final class Waypoints {
    private Waypoints() {}

    private static Net.WaypointPayload current;
    private static long expires;
    private static float sx, sy;
    private static boolean onScreen;

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(Net.WaypointPayload.ID, (payload, ctx) -> {
            current = payload;
            expires = System.currentTimeMillis() + payload.seconds() * 1000L;
        });
        WorldRenderEvents.LAST.register(ctx -> {
            if (current == null) return;
            Vec3d cam = ctx.camera().getPos();
            Vec3d p = new Vec3d(current.x() + 0.5, current.y() + 0.5, current.z() + 0.5).subtract(cam);
            Matrix4f m = new Matrix4f(ctx.projectionMatrix()).mul(ctx.positionMatrix());
            Vector4f v = new Vector4f((float) p.x, (float) p.y, (float) p.z, 1f).mul(m);
            MinecraftClient mc = MinecraftClient.getInstance();
            int w = mc.getWindow().getScaledWidth(), h = mc.getWindow().getScaledHeight();
            onScreen = v.w > 0.05f;
            if (!onScreen) return;
            sx = (v.x / v.w + 1f) * 0.5f * w;
            sy = (1f - v.y / v.w) * 0.5f * h;
            if (sx < -20 || sx > w + 20 || sy < -20 || sy > h + 20) onScreen = false;
        });
        HudRenderCallback.EVENT.register(Waypoints::render);
    }

    public static void clear() {
        current = null;
    }

    private static void render(DrawContext ctx, net.minecraft.client.render.RenderTickCounter tick) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (current == null || mc.player == null || mc.options.hudHidden) return;
        if (Cutscene.weight(tick.getTickDelta(true)) > 0) return;
        Vec3d me = mc.player.getPos();
        double dx = current.x() + 0.5 - me.x, dz = current.z() + 0.5 - me.z;
        double dist = Math.sqrt(dx * dx + dz * dz);
        int dy = current.y() - (int) Math.floor(me.y);
        if (System.currentTimeMillis() > expires || (dist < 3 && Math.abs(dy) < 4)) {
            current = null;
            return;
        }
        int color = 0xFF000000 | current.color();
        var tr = mc.textRenderer;
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        String vert = Math.abs(dy) < 3 ? "" : (dy > 0 ? " ↑" : " ↓") + Math.abs(dy);
        String label = current.label() + " · " + Math.round(dist) + Lang.ui("ui.meters") + vert;
        ctx.getMatrices().push();
        ctx.getMatrices().translate(0, 0, 300); // поверх чата
        if (onScreen) {
            int x = (int) sx, y = (int) sy;
            float pulse = 0.6f + 0.4f * MathHelper.sin((mc.player.age + tick.getTickDelta(true)) * 0.2f);
            int r = 4 + Math.round(pulse * 2);
            for (int i = 0; i <= r; i++) ctx.fill(x - (r - i), y - i, x + (r - i) + 1, y - i + 1, color);
            for (int i = 0; i <= r; i++) ctx.fill(x - (r - i), y + i, x + (r - i) + 1, y + i + 1, color);
            ctx.fill(x - 1, y - 1, x + 2, y + 2, 0xFFFFFFFF);
            int tw = tr.getWidth(label);
            ctx.fill(x - tw / 2 - 3, y + r + 3, x + tw / 2 + 3, y + r + 14, 0x90000000);
            ctx.drawText(tr, label, x - tw / 2, y + r + 5, color, false);
        } else {
            // за спиной: стрелка вверху экрана, куда повернуться
            float yawTo = (float) Math.toDegrees(Math.atan2(-dx, dz));
            float diff = MathHelper.wrapDegrees(yawTo - mc.player.getYaw());
            String arrow = diff < 0 ? "◀ " : "";
            String arrowR = diff >= 0 ? " ▶" : "";
            String text = arrow + label + arrowR;
            int tw = tr.getWidth(text);
            int x = w / 2 - tw / 2, y = 22;
            ctx.fill(x - 4, y - 3, x + tw + 4, y + 10, 0x90000000);
            ctx.drawText(tr, text, x, y, color, false);
        }
        ctx.getMatrices().pop();
    }
}
