package com.capijefe.client;

import com.capijefe.CapiJefe;
import com.capijefe.SlimeJugadorEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;

public class SlimeJugadorRenderer extends HumanoidMobRenderer<SlimeJugadorEntity, HumanoidModel<SlimeJugadorEntity>> {
    private static final ResourceLocation TEXTURA =
            ResourceLocation.fromNamespaceAndPath(CapiJefe.ID, "textures/entity/slime_jugador.png");

    public SlimeJugadorRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER)), 0.5f);
        addLayer(new HumanoidArmorLayer<>(this,
                new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
                ctx.getModelManager()));
    }

    @Override
    public ResourceLocation getTextureLocation(SlimeJugadorEntity e) { return TEXTURA; }
}
