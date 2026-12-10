package com.capijefe.client;

import com.capijefe.Sonidos;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;

/** Música de combate en bucle, sin atenuación por distancia y con volumen bajo. */
public class MusicaJefe extends AbstractTickableSoundInstance {
    public MusicaJefe() {
        super(Sonidos.MUSICA.get(), SoundSource.MUSIC, SoundInstance.createUnseededRandom());
        this.looping = true;
        this.delay = 0;
        this.volume = 0.45f;
        this.relative = true;
        this.attenuation = SoundInstance.Attenuation.NONE;
    }

    @Override
    public void tick() { }

    public void parar() { stop(); }
}
