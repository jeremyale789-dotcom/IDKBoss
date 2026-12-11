package com.capijefe;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** TNT que lanza el jefe: hace un daño fijo en un radio fijo y no rompe bloques. */
public class TntJefeEntity extends PrimedTnt {
    private float dano = 16f;
    private double radio = 5.0;

    public TntJefeEntity(EntityType<? extends PrimedTnt> tipo, Level level) {
        super(tipo, level);
    }

    public void configurar(float dano, double radio) {
        this.dano = dano;
        this.radio = radio;
    }

    @Override
    public void tick() {
        applyGravity();
        move(MoverType.SELF, getDeltaMovement());
        setDeltaMovement(getDeltaMovement().scale(0.98));
        if (onGround()) setDeltaMovement(getDeltaMovement().multiply(0.7, -0.5, 0.7));
        int f = getFuse() - 1;
        setFuse(f);
        if (f <= 0) {
            discard();
            if (level() instanceof ServerLevel sl) explotar(sl);
        } else if (level().isClientSide) {
            level().addParticle(ParticleTypes.SMOKE, getX(), getY() + 0.5, getZ(), 0, 0, 0);
        }
    }

    private void explotar(ServerLevel sl) {
        sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, getX(), getY(0.5), getZ(), 1, 0, 0, 0, 0);
        sl.sendParticles(ParticleTypes.FLAME, getX(), getY(0.5), getZ(), (int) (radio * 12),
                radio * 0.4, radio * 0.3, radio * 0.4, 0.05);
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.DRAGON_FIREBALL_EXPLODE, SoundSource.HOSTILE, 4f, 0.9f);
        DamageSource fuente = new DamageSource(sl.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(CapibaraEntity.DANO), this);
        for (Player p : sl.getEntitiesOfClass(Player.class, getBoundingBox().inflate(radio),
                pl -> pl.isAlive() && !pl.isSpectator() && !pl.isCreative() && pl.distanceToSqr(this) <= radio * radio)) {
            p.hurt(fuente, dano); // daño fijo dentro del radio, ignora la armadura
            Vec3 d = p.position().subtract(position()).multiply(1, 0, 1).normalize();
            p.push(d.x * 1.2, 0.5, d.z * 1.2);
            p.hurtMarked = true;
        }
    }
}
