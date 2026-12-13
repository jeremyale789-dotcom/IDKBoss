package com.capijefe.client;

import com.capijefe.CapiJefe;
import com.capijefe.CapibaraEntity;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.CustomizeGuiOverlayEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Barra de vida del jefe: un hexágono con su cara y una barra de arcoíris hecha de gemas.
 * Primero aparece solo la cara en el hexágono y después la barra sale hacia la derecha.
 */
@Mod.EventBusSubscriber(modid = CapiJefe.ID, value = Dist.CLIENT)
public class BarraJefeHud {
    private static ResourceLocation tex(String n) { return ResourceLocation.fromNamespaceAndPath(CapiJefe.ID, n); }
    private static final ResourceLocation HEX = tex("textures/gui/hexagono.png");
    private static final ResourceLocation LLENA = tex("textures/gui/barra_llena.png");
    private static final ResourceLocation VACIA = tex("textures/gui/barra_vacia.png");
    private static final ResourceLocation BRILLO = tex("textures/gui/brillo.png");
    private static final ResourceLocation CARA = tex("textures/entity/capibara.png");
    private static final int HEX_W = 60, HEX_H = 66, BAR_W = 260, BAR_H = 32;

    private static boolean visible;
    private static long inicio, sacudidaHasta, ultimoDibujo;
    private static float vidaAnterior = 1, vidaSuave = 1;

    /**
     * Quita la barra de vida normal de Minecraft para este jefe y dibuja la nuestra en su lugar.
     * (RenderGuiEvent ya no existe en Forge 1.21.1, así que se dibuja desde este evento.)
     */
    @SubscribeEvent
    public static void ocultarBarraNormal(CustomizeGuiOverlayEvent.BossEventProgress e) {
        if (!e.getBossEvent().getName().getString().contains("Señor Capibara")) return;
        e.setCanceled(true);
        dibujar(e.getGuiGraphics());
    }

    private static float salidaRebote(float x) { // la cara aparece con un pequeño rebote
        float c1 = 1.70158f, c3 = c1 + 1;
        return 1 + c3 * (float) Math.pow(x - 1, 3) + c1 * (float) Math.pow(x - 1, 2);
    }

    private static int px(float v) { return Math.max(1, Math.round(v)); }

