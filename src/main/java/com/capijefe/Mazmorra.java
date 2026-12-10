package com.capijefe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.*;

/** Construye (poco a poco, sin congelar el servidor) una mazmorra gigante con palacio y caverna. */
public class Mazmorra {
    public static final int AX = 28, AZ = 38, PROFUNDIDAD = 16, HOYO = 11;
    private static final int COLS = 7, ROWS = 6, PITCH = 27, RR = 8;
    private static final int MOB = 0, LOOT = 1, DECOR = 2, INICIO = 3, TESORO = 4;
    private static final int[] MANZANAS = {6, 6, 6, 6, 4, 4}; // 32 en total

    private static final Deque<Runnable> cola = new ArrayDeque<>();
    private static ServerLevel nivel;
    private static ServerPlayer jugador;
    private static BlockPos c, P;
    private static int total;
    private static boolean eraInvulnerable;
    private static Random azar;
    private static List<EntityType<?>> vanilla, otros;

    public static void construir(ServerPlayer p) {
        if (!cola.isEmpty()) {
            p.sendSystemMessage(Component.literal("Ya se está construyendo una mazmorra, espera a que termine."));
            return;
        }
        nivel = p.serverLevel();
        jugador = p;
        int y = Mth.clamp(p.blockPosition().getY(), nivel.getMinBuildHeight() + 30, nivel.getMaxBuildHeight() - 45);
        c = new BlockPos(p.getBlockX(), y, p.getBlockZ());
        P = c.offset(0, 0, -((ROWS - 1) * PITCH + 13 + 20 + AZ + 4)); // centro del palacio
        azar = new Random(c.asLong() ^ nivel.getGameTime());
        prepararMobs();

        // ---- laberinto de habitaciones ----
        boolean[][] este = new boolean[COLS][ROWS], norte = new boolean[COLS][ROWS], vis = new boolean[COLS][ROWS];
        Deque<int[]> pila = new ArrayDeque<>();
        pila.push(new int[]{3, 0});
        vis[3][0] = true;
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!pila.isEmpty()) {
            int[] a = pila.peek();
            List<int[]> vec = new ArrayList<>();
            for (int[] d : dirs) {
                int nx = a[0] + d[0], nz = a[1] + d[1];
                if (nx >= 0 && nx < COLS && nz >= 0 && nz < ROWS && !vis[nx][nz]) vec.add(new int[]{nx, nz});
            }
            if (vec.isEmpty()) { pila.pop(); continue; }
            int[] n = vec.get(azar.nextInt(vec.size()));
            if (n[0] == a[0] + 1) este[a[0]][a[1]] = true;
            else if (n[0] == a[0] - 1) este[n[0]][n[1]] = true;
            else if (n[1] == a[1] + 1) norte[a[0]][a[1]] = true;
            else norte[n[0]][n[1]] = true;
            vis[n[0]][n[1]] = true;
            pila.push(n);
        }
        for (int i = 0; i < 8; i++) { // atajos para que no sea un laberinto perfecto
            int col = azar.nextInt(COLS), row = azar.nextInt(ROWS);
            if (azar.nextBoolean()) { if (col < COLS - 1) este[col][row] = true; }
            else if (row < ROWS - 1) norte[col][row] = true;
        }

        int[][] tipo = new int[COLS][ROWS];
        List<int[]> callejones = new ArrayList<>(), resto = new ArrayList<>();
        for (int col = 0; col < COLS; col++)
            for (int row = 0; row < ROWS; row++) {
                if (col == 3 && row == 0) { tipo[col][row] = INICIO; continue; }
                if (col == 3 && row == ROWS - 1) { tipo[col][row] = TESORO; continue; }
                int g = (este[col][row] ? 1 : 0) + (norte[col][row] ? 1 : 0) + (col > 0 && este[col - 1][row] ? 1 : 0)
                        + (row > 0 && norte[col][row - 1] ? 1 : 0);
                (g == 1 ? callejones : resto).add(new int[]{col, row});
            }
        Collections.shuffle(callejones, azar);
        Collections.shuffle(resto, azar);
        List<int[]> loot = new ArrayList<>(callejones);
        loot.addAll(resto);
        loot = new ArrayList<>(loot.subList(0, MANZANAS.length));
        Map<Integer, Integer> indiceLoot = new HashMap<>();
        for (int i = 0; i < loot.size(); i++) indiceLoot.put(loot.get(i)[0] * 10 + loot.get(i)[1], i);
        for (int col = 0; col < COLS; col++)
            for (int row = 0; row < ROWS; row++) {
                if (tipo[col][row] != 0) continue;
                if (indiceLoot.containsKey(col * 10 + row)) tipo[col][row] = LOOT;
                else tipo[col][row] = azar.nextInt(8) == 0 ? DECOR : MOB;
            }

