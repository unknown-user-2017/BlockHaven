package com.blockhaven.heartbound.client;

import com.blockhaven.heartbound.Anim;
import com.blockhaven.heartbound.CompanionEntity;
import com.blockhaven.heartbound.Lang;
import com.blockhaven.heartbound.Persona;
import com.blockhaven.heartbound.client.anim.Clips;
import com.blockhaven.heartbound.client.anim.CompanionAnimator;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.model.ModelPart;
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

/** Спутники рисуются моделью игрока со своим скином, умеют сидеть, обниматься и говорить облачками. */
public class CompanionRenderer extends BipedEntityRenderer<CompanionEntity, PlayerEntityModel<CompanionEntity>> {
    private final Persona persona;
    private final CompanionModel slimModel;
    private final CompanionModel wideModel;

    public CompanionRenderer(EntityRendererFactory.Context ctx, Persona persona) {
        super(ctx, new CompanionModel(ctx.getPart(EntityModelLayers.PLAYER_SLIM), true), 0.5f);
        this.persona = persona;
        this.slimModel = (CompanionModel) this.model;
        this.wideModel = new CompanionModel(ctx.getPart(EntityModelLayers.PLAYER), false);
    }

    @Override
    public Identifier getTexture(CompanionEntity entity) {
        return SkinManager.texture(persona);
    }

    /** true, пока спутник рисуется портретом в окне — без облачка и имени. */
    public static boolean inGui = false;

    @Override
    public void render(CompanionEntity entity, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider vcp, int light) {
        this.model = persona.slim() ? slimModel : wideModel;
        if (entity.isInvisible()) return;
        matrices.push();
        if (entity.isInSittingPose()) matrices.translate(0.0, -0.55, 0.0);
        super.render(entity, yaw, tickDelta, matrices, vcp, light);
        if (!inGui && !Cutscene.isStar(entity, tickDelta)) renderSpeech(entity, tickDelta, matrices, vcp, light);
        matrices.pop();
    }

    @Override
    protected void setupTransforms(CompanionEntity entity, MatrixStack matrices, float animationProgress, float bodyYaw, float tickDelta, float scale) {
        super.setupTransforms(entity, matrices, animationProgress, bodyYaw, tickDelta, scale);
        float swim = MathHelper.lerp(tickDelta, entity.clientSwimPrev, entity.clientSwim);
        if (swim > 0) {
            // как игрок вплавь: тело ложится на воду
            matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_X.rotationDegrees(-85f * swim));
            matrices.translate(0.0f, -1.0f * swim, 0.3f * swim);
        }
        CompanionAnimator.root(matrices, entity, entity.age + tickDelta, entity.limbAnimator.getSpeed(tickDelta));
    }

    @Override
    protected void renderLabelIfPresent(CompanionEntity entity, Text text, MatrixStack matrices, VertexConsumerProvider vcp, int light, float tickDelta) {
        if (inGui || Cutscene.isStar(entity, tickDelta)) return;
        Text name = entity.hasCustomName() ? text
                : Text.literal(persona.name(Lang.client())).formatted(persona.color);
        super.renderLabelIfPresent(entity, name, matrices, vcp, light, tickDelta);
    }

    /** Облачко с репликой над головой. */
    private void renderSpeech(CompanionEntity entity, float tickDelta, MatrixStack matrices, VertexConsumerProvider vcp, int light) {
        String speech = entity.getSpeech();
        if (speech.isEmpty()) return;
        float age = entity.age - entity.clientSpeechStart + tickDelta;
        boolean thinking = "…".equals(speech);
        boolean thought = CompanionEntity.isThought(speech);
        speech = CompanionEntity.speechText(speech);
        float duration = thinking ? Float.MAX_VALUE : MathHelper.clamp(70 + speech.length() * 2.6f, 90, 300);
        if (age > duration || age < 0) return;
        if (this.dispatcher.getSquaredDistanceToCamera(entity) > 24 * 24) return;
        float alpha = thinking ? 1f : MathHelper.clamp((duration - age) / 15f, 0f, 1f) * MathHelper.clamp(age / 4f, 0f, 1f);
        if (alpha < 0.05f) return;

        TextRenderer tr = getTextRenderer();
        String shown = thinking ? ".".repeat(1 + (entity.age / 6) % 3) : speech;
        List<OrderedText> lines = thought
                ? tr.wrapLines(net.minecraft.text.Text.literal(shown).formatted(net.minecraft.util.Formatting.ITALIC), 170)
                : tr.wrapLines(StringVisitable.plain(shown), 170);
        if (lines.size() > 8) lines = lines.subList(0, 8);

        matrices.push();
        matrices.translate(0.0, entity.getHeight() + 0.8, 0.0);
        matrices.multiply(this.dispatcher.getRotation());
        matrices.scale(0.025f, -0.025f, 0.025f);
        Matrix4f m = matrices.peek().getPositionMatrix();
        int bg = ((int) (alpha * 0.7f * 255) << 24) | 0x1A0F2A;
        int a = Math.max(5, (int) (alpha * 255));
        int color = (a << 24) | (thought ? 0xC8C0DC : 0xFFFFFF);
        int accent = (a << 24) | persona.rgb;
        int n = lines.size();
        for (int i = 0; i < n; i++) {
            OrderedText line = lines.get(i);
            float x = -tr.getWidth(line) / 2f;
            float y = (i - n) * 10f;
            // как у табличек с именем: фон + полупрозрачный текст сквозь стены, потом чёткий текст
            tr.draw(line, x, y, (Math.min(a, 0x30) << 24) | 0xFFFFFF, false, m, vcp, TextRenderer.TextLayerType.SEE_THROUGH, bg, light);
            tr.draw(line, x, y, thinking ? accent : color, false, m, vcp, TextRenderer.TextLayerType.NORMAL, 0, light);
        }
        // маленький «хвостик» облачка
        String tail = thought ? "°" : "▼"; // у мысли — пузырьки
        float tx = -tr.getWidth(tail) / 2f;
        tr.draw(tail, tx, 0f, (Math.min(a, 0x30) << 24) | (persona.rgb & 0xFFFFFF), false, m, vcp, TextRenderer.TextLayerType.SEE_THROUGH, 0, light);
        tr.draw(tail, tx, 0f, accent, false, m, vcp, TextRenderer.TextLayerType.NORMAL, 0, light);
        matrices.pop();
    }

    /** Модель игрока, которая умеет сидеть и принимать позы анимаций. */
    public static class CompanionModel extends PlayerEntityModel<CompanionEntity> {
        CompanionModel(ModelPart root, boolean slim) {
            super(root, slim);
        }

        @Override
        public void setAngles(CompanionEntity entity, float limbAngle, float limbDistance, float animationProgress, float headYaw, float headPitch) {
            this.riding = entity.isInSittingPose() || entity.hasVehicle();
            Clips.resetPivots(this);
            float ticks = animationProgress - entity.age;
            this.leaningPitch = MathHelper.lerp(MathHelper.clamp(ticks, 0f, 1f), entity.clientSwimPrev, entity.clientSwim); // гребки руками
            super.setAngles(entity, limbAngle, limbDistance, animationProgress, headYaw, headPitch);
            CompanionAnimator.pose(this, entity, animationProgress, limbDistance);
        }
    }
}
