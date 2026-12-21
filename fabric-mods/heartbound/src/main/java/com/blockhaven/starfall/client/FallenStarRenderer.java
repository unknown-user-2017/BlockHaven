package com.blockhaven.starfall.client;

import com.blockhaven.starfall.FallenStarBlock;
import com.blockhaven.starfall.StarfallMod;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Упавшая звезда — объёмная пятиконечная звезда: светится, медленно вращается и покачивается, вокруг ореол. */
public class FallenStarRenderer implements BlockEntityRenderer<FallenStarBlock.Entity> {
    private static final Identifier BODY = Identifier.of(StarfallMod.MOD_ID, "textures/entity/star_body.png");
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final int POINTS = 5;
    private static final float R = 0.42f, r = 0.18f, DEPTH = 0.13f;

    public FallenStarRenderer(BlockEntityRendererFactory.Context ctx) {}

    @Override
    public void render(FallenStarBlock.Entity entity, float tickDelta, MatrixStack matrices, VertexConsumerProvider consumers, int light, int overlay) {
        long seed = entity.getPos().asLong();
        float t = (entity.getWorld() == null ? 0 : entity.getWorld().getTime() % 24000L) + tickDelta;
        float phase = (seed % 360 + 360) % 360;

        matrices.push();
        matrices.translate(0.5, 0.55 + Math.sin((t + phase) * 0.06) * 0.06, 0.5);
        // ореол — всегда лицом к камере
        matrices.push();
        matrices.multiply(MinecraftClient.getInstance().gameRenderer.getCamera().getRotation());
        float pulse = 0.85f + 0.15f * (float) Math.sin((t + phase) * 0.15);
        halo(matrices, consumers.getBuffer(RenderLayer.getLightning()), 0.95f * pulse, 0.55f);
        halo(matrices, consumers.getBuffer(RenderLayer.getLightning()), 0.5f * pulse, 0.6f);
        matrices.pop();

        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((t + phase) * 1.6f));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) Math.sin((t + phase) * 0.03) * 12f));
        star(matrices, consumers.getBuffer(RenderLayer.getEntityCutoutNoCull(BODY)));
        matrices.pop();
    }

    private static void star(MatrixStack matrices, VertexConsumer vc) {
        MatrixStack.Entry e = matrices.peek();
        Matrix4f m = e.getPositionMatrix();
        int n = POINTS * 2;
        float[] xs = new float[n], ys = new float[n];
        for (int i = 0; i < n; i++) {
            double a = Math.PI / 2 + i * Math.PI / POINTS;
            float rad = (i % 2 == 0) ? R : r;
            xs[i] = (float) Math.cos(a) * rad;
            ys[i] = (float) Math.sin(a) * rad;
        }
        for (int side = -1; side <= 1; side += 2) {
            Vector3f c = new Vector3f(0, 0, side * DEPTH);
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                Vector3f a = new Vector3f(xs[i], ys[i], 0), b = new Vector3f(xs[j], ys[j], 0);
                if (side < 0) { Vector3f tmp = a; a = b; b = tmp; }
                Vector3f nrm = new Vector3f(a).sub(c).cross(new Vector3f(b).sub(c)).normalize();
                float ua = isTip(a) ? 1f : 0.55f, ub = isTip(b) ? 1f : 0.55f;
                vertex(vc, m, e, c, 0f, nrm);
                vertex(vc, m, e, a, ua, nrm);
                vertex(vc, m, e, b, ub, nrm);
                vertex(vc, m, e, b, ub, nrm);
            }
        }
    }

    private static boolean isTip(Vector3f v) {
        return v.x * v.x + v.y * v.y > (R * R + r * r) / 2;
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, MatrixStack.Entry e, Vector3f p, float u, Vector3f n) {
        vc.vertex(m, p.x, p.y, p.z).color(255, 255, 255, 255).texture(u * 0.99f, 0.5f)
                .overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, n.x, n.y, n.z);
    }

    /** Мягкое свечение: веер треугольников, в центре ярко, к краю прозрачно. */
    private static void halo(MatrixStack matrices, VertexConsumer vc, float size, float alpha) {
        Matrix4f m = matrices.peek().getPositionMatrix();
        int seg = 16;
        int ca = (int) (alpha * 255);
        for (int i = 0; i < seg; i++) {
            double a0 = i * Math.PI * 2 / seg, a1 = (i + 1) * Math.PI * 2 / seg;
            vc.vertex(m, 0, 0, 0).color(255, 220, 120, ca);
            vc.vertex(m, (float) Math.cos(a0) * size, (float) Math.sin(a0) * size, 0).color(255, 170, 40, 0);
            vc.vertex(m, (float) Math.cos(a1) * size, (float) Math.sin(a1) * size, 0).color(255, 170, 40, 0);
            vc.vertex(m, 0, 0, 0).color(255, 220, 120, ca);
            // обратная сторона, чтобы не зависеть от отсечения граней
            vc.vertex(m, 0, 0, 0).color(255, 220, 120, ca);
            vc.vertex(m, (float) Math.cos(a1) * size, (float) Math.sin(a1) * size, 0).color(255, 170, 40, 0);
            vc.vertex(m, (float) Math.cos(a0) * size, (float) Math.sin(a0) * size, 0).color(255, 170, 40, 0);
            vc.vertex(m, 0, 0, 0).color(255, 220, 120, ca);
        }
    }

    @Override
    public boolean rendersOutsideBoundingBox(FallenStarBlock.Entity entity) {
        return true;
    }

    @Override
    public int getRenderDistance() {
        return 128;
    }
}