    private static void dibujar(GuiGraphics g) {
        CapibaraEntity jefe = ClienteEventos.jefeEnCombate();
        long ahora = Util.getMillis();
        if (ahora - ultimoDibujo > 400) visible = false; // hubo una pausa: reinicia la animación de entrada
        ultimoDibujo = ahora;
        if (jefe == null) { visible = false; return; }
        if (!visible) { visible = true; inicio = ahora; vidaAnterior = 1; vidaSuave = 1; }
        float pct = Mth.clamp(jefe.getHealth() / jefe.getMaxHealth(), 0f, 1f);
        if (pct < vidaAnterior - 0.0005f) sacudidaHasta = ahora + 320;
        vidaAnterior = pct;
        vidaSuave += (pct - vidaSuave) * 0.07f;

        float k = Math.min(1f, (g.guiWidth() - 16) / (float) (HEX_W + BAR_W));
        int hw = Math.round(HEX_W * k), hh = Math.round(HEX_H * k), bw = Math.round(BAR_W * k), bh = Math.round(BAR_H * k);
        int x0 = (g.guiWidth() - (hw + bw - 2)) / 2, y0 = 6;
        int hcx = x0 + hw / 2, hcy = y0 + hh / 2;
        int sx = 0, sy = 0;
        if (ahora < sacudidaHasta) { // el jefe se sacude al recibir daño
            sx = Math.round((float) Math.sin(ahora * 0.11) * 2 * k);
            sy = Math.round((float) Math.cos(ahora * 0.13) * 1.5f * k);
        }

        float tHex = Mth.clamp((ahora - inicio) / 650f, 0f, 1f);
        float tBar = Mth.clamp((ahora - inicio - 700) / 750f, 0f, 1f);
        float s = salidaRebote(tHex);
        float p = 1 - (float) Math.pow(1 - tBar, 3); // la barra se corre hacia la derecha

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // ---- barra (detrás del hexágono, sale desde él) ----
        if (tBar > 0) {
            int bx = x0 + hw - Math.round(2 * k), by = hcy - bh / 2;
            int ox = Math.round(-(1 - p) * bw);
            g.enableScissor(bx, by - 2, bx + bw + 4, by + bh + 2);
            g.blit(VACIA, bx + ox, by, bw, bh, 0, 0, BAR_W, BAR_H, BAR_W, BAR_H);
            int wSuave = Math.round(vidaSuave * bw), wLleno = Math.round(pct * bw);
            if (wSuave > wLleno) { // lo que acaba de perder, en blanco
                g.setColor(1f, 1f, 1f, 0.45f);
                g.blit(LLENA, bx + ox, by, wSuave, bh, 0, 0, Math.round(vidaSuave * BAR_W), BAR_H, BAR_W, BAR_H);
                g.setColor(1f, 1f, 1f, 1f);
            }
            if (wLleno > 0) {
                g.blit(LLENA, bx + ox, by, wLleno, bh, 0, 0, Math.max(1, Math.round(pct * BAR_W)), BAR_H, BAR_W, BAR_H);
                g.enableScissor(bx + ox, by, bx + ox + wLleno, by + bh); // destello que recorre las gemas
                float pos = ((ahora / 14) % (BAR_W + 120)) - 60;
                g.setColor(1f, 1f, 1f, 0.55f);
                g.blit(BRILLO, bx + ox + Math.round(pos * k), by, Math.round(40 * k), bh, 0, 0, 40, 32, 40, 32);
                g.setColor(1f, 1f, 1f, 1f);
                g.disableScissor();
            }
            g.disableScissor();
            if (tBar > 0.85f) {
                Component nombre = Component.literal("Señor Capibara");
                g.drawString(Minecraft.getInstance().font, nombre,
                        bx + (bw - Minecraft.getInstance().font.width(nombre)) / 2, by + bh + 2, 0xFFFFFF, true);
            }
        }

        // ---- hexágono con la cara ----
        if (s > 0.02f) {
            int w = Math.max(2, Math.round(hw * s)), h = Math.max(2, Math.round(hh * s));
            g.blit(HEX, hcx - w / 2 + sx, hcy - h / 2 + sy, w, h, 0, 0, HEX_W, HEX_H, HEX_W, HEX_H);
            if (s > 0.35f) {
                float alfa = Mth.clamp((s - 0.35f) / 0.5f, 0f, 1f);
                float rojo = pct < 0.33f ? 0.62f : 1f; // enfurecido cuando le queda poca vida
                g.setColor(1f, rojo, rojo, alfa);
                float m = 2.1f * k * Math.min(s, 1f); // tamaño de un pixel de la textura en pantalla
                int fx = hcx - Math.round(9 * m) + sx, fy = hcy - Math.round(7 * m) + sy;
                g.blit(CARA, fx + Math.round(0.5f * m), fy - Math.round(5 * m), px(4 * m), px(5 * m), 119, 47, 4, 5, 256, 256);
                g.blit(CARA, fx + Math.round(13.5f * m), fy - Math.round(5 * m), px(4 * m), px(5 * m), 119, 47, 4, 5, 256, 256);
                g.blit(CARA, fx, fy, px(18 * m), px(16 * m), 18, 62, 18, 16, 256, 256);
                g.blit(CARA, fx + Math.round(2 * m), fy + Math.round(4 * m), px(14 * m), px(10 * m), 80, 52, 14, 10, 256, 256);
                g.setColor(1f, 1f, 1f, 1f);
            }
        }
        RenderSystem.disableBlend();
    }
}
