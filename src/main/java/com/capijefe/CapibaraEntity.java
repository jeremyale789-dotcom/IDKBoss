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
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.*;

public class CapibaraEntity extends Monster {
    public static final int ESPERA = 0, REPOSO = 1, MOVERSE = 2, PISO = 3, APUNTAR = 4, ESTAMPIDA = 5,
            AGARRE = 6, ATURDIDO = 7, SALTO = 8, ROMPER = 9, LANZAR = 10, INTRO = 11, POCION = 12, PARED = 13,
            INVOCAR = 14, TNT = 15;

    // Cinemática de entrada (ticks). El primer audio dura ~4.7 s (94 ticks)
    public static final int T_CAM2 = 60, T_VOZ1 = 80, T_VOZ2 = T_VOZ1 + 94 + 10, T_FIN = T_VOZ2 + 60;
    private static final int T_ROMPER = 200; // el audio "BASTA DE JUEGOS" dura ~8.8 s
    private static final int MUSICA_INTRO = 620, MUSICA_LOOP = 2660; // 0:31 y 2:13 en ticks

    public static final ResourceKey<DamageType> DANO = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(CapiJefe.ID, "jefe"));

    private static final EntityDataAccessor<Integer> ESTADO =
            SynchedEntityData.defineId(CapibaraEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> MUSICA =
            SynchedEntityData.defineId(CapibaraEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> CLON =
            SynchedEntityData.defineId(CapibaraEntity.class, EntityDataSerializers.BOOLEAN);
    // frase que está diciendo: (contador << 2) | tono, 0 = callado. Tono 1 = resignado, 2 = desafiante, 3 = gritando
    private static final EntityDataAccessor<Integer> VOZ =
            SynchedEntityData.defineId(CapibaraEntity.class, EntityDataSerializers.INT);

    private final ServerBossEvent barra = new ServerBossEvent(Component.literal("Señor Capibara"),
            BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_6);
    private final Set<Player> arrollados = new HashSet<>();
    private final List<double[]> rocas = new ArrayList<>(); // x, y, z, cuenta atrás

    private BlockPos centro, salon;
    private boolean enMazmorra, fase2, fuerte, introHecha, aturdido67, aturdido34, chocara, golpeado, puertaAbierta;
    private int tiempo, duracionAturdido, esperaPiso = 200, siguiente, numEstampida, tiempoGolpe;
    private int esperaSlimes = 300, esperaClon, esperaTnt = 200, tipoInvocacion;
    private int combateTicks, siguienteSeam, musicaN, ultimoAviso = -1, jugadoresEscala = 1;
    private long vozHasta;
    private float reduccion = 0.25f; // el daño recibido se multiplica por esto (menor = más vida)
    private Player objetivo, ultimoObjetivo;
    private UUID clonId, padreId;
    private Vec3 direccion = Vec3.ZERO, inicioSalto = Vec3.ZERO, paredPunto = Vec3.ZERO, paredDir = Vec3.ZERO;
    public int inicioAnimacion, inicioVoz; // solo cliente
    private int vozContador;

    public CapibaraEntity(EntityType<? extends Monster> tipo, Level level) {
        super(tipo, level);
        setPersistenceRequired();
        xpReward = 500;
        barra.setVisible(false);
    }

    public static AttributeSupplier.Builder atributos() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 1024)   // con la reducción de daño equivale a miles de puntos
                .add(Attributes.MOVEMENT_SPEED, 0.28)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.FOLLOW_RANGE, 64)
                .add(Attributes.STEP_HEIGHT, 1.5);
    }

    public void configurarMazmorra(BlockPos c) { centro = c; salon = c; enMazmorra = true; }

    /** Convierte esta entidad en el clon rosa del jefe. */
    public void initClon(CapibaraEntity padre) {
        entityData.set(CLON, true);
        padreId = padre.getUUID();
        introHecha = true;
        enMazmorra = false;
        centro = padre.centro;
        reduccion = padre.reduccion;
        jugadoresEscala = padre.jugadoresEscala;
        AttributeInstance vida = getAttribute(Attributes.MAX_HEALTH);
        if (vida != null) vida.setBaseValue(1024 * 0.33); // 33% de la vida normal
        setHealth(getMaxHealth());
        AttributeInstance esc = getAttribute(Attributes.SCALE);
        if (esc != null) esc.setBaseValue(padre.getScale());
        xpReward = 0;
    }

    public boolean esClon() { return entityData.get(CLON); }
    public int voz() { return entityData.get(VOZ); }
    public int musica() { return entityData.get(MUSICA); }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(ESTADO, ESPERA);
        b.define(MUSICA, 0);
        b.define(CLON, false);
        b.define(VOZ, 0);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> clave) {
        super.onSyncedDataUpdated(clave);
        if (ESTADO.equals(clave)) inicioAnimacion = tickCount;
        if (VOZ.equals(clave)) inicioVoz = tickCount;
    }

    public int estado() { return entityData.get(ESTADO); }

    private void cambiar(int nuevo) {
        entityData.set(ESTADO, nuevo);
        tiempo = 0;
    }

    @Override
    protected BodyRotationControl createBodyControl() {
        return new BodyRotationControl(this) {
            @Override
            public void clientTick() {
                if (estado() != INTRO) super.clientTick(); // en la intro gira primero la cabeza y luego el cuerpo
            }
        };
    }

    /** En fase 2 (tras la poción) todos los ataques hacen el doble. */
    private int m() { return fuerte ? 2 : 1; }

    /** Los ataques son un 15% más rápidos por cada jugador. */
    private int rap(int ticks) { return Math.max(1, Math.round(ticks / (1f + 0.15f * jugadoresEscala))); }

    private float reduccionPara(int jugadores) { return 0.25f / (1f + 0.3f * jugadores); } // +30% de vida por jugador

    // ---------------- VOCES: nunca dos frases a la vez ----------------
    private boolean decir(SoundEvent s, int ticks, boolean forzar, int tono) {
        long ahora = level().getGameTime();
        int e = estado();
        if (!forzar && (ahora < vozHasta || e == POCION || e == SALTO || e == ROMPER)) return false;
        playSound(s, 4f, 1f);
        vozHasta = ahora + ticks;
        vozContador++;
        entityData.set(VOZ, (vozContador << 2) | tono); // el cliente anima la boca y el cuerpo mientras habla
        return true;
    }

    // ---------------- CEREBRO ----------------
    @Override
    protected void customServerAiStep() {
        if (centro == null) centro = blockPosition();
        tiempo++;
        if (esperaPiso > 0) esperaPiso--;
        if (esperaSlimes > 0) esperaSlimes--;
        if (esperaClon > 0) esperaClon--;
        if (esperaTnt > 0) esperaTnt--;
        barra.setProgress(getHealth() / getMaxHealth());
        if (voz() != 0 && level().getGameTime() >= vozHasta) entityData.set(VOZ, 0);

        int e = estado();
        if (e == ESPERA) { esperar(); return; }
        if (e == INTRO) { intro(); return; }

        musicaYAvisos();
        gestionarClon();
        revisarVida();
        if (objetivo == null || !valido(objetivo)) objetivo = buscarObjetivo();

        e = estado();
        if (e == ATURDIDO) {
            getNavigation().stop();
            particulas(ParticleTypes.CRIT, getX(), getY() + 5.5 * getScale(), getZ(), 3, 0.8);
            if (tiempo >= duracionAturdido) cambiar(REPOSO);
        } else if (e == POCION) pocion();
        else if (e == SALTO) saltar();
        else if (e == ROMPER) romperPiso();
        else if (e == AGARRE) agarrar();
        else if (e == ESTAMPIDA) correr();
        else if (e == PARED) pared();
        else if (e == INVOCAR) invocar();
        else if (e == TNT) tnt();
        else if (objetivo == null) { if (e != REPOSO) cambiar(REPOSO); }
        else if (e == REPOSO) {
            getLookControl().setLookAt(objetivo, 30, 30);
            if (tiempo >= rap(50)) elegirAtaque();
        } else if (e == MOVERSE) moverse();
        else if (e == PISO) levantarPiso();
        else if (e == APUNTAR) apuntar();
        else if (e == LANZAR) lanzar();
    }

    /** El servidor marca cuándo empieza cada tramo de la música (así todos oyen lo mismo) y suelta una frase en el empalme. */
    private void musicaYAvisos() {
        if (esClon()) return;
        combateTicks++;
        if (combateTicks == 1) {
            musicaN = 1;
            entityData.set(MUSICA, 1);
            siguienteSeam = MUSICA_INTRO - 2;
        } else if (combateTicks >= siguienteSeam) {
            musicaN++;
            entityData.set(MUSICA, musicaN);
            siguienteSeam += MUSICA_LOOP - 2;
            // una frase al azar que no se repita seguido; si ya hay otra sonando, esta se omite
            SoundEvent[] voces = {Sonidos.VOZ_AVISO1.get(), Sonidos.VOZ_AVISO2.get(), Sonidos.VOZ_AVISO3.get()};
            int[] duraciones = {77, 132, 202};
            int idx;
            do idx = random.nextInt(voces.length); while (idx == ultimoAviso);
            int[] tonos = {3, 3, 2};
            if (decir(voces[idx], duraciones[idx], false, tonos[idx])) ultimoAviso = idx;
        }
    }

    // ---------------- ENTRADA: LA PUERTA ----------------
    private void esperar() {
        getNavigation().stop();
        if (introHecha || !enMazmorra) { listo(); return; }
        mirarHacia(new Vec3(0, 0, -1)); // de espaldas, mirando al trono
        if (tickCount % 10 != 0 || !(level() instanceof ServerLevel sl)) return;
        List<ServerPlayer> ps = participantes();
        if (ps.isEmpty()) return;
        Vec3 d = puertaCentro();
        if (!puertaAbierta) {
            boolean todos = true, alguno = false;
            for (ServerPlayer p : ps) {
                double dist = p.position().distanceTo(d);
                if (dist > 16) todos = false;
                if (dist <= 26) alguno = true;
            }
            if (todos) {
                puertaAbierta = true;
                Mazmorra.puerta(sl, salon, false);
                level().playSound(null, BlockPos.containing(d), SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 3f, 0.4f);
                aviso(ps, "§eLa puerta se abre...");
            } else if (alguno && tickCount % 100 == 0) {
                aviso(ps, "§cLa puerta solo se abre si TODOS los jugadores están cerca.");
            }
        } else {
            boolean dentro = true, cerca = false;
            for (ServerPlayer p : ps) {
                if (p.getZ() >= d.z - 5 || distanceTo(p) > 75) dentro = false;
                if (p.position().distanceTo(d) < 45) cerca = true;
            }
            if (dentro) {
                Mazmorra.puerta(sl, salon, true);
                level().playSound(null, BlockPos.containing(d), SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 3f, 0.3f);
                puertaAbierta = false;
                fijarRespawn(ps, salon.offset(0, 0, Mazmorra.AZ - 10)); // reaparecen arriba
                iniciarIntro(ps);
            } else if (!cerca) {
                puertaAbierta = false; // se fueron todos: se vuelve a cerrar
                Mazmorra.puerta(sl, salon, true);
            }
        }
    }

    private void iniciarIntro(List<ServerPlayer> l) {
        int n = l.size();
        jugadoresEscala = Math.max(1, n);
        reduccion = reduccionPara(jugadoresEscala);
        for (int i = 0; i < n; i++)
            l.get(i).connection.teleport(getX() + (i - (n - 1) / 2.0) * 3.0, getY(), getZ() + 12, 180f, 0f);
        introHecha = true;
        cambiar(INTRO);
    }

    private List<ServerPlayer> participantes() {
        List<ServerPlayer> r = new ArrayList<>();
        if (level() instanceof ServerLevel sl && salon != null) {
            Vec3 d = puertaCentro();
            for (ServerPlayer p : sl.players())
                if (p.isAlive() && !p.isSpectator() && !p.isCreative() && p.position().distanceTo(d) < 250) r.add(p);
        }
        return r;
    }

    private Vec3 puertaCentro() {
        return new Vec3(salon.getX() + 0.5, salon.getY() + 2, salon.getZ() + Mazmorra.AZ + 1.5);
    }

    private void fijarRespawn(List<ServerPlayer> ps, BlockPos pos) {
        for (ServerPlayer p : ps) p.setRespawnPosition(level().dimension(), pos, 0f, true, false);
    }

    private void aviso(List<ServerPlayer> ps, String texto) {
        for (ServerPlayer p : ps) p.displayClientMessage(Component.literal(texto), true);
    }

    private BlockPos buscarSuelo(int x, int z, int yArriba, int yAbajo) {
        for (int y = yArriba; y >= yAbajo; y--) {
            BlockPos p = new BlockPos(x, y, z);
            if (!level().getBlockState(p).isAir() && level().getBlockState(p.above()).isAir()
                    && level().getBlockState(p.above(2)).isAir()) return p.above();
        }
        return null;
    }

    private void intro() {
        getNavigation().stop();
        float cabeza = 180f, cuerpo = 180f;
        if (tiempo >= T_VOZ1) { // se voltea: primero la cabeza y un instante después el cuerpo
            float h = Mth.clamp((tiempo - T_VOZ1) / 14f, 0f, 1f);
            float c = Mth.clamp((tiempo - T_VOZ1 - 10) / 34f, 0f, 1f);
            h = h * h * (3 - 2 * h);
            c = c * c * (3 - 2 * c);
            cabeza = 180f * (1 - h);
            cuerpo = 180f * (1 - c);
        }
        setYRot(cuerpo);
        yBodyRot = cuerpo;
        yHeadRot = cabeza;
        if (tiempo == T_VOZ1) decir(Sonidos.VOZ_HMM.get(), 94, true, 1);
        if (tiempo == T_VOZ2) decir(Sonidos.VOZ_REALMENTE.get(), 168, true, 2);
        if (tiempo >= T_FIN) listo();
    }

    private void listo() {
        if (!esClon()) {
            barra.setVisible(true);
            if (!enMazmorra) { // invocado con /summon: la vida también escala con los jugadores cercanos
                jugadoresEscala = Math.max(1, jugadores(60).size());
                reduccion = reduccionPara(jugadoresEscala);
            }
        }
        cambiar(REPOSO);
    }

    // ---------------- OBJETIVOS ----------------
    private CapibaraEntity clon() {
        return clonId != null && level() instanceof ServerLevel sl && sl.getEntity(clonId) instanceof CapibaraEntity c ? c : null;
    }

    private CapibaraEntity padre() {
        return padreId != null && level() instanceof ServerLevel sl && sl.getEntity(padreId) instanceof CapibaraEntity c ? c : null;
    }

    private Player objetivoDelOtro() {
        CapibaraEntity otro = esClon() ? padre() : clon();
        return otro == null ? null : otro.objetivo;
    }

    private Player masDebil() {
        Player mejor = null;
        float vida = Float.MAX_VALUE;
        for (Player p : jugadores(48)) {
            float hp = p.getHealth() + p.getAbsorptionAmount();
            if (hp <= 8f && hp < vida) { vida = hp; mejor = p; }
        }
        return mejor;
    }

    /** Prioriza al que tiene poca vida; si no, rota entre jugadores y evita al que persigue el otro jefe. */
    private Player elegirObjetivo() {
        Player debil = masDebil();
        Player otro = objetivoDelOtro();
        if (debil != null && (debil != otro || jugadores(48).size() < 2)) { ultimoObjetivo = debil; return debil; }
        List<Player> l = new ArrayList<>(jugadores(48));
        if (l.isEmpty()) return null;
        if (l.size() > 1) { l.remove(ultimoObjetivo); if (l.size() > 1) l.remove(otro); }
        Player p = l.get(random.nextInt(l.size()));
        ultimoObjetivo = p;
        return p;
    }

    private void elegirAtaque() {
        objetivo = elegirObjetivo();
        if (objetivo == null) return;
        if (!esClon()) {
            if (esperaSlimes == 0 && random.nextFloat() < 0.18f) {
                tipoInvocacion = 0;
                esperaSlimes = 1200;
                cambiar(INVOCAR);
                return;
            }
            if (fase2 && clonId == null && esperaClon == 0 && random.nextFloat() < 0.25f) {
                tipoInvocacion = 1;
                cambiar(INVOCAR);
                return;
            }
        }
        if (esperaTnt == 0 && random.nextFloat() < 0.2f) {
            esperaTnt = 500;
            cambiar(TNT);
            return;
        }
        boolean debil = objetivo.getHealth() + objetivo.getAbsorptionAmount() <= 8f;
        if (debil) { // va a por el que está casi muerto
            float f = random.nextFloat();
            siguiente = f < 0.6f ? AGARRE : (fase2 && f < 0.85f ? LANZAR : APUNTAR);
        } else if (esperaPiso == 0 && random.nextFloat() < 0.4f) siguiente = PISO;
        else {
            int[] opciones = fase2 ? new int[]{APUNTAR, AGARRE, LANZAR} : new int[]{APUNTAR, AGARRE};
            siguiente = opciones[random.nextInt(opciones.length)];
        }
        numEstampida = 1;
        cambiar(MOVERSE);
    }

    /** Fase 2: 33% de probabilidad de golpear la pared tras una habilidad. */
    private void finAtaque() {
        if (fase2 && !esClon() && random.nextFloat() < 0.33f) {
            golpeado = false;
            rocas.clear();
            cambiar(PARED);
        } else cambiar(REPOSO);
    }

    /** Se acerca para agarrar o levantar el piso; se aleja para embestir o lanzar. */
    private void moverse() {
        if (tiempo % 40 == 0 && siguiente != PISO) { // si alguien queda con poca vida, cambia de objetivo
            Player bajo = masDebil();
            if (bajo != null && bajo != objetivo) objetivo = bajo;
        }
        double d = distanciaPlana(objetivo);
        getLookControl().setLookAt(objetivo, 30, 30);
        if (siguiente == AGARRE) {
            getNavigation().moveTo(objetivo, 1.35);
            if (d < 4.0 * getScale() && Math.abs(objetivo.getY() - getY()) < 4) {
                getNavigation().stop();
                cambiar(AGARRE);
                objetivo.startRiding(this, true);
                playSound(SoundEvents.RAVAGER_ROAR, 3, 0.6f);
            } else if (tiempo > 160) cambiar(REPOSO);
        } else if (siguiente == PISO) {
            getNavigation().moveTo(objetivo, 1.2);
            if (d < 7 * getScale() || tiempo > 80) { getNavigation().stop(); cambiar(PISO); }
        } else {
            double meta = siguiente == LANZAR ? 16 : 12;
            if (d < meta && tiempo % 10 == 1) {
                Vec3 lejos = position().subtract(objetivo.position()).multiply(1, 0, 1).normalize().scale(8);
                double x = Mth.clamp(getX() + lejos.x, centro.getX() - 40, centro.getX() + 40);
                double z = Mth.clamp(getZ() + lejos.z, centro.getZ() - 40, centro.getZ() + 40);
                getNavigation().moveTo(x, getY(), z, 1.3);
            }
            if (d >= meta || tiempo > 70) { getNavigation().stop(); cambiar(siguiente); }
        }
    }

    // ---------------- ATAQUE 1: LEVANTAR EL PISO ----------------
    private void levantarPiso() {
        getNavigation().stop();
        double radio = 10 * getScale();
        int w = rap(35);
        if (tiempo == 1) playSound(SoundEvents.RAVAGER_ROAR, 3, 0.5f);
        if (tiempo < w && tiempo % 4 == 0) {
            for (int i = 0; i < 48; i++) {
                double a = i * Math.PI / 24;
                particulas(ParticleTypes.FLAME, getX() + Math.cos(a) * radio, getY() + 0.2, getZ() + Math.sin(a) * radio, 1, 0);
            }
        }
        if (tiempo == w) {
            playSound(SoundEvents.WARDEN_ATTACK_IMPACT, 4, 0.5f);
            for (int i = 0; i < 40; i++) {
                double a = random.nextDouble() * Math.PI * 2, r = 2 + random.nextDouble() * (radio - 2);
                BlockPos p = BlockPos.containing(getX() + Math.cos(a) * r, getY() - 0.5, getZ() + Math.sin(a) * r);
                BlockState s = level().getBlockState(p);
                if (!s.isAir()) {
                    EscombroEntity.decorativo(level(), Vec3.atBottomCenterOf(p).add(0, 1, 0), s, 0.9 + random.nextDouble() * 0.4);
                }
            }
            for (Player p : jugadores(radio + 6)) {
                if (distanciaPlana(p) <= radio && Math.abs(p.getY() - getY()) < 4) {
                    p.hurt(dano(), 10f * m()); // 5 corazones (10 en fase 2)
                    p.setDeltaMovement(0, 1.7, 0);
                    p.hurtMarked = true;
                }
            }
        }
        if (tiempo >= rap(60)) { esperaPiso = 600; finAtaque(); }
    }

    // ---------------- ATAQUE 2: ESTAMPIDAS ----------------
    private void apuntar() {
        getNavigation().stop();
        if (tiempo == 1) {
            objetivo = elegirObjetivo();
            if (objetivo == null) { cambiar(REPOSO); return; }
            playSound(SoundEvents.RAVAGER_ROAR, 3, 0.8f);
        }
        if (tiempo < rap(20)) {
            direccion = objetivo.position().subtract(position()).multiply(1, 0, 1).normalize();
        }
        mirarHacia(direccion);
        particulas(ParticleTypes.LARGE_SMOKE, getX(), getY() + 0.3, getZ(), 6, 1.2);
        if (tiempo >= rap(30)) {
            chocara = numEstampida == 3 && random.nextBoolean();
            arrollados.clear();
            cambiar(ESTAMPIDA);
        }
    }

    private void correr() {
        getNavigation().stop();
        mirarHacia(direccion);
        romperObstaculos();
        if (tiempo > 3 && horizontalCollision) {
            playSound(SoundEvents.ANVIL_LAND, 4, 0.5f);
            particulas(ParticleTypes.EXPLOSION, getX(), getY() + 3, getZ(), 8, 1.5);
            if (chocara) aturdir(300); else terminarEstampida();
            return;
        }
        setDeltaMovement(direccion.x * 1.35, getDeltaMovement().y, direccion.z * 1.35); // más rápida
        if (tiempo % 4 == 0) playSound(SoundEvents.RAVAGER_STEP, 3, 0.7f);
        for (Player p : jugadores(8)) {
            if (getBoundingBox().inflate(0.8).intersects(p.getBoundingBox()) && arrollados.add(p)) {
                p.hurt(dano(), 14f * m()); // 7 corazones que ignoran la armadura (14 en fase 2)
                p.push(direccion.x * 2.5, 0.8, direccion.z * 2.5);
                p.hurtMarked = true;
            }
        }
        if (tiempo >= (chocara ? 100 : 20)) terminarEstampida();
    }

    private static boolean esPilar(BlockState s) { return s.is(Blocks.QUARTZ_PILLAR) || s.is(Blocks.CHISELED_QUARTZ_BLOCK); }

    /** La estampida revienta las columnas del palacio y los picos (estalagmitas y estalactitas) del fondo. */
    private void romperObstaculos() {
        AABB zona = getBoundingBox().inflate(0.5, 0, 0.5).move(direccion.x * 1.8, 0, direccion.z * 1.8);
        BlockPos min = BlockPos.containing(zona.minX, zona.minY, zona.minZ), max = BlockPos.containing(zona.maxX, zona.maxY, zona.maxZ);
        for (BlockPos p : BlockPos.betweenClosed(min, max)) {
            BlockState s = level().getBlockState(p);
            if (s.is(Blocks.QUARTZ_PILLAR)) {
                BlockPos q = p;
                while (esPilar(level().getBlockState(q.below()))) q = q.below(); // baja hasta la base
                for (int n = 0; n < 60 && esPilar(level().getBlockState(q)); n++) {
                    level().destroyBlock(q, false);
                    q = q.above();
                }
            } else if (s.is(Blocks.DRIPSTONE_BLOCK) && picoAislado(p)) {
                BlockPos q = p;
                while (level().getBlockState(q.below()).is(Blocks.DRIPSTONE_BLOCK) && picoAislado(q.below())) q = q.below();
                for (int n = 0; n < 12 && level().getBlockState(q).is(Blocks.DRIPSTONE_BLOCK); n++) {
                    level().destroyBlock(q.immutable(), false);
                    q = q.above();
                }
            }
        }
    }

    private boolean picoAislado(BlockPos p) { // un pico sobresale: casi todos sus lados son aire
        int aire = 0;
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL)
            if (level().getBlockState(p.relative(d)).isAir()) aire++;
        return aire >= 3;
    }

    private void terminarEstampida() {
        setDeltaMovement(0, 0, 0);
        if (numEstampida < 3 && random.nextBoolean()) { numEstampida++; cambiar(APUNTAR); }
        else finAtaque();
    }

    // ---------------- ATAQUE 3: AGARRE ----------------
    private void agarrar() {
        getNavigation().stop();
        if (!(getFirstPassenger() instanceof Player p) || !p.isAlive()) { finAtaque(); return; }
        if (tiempo % 20 == 0) {
            p.hurt(dano(), 4f * m()); // 2 corazones por segundo (4 en fase 2)
            playSound(SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, 2, 0.5f);
            particulas(ParticleTypes.DAMAGE_INDICATOR, p.getX(), p.getY() + 1, p.getZ(), 8, 0.3);
        }
        if (!p.isAlive()) finAtaque();
        else if (tiempo >= 300) aturdir(300);
    }

    public void soltar() {
        if (estado() == AGARRE) cambiar(REPOSO);
        ejectPassengers();
    }

    // Geometría del agarre: los puños quedan justo en la cabeza y en los pies del jugador, que mide 1.8 y va tendido.
    public static float yawAgarre(float escala) {
        return (float) Math.asin(Mth.clamp((1.6875f * escala - 0.9f) / (2.25f * escala * 0.976f), 0f, 0.9f));
    }
    private static double avanceAgarre(float escala) { return 2.25 * escala * 0.976 * Math.cos(yawAgarre(escala)); }
    private static double alturaAgarre(float escala) { return (3.75 - 2.25 * 0.219) * escala; }

    @Override
    protected void positionRider(Entity pasajero, Entity.MoveFunction mover) {
        float sc = getScale();
        Vec3 f = Vec3.directionFromRotation(0, yBodyRot).scale(avanceAgarre(sc));
        mover.accept(pasajero, getX() + f.x, getY() + alturaAgarre(sc) - 0.9, getZ() + f.z);
    }

    @Override
    public boolean shouldRiderSit() { return false; }

    // ---------------- ESCOMBRO LANZADO (fase 2) ----------------
    private void lanzar() {
        getNavigation().stop();
        getLookControl().setLookAt(objetivo, 30, 30);
        mirarHacia(objetivo.position().subtract(position()).multiply(1, 0, 1).normalize());
        if (tiempo == rap(5)) playSound(SoundEvents.WARDEN_ATTACK_IMPACT, 3, 0.8f);
        if (tiempo == rap(30)) {
            // 9 corazones (18) x2 = 36: más que la vida completa, revienta el tótem de golpe
            EscombroEntity.lanzar(level(), position().add(0, 6 * getScale(), 0), objetivo,
                    Blocks.COBBLED_DEEPSLATE.defaultBlockState(), this, 18f * m());
            playSound(SoundEvents.RAVAGER_ATTACK, 3, 0.6f);
        }
        if (tiempo >= rap(50)) finAtaque();
    }

    // ---------------- INVOCAR SLIMES / CLON ROSA ----------------
    private void invocar() {
        getNavigation().stop();
        if (tiempo == 1) playSound(SoundEvents.RAVAGER_ROAR, 3, 0.7f);
        if (tiempo >= rap(10) && tiempo % 5 == 0)
            particulas(ParticleTypes.WITCH, getX(), getY() + 4 * getScale(), getZ(), 12, 1.2);
        if (tiempo == rap(30)) {
            if (tipoInvocacion == 0) invocarSlimes(); else invocarClon();
        }
        if (tiempo >= rap(55)) finAtaque();
    }

    /** ¿Cabe la entidad en ese punto sin tocar paredes y con suelo debajo? */
    private boolean lugarLibre(Entity e, double x, double y, double z) {
        e.setPos(x, y, z);
        AABB caja = e.getBoundingBox();
        return level().noCollision(e, caja) && !level().containsAnyLiquid(caja)
                && !level().noCollision(e, caja.move(0, -0.6, 0));
    }

    private boolean colocarLibre(Entity e, double minRadio, double maxRadio) {
        for (int i = 0; i < 40; i++) {
            double ang = random.nextDouble() * Math.PI * 2, rad = minRadio + random.nextDouble() * (maxRadio - minRadio);
            if (lugarLibre(e, getX() + Math.cos(ang) * rad, getY(), getZ() + Math.sin(ang) * rad)) return true;
        }
        return false;
    }

    private void invocarSlimes() {
        if (!(level() instanceof ServerLevel sl)) return;
        int vivos = sl.getEntitiesOfClass(SlimeJugadorEntity.class, getBoundingBox().inflate(60)).size();
        int cantidad = Math.min(6, Math.max(2, 2 * jugadoresEscala));
        playSound(SoundEvents.EVOKER_PREPARE_SUMMON, 4, 0.6f);
        for (int i = 0; i < cantidad && vivos < 10; i++) {
            SlimeJugadorEntity s = CapiJefe.SLIME.get().create(sl);
            if (s == null) break;
            if (!colocarLibre(s, 5, 10)) continue;
            s.moveTo(s.getX(), s.getY(), s.getZ(), random.nextFloat() * 360f, 0f);
            s.finalizeSpawn(sl, sl.getCurrentDifficultyAt(s.blockPosition()), MobSpawnType.MOB_SUMMONED, null);
            s.setPersistenceRequired();
            sl.addFreshEntity(s);
            particulas(ParticleTypes.POOF, s.getX(), s.getY() + 1, s.getZ(), 12, 0.4);
            vivos++;
        }
    }

    private void invocarClon() {
        if (!(level() instanceof ServerLevel sl)) return;
        CapibaraEntity c = CapiJefe.CAPIBARA.get().create(sl);
        if (c == null) return;
        c.initClon(this); // primero el tamaño, para comprobar que cabe en el lugar
        if (!colocarLibre(c, 8, 18)) { esperaClon = 200; return; } // sin sitio libre: lo intenta más tarde
        c.moveTo(c.getX(), c.getY(), c.getZ(), getYRot(), 0f);
        sl.addFreshEntity(c);
        clonId = c.getUUID();
        playSound(SoundEvents.EVOKER_PREPARE_SUMMON, 4, 0.4f);
        particulas(ParticleTypes.PORTAL, c.getX(), c.getY() + 3, c.getZ(), 60, 1.5);
    }

    private void gestionarClon() {
        if (esClon()) {
            if (tickCount % 40 == 0 && padre() == null) discard(); // sin jefe no hay clon
            return;
        }
        if (clonId != null && tickCount % 20 == 0) {
            CapibaraEntity c = clon();
            if (c == null || !c.isAlive()) { clonId = null; esperaClon = 2400; } // 2 minutos antes de otro
        }
    }

    // ---------------- TNT (las dos fases) ----------------
    private void tnt() {
        getNavigation().stop();
        if (tiempo == 1) playSound(SoundEvents.WITCH_THROW, 3, 0.6f);
        if (tiempo == rap(20)) {
            playSound(SoundEvents.RAVAGER_ATTACK, 3, 0.8f);
            for (int i = 0; i < 10; i++) {
                TntJefeEntity t = new TntJefeEntity(CapiJefe.TNT.get(), level());
                double a = i * Math.PI * 2 / 10 + random.nextDouble() * 0.3, v = 0.45 + random.nextDouble() * 0.55;
                t.setPos(getX(), getY() + 3 * getScale(), getZ());
                t.setDeltaMovement(Math.cos(a) * v, 0.5 + random.nextDouble() * 0.4, Math.sin(a) * v);
                t.setFuse(45 + random.nextInt(30));
                t.configurar(fuerte ? 40f : 16f, fuerte ? 8.0 : 5.0); // 8 corazones / radio 5; en fase 2 revienta el tótem / radio 8
                level().addFreshEntity(t);
            }
        }
        if (tiempo >= rap(45)) finAtaque();
    }

    // ---------------- FASE 2: GOLPE A LA PARED Y ROCAS DEL TECHO ----------------
    private void pared() {
        if (tiempo == 1) buscarPared();
        mirarHacia(paredDir);
        if (!golpeado) {
            Vec3 meta = paredPunto.subtract(paredDir.scale(3 + getBbWidth() / 2));
            getNavigation().moveTo(meta.x, getY(), meta.z, 1.2);
            if (Math.hypot(meta.x - getX(), meta.z - getZ()) < 3 || tiempo > 100) {
                golpeado = true;
                tiempoGolpe = tiempo;
                getNavigation().stop();
            }
            return;
        }
        getNavigation().stop();
        int g = tiempo - tiempoGolpe;
        if (g == rap(18)) golpearPared();
        if (g >= rap(18)) soltarRocas();
        if (g >= rap(150)) cambiar(REPOSO);
    }

    private void buscarPared() {
        Vec3 ojo = position().add(0, 1.5, 0);
        double mejor = Double.MAX_VALUE;
        paredPunto = ojo.add(1, 0, 0);
        paredDir = new Vec3(1, 0, 0);
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            Vec3 d = new Vec3(Math.cos(a), 0, Math.sin(a));
            BlockHitResult r = level().clip(new ClipContext(ojo, ojo.add(d.scale(60)), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, this));
            double dist = r.getLocation().distanceTo(ojo);
            if (dist < mejor) { mejor = dist; paredPunto = r.getLocation(); paredDir = d; }
        }
    }

    private void golpearPared() {
        playSound(SoundEvents.WARDEN_ATTACK_IMPACT, 5, 0.4f);
        particulas(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DEEPSLATE.defaultBlockState()),
                paredPunto.x, paredPunto.y, paredPunto.z, 200, 3);
        rocas.clear();
        for (Player p : jugadores(60)) {
            rocas.add(new double[]{p.getX(), p.getY(), p.getZ(), 25 + random.nextInt(20)}); // una justo encima
            for (int i = 0; i < 4; i++)
                rocas.add(new double[]{p.getX() + random.nextInt(11) - 5, p.getY(), p.getZ() + random.nextInt(11) - 5,
                        30 + random.nextInt(70)});
        }
        for (int i = 0; i < 8; i++) {
            double a = random.nextDouble() * Math.PI * 2, r = random.nextDouble() * 24;
            rocas.add(new double[]{getX() + Math.cos(a) * r, getY(), getZ() + Math.sin(a) * r, 20 + random.nextInt(90)});
        }
    }

    private void soltarRocas() {
        Iterator<double[]> it = rocas.iterator();
        while (it.hasNext()) {
            double[] r = it.next();
            r[3]--;
            if (r[3] > 0) {
                if (((int) r[3]) % 3 == 0) particulas(ParticleTypes.FLAME, r[0], r[1] + 0.2, r[2], 2, 0.8);
            } else {
                double techo = techo(r[0], r[1], r[2]);
                EscombroEntity.caer(level(), new Vec3(r[0], techo - 2.0, r[2]),
                        Blocks.COBBLED_DEEPSLATE.defaultBlockState(), this, 16f); // 8 corazones
                it.remove();
            }
        }
    }

    private double techo(double x, double y, double z) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(x, y + 2, z);
        for (int i = 0; i < 24; i++) {
            if (!level().getBlockState(m).isAir()) return m.getY();
            m.move(0, 1, 0);
        }
        return y + 16;
    }

    // ---------------- ATURDIMIENTOS Y TRANSICIÓN A FASE 2 ----------------
    private void aturdir(int ticks) {
        duracionAturdido = ticks;
        cambiar(ATURDIDO);
        ejectPassengers();
        setDeltaMovement(0, 0, 0);
        playSound(SoundEvents.RAVAGER_STUNNED, 3, 0.7f);
    }

    private void revisarVida() {
        if (esClon()) return;
        int e = estado();
        if (e == SALTO || e == ROMPER || e == POCION || e == ATURDIDO) return;
        float v = getHealth() / getMaxHealth();
        if (!fase2 && v <= 0.5f) {
            aturdido67 = true;
            long resto = vozHasta - level().getGameTime();
            if (resto > 0) { // hay una frase sonando: se queda aturdido hasta que termine
                aturdir((int) resto + 5);
                return;
            }
            ejectPassengers();
            getNavigation().stop();
            cambiar(POCION);
        } else if (!aturdido67 && v <= 0.67f) { aturdido67 = true; aturdir(200); }
        else if (!aturdido34 && v <= 0.34f) { aturdido34 = true; aturdir(200); }
    }

    /** Se toma una poción: crece y se vuelve más fuerte. */
    private void pocion() {
        getNavigation().stop();
        setDeltaMovement(0, getDeltaMovement().y, 0);
        if (tiempo == 10) playSound(SoundEvents.WITCH_DRINK, 3, 0.6f);
        if (tiempo >= 10 && tiempo < 40 && tiempo % 5 == 0)
            particulas(ParticleTypes.WITCH, getX(), getY() + 4.6 * getScale(), getZ(), 10, 0.5);
        if (tiempo >= 40 && tiempo <= 80) {
            AttributeInstance escala = getAttribute(Attributes.SCALE);
            if (escala != null) escala.setBaseValue(1 + 0.5 * (tiempo - 40) / 40.0);
            particulas(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1, getZ(), 10, 1.5);
            if (tiempo % 20 == 0) playSound(SoundEvents.RAVAGER_ROAR, 4, 0.4f);
        }
        if (tiempo >= 90) {
            fuerte = true;
            inicioSalto = position();
            setNoGravity(true);
            cambiar(SALTO);
        }
    }

    private void saltar() {
        double t = Math.min(1, tiempo / 30.0);
        Vec3 fin = Vec3.atBottomCenterOf(centro);
        Vec3 p = inicioSalto.lerp(fin, t).add(0, Math.sin(t * Math.PI) * 9, 0);
        setDeltaMovement(Vec3.ZERO);
        setPos(p.x, p.y, p.z);
        if (t >= 1) { setNoGravity(false); cambiar(ROMPER); }
    }

    /** Golpea el piso con los dos puños, sonando "BASTA DE JUEGOS": cada golpe levanta bloques y atrae a todos al centro. */
    private void romperPiso() {
        getNavigation().stop();
        setDeltaMovement(0, getDeltaMovement().y, 0);
        if (tiempo == 1) decir(Sonidos.VOZ_BASTA.get(), 176, true, 3);
        if (tiempo % 20 == 14) golpeCentro(tiempo / 20);
        if (tiempo >= T_ROMPER) {
            if (enMazmorra) romperTodo();
            fase2 = true;
            if (enMazmorra) {
                BlockPos abajo = buscarSuelo(centro.getX() + 14, centro.getZ() + 12, centro.getY() + 12, centro.getY() - 8);
                fijarRespawn(participantes(), abajo != null ? abajo : centro);
            }
            playSound(SoundEvents.ANVIL_LAND, 4, 0.3f);
            cambiar(REPOSO);
        }
    }

    private void golpeCentro(int n) {
        playSound(SoundEvents.WARDEN_ATTACK_IMPACT, 5, 0.4f);
        particulas(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DEEPSLATE.defaultBlockState()),
                getX(), getY() + 0.3, getZ(), 200, 4);
        if (enMazmorra) {
            int r = Math.min(Mazmorra.HOYO, 4 + n * 3);
            for (int dx = -r; dx <= r; dx++)
                for (int dz = -r; dz <= r; dz++) {
                    double d2 = dx * dx + dz * dz;
                    if (d2 > r * r) continue;
                    BlockPos p = centro.offset(dx, -1, dz);
                    BlockState s = level().getBlockState(p);
                    if (s.isAir()) continue;
                    if (random.nextInt(14) == 0) { // los bloques saltan por el aire
                        double d = Math.sqrt(d2) + 1;
                        EscombroEntity.decorativo(level(), Vec3.atBottomCenterOf(p).add(0, 1, 0), s,
                                0.7 + random.nextDouble() * 0.9, dx / d * 0.35, dz / d * 0.35);
                    }
                    if (random.nextInt(3) == 0)
                        level().setBlock(p, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), 2);
                }
        }
        // cada golpe atrae a los jugadores hacia el centro
        for (Player p : jugadores(64)) {
            Vec3 v = Vec3.atBottomCenterOf(centro).subtract(p.position()).multiply(1, 0, 1);
            double len = v.length();
            if (len > 3) v = v.scale(1.4 / len); else v = Vec3.ZERO;
            p.setDeltaMovement(v.x, 0.45, v.z);
            p.hurtMarked = true;
        }
    }

    private void romperTodo() {
        int r = Mazmorra.HOYO, lanzados = 0;
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > r * r) continue;
                BlockPos suelo = centro.offset(dx, -1, dz);
                BlockState s = level().getBlockState(suelo);
                if (lanzados < 90 && !s.isAir() && random.nextInt(18) == 0) {
                    double d = Math.sqrt(dx * dx + dz * dz) + 1;
                    EscombroEntity.decorativo(level(), Vec3.atBottomCenterOf(suelo).add(0, 1, 0), s,
                            0.8 + random.nextDouble(), dx / d * 0.4, dz / d * 0.4);
                    lanzados++;
                }
                for (int y = 0; y >= -6; y--) level().setBlock(centro.offset(dx, y, dz), Blocks.AIR.defaultBlockState(), 2 | 16 | 32);
            }
        for (int sx = -1; sx <= 1; sx += 2)           // las columnas que quedan sin suelo
            for (int z = -24; z <= 24; z += 8)
                if (17 * 17 + z * z <= r * r)
                    for (int y = 0; y <= 45; y++) level().setBlock(centro.offset(sx * 17, y, z), Blocks.AIR.defaultBlockState(), 2 | 16 | 32);
        centro = centro.below(Mazmorra.PROFUNDIDAD);
    }

    // ---------------- DAÑO Y UTILIDADES ----------------
    @Override
    public boolean hurt(DamageSource fuente, float cantidad) {
        if (fuente.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(fuente, cantidad);
        int e = estado();
        if (e == ESPERA || e == INTRO || e == POCION || e == SALTO || e == ROMPER
                || fuente.is(DamageTypes.IN_WALL)) return false;
        return super.hurt(fuente, cantidad * reduccion);
    }

    @Override
    public boolean isPushable() { return false; }
    @Override
    protected boolean canRide(Entity vehiculo) { return false; }

    @Override
    public void die(DamageSource fuente) {
        ejectPassengers();
        if (!esClon()) {
            CapibaraEntity c = clon();
            if (c != null) c.discard();
            if (enMazmorra && salon != null && level() instanceof ServerLevel sl) Mazmorra.puerta(sl, salon, false);
        }
        super.die(fuente);
    }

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

    private double distanciaPlana(Entity e) {
        return Math.hypot(e.getX() - getX(), e.getZ() - getZ());
    }

    private void fijarYaw(float yaw) {
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
    }

    private void mirarHacia(Vec3 d) {
        fijarYaw((float) (Mth.atan2(d.z, d.x) * 180 / Math.PI) - 90);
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
        if (salon != null) t.putLong("Salon", salon.asLong());
        t.putBoolean("Mazmorra", enMazmorra);
        t.putBoolean("Fase2", fase2);
        t.putBoolean("Fuerte", fuerte);
        t.putBoolean("Intro", introHecha);
        t.putBoolean("Puerta", puertaAbierta);
        t.putBoolean("Stun67", aturdido67);
        t.putBoolean("Stun34", aturdido34);
        t.putBoolean("EsClon", esClon());
        t.putInt("Escala", jugadoresEscala);
        if (padreId != null) t.putUUID("Padre", padreId);
        if (clonId != null) t.putUUID("Clon", clonId);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag t) {
        super.readAdditionalSaveData(t);
        if (t.contains("Centro")) centro = BlockPos.of(t.getLong("Centro"));
        if (t.contains("Salon")) salon = BlockPos.of(t.getLong("Salon"));
        enMazmorra = t.getBoolean("Mazmorra");
        fase2 = t.getBoolean("Fase2");
        fuerte = t.getBoolean("Fuerte");
        introHecha = t.getBoolean("Intro");
        puertaAbierta = t.getBoolean("Puerta");
        aturdido67 = t.getBoolean("Stun67");
        aturdido34 = t.getBoolean("Stun34");
        entityData.set(CLON, t.getBoolean("EsClon"));
        if (t.contains("Escala")) jugadoresEscala = Math.max(1, t.getInt("Escala"));
        reduccion = reduccionPara(jugadoresEscala);
        if (t.hasUUID("Padre")) padreId = t.getUUID("Padre");
        if (t.hasUUID("Clon")) clonId = t.getUUID("Clon");
        setNoGravity(false);
    }
}
