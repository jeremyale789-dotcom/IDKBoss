package com.capijefe;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.Level;

/** TNT que lanza el jefe: explota hacia las personas pero no rompe bloques. */
public class TntJefeEntity extends PrimedTnt {
    public TntJefeEntity(EntityType<? extends PrimedTnt> tipo, Level level) {
        super(tipo, level);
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
            if (!level().isClientSide)
                level().explode(this, getX(), getY(0.0625), getZ(), 4.0f, Level.ExplosionInteraction.NONE);
        } else if (level().isClientSide) {
            level().addParticle(ParticleTypes.SMOKE, getX(), getY() + 0.5, getZ(), 0, 0, 0);
        }
    }
}
