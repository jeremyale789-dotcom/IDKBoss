package com.capijefe.client;

import com.capijefe.CapiJefe;
import net.minecraft.client.renderer.entity.TntRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = CapiJefe.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClienteSetup {
    @SubscribeEvent
    public static void capas(EntityRenderersEvent.RegisterLayerDefinitions e) {
        e.registerLayerDefinition(CapibaraModel.CAPA, CapibaraModel::crear);
    }

    @SubscribeEvent
    public static void renders(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(CapiJefe.CAPIBARA.get(), CapibaraRenderer::new);
        e.registerEntityRenderer(CapiJefe.ESCOMBRO.get(), EscombroRenderer::new);
        e.registerEntityRenderer(CapiJefe.SLIME.get(), SlimeJugadorRenderer::new);
        e.registerEntityRenderer(CapiJefe.TNT.get(), TntRenderer::new);
    }
}
