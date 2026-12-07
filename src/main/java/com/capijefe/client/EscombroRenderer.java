package com.capijefe.client;

import com.capijefe.EscombroEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;

public class EscombroRenderer extends EntityRenderer<EscombroEntity> {
    private final BlockRenderDispatcher bloques;

    public EscombroRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        bloques = ctx.getBlockRenderDispatcher();
    }

    @Override
    public void render(EscombroEntity e, float yaw, float parcial, PoseStack pila, MultiBufferSource buffer, int luz) {
        float s = e.getEscala(), giro = (e.tickCount + parcial) * 12;
        pila.pushPose();
        pila.translate(0, s / 2, 0);
        pila.mulPose(Axis.YP.rotationDegrees(giro));
        pila.mulPose(Axis.XP.rotationDegrees(giro * 0.7f));
        pila.scale(s, s, s);
        pila.translate(-0.5, -0.5, -0.5);
        bloques.renderSingleBlock(e.getBloque(), pila, buffer, luz, OverlayTexture.NO_OVERLAY);
        pila.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(EscombroEntity e) { return TextureAtlas.LOCATION_BLOCKS; }
}
