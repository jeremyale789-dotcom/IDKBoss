package com.capijefe.client;

import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** Un tramo de la música de combate (sin atenuación por distancia, volumen bajo). */
public class MusicaJefe extends AbstractTickableSoundInstance {
    public MusicaJefe(SoundEvent sonido, float volumen) {
        super(sonido, SoundSource.MUSIC, SoundInstance.createUnseededRandom());
        this.looping = false;
        this.delay = 0;
        this.volume = volumen;
        this.relative = true;
        this.attenuation = SoundInstance.Attenuation.NONE;
    }

    @Override
    public void tick() { }

    public void parar() { stop(); }
}
