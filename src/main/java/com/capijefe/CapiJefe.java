package com.capijefe;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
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

    public static final DeferredRegister<Block> BLOQUES = DeferredRegister.create(ForgeRegistries.BLOCKS, ID);
    public static final RegistryObject<Block> PUERTA = BLOQUES.register("puerta_jefe",
            () -> new Block(BlockBehaviour.Properties.of().strength(-1.0f, 3600000.0f)
                    .sound(SoundType.METAL).noLootTable()));

    public static final RegistryObject<EntityType<TntJefeEntity>> TNT = ENTIDADES.register("tnt_jefe",
            () -> EntityType.Builder.<TntJefeEntity>of(TntJefeEntity::new, MobCategory.MISC)
                    .fireImmune().sized(0.98f, 0.98f).clientTrackingRange(10).updateInterval(10).noSave()
                    .build("tnt_jefe"));

    public static final RegistryObject<EntityType<SlimeJugadorEntity>> SLIME = ENTIDADES.register("slime_jugador",
            () -> EntityType.Builder.<SlimeJugadorEntity>of(SlimeJugadorEntity::new, MobCategory.MONSTER)
                    .sized(0.6f, 1.95f).clientTrackingRange(8).build("slime_jugador"));

    public CapiJefe() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ENTIDADES.register(bus);
        BLOQUES.register(bus);
        Sonidos.SONIDOS.register(bus);
        bus.addListener((EntityAttributeCreationEvent e) -> {
            e.put(CAPIBARA.get(), CapibaraEntity.atributos().build());
            e.put(SLIME.get(), SlimeJugadorEntity.atributos().build());
        });

        MinecraftForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> Mazmorra.comando(e.getDispatcher()));
        MinecraftForge.EVENT_BUS.addListener((ServerStartedEvent e) -> Mazmorra.iniciar(e.getServer().overworld()));
        MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> Mazmorra.limpiar());
        MinecraftForge.EVENT_BUS.addListener((ChunkEvent.Load e) -> Mazmorra.alCargar(e));
        MinecraftForge.EVENT_BUS.addListener((ExplosionEvent.Detonate e) -> Mazmorra.alExplotar(e));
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
