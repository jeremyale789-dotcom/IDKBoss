package com.capijefe.client;

import com.capijefe.CapiJefe;
import com.capijefe.CapibaraEntity;
import com.capijefe.Sonidos;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** Música de combate y cámaras de la cinemática de entrada (todo del lado del cliente). */
@Mod.EventBusSubscriber(modid = CapiJefe.ID, value = Dist.CLIENT)
public class ClienteEventos {
    // Canción original: el inicio (0:00-0:31) suena una vez y luego se repite del 0:31 al 2:44.
    // Entre una vuelta y otra suena una voz del jefe para disimular el empalme.
    private static final int INTRO_TICKS = 620, LOOP_TICKS = 2660, SOLAPE = 2;
    private static final List<MusicaJefe> sonando = new ArrayList<>();
    private static int tMusica = -1, siguienteLoop, vozTurno;
    private static CapibaraEntity jefeCache;
    private static CapibaraEntity intro;
    private static boolean cinematica, guiAntes;
    private static Method setPosicion;
    private static Field separada;

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            jefeCache = null;
        } else if (jefeCache == null || !jefeCache.isAlive() || mc.player.tickCount % 4 == 0) {
            jefeCache = null;
            for (CapibaraEntity c : mc.level.getEntitiesOfClass(CapibaraEntity.class, mc.player.getBoundingBox().inflate(90)))
                if (c.isAlive()) { jefeCache = c; break; }
        }
        CapibaraEntity jefe = jefeCache;

        intro = jefe != null && jefe.estado() == CapibaraEntity.INTRO ? jefe : null;
        if (intro != null && !cinematica) {
            cinematica = true;
            guiAntes = mc.options.hideGui;
            mc.options.hideGui = true;
            mc.gameRenderer.setRenderHand(false);
        } else if (intro == null && cinematica) {
            cinematica = false;
            mc.options.hideGui = guiAntes;
            mc.gameRenderer.setRenderHand(true);
        }

        boolean combate = jefe != null && jefe.estado() != CapibaraEntity.ESPERA
                && jefe.estado() != CapibaraEntity.INTRO;
        if (combate) {
            if (mc.isPaused()) return;
            if (tMusica < 0) {
                tMusica = 0;
                siguienteLoop = INTRO_TICKS - SOLAPE;
                reproducir(mc, new MusicaJefe(Sonidos.MUSICA_INTRO.get(), 0.45f));
            } else tMusica++;
            if (tMusica >= siguienteLoop) {
                siguienteLoop += LOOP_TICKS - SOLAPE;
                reproducir(mc, new MusicaJefe(Sonidos.MUSICA_LOOP.get(), 0.45f));
                mc.getSoundManager().play(SimpleSoundInstance.forUI(
                        (vozTurno++ % 2 == 0 ? Sonidos.VOZ_AVISO1 : Sonidos.VOZ_AVISO2).get(), 1f, 0.9f));
            }
        } else if (tMusica >= 0) {
            for (MusicaJefe m : sonando) m.parar();
            sonando.clear();
            tMusica = -1;
        }
    }

    private static void reproducir(Minecraft mc, MusicaJefe m) {
        mc.getSoundManager().play(m);
        sonando.add(m);
        if (sonando.size() > 4) sonando.remove(0);
    }

    /** Durante la cinemática el jugador no se puede mover. */
    @SubscribeEvent
    public static void entrada(MovementInputUpdateEvent e) {
        if (intro == null) return;
        Input i = e.getInput();
        i.up = false;
        i.down = false;
        i.left = false;
        i.right = false;
        i.forwardImpulse = 0;
        i.leftImpulse = 0;
        i.jumping = false;
        i.shiftKeyDown = false;
    }

    /**
     * 1) todo desde lejos, 2) el jefe de espaldas (se voltea y habla),
     * 3) jugadores a la izquierda y jefe a la derecha. Al terminar vuelve la cámara normal.
     */
    @SubscribeEvent
    public static void camara(ViewportEvent.ComputeCameraAngles e) {
        CapibaraEntity b = intro;
        if (b == null) return;
        float t = (b.tickCount - b.inicioAnimacion) + (float) e.getPartialTick();
        Vec3 p = b.position(), cam, mira;
        if (t < CapibaraEntity.T_CAM2) {
            double k = t / CapibaraEntity.T_CAM2;
            cam = p.add(0, 13 - 1.5 * k, 54 - 6 * k);
            mira = p.add(0, 4, 0);
        } else if (t < CapibaraEntity.T_VOZ2) {
            double k = Mth.clamp((t - CapibaraEntity.T_CAM2) / (double) (CapibaraEntity.T_VOZ2 - CapibaraEntity.T_CAM2), 0, 1);
            cam = p.add(0, 4.4 - 0.5 * k, 10 - 1.5 * k);
            mira = p.add(0, 4.2, 0);
        } else {
            cam = p.add(15, 3.6, 6);
            mira = p.add(0, 3.2, 6);
        }
        double dx = mira.x - cam.x, dy = mira.y - cam.y, dz = mira.z - cam.z;
        e.setYaw((float) (Mth.atan2(-dx, dz) * 57.29578));
        e.setPitch((float) (-Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * 57.29578));
        mover(e.getCamera(), cam);
    }

    private static void mover(Camera camara, Vec3 pos) {
        try {
            if (setPosicion == null) {
                setPosicion = ObfuscationReflectionHelper.findMethod(Camera.class, "setPosition",
                        double.class, double.class, double.class);
                separada = ObfuscationReflectionHelper.findField(Camera.class, "detached");
            }
            setPosicion.invoke(camara, pos.x, pos.y, pos.z);
            separada.setBoolean(camara, true); // así se ve el cuerpo de los jugadores
        } catch (Exception ex) {
            // si falla, la cinemática se queda con la cámara normal
        }
    }
}
