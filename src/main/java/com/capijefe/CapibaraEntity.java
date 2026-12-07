package com.capijefe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.*;

public class CapibaraEntity extends Monster {
    public static final int REPOSO = 0, MOVERSE = 1, PISO = 2, APUNTAR = 3, ESTAMPIDA = 4,
            AGARRE = 5, ATURDIDO = 6, SALTO = 7, ROMPER = 8, LANZAR = 9;

    public static final ResourceKey<DamageType> DANO = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(CapiJefe.ID, "jefe"));

    private static final EntityDataAccessor<Integer> ESTADO =
            SynchedEntityData.defineId(CapibaraEntity.class, EntityDataSerializers.INT);

    private final ServerBossEvent barra = new ServerBossEvent(Component.literal("Señor Capibara"),
            BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_6);
    private final Map<Player, Integer> sinCaida = new HashMap<>();
    private final Set<Player> arrollados = new HashSet<>();

    private BlockPos centro;
    private boolean enMazmorra, fase2, aturdido67, aturdido34, chocara;
    private int tiempo, duracionAturdido, esperaPiso = 200, siguiente, numEstampida;
    private Player objetivo;
    private Vec3 direccion = Vec3.ZERO, inicioSalto = Vec3.ZERO;
    public int inicioAnimacion; // solo cliente

    public CapibaraEntity(EntityType<? extends Monster> tipo, Level level) {
        super(tipo, level);
        setPersistenceRequired();
        xpReward = 500;
    }

    public static AttributeSupplier.Builder atributos() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 1024)   // con la reducción de daño equivale a ~4096
                .add(Attributes.MOVEMENT_SPEED, 0.28)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.FOLLOW_RANGE, 64)
                .add(Attributes.STEP_HEIGHT, 1.5);
    }

    public void configurarMazmorra(BlockPos c) { centro = c; enMazmorra = true; }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(ESTADO, REPOSO);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> clave) {
        super.onSyncedDataUpdated(clave);
        if (ESTADO.equals(clave)) inicioAnimacion = tickCount;
    }

    public int estado() { return entityData.get(ESTADO); }

    private void cambiar(int nuevo) {
        entityData.set(ESTADO, nuevo);
        tiempo = 0;
    }

    // ---------------- CEREBRO ----------------
    @Override
    protected void customServerAiStep() {
        if (centro == null) centro = blockPosition();
        tiempo++;
        if (esperaPiso > 0) esperaPiso--;
        barra.setProgress(getHealth() / getMaxHealth());
        protegerCaidas();
        revisarVida();

        if (objetivo == null || !valido(objetivo)) objetivo = buscarObjetivo();
        int e = estado();
        if (e == ATURDIDO) {
            getNavigation().stop();
            particulas(ParticleTypes.CRIT, getX(), getY() + 5.5, getZ(), 3, 0.8);
            if (tiempo >= duracionAturdido) cambiar(REPOSO);
        } else if (e == SALTO) saltar();
        else if (e == ROMPER) romperPiso();
        else if (e == AGARRE) agarrar();
        else if (e == ESTAMPIDA) correr();
        else if (objetivo == null) { if (e != REPOSO) cambiar(REPOSO); }
        else if (e == REPOSO) {
            getLookControl().setLookAt(objetivo, 30, 30);
            if (tiempo >= 50) elegirAtaque();
        } else if (e == MOVERSE) moverse();
        else if (e == PISO) levantarPiso();
        else if (e == APUNTAR) apuntar();
        else if (e == LANZAR) lanzar();
    }

    private void elegirAtaque() {
        objetivo = buscarObjetivoAleatorio();
        if (objetivo == null) return;
        if (esperaPiso == 0 && random.nextFloat() < 0.4f) siguiente = PISO;
        else {
            int[] opciones = fase2 ? new int[]{APUNTAR, AGARRE, LANZAR} : new int[]{APUNTAR, AGARRE};
            siguiente = opciones[random.nextInt(opciones.length)];
        }
        numEstampida = 1;
        cambiar(MOVERSE);
    }

    /** Se acerca para agarrar o levantar el piso; se aleja para embestir o lanzar. */
    private void moverse() {
        double d = distanciaPlana(objetivo);
        getLookControl().setLookAt(objetivo, 30, 30);
        if (siguiente == AGARRE) {
            getNavigation().moveTo(objetivo, 1.35);
            if (d < 4.0 && Math.abs(objetivo.getY() - getY()) < 4) {
                getNavigation().stop();
                cambiar(AGARRE);
                objetivo.startRiding(this, true);
                playSound(SoundEvents.RAVAGER_ROAR, 3, 0.6f);
            } else if (tiempo > 160) cambiar(REPOSO);
        } else if (siguiente == PISO) {
            getNavigation().moveTo(objetivo, 1.2);
            if (d < 7 || tiempo > 80) { getNavigation().stop(); cambiar(PISO); }
        } else {
            double meta = siguiente == LANZAR ? 16 : 12;
            if (d < meta && tiempo % 10 == 1) {
                Vec3 lejos = position().subtract(objetivo.position()).multiply(1, 0, 1).normalize().scale(8);
                double x = Mth.clamp(getX() + lejos.x, centro.getX() - 26, centro.getX() + 26);
                double z = Mth.clamp(getZ() + lejos.z, centro.getZ() - 26, centro.getZ() + 26);
                getNavigation().moveTo(x, getY(), z, 1.3);
            }
            if (d >= meta || tiempo > 70) { getNavigation().stop(); cambiar(siguiente); }
        }
    }

    // ---------------- ATAQUE 1: LEVANTAR EL PISO ----------------
    private void levantarPiso() {
        getNavigation().stop();
        if (tiempo == 1) playSound(SoundEvents.RAVAGER_ROAR, 3, 0.5f);
        if (tiempo < 35 && tiempo % 4 == 0) {
            for (int i = 0; i < 48; i++) {
                double a = i * Math.PI / 24;
                particulas(ParticleTypes.FLAME, getX() + Math.cos(a) * 10, getY() + 0.2, getZ() + Math.sin(a) * 10, 1, 0);
            }
        }
        if (tiempo == 35) {
            playSound(SoundEvents.WARDEN_ATTACK_IMPACT, 4, 0.5f);
            for (int i = 0; i < 40; i++) {
                double a = random.nextDouble() * Math.PI * 2, r = 2 + random.nextDouble() * 8;
                BlockPos p = BlockPos.containing(getX() + Math.cos(a) * r, getY() - 0.5, getZ() + Math.sin(a) * r);
                BlockState s = level().getBlockState(p);
                if (!s.isAir()) {
                    EscombroEntity.decorativo(level(), Vec3.atBottomCenterOf(p).add(0, 1, 0), s, 0.9 + random.nextDouble() * 0.4);
                }
            }
            for (Player p : jugadores(16)) {
                if (distanciaPlana(p) <= 10 && Math.abs(p.getY() - getY()) < 4) {
                    p.hurt(dano(), 10); // 5 corazones
                    p.setDeltaMovement(0, 1.7, 0);
                    p.hurtMarked = true;
                    sinCaida.put(p, 100);
                }
            }
        }
        if (tiempo >= 60) { esperaPiso = 600; cambiar(REPOSO); }
    }

    private void protegerCaidas() {
        sinCaida.entrySet().removeIf(en -> {
            en.getKey().resetFallDistance();
            en.setValue(en.getValue() - 1);
            return en.getValue() <= 0;
        });
        if (fase2 && enMazmorra && tickCount % 10 == 0) {
            for (Player p : jugadores(48)) {
                if (p.getY() > centro.getY() + 6) p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 80));
            }
        }
    }

    // ---------------- ATAQUE 2: ESTAMPIDAS ----------------
    private void apuntar() {
        getNavigation().stop();
        if (tiempo == 1) {
            objetivo = buscarObjetivoAleatorio();
            if (objetivo == null) { cambiar(REPOSO); return; }
            playSound(SoundEvents.RAVAGER_ROAR, 3, 0.8f);
        }
        if (tiempo < 20) {
            direccion = objetivo.position().subtract(position()).multiply(1, 0, 1).normalize();
        }
        mirarHacia(direccion);
        particulas(ParticleTypes.LARGE_SMOKE, getX(), getY() + 0.3, getZ(), 6, 1.2);
        if (tiempo >= 30) {
            chocara = numEstampida == 3 && random.nextBoolean();
            arrollados.clear();
            cambiar(ESTAMPIDA);
        }
    }

    private void correr() {
        getNavigation().stop();
        mirarHacia(direccion);
        if (tiempo > 3 && horizontalCollision) {
            playSound(SoundEvents.ANVIL_LAND, 4, 0.5f);
            particulas(ParticleTypes.EXPLOSION, getX(), getY() + 3, getZ(), 8, 1.5);
            if (chocara) aturdir(300); else terminarEstampida();
            return;
        }
        setDeltaMovement(direccion.x * 0.95, getDeltaMovement().y, direccion.z * 0.95);
        if (tiempo % 5 == 0) playSound(SoundEvents.RAVAGER_STEP, 3, 0.7f);
        for (Player p : jugadores(8)) {
            if (getBoundingBox().inflate(0.6).intersects(p.getBoundingBox()) && arrollados.add(p)) {
                p.hurt(damageSources().mobAttack(this), 18);
                p.push(direccion.x * 2, 0.8, direccion.z * 2);
                p.hurtMarked = true;
            }
        }
        if (tiempo >= (chocara ? 100 : 25)) terminarEstampida();
    }

    private void terminarEstampida() {
        setDeltaMovement(0, 0, 0);
        if (numEstampida < 3 && random.nextBoolean()) { numEstampida++; cambiar(APUNTAR); }
        else cambiar(REPOSO);
    }

    // ---------------- ATAQUE 3: AGARRE ----------------
    private void agarrar() {
        getNavigation().stop();
        if (!(getFirstPassenger() instanceof Player p) || !p.isAlive()) { cambiar(REPOSO); return; }
        if (tiempo % 20 == 0) {
            p.hurt(dano(), fase2 ? 6 : 4); // 3 o 2 corazones por segundo
            playSound(SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, 2, 0.5f);
            particulas(ParticleTypes.DAMAGE_INDICATOR, p.getX(), p.getY() + 1, p.getZ(), 8, 0.3);
        }
        if (!p.isAlive()) cambiar(REPOSO);
        else if (tiempo >= 300) aturdir(300);
    }

    public void soltar() {
        if (estado() == AGARRE) cambiar(REPOSO);
        ejectPassengers();
    }

    @Override
    protected void positionRider(Entity pasajero, Entity.MoveFunction mover) {
        Vec3 f = Vec3.directionFromRotation(0, yBodyRot).scale(2.7);
        mover.accept(pasajero, getX() + f.x, getY() + 2.2, getZ() + f.z);
    }

    @Override
    public boolean shouldRiderSit() { return false; }

    // ---------------- ATAQUE FASE 2: ESCOMBRO ----------------
    private void lanzar() {
        getNavigation().stop();
        getLookControl().setLookAt(objetivo, 30, 30);
        mirarHacia(objetivo.position().subtract(position()).multiply(1, 0, 1).normalize());
        if (tiempo == 5) playSound(SoundEvents.WARDEN_ATTACK_IMPACT, 3, 0.8f);
        if (tiempo == 30) {
            EscombroEntity.lanzar(level(), position().add(0, 6, 0), objetivo,
                    Blocks.COBBLED_DEEPSLATE.defaultBlockState(), this);
            playSound(SoundEvents.RAVAGER_ATTACK, 3, 0.6f);
        }
        if (tiempo >= 50) cambiar(REPOSO);
    }

    // ---------------- ATURDIMIENTOS Y FASE 2 ----------------
    private void aturdir(int ticks) {
        duracionAturdido = ticks;
        cambiar(ATURDIDO);
        ejectPassengers();
        setDeltaMovement(0, 0, 0);
        playSound(SoundEvents.RAVAGER_STUNNED, 3, 0.7f);
    }

    private void revisarVida() {
        int e = estado();
        if (e == SALTO || e == ROMPER) return;
        float v = getHealth() / getMaxHealth();
        if (!fase2 && v <= 0.5f) {
            aturdido67 = true;
            cambiar(SALTO);
            ejectPassengers();
            getNavigation().stop();
            inicioSalto = position();
            setNoGravity(true);
            playSound(SoundEvents.RAVAGER_ROAR, 4, 0.4f);
        } else if (!aturdido67 && v <= 0.67f) { aturdido67 = true; aturdir(200); }
        else if (!aturdido34 && v <= 0.34f) { aturdido34 = true; aturdir(200); }
    }

    private void saltar() {
        double t = Math.min(1, tiempo / 30.0);
        Vec3 fin = Vec3.atBottomCenterOf(centro);
        Vec3 p = inicioSalto.lerp(fin, t).add(0, Math.sin(t * Math.PI) * 9, 0);
        setDeltaMovement(Vec3.ZERO);
        setPos(p.x, p.y, p.z);
        if (t >= 1) { setNoGravity(false); cambiar(ROMPER); }
    }

    private void romperPiso() {
        getNavigation().stop();
        if (tiempo % 15 == 0) {
            playSound(SoundEvents.WARDEN_ATTACK_IMPACT, 4, 0.4f);
            particulas(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DEEPSLATE.defaultBlockState()),
                    getX(), getY() + 0.3, getZ(), 120, 3);
            if (enMazmorra) {
                int radio = tiempo / 15 * 4;
                for (int i = 0; i < radio * 12; i++) {
                    BlockPos p = centro.offset(random.nextInt(radio * 2 + 1) - radio, -1, random.nextInt(radio * 2 + 1) - radio);
                    if (!level().getBlockState(p).isAir())
                        level().setBlock(p, Blocks.CRACKED_DEEPSLATE_TILES.defaultBlockState(), 2);
                }
            }
        }
        if (tiempo >= 120) {
            if (enMazmorra) {
                for (Player p : jugadores(48)) p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 160));
                int r = Mazmorra.RADIO;
                for (int x = -r; x <= r; x++)
                    for (int z = -r; z <= r; z++)
                        for (int y = -2; y <= -1; y++)
                            level().setBlock(centro.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                centro = centro.below(Mazmorra.PROFUNDIDAD);
            }
            fase2 = true;
            playSound(SoundEvents.ANVIL_LAND, 4, 0.3f);
            cambiar(REPOSO);
        }
    }

    // ---------------- DAÑO Y UTILIDADES ----------------
    @Override
    public boolean hurt(DamageSource fuente, float cantidad) {
        if (fuente.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(fuente, cantidad);
        if (estado() == SALTO || estado() == ROMPER || fuente.is(DamageTypes.IN_WALL)) return false;
        return super.hurt(fuente, cantidad * 0.25f);
    }

    @Override
    public boolean causeFallDamage(float d, float m, DamageSource f) { return false; }
    @Override
    public boolean isPushable() { return false; }
    @Override
    protected boolean canRide(Entity vehiculo) { return false; }

    private DamageSource dano() {
        return new DamageSource(level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(DANO), this);
    }

    private boolean valido(Player p) {
        return p.isAlive() && !p.isCreative() && !p.isSpectator() && p.level() == level() && distanceTo(p) < 64;
    }

    private List<Player> jugadores(double radio) {
        return level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(radio), this::valido);
    }

    private Player buscarObjetivo() {
        return jugadores(48).stream().min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
    }

    private Player buscarObjetivoAleatorio() {
        List<Player> l = jugadores(48);
        return l.isEmpty() ? null : l.get(random.nextInt(l.size()));
    }

    private double distanciaPlana(Entity e) {
        return Math.hypot(e.getX() - getX(), e.getZ() - getZ());
    }

    private void mirarHacia(Vec3 d) {
        float yaw = (float) (Mth.atan2(d.z, d.x) * 180 / Math.PI) - 90;
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
    }

    private void particulas(ParticleOptions tipo, double x, double y, double z, int n, double s) {
        ((ServerLevel) level()).sendParticles(tipo, x, y, z, n, s, s * 0.3, s, 0.02);
    }

    @Override
    public void startSeenByPlayer(ServerPlayer p) { super.startSeenByPlayer(p); barra.addPlayer(p); }
    @Override
    public void stopSeenByPlayer(ServerPlayer p) { super.stopSeenByPlayer(p); barra.removePlayer(p); }

    @Override
    public void addAdditionalSaveData(CompoundTag t) {
        super.addAdditionalSaveData(t);
        if (centro != null) t.putLong("Centro", centro.asLong());
        t.putBoolean("Mazmorra", enMazmorra);
        t.putBoolean("Fase2", fase2);
        t.putBoolean("Stun67", aturdido67);
        t.putBoolean("Stun34", aturdido34);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag t) {
        super.readAdditionalSaveData(t);
        if (t.contains("Centro")) centro = BlockPos.of(t.getLong("Centro"));
        enMazmorra = t.getBoolean("Mazmorra");
        fase2 = t.getBoolean("Fase2");
        aturdido67 = t.getBoolean("Stun67");
        aturdido34 = t.getBoolean("Stun34");
        setNoGravity(false);
    }
}
