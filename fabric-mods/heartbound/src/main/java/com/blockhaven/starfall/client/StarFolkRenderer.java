package com.blockhaven.starfall.client;

import com.blockhaven.heartbound.Lang;
import com.blockhaven.starfall.village.Folk;
import com.blockhaven.starfall.village.StarFolkEntity;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.OrderedText;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;

import java.util.List;

/** Жители звёздной деревни: модель игрока, свой скин у каждого, имя на языке игрока и облачко реплик. */
public class StarFolkRenderer extends BipedEntityRenderer<StarFolkEntity, PlayerEntityModel<StarFolkEntity>> {
    private final PlayerEntityModel<StarFolkEntity> slim, wide;

    public StarFolkRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new PlayerEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER), false), 0.5f);
        wide = model;
        slim = new PlayerEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER_SLIM), true);
    }

    static boolean slim(Folk f) {
        return f.slim();
    }

    @Override
    public Identifier getTexture(StarFolkEntity e) {
        int v = e.getVariant() % e.getKind().skins();
        return Identifier.of("starfall", "textures/entity/folk/" + e.getKind().id() + (v == 0 ? "" : "_" + v) + ".png");
    }

    @Override
    public void render(StarFolkEntity e, float yaw, float tickDelta, MatrixStack m, VertexConsumerProvider vcp, int light) {
        model = slim(e.getKind()) ? slim : wide;
        model.hat.visible = true;
        model.jacket.visible = true;
        model.leftSleeve.visible = model.rightSleeve.visible = true;
        model.leftPants.visible = model.rightPants.visible = true;
        super.render(e, yaw, tickDelta, m, vcp, light);
        if (!portrait) renderSpeech(e, tickDelta, m, vcp, light);
    }

    /** Пока рисуем портрет в окне разговора — без таблички с именем. */
    public static boolean portrait;

    @Override
    protected boolean hasLabel(StarFolkEntity e) {
        if (portrait) return false;
        return this.dispatcher.getSquaredDistanceToCamera(e) < (StarfallClient.marks.containsKey(e.getKind().id()) ? 32 * 32 : 12 * 12);
    }

    @Override
    protected void renderLabelIfPresent(StarFolkEntity e, Text text, MatrixStack m, VertexConsumerProvider vcp, int light, float tickDelta) {
        Text name = e.hasCustomName() ? text : Text.literal("✦ " + e.name(Lang.client())).withColor(e.getKind().rgb);
        Character mark = StarfallClient.marks.get(e.getKind().id());
        if (mark != null) {
            // метка задания: «!» — есть задание, «?» — можно сдать
            m.push();
            m.translate(0, 0.32, 0);
            // «!» — есть задание, «?» зелёный — можно сдать, «?» серый — задание взято, ещё собираешь
            super.renderLabelIfPresent(e, Text.literal(mark == '!' ? "!" : "?").formatted(net.minecraft.util.Formatting.BOLD)
                    .withColor(mark == '?' ? 0x7CFF7C : mark == '*' ? 0xC8C8C8 : 0xFFD84A), m, vcp, 0xF000F0, tickDelta);
            m.pop();
        }
        super.renderLabelIfPresent(e, name, m, vcp, light, tickDelta);
    }

    private void renderSpeech(StarFolkEntity e, float tickDelta, MatrixStack matrices, VertexConsumerProvider vcp, int light) {
        String speech = e.getSpeech();
        if (speech.isEmpty()) return;
        float age = e.age - e.clientSpeechStart + tickDelta;
        boolean thinking = "…".equals(speech);
        float duration = thinking ? 600 : MathHelper.clamp(70 + speech.length() * 2.6f, 90, 300);
        if (age > duration || age < 0) return;
        if (this.dispatcher.getSquaredDistanceToCamera(e) > 20 * 20) return;
        float alpha = thinking ? 1f : MathHelper.clamp((duration - age) / 15f, 0f, 1f) * MathHelper.clamp(age / 4f, 0f, 1f);
        if (alpha < 0.05f) return;
        TextRenderer tr = getTextRenderer();
        String shown = thinking ? ".".repeat(1 + (e.age / 6) % 3) : speech;
        List<OrderedText> lines = tr.wrapLines(StringVisitable.plain(shown), 160);
        if (lines.size() > 7) lines = lines.subList(0, 7);
        matrices.push();
        matrices.translate(0.0, e.getHeight() + 0.85, 0.0);
        matrices.multiply(this.dispatcher.getRotation());
        matrices.scale(0.025f, -0.025f, 0.025f);
        Matrix4f mat = matrices.peek().getPositionMatrix();
        int bg = ((int) (alpha * 0.7f * 255) << 24) | 0x101830;
        int a = Math.max(5, (int) (alpha * 255));
        int rgb = e.getKind().rgb;
        int n = lines.size();
        for (int i = 0; i < n; i++) {
            OrderedText line = lines.get(i);
            float x = -tr.getWidth(line) / 2f, y = (i - n) * 10f - 10f;
            tr.draw(line, x, y, (Math.min(a, 0x30) << 24) | 0xFFFFFF, false, mat, vcp, TextRenderer.TextLayerType.SEE_THROUGH, bg, light);
            tr.draw(line, x, y, (a << 24) | (thinking ? rgb : 0xFFFFFF), false, mat, vcp, TextRenderer.TextLayerType.NORMAL, 0, light);
        }
        float tx = -tr.getWidth("✦") / 2f;
        tr.draw("✦", tx, -10f, (a << 24) | rgb, false, mat, vcp, TextRenderer.TextLayerType.NORMAL, 0, light);
        matrices.pop();
    }
}
