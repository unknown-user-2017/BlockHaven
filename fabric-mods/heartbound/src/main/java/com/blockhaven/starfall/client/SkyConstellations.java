package com.blockhaven.starfall.client;

import com.blockhaven.starfall.Constellations;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Зажжённые созвездия на ночном небе: золотые звёзды и тонкие линии между ними. */
public final class SkyConstellations {
    private SkyConstellations() {}

    private static final float DIST = 100f, SCALE = 9f;

    public static void render(WorldRenderContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        int lit = StarfallClient.constellations;
        if (lit <= 0 || mc.world == null || !mc.world.getDimension().hasSkyLight() || mc.world.getRegistryKey() != net.minecraft.world.World.OVERWORLD) return;
        float delta = ctx.tickCounter().getTickDelta(true);
        float bright = mc.world.getStarBrightness(delta) * (1f - mc.world.getRainGradient(delta));
        if (bright < 0.03f) return;
        bright = Math.min(1f, bright * 1.6f);

        Matrix4f m = new Matrix4f(ctx.positionMatrix());
        Tessellator tes = Tessellator.getInstance();
        BufferBuilder buf = tes.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        long time = mc.world.getTime();
        for (int ci = 0; ci < Math.min(lit, Constellations.ALL.size()); ci++) {
            var c = Constellations.ALL.get(ci);
            double az = Math.toRadians(c.az()), el = Math.toRadians(c.el());
            Vector3f dir = new Vector3f((float) (Math.sin(az) * Math.cos(el)), (float) Math.sin(el), (float) (-Math.cos(az) * Math.cos(el)));
            Vector3f right = new Vector3f(dir).cross(0, 1, 0);
            if (right.lengthSquared() < 1e-4) right.set(1, 0, 0);
            right.normalize();
            Vector3f up = new Vector3f(right).cross(dir).normalize();
            Vector3f[] pts = new Vector3f[c.points().length];
            for (int i = 0; i < pts.length; i++) {
                float[] p = c.points()[i];
                pts[i] = new Vector3f(dir).mul(DIST).add(new Vector3f(right).mul(p[0] * SCALE)).add(new Vector3f(up).mul(p[1] * SCALE));
            }
            int la = (int) (bright * 110);
            for (int[] l : c.lines()) line(buf, m, pts[l[0]], pts[l[1]], dir, 0.12f, 255, 200, 110, la);
            for (int i = 0; i < pts.length; i++) {
                float tw = 0.8f + 0.2f * (float) Math.sin((time + i * 37 + ci * 91) * 0.11);
                star(buf, m, pts[i], right, up, 0.9f * tw, 255, 240, 190, (int) (bright * 255 * tw));
                star(buf, m, pts[i], right, up, 2.2f * tw, 255, 190, 80, (int) (bright * 60));
            }
        }
        var built = buf.endNullable();
        if (built == null) return;
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SrcFactor.SRC_ALPHA, com.mojang.blaze3d.platform.GlStateManager.DstFactor.ONE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.identity();
        RenderSystem.applyModelViewMatrix();
        Matrix4f oldProj = RenderSystem.getProjectionMatrix();
        var sorter = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(ctx.projectionMatrix(), sorter);
        BufferRenderer.drawWithGlobalProgram(built);
        RenderSystem.setProjectionMatrix(oldProj, sorter);
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static void star(BufferBuilder b, Matrix4f m, Vector3f c, Vector3f right, Vector3f up, float s, int r, int g, int bl, int a) {
        // ромбик-«искра»
        b.vertex(m, c.x + up.x * s, c.y + up.y * s, c.z + up.z * s).color(r, g, bl, a);
        b.vertex(m, c.x + right.x * s * 0.45f, c.y + right.y * s * 0.45f, c.z + right.z * s * 0.45f).color(r, g, bl, a);
        b.vertex(m, c.x - up.x * s, c.y - up.y * s, c.z - up.z * s).color(r, g, bl, a);
        b.vertex(m, c.x - right.x * s * 0.45f, c.y - right.y * s * 0.45f, c.z - right.z * s * 0.45f).color(r, g, bl, a);
        b.vertex(m, c.x + right.x * s, c.y + right.y * s, c.z + right.z * s).color(r, g, bl, a);
        b.vertex(m, c.x + up.x * s * 0.45f, c.y + up.y * s * 0.45f, c.z + up.z * s * 0.45f).color(r, g, bl, a);
        b.vertex(m, c.x - right.x * s, c.y - right.y * s, c.z - right.z * s).color(r, g, bl, a);
        b.vertex(m, c.x - up.x * s * 0.45f, c.y - up.y * s * 0.45f, c.z - up.z * s * 0.45f).color(r, g, bl, a);
    }

    private static void line(BufferBuilder b, Matrix4f m, Vector3f p, Vector3f q, Vector3f dir, float w, int r, int g, int bl, int a) {
        Vector3f d = new Vector3f(q).sub(p);
        Vector3f side = new Vector3f(d).cross(dir).normalize().mul(w);
        b.vertex(m, p.x + side.x, p.y + side.y, p.z + side.z).color(r, g, bl, a);
        b.vertex(m, q.x + side.x, q.y + side.y, q.z + side.z).color(r, g, bl, a);
        b.vertex(m, q.x - side.x, q.y - side.y, q.z - side.z).color(r, g, bl, a);
        b.vertex(m, p.x - side.x, p.y - side.y, p.z - side.z).color(r, g, bl, a);
    }
}
