package com.capijefe.client;

import com.capijefe.CapiJefe;
import com.capijefe.CapibaraEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;

/**
 * Cuando el jefe agarra a alguien, se ve tendido de lado a lado: una mano del jefe lo sujeta por la cabeza
 * y la otra por los pies. La orientación depende solo del jefe (no del giro de cámara del jugador).
 */
@Mod.EventBusSubscriber(modid = CapiJefe.ID, value = Dist.CLIENT)
public class AgarreRender {
    private static float yb, ybo, yh, yho, xr, xro;
    private static boolean activo;

    private static CapibaraEntity jefe(Player p) {
        return p.getVehicle() instanceof CapibaraEntity c && c.estado() == CapibaraEntity.AGARRE ? c : null;
    }

    @SubscribeEvent
    public static void antes(RenderPlayerEvent.Pre e) {
        Player p = e.getEntity();
        CapibaraEntity c = jefe(p);
        if (c == null) return;
        activo = true;
        // el cuerpo del jugador sigue al del jefe mientras se dibuja
        yb = p.yBodyRot; ybo = p.yBodyRotO; yh = p.yHeadRot; yho = p.yHeadRotO; xr = p.getXRot(); xro = p.xRotO;
        p.yBodyRot = c.yBodyRot; p.yBodyRotO = c.yBodyRotO;
        p.yHeadRot = c.yBodyRot; p.yHeadRotO = c.yBodyRotO;
        p.setXRot(0); p.xRotO = 0;
        float theta = (float) Math.toRadians(180f - Mth.rotLerp(e.getPartialTick(), c.yBodyRotO, c.yBodyRot));
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        ps.translate(0, 0.9, 0); // gira alrededor del centro del cuerpo
        float forcejeo = (float) Math.sin(p.tickCount * 0.3) * 0.05f;
        ps.mulPose(new Quaternionf(new AxisAngle4f((float) Math.toRadians(90) + forcejeo, (float) Math.sin(theta), 0f, (float) Math.cos(theta))));
        ps.translate(0, -0.9, 0);
    }

    @SubscribeEvent
    public static void despues(RenderPlayerEvent.Post e) {
        if (!activo) return;
        activo = false;
        Player p = e.getEntity();
        p.yBodyRot = yb; p.yBodyRotO = ybo; p.yHeadRot = yh; p.yHeadRotO = yho; p.setXRot(xr); p.xRotO = xro;
        e.getPoseStack().popPose();
    }
}
