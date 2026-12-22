package com.blockhaven.heartbound.client;

import com.blockhaven.heartbound.Anim;
import com.blockhaven.heartbound.CompanionEntity;
import com.blockhaven.heartbound.HeartboundConfig;
import com.blockhaven.heartbound.Lang;
import com.blockhaven.heartbound.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/**
 * Кат-сцена парной анимации: камера отъезжает в сторону (или кружит вокруг), сверху и снизу — чёрные полосы,
 * игрок не двигается. Shift — пропустить.
 */
public final class Cutscene {
    private static final float BLEND = 0.7f; // секунды на въезд/выезд камеры

    private static CompanionEntity active;
    private static Anim anim = Anim.NONE;
    private static int startAge;
    private static float side = 1f;
    /** Тики «выезда» после окончания сцены. */
    private static int outTicks;
    private static float lastWeight;
    private static boolean skipSent;

    private Cutscene() {}

    /** Этот спутник — в кадре кат-сцены (без имени и облачка: реплика внизу, как субтитры). */
    public static boolean isStar(CompanionEntity e, float tickDelta) {
        return e == active && weight(tickDelta) > 0.3f;
    }

    public static boolean locked() {
        return active != null;
    }

    public static void tick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.world == null || !HeartboundConfig.get().cutscenes) {
            active = null;
            return;
        }
        CompanionEntity found = null;
        for (Entity e : mc.world.getEntities()) {
            if (e instanceof CompanionEntity c && p.getUuid().equals(c.getOwnerUuid())
                    && c.getAnim().cutscene() && c.squaredDistanceTo(p) < 6 * 6) {
                found = c;
                break;
            }
        }
        if (found != null && (active != found || found.clientAnimStart != startAge)) {
            boolean continuing = active == found && outTicks == 0;
            active = found;
            anim = found.getAnim();
            startAge = found.clientAnimStart;
            skipSent = false;
            if (!continuing) side = chooseSide(mc, found);
        } else if (found == null && active != null) {
            // Сцена кончилась. Если камера уже сама вернулась к игроку (сцена доиграла до конца),
            // второй «выезд» не нужен — иначе камера на миг прыгает обратно в кат-сцену.
            float w = weight(1f);
            active = null;
            outTicks = w <= 0.02f ? 0 : Math.max(1, Math.round(BLEND * 20 * w));
            if (outTicks == 0) lastCam = null;
        }
        if (outTicks > 0 && active == null) outTicks--;

        if (active != null) {
            // игрок смотрит на спутника (или туда же, куда он)
            float want = switch (anim.layout) {
                case BESIDE, BACK -> active.getYaw();
                default -> yawTo(p.getPos(), active.getPos());
            };
            float y = p.getYaw() + MathHelper.wrapDegrees(want - p.getYaw()) * 0.5f;
            p.setYaw(y);
            p.setHeadYaw(y);
            p.setBodyYaw(y);
            p.setPitch(p.getPitch() * 0.5f);
            if (mc.options.sneakKey.isPressed() && !skipSent && ClientPlayNetworking.canSend(Net.ActionPayload.ID)) {
                skipSent = true;
                ClientPlayNetworking.send(new Net.ActionPayload(active.getId(), "stop_anim", ""));
            }
        }
    }

    /** С какой стороны поставить камеру: где не мешают стены. */
    private static float chooseSide(MinecraftClient mc, CompanionEntity c) {
        ClientPlayerEntity p = mc.player;
        for (float s : new float[]{1f, -1f}) {
            Vec3d[] cam = compute(p.getPos(), c.getPos(), c.getAnim(), 0f, s, c);
            if (clear(mc, cam[1], cam[0])) return s;
        }
        return 1f;
    }

    private static boolean clear(MinecraftClient mc, Vec3d from, Vec3d to) {
        HitResult hit = mc.world.raycast(new RaycastContext(from, to, RaycastContext.ShapeType.VISUAL, RaycastContext.FluidHandling.NONE, mc.player));
        return hit.getType() == HitResult.Type.MISS;
    }

    static float yawTo(Vec3d from, Vec3d to) {
        return (float) Math.toDegrees(Math.atan2(-(to.x - from.x), to.z - from.z));
    }

    /** [позиция камеры, точка, куда смотреть]. */
    private static Vec3d[] compute(Vec3d pp, Vec3d cp, Anim a, float t, float side, CompanionEntity c) {
        Vec3d mid = pp.add(cp).multiply(0.5);
        Vec3d axis = new Vec3d(cp.x - pp.x, 0, cp.z - pp.z);
        if (axis.lengthSquared() < 0.04) axis = Vec3d.fromPolar(0, c.getYaw());
        axis = axis.normalize();
        Vec3d perp = new Vec3d(-axis.z, 0, axis.x).multiply(side);
        Vec3d forward = Vec3d.fromPolar(0, c.getYaw());
        double focusY = a == Anim.STARGAZE ? 0.35 : a == Anim.SIT_TOGETHER ? 0.75 : 1.15;
        Vec3d focus = mid.add(0, focusY, 0);
        Vec3d cam;
        switch (a.cam) {
            case ORBIT -> {
                double ang = Math.toRadians(-20 + t * 24) * side;
                Vec3d dir = rotate(perp, ang);
                cam = focus.add(dir.multiply(3.3)).add(0, 0.55, 0);
            }
            case TOP -> cam = focus.add(perp.multiply(0.5)).add(forward.multiply(0.9)).add(0, 4.2, 0);
            case FRONT -> cam = focus.add(forward.multiply(3.4)).add(perp.multiply(0.6)).add(0, 0.45, 0);
            default -> { // SIDE: камера сбоку, медленно наезжает
                double ang = Math.toRadians(-14 + Math.min(t, 6) * 3) * side;
                Vec3d dir = rotate(perp, ang);
                cam = focus.add(dir.multiply(3.1 - Math.min(t, 5) * 0.1)).add(0, 0.3, 0);
            }
        }
        return new Vec3d[]{cam, focus};
    }

    private static Vec3d rotate(Vec3d v, double ang) {
        double cs = Math.cos(ang), sn = Math.sin(ang);
        return new Vec3d(v.x * cs - v.z * sn, 0, v.x * sn + v.z * cs);
    }

    /** Сила кат-сцены 0..1 (въезд/выезд камеры). */
    public static float weight(float tickDelta) {
        if (active == null) {
            if (outTicks <= 0) return 0;
            return Clip01((outTicks - tickDelta) / (BLEND * 20));
        }
        float t = (active.age + tickDelta - startAge) / 20f;
        float w = Clip01(t / BLEND);
        if (anim.duration > 0) {
            float left = (anim.duration - (active.age + tickDelta - startAge)) / 20f;
            w = Math.min(w, Clip01(left / BLEND));
        }
        return w;
    }

    private static float Clip01(float x) {
        x = MathHelper.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    private static Vec3d lastCam, lastFocus;

    /**
     * Позиция и поворот камеры кат-сцены, смешанные с обычной камерой.
     * @return null — кат-сцены нет; иначе {x,y,z,yaw,pitch}.
     */
    public static double[] camera(MinecraftClient mc, Vec3d vanillaPos, float vanillaYaw, float vanillaPitch, float tickDelta) {
        float w = weight(tickDelta);
        lastWeight = w;
        if (w <= 0.001f || mc.player == null) return null;
        Vec3d cam, focus;
        if (active != null) {
            Vec3d pp = mc.player.getLerpedPos(tickDelta);
            Vec3d cp = active.getLerpedPos(tickDelta);
            float t = (active.age + tickDelta - startAge) / 20f;
            Vec3d[] r = compute(pp, cp, anim, t, side, active);
            cam = r[0];
            focus = r[1];
            HitResult hit = mc.world.raycast(new RaycastContext(focus, cam, RaycastContext.ShapeType.VISUAL, RaycastContext.FluidHandling.NONE, mc.player));
            if (hit.getType() != HitResult.Type.MISS) {
                Vec3d d = cam.subtract(focus).normalize();
                cam = hit.getPos().subtract(d.multiply(0.25));
            }
            lastCam = cam;
            lastFocus = focus;
        } else {
            if (lastCam == null) return null;
            cam = lastCam;
            focus = lastFocus;
        }
        Vec3d dir = focus.subtract(cam);
        double horiz = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
        float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
        float pitch = (float) Math.toDegrees(-Math.atan2(dir.y, horiz));
        Vec3d pos = vanillaPos.lerp(cam, w);
        float y = vanillaYaw + MathHelper.wrapDegrees(yaw - vanillaYaw) * w;
        float pt = MathHelper.lerp(w, vanillaPitch, pitch);
        return new double[]{pos.x, pos.y, pos.z, y, pt};
    }

    /** Чёрные полосы сверху и снизу. */
    public static void renderBars(DrawContext ctx, float tickDelta) {
        float w = Math.max(lastWeight, weight(tickDelta));
        if (w <= 0) return;
        int h = ctx.getScaledWindowHeight(), wd = ctx.getScaledWindowWidth();
        int bar = (int) (h * 0.11f * w);
        ctx.fill(0, 0, wd, bar, 0xFF000000);
        ctx.fill(0, h - bar, wd, h, 0xFF000000);
        if (active != null && w > 0.9f) {
            var tr = MinecraftClient.getInstance().textRenderer;
            String hint = Lang.ui("ui.cutscene.skip");
            ctx.drawText(tr, hint, wd - tr.getWidth(hint) - 6, (bar - 8) / 2, 0xFF7A7A8A, false);
            String speech = active.getSpeech();
            if (!speech.isEmpty() && !"…".equals(speech)) {
                boolean thought = CompanionEntity.isThought(speech);
                var txt = net.minecraft.text.Text.literal(CompanionEntity.speechText(speech));
                if (thought) txt = txt.formatted(net.minecraft.util.Formatting.ITALIC);
                var lines = tr.wrapLines(txt, wd - 60);
                int y = h - bar + (bar - lines.size() * 10) / 2;
                for (var l : lines) {
                    ctx.drawCenteredTextWithShadow(tr, l, wd / 2, y, active.getPersona().rgb);
                    y += 10;
                }
            }
        }
    }
}
