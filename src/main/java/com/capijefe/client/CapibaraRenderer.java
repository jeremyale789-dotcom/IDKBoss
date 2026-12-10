package com.capijefe.client;

import com.capijefe.CapiJefe;
import com.capijefe.CapibaraEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class CapibaraRenderer extends MobRenderer<CapibaraEntity, CapibaraModel> {
    private static final ResourceLocation TEXTURA =
            ResourceLocation.fromNamespaceAndPath(CapiJefe.ID, "textures/entity/capibara.png");

    public CapibaraRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new CapibaraModel(ctx.bakeLayer(CapibaraModel.CAPA)), 2.0f);
    }

    private static final ResourceLocation ROSA =
            ResourceLocation.fromNamespaceAndPath(CapiJefe.ID, "textures/entity/capibara_rosa.png");

    @Override
    public ResourceLocation getTextureLocation(CapibaraEntity e) { return e.esClon() ? ROSA : TEXTURA; }
}
