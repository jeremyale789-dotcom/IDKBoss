package com.capijefe;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class Sonidos {
    public static final DeferredRegister<SoundEvent> SONIDOS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, CapiJefe.ID);

    public static final RegistryObject<SoundEvent> VOZ_HMM = reg("voz_hmm");
    public static final RegistryObject<SoundEvent> VOZ_REALMENTE = reg("voz_realmente");
    public static final RegistryObject<SoundEvent> VOZ_BASTA = reg("voz_basta");
    public static final RegistryObject<SoundEvent> VOZ_AVISO1 = reg("voz_aviso1");
    public static final RegistryObject<SoundEvent> VOZ_AVISO2 = reg("voz_aviso2");
    public static final RegistryObject<SoundEvent> VOZ_AVISO3 = reg("voz_aviso3");
    public static final RegistryObject<SoundEvent> MUSICA_INTRO = reg("musica_intro");
    public static final RegistryObject<SoundEvent> MUSICA_LOOP = reg("musica_loop");

    private static RegistryObject<SoundEvent> reg(String n) {
        return SONIDOS.register(n, () -> SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(CapiJefe.ID, n)));
    }
}
