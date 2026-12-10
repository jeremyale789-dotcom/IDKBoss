package com.capijefe;

import net.minecraft.commands.Commands;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(CapiJefe.ID)
public class CapiJefe {
    public static final String ID = "capijefe";
    public static final DeferredRegister<EntityType<?>> ENTIDADES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);

    public static final RegistryObject<EntityType<CapibaraEntity>> CAPIBARA = ENTIDADES.register("capibara",
            () -> EntityType.Builder.<CapibaraEntity>of(CapibaraEntity::new, MobCategory.MONSTER)
                    .sized(3.0f, 5.2f).clientTrackingRange(10).build("capibara"));

    public static final RegistryObject<EntityType<EscombroEntity>> ESCOMBRO = ENTIDADES.register("escombro",
            () -> EntityType.Builder.<EscombroEntity>of(EscombroEntity::new, MobCategory.MISC)
                    .sized(1.6f, 1.6f).clientTrackingRange(8).updateInterval(1).noSave().build("escombro"));

    public CapiJefe() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ENTIDADES.register(bus);
        Sonidos.SONIDOS.register(bus);
        bus.addListener((EntityAttributeCreationEvent e) ->
                e.put(CAPIBARA.get(), CapibaraEntity.atributos().build()));

        MinecraftForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(
                Commands.literal("capimazmorra").requires(s -> s.hasPermission(2)).executes(ctx -> {
                    Mazmorra.construir(ctx.getSource().getPlayerOrException());
                    return 1;
                })));

        MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END) Mazmorra.tick();
        });

        // Impide bajarse con Shift mientras el jefe te tiene agarrado
        MinecraftForge.EVENT_BUS.addListener((EntityMountEvent e) -> {
            if (!e.getLevel().isClientSide && e.isDismounting()
                    && e.getEntityBeingMounted() instanceof CapibaraEntity jefe
                    && jefe.isAlive() && jefe.estado() == CapibaraEntity.AGARRE
                    && e.getEntityMounting().isAlive()) {
                e.setCanceled(true);
            }
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity().getVehicle() instanceof CapibaraEntity jefe) jefe.soltar();
        });
    }
}
