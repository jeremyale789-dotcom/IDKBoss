package com.capijefe.client;

import com.capijefe.CapiJefe;
import com.capijefe.CapibaraEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Cuando el jefe agarra a alguien, se ve tendido, sujeto por las manos y los pies entre los dos puños. */
@Mod.EventBusSubscriber(modid = CapiJefe.ID, value = Dist.CLIENT)
public class AgarreRender {
    private static CapibaraEntity jefe(RenderPlayerEvent e) {
        return e.getEntity().getVehicle() instanceof CapibaraEntity c && c.estado() == CapibaraEntity.AGARRE ? c : null;
    }

    @SubscribeEvent
    public static void antes(RenderPlayerEvent.Pre e) {
        CapibaraEntity c = jefe(e);
        if (c == null) return;
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        ps.translate(0, 0.9, 0);
        ps.mulPose(Axis.YP.rotationDegrees(-c.yBodyRot)); // ejes del jefe
        ps.mulPose(Axis.ZP.rotationDegrees(90));          // tendido de lado a lado, entre sus puños
        ps.mulPose(Axis.XP.rotationDegrees((float) Math.sin(e.getEntity().tickCount * 0.35) * 6f)); // forcejea
        ps.translate(0, -0.9, 0);
    }

    @SubscribeEvent
    public static void despues(RenderPlayerEvent.Post e) {
        if (jefe(e) != null) e.getPoseStack().popPose();
    }
}