        // ---- cola de trabajo: 1) rellenar 2) vaciar 3) decorar ----
        for (int col = 0; col < COLS; col++)
            for (int row = 0; row < ROWS; row++) {
                int x = cx(col), z = cz(row);
                cola.add(() -> rellenarCelda(x, z));
            }
        for (int z = -(AZ + 4); z <= AZ + 4; z++) {
            int zz = z;
            cola.add(() -> losa(zz));
        }
        cola.add(Mazmorra::mangaPalacio);
        for (int col = 0; col < COLS; col++)
            for (int row = 0; row < ROWS; row++) {
                int x = cx(col), z = cz(row);
                cola.add(() -> vaciarSala(x, z));
                if (este[col][row]) cola.add(() -> pasillo(x, z, x + PITCH, z));
                if (norte[col][row]) cola.add(() -> pasillo(x, z, x, z - PITCH));
            }
        cola.add(Mazmorra::pasilloPalacio);
        for (int col = 0; col < COLS; col++)
            for (int row = 0; row < ROWS; row++) {
                int x = cx(col), z = cz(row), t = tipo[col][row];
                Integer idx = indiceLoot.get(col * 10 + row);
                cola.add(() -> decorarSala(x, z, t, idx == null ? -1 : idx));
            }
        cola.add(Mazmorra::decorarPalacio);
        cola.add(Mazmorra::terminar);
        total = cola.size();

