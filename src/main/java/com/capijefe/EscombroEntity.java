package com.capijefe;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class EscombroEntity extends Entity {
    private static final EntityDataAccessor<BlockState> BLOQUE =
            SynchedEntityData.defineId(EscombroEntity.class, EntityDataSerializers.BLOCK_STATE);
    private static final EntityDataAccessor<Float> ESCALA =
            SynchedEntityData.defineId(EscombroEntity.class, EntityDataSerializers.FLOAT);
    private static final double GRAVEDAD = 0.05;
    private boolean hiere;
    private float dano;
    private Entity dueno;

    public EscombroEntity(EntityType<?> tipo, Level level) {
        super(tipo, level);
        noPhysics = true;
    }

    private static EscombroEntity crear(Level l, Vec3 pos, BlockState s, float escala) {
        EscombroEntity e = new EscombroEntity(CapiJefe.ESCOMBRO.get(), l);
        e.setPos(pos.x, pos.y, pos.z);
        e.entityData.set(BLOQUE, s);
        e.entityData.set(ESCALA, escala);
        return e;
    }

    /** Pedazo de piso que sale volando (solo visual). */
    public static void decorativo(Level l, Vec3 pos, BlockState s, double velocidad) {
        EscombroEntity e = crear(l, pos, s, 1f);
        e.setDeltaMovement(0, velocidad, 0);
        l.addFreshEntity(e);
    }

    public static void decorativo(Level l, Vec3 pos, BlockState s, double vy, double vx, double vz) {
        EscombroEntity e = crear(l, pos, s, 1f);
        e.setDeltaMovement(vx, vy, vz);
        l.addFreshEntity(e);
    }

    /** Escombro lanzado hacia un jugador. */
    public static void lanzar(Level l, Vec3 desde, Player a, BlockState s, Entity dueno, float dano) {
        EscombroEntity e = crear(l, desde, s, 1.8f);
        Vec3 d = a.position().subtract(desde);
        double t = Math.max(8, d.length() / 1.2);
        e.setDeltaMovement(d.x / t, (d.y + GRAVEDAD * t * (t - 1) / 2) / t, d.z / t);
        e.hiere = true;
        e.dano = dano;
        e.dueno = dueno;
        l.addFreshEntity(e);
    }

    /** Roca que cae del techo. */
    public static void caer(Level l, Vec3 desde, BlockState s, Entity dueno, float dano) {
        EscombroEntity e = crear(l, desde, s, 1.8f);
        e.setDeltaMovement(0, -0.2, 0);
        e.hiere = true;
        e.dano = dano;
        e.dueno = dueno;
        l.addFreshEntity(e);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        setPos(position().add(getDeltaMovement()));
        setDeltaMovement(getDeltaMovement().add(0, -GRAVEDAD, 0));
        if (hiere) {
            for (Player p : level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(0.4))) {
                if (p.isCreative() || p.isSpectator()) continue;
                p.hurt(new DamageSource(level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                        .getHolderOrThrow(CapibaraEntity.DANO), dueno), dano);
                romper();
                return;
            }
            if (tickCount > 3 && !level().noCollision(this)) romper();
            else if (tickCount > 120) discard();
        } else if (tickCount > 5 && getDeltaMovement().y < -0.7) {
            discard();
        }
    }

    private void romper() {
        ((ServerLevel) level()).sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, getBloque()),
                getX(), getY() + 0.5, getZ(), 80, 1, 0.5, 1, 0.1);
        discard();
    }

    public BlockState getBloque() { return entityData.get(BLOQUE); }
    public float getEscala() { return entityData.get(ESCALA); }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(BLOQUE, Blocks.STONE.defaultBlockState());
        b.define(ESCALA, 1f);
    }
    @Override
    protected void readAdditionalSaveData(CompoundTag t) {}
    @Override
    protected void addAdditionalSaveData(CompoundTag t) {}
}
