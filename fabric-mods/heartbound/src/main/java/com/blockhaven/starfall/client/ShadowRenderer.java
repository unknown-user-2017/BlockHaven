package com.blockhaven.starfall.client;

import com.blockhaven.starfall.saga.ShadowEntity;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.feature.EyesFeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

/** Тень Тишины: огромный тёмный силуэт со звёздной пылью на теле и светящимися глазами. */
public class ShadowRenderer extends BipedEntityRenderer<ShadowEntity, BipedEntityModel<ShadowEntity>> {
    private static final Identifier TEX = Identifier.of("starfall", "textures/entity/shadow.png");
    private static final RenderLayer EYES = RenderLayer.getEyes(Identifier.of("starfall", "textures/entity/shadow_eyes.png"));

    public ShadowRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new BipedEntityModel<>(ctx.getPart(EntityModelLayers.ZOMBIE)), 0.9f);
        addFeature(new EyesFeatureRenderer<>(this) {
            @Override public RenderLayer getEyesTexture() { return EYES; }
        });
    }

    @Override
    protected void scale(ShadowEntity e, MatrixStack m, float tickDelta) {
        m.scale(1.45f, 1.45f, 1.45f);
    }

    @Override
    public Identifier getTexture(ShadowEntity e) { return TEX; }
}