        eraInvulnerable = p.isInvulnerable();
        p.setInvulnerable(true);
        p.connection.teleport(c.getX() + 0.5, c.getY() + 40, c.getZ() + 0.5, 180f, 0f);
        p.sendSystemMessage(Component.literal("§eConstruyendo la mazmorra gigante... puede tardar un poco."));
    }

    public static void tick() {
        if (cola.isEmpty()) return;
        long fin = System.nanoTime() + 20_000_000L;
        while (!cola.isEmpty() && System.nanoTime() < fin) cola.poll().run();
        if (jugador != null && nivel.getGameTime() % 20 == 0 && total > 0)
            jugador.displayClientMessage(Component.literal("Construyendo mazmorra: "
                    + (100 - cola.size() * 100 / total) + "%"), true);
    }

    private static int cx(int col) { return c.getX() + (col - 3) * PITCH; }
    private static int cz(int row) { return c.getZ() - row * PITCH; }

    // ================= LABERINTO =================
    private static void rellenarCelda(int cx, int cz) {
        for (int x = cx - 13; x <= cx + 13; x++)
            for (int z = cz - 13; z <= cz + 13; z++)
                for (int y = -2; y <= 9; y++) poner(x, c.getY() + y, z, muroCelda(x, y, z));
    }

    private static BlockState muroCelda(int x, int y, int z) {
        int h = hash(x, y, z);
        return (h < 70 ? Blocks.DEEPSLATE_BRICKS : h < 85 ? Blocks.CRACKED_DEEPSLATE_BRICKS
                : h < 95 ? Blocks.DEEPSLATE_TILES : Blocks.POLISHED_BLACKSTONE_BRICKS).defaultBlockState();
    }

    private static void vaciarSala(int cx, int cz) {
        for (int x = cx - RR; x <= cx + RR; x++)
            for (int z = cz - RR; z <= cz + RR; z++) {
                poner(x, c.getY() - 1, z, Blocks.DEEPSLATE_TILES.defaultBlockState());
                for (int y = 0; y <= 7; y++) poner(x, c.getY() + y, z, Blocks.AIR.defaultBlockState());
            }
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sz = -1; sz <= 1; sz += 2)
                poner(cx + sx * 7, c.getY() + 8, cz + sz * 7, Blocks.SEA_LANTERN.defaultBlockState());
    }

    private static void pasillo(int x1, int z1, int x2, int z2) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                boolean eje = x1 != x2;
                for (int o = -2; o <= 2; o++) {
                    int px = eje ? x : x + o, pz = eje ? z + o : z;
                    for (int y = 0; y <= 4; y++) poner(px, c.getY() + y, pz, Blocks.AIR.defaultBlockState());
                }
                if (Math.floorMod(eje ? x : z, 6) == 0) poner(x, c.getY() + 5, z, Blocks.SEA_LANTERN.defaultBlockState());
            }
    }

    private static void decorarSala(int cx, int cz, int tipo, int idx) {
        int y = c.getY();
        BlockState pilar = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        if (tipo == MOB || tipo == DECOR) {
            for (int sx = -1; sx <= 1; sx += 2)
                for (int sz = -1; sz <= 1; sz += 2)
                    for (int h = 0; h <= 7; h++) poner(cx + sx * 4, y + h, cz + sz * 4, pilar);
        }
        if (tipo == MOB) {
            int[][] sp = {{6, 0}, {-6, 0}, {0, 6}};
            for (int[] s : sp) {
                BlockPos pos = new BlockPos(cx + s[0], y, cz + s[1]);
                nivel.setBlock(pos, Blocks.SPAWNER.defaultBlockState(), 2 | 16);
                if (nivel.getBlockEntity(pos) instanceof SpawnerBlockEntity sb)
                    sb.setEntityId(elegirMob(), RandomSource.create(azar.nextLong()));
            }
        } else if (tipo == DECOR) {
            poner(cx, y, cz, Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState());
            poner(cx, y + 1, cz, Blocks.SOUL_LANTERN.defaultBlockState());
        } else if (tipo == LOOT || tipo == TESORO) {
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++)
                    poner(cx + dx, y, cz + dz, Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState());
            for (int sx = -1; sx <= 1; sx += 2)
                for (int sz = -1; sz <= 1; sz += 2)
                    poner(cx + sx, y + 1, cz + sz, Blocks.SOUL_LANTERN.defaultBlockState());
            BlockPos cofre = new BlockPos(cx, y + 1, cz);
            nivel.setBlock(cofre, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH), 2 | 16);
            List<ItemStack> items = new ArrayList<>();
            if (tipo == TESORO) {
                items.add(new ItemStack(Items.TOTEM_OF_UNDYING));
                items.add(new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 4));
            } else {
                items.add(new ItemStack(Items.GOLDEN_APPLE, MANZANAS[idx]));
                List<ItemStack> pociones = new ArrayList<>(List.of(
                        pocion(Items.POTION, Potions.STRONG_HEALING), pocion(Items.POTION, Potions.STRONG_HEALING),
                        pocion(Items.POTION, Potions.STRONG_HEALING), pocion(Items.POTION, Potions.STRONG_REGENERATION),
                        pocion(Items.POTION, Potions.STRONG_STRENGTH), pocion(Items.POTION, Potions.STRONG_SWIFTNESS),
                        pocion(Items.POTION, Potions.LONG_FIRE_RESISTANCE),
                        pocion(Items.SPLASH_POTION, Potions.STRONG_HEALING), pocion(Items.SPLASH_POTION, Potions.STRONG_HEALING)));
                Collections.shuffle(pociones, azar);
                items.addAll(pociones.subList(0, 5));
                items.add(new ItemStack(Items.ARROW, 64));
                items.add(new ItemStack(Items.ARROW, 64));
                items.add(new ItemStack(Items.SPECTRAL_ARROW, 32));
            }
            if (nivel.getBlockEntity(cofre) instanceof ChestBlockEntity cb) {
                List<Integer> slots = new ArrayList<>();
                for (int i = 0; i < 27; i++) slots.add(i);
                Collections.shuffle(slots, azar);
                for (int i = 0; i < items.size(); i++) cb.setItem(slots.get(i), items.get(i));
                cb.setChanged();
            }
        }
    }

    private static ItemStack pocion(Item base, Holder<Potion> p) {
        return PotionContents.createItemStack(base, p);
    }

    // ================= MOBS (vanilla + otros mods) =================
    @SuppressWarnings("unchecked")
    private static void prepararMobs() {
        vanilla = List.of(EntityType.ZOMBIE, EntityType.SKELETON, EntityType.SPIDER, EntityType.HUSK, EntityType.STRAY,
                EntityType.VINDICATOR, EntityType.WITCH, EntityType.WITHER_SKELETON, EntityType.BLAZE,
                EntityType.PIGLIN_BRUTE, EntityType.CAVE_SPIDER, EntityType.CREEPER);
        otros = new ArrayList<>();
        for (EntityType<?> t : ForgeRegistries.ENTITY_TYPES) {
            net.minecraft.resources.ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(t);
            if (id == null || id.getNamespace().equals("minecraft") || id.getNamespace().equals(CapiJefe.ID)) continue;
            if (t.getCategory() != MobCategory.MONSTER) continue;
            try {
                if (!DefaultAttributes.hasSupplier(t)) continue;
                double vida = DefaultAttributes.getSupplier((EntityType<? extends LivingEntity>) t)
                        .getBaseValue(Attributes.MAX_HEALTH);
                if (vida > 150) continue; // fuera jefes de otros mods
                otros.add(t);
            } catch (Exception ignorado) { }
        }
    }

    private static EntityType<?> elegirMob() {
        if (!otros.isEmpty() && azar.nextBoolean()) return otros.get(azar.nextInt(otros.size()));
        return vanilla.get(azar.nextInt(vanilla.size()));
    }

    // ================= PALACIO Y CAVERNA =================
    private static boolean dentro(int x, int z) {
        return (double) x * x / (AX * AX) + (double) z * z / (AZ * AZ) <= 1;
    }

    private static double ruido(int x, int z) {
        return 0.5 + 0.25 * Math.sin(x * 0.23 + z * 0.11) + 0.25 * Math.sin(z * 0.19 - x * 0.13 + 1.3);
    }

    private static void losa(int z) {
        int R = PROFUNDIDAD;
        for (int x = -(AX + 4); x <= AX + 4; x++) {
            double e2 = (double) x * x / ((AX + 4) * (AX + 4)) + (double) z * z / ((AZ + 4) * (AZ + 4));
            if (e2 > 1) continue;
            double e = (double) x * x / (AX * AX) + (double) z * z / (AZ * AZ);
            boolean dentro = e <= 1;
            double borde = dentro ? Mth.clamp((1 - e) / 0.25, 0, 1) : 0;
            int yf = -R - 1 + (int) Math.round(ruido(x, z) * 2) + (int) Math.round((1 - borde) * 8);   // suelo de la cueva
            int yc = -4 - (int) Math.round(ruido(z + 17, x - 9) * 2) - (int) Math.round((1 - borde) * 8); // techo de la cueva
            for (int y = -(R + 7); y <= 29; y++) {
                BlockState s;
                if (!dentro) s = y >= -2 ? muroPalacio(x, y, z) : roca(x, y, z);
                else if (y >= 26) s = Blocks.DEEPSLATE_BRICKS.defaultBlockState();
                else if (y >= 0) s = Blocks.AIR.defaultBlockState();
                else if (y >= -2) s = ((x + z) & 1) == 0 ? Blocks.POLISHED_BLACKSTONE.defaultBlockState()
                        : Blocks.POLISHED_DEEPSLATE.defaultBlockState();
                else if (y <= yf || y > yc) s = roca(x, y, z);
                else s = Blocks.AIR.defaultBlockState();
                poner(P.getX() + x, P.getY() + y, P.getZ() + z, s);
            }
            if (dentro && e < 0.85) { // estalactitas, estalagmitas y luces de la cueva
                int h = hash(x, 0, z);
                if (yc > yf + 3) {
                    if (Math.hypot(x, z) > 14 && h % 17 == 0) for (int i = 0; i < 2 + h % 4; i++)
                        poner(P.getX() + x, P.getY() + yc - i, P.getZ() + z, Blocks.DRIPSTONE_BLOCK.defaultBlockState());
                    if (Math.hypot(x, z) > 14 && h % 19 == 1) for (int i = 1; i <= 2 + h % 3; i++)
                        poner(P.getX() + x, P.getY() + yf + i, P.getZ() + z, Blocks.DRIPSTONE_BLOCK.defaultBlockState());
                    if (h % 23 == 2) poner(P.getX() + x, P.getY() + yc + 1, P.getZ() + z,
                            (h % 2 == 0 ? Blocks.SHROOMLIGHT : Blocks.OCHRE_FROGLIGHT).defaultBlockState());
                }
            }
        }
    }

    private static BlockState muroPalacio(int x, int y, int z) {
        if (y == 6 || y == 7) return Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState();
        return (hash(x, y, z) < 12 ? Blocks.CRACKED_DEEPSLATE_BRICKS : Blocks.DEEPSLATE_BRICKS).defaultBlockState();
    }

    private static BlockState roca(int x, int y, int z) {
        int h = hash(x, y, z);
        return (h < 35 ? Blocks.DEEPSLATE : h < 55 ? Blocks.TUFF : h < 75 ? Blocks.COBBLED_DEEPSLATE
                : h < 85 ? Blocks.SMOOTH_BASALT : h < 93 ? Blocks.DRIPSTONE_BLOCK : Blocks.DEEPSLATE).defaultBlockState();
    }

    private static int hash(int x, int y, int z) {
        return Math.floorMod(x * 73856093 ^ y * 19349663 ^ z * 83492791, 100);
    }

    private static void mangaPalacio() {
        int zs = cz(ROWS - 1) - 13;
        for (int x = c.getX() - 4; x <= c.getX() + 4; x++)
            for (int z = zs - 20; z <= zs; z++)
                for (int y = -2; y <= 8; y++) poner(x, c.getY() + y, z, muroCelda(x, y, z));
    }

    private static void pasilloPalacio() {
        int x = c.getX(), z1 = cz(ROWS - 1), z2 = P.getZ() + AZ;
        for (int z = z2; z <= z1; z++) {
            for (int o = -2; o <= 2; o++)
                for (int y = 0; y <= 4; y++) poner(x + o, c.getY() + y, z, Blocks.AIR.defaultBlockState());
            if (Math.floorMod(z, 6) == 0) poner(x, c.getY() + 5, z, Blocks.SEA_LANTERN.defaultBlockState());
        }
    }

    private static void decorarPalacio() {
        int px = P.getX(), py = P.getY(), pz = P.getZ();
        // alfombra roja hasta el trono
        for (int z = -29; z <= 37; z++)
            for (int x = -2; x <= 2; x++)
                if (dentro(x, z)) poner(px + x, py, pz + z, Blocks.RED_CARPET.defaultBlockState());
        // tarima del trono
        for (int z = -38; z <= -30; z++)
            for (int x = -8; x <= 8; x++)
                if (dentro(x, z)) {
                    poner(px + x, py, pz + z, Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
                    if (z <= -33 && Math.abs(x) <= 5)
                        poner(px + x, py + 1, pz + z, Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
                }
        BlockState dorado = Blocks.YELLOW_CONCRETE.defaultBlockState();
        poner(px, py + 2, pz - 35, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS.defaultBlockState()
                .setValue(StairBlock.FACING, Direction.NORTH));
        for (int y = 2; y <= 3; y++) {
            poner(px - 2, py + y, pz - 35, dorado);
            poner(px + 2, py + y, pz - 35, dorado);
        }
        for (int x = -2; x <= 2; x++)
            for (int y = 2; y <= 9; y++)
                poner(px + x, py + y, pz - 36, y == 9 ? dorado : Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
        for (int y = 10; y <= 12; y++) poner(px, py + y, pz - 36, dorado);
        // columnas de cuarzo
        int[] zs = {-24, -16, -8, 0, 8, 16, 24};
        for (int sx = -1; sx <= 1; sx += 2)
            for (int zc : zs) {
                int x = sx * 17;
                poner(px + x, py, pz + zc, Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState());
                for (int y = 1; y <= 24; y++) poner(px + x, py + y, pz + zc, Blocks.QUARTZ_PILLAR.defaultBlockState());
                poner(px + x, py + 25, pz + zc, Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState());
            }
        // lámparas colgantes
        int[] zl = {-20, -10, 0, 10, 20};
        for (int sx = -1; sx <= 1; sx += 2)
            for (int zc : zl) {
                int x = sx * 9;
                for (int y = 23; y <= 25; y++) poner(px + x, py + y, pz + zc, Blocks.CHAIN.defaultBlockState());
                poner(px + x, py + 22, pz + zc, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
            }
    }

    private static void terminar() {
        CapibaraEntity jefe = CapiJefe.CAPIBARA.get().create(nivel);
        if (jefe != null) {
            double bx = P.getX() + 0.5, bz = P.getZ() - 26 + 0.5;
            nivel.getChunk(((int) bx) >> 4, ((int) bz) >> 4);
            jefe.moveTo(bx, P.getY(), bz, 180f, 0f);
            jefe.configurarMazmorra(P);
            nivel.addFreshEntity(jefe);
        }
        if (jugador != null) {
            jugador.connection.teleport(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 180f, 0f);
            jugador.resetFallDistance();
            jugador.setInvulnerable(eraInvulnerable);
            jugador.sendSystemMessage(Component.literal("§aMazmorra lista. Ve hacia el §lnorte§r§a. Mobs de otros mods encontrados: "
                    + otros.size() + ". Palacio en X " + P.getX() + " Z " + P.getZ()));
            jugador = null;
        }
    }

    private static void poner(int x, int y, int z, BlockState s) {
        nivel.setBlock(new BlockPos(x, y, z), s, 2 | 16);
    }
}
