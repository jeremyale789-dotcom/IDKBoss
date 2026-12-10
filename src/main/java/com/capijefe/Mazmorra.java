package com.capijefe;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.level.ChunkEvent;

import java.util.*;
import java.util.function.Consumer;

/**
 * Mazmorra gigante generada de forma natural a ~5000 bloques del spawn.
 * Cada chunk nuevo de la zona se rellena poco a poco (sin congelar el servidor).
 */
public class Mazmorra {
    public static final int AX = 30, AZ = 40, PROFUNDIDAD = 16, HOYO = 11;
    private static final int COLS = 5, ROWS = 5, PITCH = 47, MEDIO = 23, RR = 17, ALTO = 14, ZANJA = 32;
    private static final int PRZ = -((ROWS - 1) * PITCH + MEDIO + 24 + AZ + 4); // z relativo del palacio
    private static final int MOB = 0, LOOT = 1, DECOR = 2, INICIO = 3, TESORO = 4;
    private static final int NADA = 0, CELDA = 1, MANGA = 2, TRINCHERA = 3, PALACIO = 4;
    private static final int Y_MIN = -24, Y_MAX = 31, SEG = 14, SEGS = 4, FLAGS = 2 | 16 | 32;

    public static class Lugar {
        public final BlockPos c, palacio;
        Lugar(BlockPos c) { this.c = c; this.palacio = c.offset(0, 0, PRZ); }
    }

    private static Lugar lugar;
    private static ServerLevel nivel0;
    private static long semilla;
    private static boolean[][] este, norte;
    private static int[][] tipo;
    private static Map<Long, List<Consumer<ServerLevel>>> acciones = new HashMap<>();
    private static final Map<Long, Integer> avance = new LinkedHashMap<>();

    public static Lugar lugar() { return lugar; }

    public static void limpiar() {
        lugar = null;
        nivel0 = null;
        avance.clear();
        acciones.clear();
    }

    // ================= UBICACIÓN Y DISEÑO =================
    public static void iniciar(ServerLevel n) {
        nivel0 = n;
        semilla = n.getSeed();
        Random r = new Random(semilla * 31 + 7);
        double ang = r.nextDouble() * Math.PI * 2, dist = 5000 + (r.nextDouble() - 0.5) * 600;
        int bx = (int) (Math.cos(ang) * dist), bz = (int) (Math.sin(ang) * dist);
        ChunkGenerator gen = n.getChunkSource().getGenerator();
        RandomState rs = n.getChunkSource().randomState();
        int x = bx, z = bz;
        for (int i = 0; i < 120 && !esTierra(gen, rs, x, z); i++) { // evita océanos y ríos
            x = bx + (int) (Math.cos(i * 0.7) * i * 40);
            z = bz + (int) (Math.sin(i * 0.7) * i * 40);
        }
        x = (x >> 4 << 4) + 8;
        z = (z >> 4 << 4) + 8;
        int h = gen.getFirstOccupiedHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, n, rs);
        int y = Mth.clamp(h, n.getMinBuildHeight() + 30, n.getMaxBuildHeight() - 45);
        lugar = new Lugar(new BlockPos(x, y, z));
        disenar();
    }

    private static boolean esTierra(ChunkGenerator gen, RandomState rs, int x, int z) {
        int[][] o = {{0, 0}, {70, 0}, {-70, 0}, {0, -140}, {0, -260}, {0, 50}, {100, -200}, {-100, -200}};
        for (int[] d : o) {
            Holder<Biome> b = gen.getBiomeSource().getNoiseBiome(Math.floorDiv(x + d[0], 4), 16,
                    Math.floorDiv(z + d[1], 4), rs.sampler());
            if (b.is(BiomeTags.IS_OCEAN) || b.is(BiomeTags.IS_RIVER) || b.is(BiomeTags.IS_BEACH)) return false;
        }
        return true;
    }

    private static int cx(int col) { return lugar.c.getX() + (col - 2) * PITCH; }
    private static int cz(int row) { return lugar.c.getZ() - row * PITCH; }

    private static void accion(int x, int z, Consumer<ServerLevel> a) {
        acciones.computeIfAbsent(ChunkPos.asLong(x >> 4, z >> 4), k -> new ArrayList<>()).add(a);
    }

    private static void disenar() {
        Random r = new Random(semilla ^ 0xD00DL);
        este = new boolean[COLS][ROWS];
        norte = new boolean[COLS][ROWS];
        tipo = new int[COLS][ROWS];
        acciones = new HashMap<>();
        boolean[][] vis = new boolean[COLS][ROWS];
        Deque<int[]> pila = new ArrayDeque<>();
        pila.push(new int[]{2, 0});
        vis[2][0] = true;
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!pila.isEmpty()) {
            int[] a = pila.peek();
            List<int[]> vec = new ArrayList<>();
            for (int[] d : dirs) {
                int nx = a[0] + d[0], nz = a[1] + d[1];
                if (nx >= 0 && nx < COLS && nz >= 0 && nz < ROWS && !vis[nx][nz]) vec.add(new int[]{nx, nz});
            }
            if (vec.isEmpty()) { pila.pop(); continue; }
            int[] n = vec.get(r.nextInt(vec.size()));
            if (n[0] == a[0] + 1) este[a[0]][a[1]] = true;
            else if (n[0] == a[0] - 1) este[n[0]][n[1]] = true;
            else if (n[1] == a[1] + 1) norte[a[0]][a[1]] = true;
            else norte[n[0]][n[1]] = true;
            vis[n[0]][n[1]] = true;
            pila.push(n);
        }
        for (int i = 0; i < 6; i++) { // atajos
            int col = r.nextInt(COLS), row = r.nextInt(ROWS);
            if (r.nextBoolean()) { if (col < COLS - 1) este[col][row] = true; }
            else if (row < ROWS - 1) norte[col][row] = true;
        }
        norte[2][ROWS - 1] = true; // salida hacia el palacio

        List<int[]> callejones = new ArrayList<>(), resto = new ArrayList<>();
        for (int col = 0; col < COLS; col++)
            for (int row = 0; row < ROWS; row++) {
                if (col == 2 && row == 0) { tipo[col][row] = INICIO; continue; }
                if (col == 2 && row == ROWS - 1) { tipo[col][row] = TESORO; continue; }
                int g = (este[col][row] ? 1 : 0) + (norte[col][row] ? 1 : 0) + (col > 0 && este[col - 1][row] ? 1 : 0)
                        + (row > 0 && norte[col][row - 1] ? 1 : 0);
                (g == 1 ? callejones : resto).add(new int[]{col, row});
            }
        Collections.shuffle(callejones, r);
        Collections.shuffle(resto, r);
        List<int[]> todas = new ArrayList<>(callejones);
        todas.addAll(resto);
        int y = lugar.c.getY();
        for (int i = 0; i < todas.size(); i++) {
            int col = todas.get(i)[0], row = todas.get(i)[1];
            int t = i < 8 ? LOOT : (i < 11 ? DECOR : MOB);
            tipo[col][row] = t;
            int x0 = cx(col), z0 = cz(row), idx = i;
            if (t == MOB) {
                for (int sx = -1; sx <= 1; sx += 2)
                    for (int sz = -1; sz <= 1; sz += 2) {
                        BlockPos p = new BlockPos(x0 + sx * 13, y, z0 + sz * 13);
                        accion(p.getX(), p.getZ(), l -> {
                            if (l.getBlockEntity(p) instanceof SpawnerBlockEntity sb)
                                sb.setEntityId(CapiJefe.SLIME.get(), RandomSource.create(p.asLong()));
                        });
                    }
            } else if (t == LOOT) {
                for (int s = -1; s <= 1; s += 2) {
                    BlockPos p = new BlockPos(x0 + s * 3, y + 1, z0);
                    int clase = (s == -1 && idx % 2 == 0) ? 1 : 0;
                    accion(p.getX(), p.getZ(), l -> llenar(l, p, clase));
                }
            }
        }
        // tesoro: cofre principal y cuatro más
        int tx = cx(2), tz = cz(ROWS - 1);
        int[][] cofres = {{0, 0, 2}, {4, 0, 3}, {-4, 0, 3}, {0, 4, 3}, {0, -4, 3}};
        for (int[] cf : cofres) {
            BlockPos p = new BlockPos(tx + cf[0], y + 2, tz + cf[1]);
            int clase = cf[2];
            accion(p.getX(), p.getZ(), l -> llenar(l, p, clase));
        }
        // el jefe, de espaldas frente al trono
        BlockPos P = lugar.palacio;
        accion(P.getX(), P.getZ() - 26, l -> {
            CapibaraEntity j = CapiJefe.CAPIBARA.get().create(l);
            if (j != null) {
                j.moveTo(P.getX() + 0.5, P.getY(), P.getZ() - 26 + 0.5, 180f, 0f);
                j.configurarMazmorra(P);
                l.addFreshEntity(j);
            }
        });
    }

    // ================= LOOT =================
    private static void llenar(ServerLevel l, BlockPos p, int clase) {
        if (!(l.getBlockEntity(p) instanceof ChestBlockEntity cb)) return;
        Random r = new Random(p.asLong() ^ semilla);
        List<ItemStack> it = new ArrayList<>();
        if (clase == 2) { // lo mejor del juego
            it.add(new ItemStack(Items.TOTEM_OF_UNDYING));
            it.add(new ItemStack(Items.TOTEM_OF_UNDYING));
            it.add(new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 8));
            it.add(new ItemStack(Items.GOLDEN_APPLE, 32));
        } else {
            it.add(new ItemStack(Items.GOLDEN_APPLE, clase == 3 ? 16 : 8 + r.nextInt(9)));
            if (clase != 3) it.add(new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 1 + r.nextInt(2)));
            if (clase == 1) it.add(new ItemStack(Items.TOTEM_OF_UNDYING));
            List<ItemStack> po = new ArrayList<>(List.of(
                    pocion(Items.POTION, Potions.STRONG_HEALING), pocion(Items.POTION, Potions.STRONG_HEALING),
                    pocion(Items.POTION, Potions.STRONG_HEALING), pocion(Items.POTION, Potions.STRONG_REGENERATION),
                    pocion(Items.POTION, Potions.STRONG_STRENGTH), pocion(Items.POTION, Potions.STRONG_SWIFTNESS),
                    pocion(Items.POTION, Potions.LONG_FIRE_RESISTANCE),
                    pocion(Items.SPLASH_POTION, Potions.STRONG_HEALING), pocion(Items.SPLASH_POTION, Potions.STRONG_HEALING)));
            Collections.shuffle(po, r);
            it.addAll(po.subList(0, 6));
            it.add(new ItemStack(Items.ARROW, 64));
            it.add(new ItemStack(Items.ARROW, 64));
            it.add(new ItemStack(Items.SPECTRAL_ARROW, 32));
        }
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < 27; i++) slots.add(i);
        Collections.shuffle(slots, r);
        for (int i = 0; i < it.size(); i++) cb.setItem(slots.get(i), it.get(i));
        cb.setChanged();
    }

    private static ItemStack pocion(Item base, Holder<Potion> p) { return PotionContents.createItemStack(base, p); }

    // ================= GENERACIÓN POR CHUNKS =================
    public static void alCargar(ChunkEvent.Load e) {
        if (lugar == null || !(e.getLevel() instanceof ServerLevel l) || l.dimension() != Level.OVERWORLD) return;
        ChunkPos p = e.getChunk().getPos();
        int minX = p.getMinBlockX(), minZ = p.getMinBlockZ();
        BlockPos c = lugar.c;
        int ancho = 2 * PITCH + MEDIO;
        if (minX + 15 < c.getX() - ancho - 8 || minX > c.getX() + ancho + 8
                || minZ + 15 < c.getZ() + PRZ - AZ - 8 || minZ > c.getZ() + MEDIO + ZANJA + 8) return;
        if (e.getChunk().getBlockState(new BlockPos(minX, c.getY() + Y_MIN, minZ)).is(Blocks.BEDROCK)) return; // ya hecho
        avance.putIfAbsent(p.toLong(), 0);
    }

    public static void tick() {
        if (avance.isEmpty() || nivel0 == null || lugar == null) return;
        long fin = System.nanoTime() + 12_000_000L;
        Iterator<Map.Entry<Long, Integer>> it = avance.entrySet().iterator();
        while (it.hasNext() && System.nanoTime() < fin) {
            Map.Entry<Long, Integer> en = it.next();
            long k = en.getKey();
            if (!nivel0.hasChunk(ChunkPos.getX(k), ChunkPos.getZ(k))) { it.remove(); continue; }
            int seg = en.getValue();
            procesar(nivel0, k, seg);
            if (seg >= SEGS - 1) { finalizar(nivel0, k); it.remove(); }
            else en.setValue(seg + 1);
        }
    }

    private static void procesar(ServerLevel l, long k, int seg) {
        int cxc = ChunkPos.getX(k), czc = ChunkPos.getZ(k);
        int y0 = Y_MIN + seg * SEG, y1 = Math.min(Y_MAX, y0 + SEG - 1);
        BlockPos c = lugar.c;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int dx = 0; dx < 16; dx++)
            for (int dz = 0; dz < 16; dz++) {
                int x = cxc * 16 + dx, z = czc * 16 + dz, rx = x - c.getX(), rz = z - c.getZ();
                int zona = zona(rx, rz);
                if (zona == NADA) continue;
                int col = 0, row = 0, lx = 0, lz = 0;
                if (zona == CELDA) {
                    int u = rx + 2 * PITCH + MEDIO, v = -rz + MEDIO;
                    col = u / PITCH;
                    row = v / PITCH;
                    lx = u % PITCH - MEDIO;
                    lz = rz + row * PITCH;
                }
                for (int ry = y0; ry <= y1; ry++) {
                    m.set(x, c.getY() + ry, z);
                    BlockState s;
                    if (zona == CELDA) s = bloqueCelda(col, row, lx, lz, ry, rx, rz);
                    else if (zona == MANGA) s = bloqueManga(rx, ry, rz);
                    else if (zona == TRINCHERA) s = bloqueTrinchera(rx, ry, rz);
                    else s = palacio(rx, ry, rz - PRZ);
                    if (s != null) { l.setBlock(m, s, FLAGS); continue; }
                    if (zona == PALACIO) continue;
                    if (ry <= -3) { // cimientos sobre huecos y agua
                        BlockState cur = l.getBlockState(m);
                        if (cur.isAir() || !cur.getFluidState().isEmpty()) l.setBlock(m, muroCelda(rx, ry, rz), FLAGS);
                    } else if (zona == CELDA && ry >= 16) { // quita árboles que quedaron flotando
                        BlockState cur = l.getBlockState(m);
                        if (cur.is(BlockTags.LEAVES) || cur.is(BlockTags.LOGS)) l.setBlock(m, aire(), FLAGS);
                    }
                }
            }
    }

    private static void finalizar(ServerLevel l, long k) {
        List<Consumer<ServerLevel>> acs = acciones.get(k);
        if (acs != null) for (Consumer<ServerLevel> a : acs) a.accept(l);
        l.setBlock(new BlockPos(ChunkPos.getX(k) * 16, lugar.c.getY() + Y_MIN, ChunkPos.getZ(k) * 16),
                Blocks.BEDROCK.defaultBlockState(), FLAGS); // marca "este chunk ya está hecho"
    }

    private static int zona(int rx, int rz) {
        int pz = rz - PRZ;
        if (Math.abs(rx) <= AX + 4 && Math.abs(pz) <= AZ + 4
                && (double) rx * rx / ((AX + 4) * (AX + 4)) + (double) pz * pz / ((AZ + 4) * (AZ + 4)) <= 1) return PALACIO;
        int borde = -((ROWS - 1) * PITCH + MEDIO);
        int ancho = 2 * PITCH + MEDIO;
        if (rx >= -ancho && rx <= ancho && rz <= MEDIO && rz >= borde) return CELDA;
        if (Math.abs(rx) <= 5 && rz < borde && rz >= PRZ + AZ + 4) return MANGA;
        if (Math.abs(rx) <= 5 && rz > MEDIO && rz <= MEDIO + ZANJA) return TRINCHERA;
        return NADA;
    }

    // ================= BLOQUES: LABERINTO =================
    private static BlockState aire() { return Blocks.AIR.defaultBlockState(); }
    private static BlockState b(Block x) { return x.defaultBlockState(); }

    private static int hash(int x, int y, int z) {
        return Math.floorMod(x * 73856093 ^ y * 19349663 ^ z * 83492791, 100);
    }

    private static BlockState muroCelda(int x, int y, int z) {
        int h = hash(x, y, z);
        return b(h < 70 ? Blocks.DEEPSLATE_BRICKS : h < 85 ? Blocks.CRACKED_DEEPSLATE_BRICKS
                : h < 95 ? Blocks.DEEPSLATE_TILES : Blocks.POLISHED_BLACKSTONE_BRICKS);
    }

    private static boolean pasillo(int col, int row, int lx, int lz) {
        boolean sobreX = Math.abs(lz) <= 3, sobreZ = Math.abs(lx) <= 3;
        if (sobreX && lx >= 0 && este[col][row]) return true;
        if (sobreX && lx <= 0 && col > 0 && este[col - 1][row]) return true;
        if (sobreZ && lz <= 0 && norte[col][row]) return true;
        return sobreZ && lz >= 0 && ((row > 0 && norte[col][row - 1]) || (col == 2 && row == 0));
    }

    private static BlockState bloqueCelda(int col, int row, int lx, int lz, int ry, int rx, int rz) {
        if (ry < -2 || ry > ALTO + 1) return null;
        int t = tipo[col][row];
        boolean enSala = Math.abs(lx) <= RR && Math.abs(lz) <= RR;
        boolean enPas = !enSala && pasillo(col, row, lx, lz);
        if (ry == -2) return muroCelda(rx, ry, rz);
        if (ry == -1) return enSala ? suelo(t, lx, lz, rx, rz) : enPas ? b(Blocks.DEEPSLATE_TILES) : muroCelda(rx, ry, rz);
        if (ry <= ALTO - 1) {
            if (enSala) return sala(t, lx, ry, lz);
            if (enPas && ry <= 6) return aire();
        }
        if (enPas && ry == 7 && ((Math.floorMod(lx, 8) == 0 && lz == 0) || (Math.floorMod(lz, 8) == 0 && lx == 0)))
            return b(Blocks.SEA_LANTERN);
        return muroCelda(rx, ry, rz);
    }

    private static BlockState suelo(int t, int lx, int lz, int rx, int rz) {
        int a = Math.abs(lx), bb = Math.abs(lz);
        if (t == DECOR && bb >= 7 && bb <= 9 && a >= 4 && a <= 14) return b(Blocks.LAVA); // fosos de lava con puente
        if (a <= 1 || bb <= 1) return b(Blocks.POLISHED_BLACKSTONE_BRICKS);
        if (hash(rx, 0, rz) % 12 == 0) return b(Blocks.CRACKED_DEEPSLATE_TILES);
        return b((((lx >> 2) + (lz >> 2)) & 1) == 0 ? Blocks.DEEPSLATE_TILES : Blocks.POLISHED_DEEPSLATE);
    }

    private static BlockState cofreSur() {
        return Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH);
    }

    private static BlockState sala(int t, int lx, int ry, int lz) {
        int a = Math.abs(lx), bb = Math.abs(lz);
        // pilares
        if ((a == 10 && (bb == 10 || bb == 0)) || (a == 0 && bb == 10))
            return b(ry == 0 || ry == 12 ? Blocks.CHISELED_POLISHED_BLACKSTONE : Blocks.POLISHED_BLACKSTONE_BRICKS);
        // braseros de almas y telarañas en las esquinas
        if (a == 16 && bb == 16) return ry == 0 ? b(Blocks.SOUL_CAMPFIRE) : ry == 13 ? b(Blocks.COBWEB) : aire();
        // lámparas colgantes
        if (a == 5 && bb == 5) {
            if (ry >= 10 && ry <= 13) return b(Blocks.CHAIN);
            if (ry == 9) return Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
        }
        // nervaduras del techo
        if (ry == ALTO - 1 && (a % 8 == 0 || bb % 8 == 0)) return b(Blocks.DEEPSLATE_TILES);
        switch (t) {
            case MOB -> {
                if (a == 13 && bb == 13 && ry == 0) return b(Blocks.SPAWNER);
                if (ry == 0 && hash(lx, 3, lz) % 40 == 0) return b(Blocks.BONE_BLOCK);
                if (ry == 0 && hash(lx, 5, lz) % 90 == 1) return b(Blocks.SKELETON_SKULL);
            }
            case LOOT -> {
                if (ry == 0 && a <= 5 && bb <= 5) return b(Blocks.CHISELED_POLISHED_BLACKSTONE);
                if (ry == 1 && a == 3 && lz == 0) return cofreSur();
                if (ry == 1 && a == 5 && bb == 5) return b(Blocks.SOUL_CAMPFIRE);
                if (ry == 0 && a <= 1 && bb > 5) return b(Blocks.RED_CARPET);
            }
            case DECOR -> {
                if (a == 16 && bb <= 12 && ry <= 3) return b(Blocks.BOOKSHELF);
                if (ry == 0 && a <= 1 && bb != 0) return b(Blocks.RED_CARPET);
            }
            case INICIO -> {
                if (ry == 0 && a <= 1) return b(Blocks.RED_CARPET);
            }
            case TESORO -> {
                if (ry == 0 && a <= 8 && bb <= 8) return b(Blocks.POLISHED_BLACKSTONE_BRICKS);
                if (ry == 1 && a <= 5 && bb <= 5) return b(Blocks.YELLOW_CONCRETE);
                if (ry == 2 && ((a == 0 && bb == 0) || (a == 4 && bb == 0) || (a == 0 && bb == 4))) return cofreSur();
                if (ry == 2 && a == 5 && bb == 5) return b(Blocks.SOUL_CAMPFIRE);
                if (ry == 0 && a <= 1 && bb > 8) return b(Blocks.RED_CARPET);
            }
            default -> { }
        }
        return aire();
    }

    private static BlockState bloqueManga(int rx, int ry, int rz) {
        if (ry < -2 || ry > 8) return null;
        if (ry == -2) return muroCelda(rx, ry, rz);
        if (ry == -1) return Math.abs(rx) <= 3 ? b(Blocks.DEEPSLATE_TILES) : muroCelda(rx, ry, rz);
        if (Math.abs(rx) <= 3 && ry <= 6) return aire();
        if (ry == 7 && rx == 0 && Math.floorMod(rz, 8) == 0) return b(Blocks.SEA_LANTERN);
        return muroCelda(rx, ry, rz);
    }

    private static BlockState bloqueTrinchera(int rx, int ry, int rz) {
        if (ry < -2 || ry > 20) return null;
        if (Math.abs(rx) <= 3) return ry == -2 ? muroCelda(rx, ry, rz) : ry == -1 ? b(Blocks.DEEPSLATE_TILES) : aire();
        return ry <= 1 ? muroCelda(rx, ry, rz) : null;
    }

    // ================= BLOQUES: PALACIO Y CAVERNA =================
    private static double ruido(int x, int z) {
        return 0.5 + 0.25 * Math.sin(x * 0.23 + z * 0.11) + 0.25 * Math.sin(z * 0.19 - x * 0.13 + 1.3);
    }

    private static BlockState roca(int x, int y, int z) {
        int h = hash(x, y, z);
        return b(h < 35 ? Blocks.DEEPSLATE : h < 55 ? Blocks.TUFF : h < 75 ? Blocks.COBBLED_DEEPSLATE
                : h < 85 ? Blocks.SMOOTH_BASALT : h < 93 ? Blocks.DRIPSTONE_BLOCK : Blocks.DEEPSLATE);
    }

    private static BlockState palacio(int px, int ry, int pz) {
        int R = PROFUNDIDAD;
        if (ry < -(R + 7) || ry > 29) return null;
        int apx = Math.abs(px);
        double e = (double) px * px / (AX * AX) + (double) pz * pz / (AZ * AZ);
        boolean dentro = e <= 1;
        if (!dentro) {
            if (apx <= 3 && pz >= AZ) { // pasillo y puerta (cerrada de inicio)
                if (ry == -1) return b(Blocks.DEEPSLATE_TILES);
                if (ry >= 0 && ry <= 6) return (pz == AZ + 1 || pz == AZ + 2) ? b(Blocks.REINFORCED_DEEPSLATE) : aire();
            }
            double e12 = (double) px * px / ((AX + 2) * (AX + 2)) + (double) pz * pz / ((AZ + 2) * (AZ + 2));
            if (ry <= -(R + 6) || ry >= 28 || e12 > 1) return b(Blocks.REINFORCED_DEEPSLATE);
            if (ry >= -2) {
                if (ry == 6 || ry == 7) return b(Blocks.CHISELED_POLISHED_BLACKSTONE);
                return b(hash(px, ry, pz) < 12 ? Blocks.CRACKED_DEEPSLATE_BRICKS : Blocks.DEEPSLATE_BRICKS);
            }
            return roca(px, ry, pz);
        }
        if (ry <= -(R + 6) || ry >= 28) return b(Blocks.REINFORCED_DEEPSLATE);
        if (ry >= 26) return b(ry == 26 && px % 8 == 0 && pz % 8 == 0 ? Blocks.SEA_LANTERN : Blocks.DEEPSLATE_BRICKS);
        if (ry >= 0) return salon(px, ry, pz);
        if (ry >= -2) return b(((px + pz) & 1) == 0 ? Blocks.POLISHED_BLACKSTONE : Blocks.POLISHED_DEEPSLATE);
        // caverna bajo el palacio
        double borde = Mth.clamp((1 - e) / 0.25, 0, 1);
        int yf = -R - 1 + (int) Math.round(ruido(px, pz) * 2) + (int) Math.round((1 - borde) * 8);
        int yc = -4 - (int) Math.round(ruido(pz + 17, px - 9) * 2) - (int) Math.round((1 - borde) * 8);
        int h = hash(px, 0, pz);
        if (ry <= yf || ry > yc) {
            if (ry == yc + 1 && h % 23 == 2 && yc > yf + 3)
                return b(h % 2 == 0 ? Blocks.SHROOMLIGHT : Blocks.OCHRE_FROGLIGHT);
            return roca(px, ry, pz);
        }
        if (e < 0.85 && Math.hypot(px, pz) > 14 && yc > yf + 3) {
            if (h % 17 == 0 && ry > yc - (2 + h % 4)) return b(Blocks.DRIPSTONE_BLOCK);
            if (h % 19 == 1 && ry <= yf + 2 + h % 3) return b(Blocks.DRIPSTONE_BLOCK);
        }
        return aire();
    }

    private static BlockState salon(int px, int ry, int pz) {
        int apx = Math.abs(px);
        if (ry == 0 && apx <= 2 && pz >= -29 && pz <= 37) return b(Blocks.RED_CARPET);
        if (pz <= -30 && apx <= 8) { // tarima
            if (ry == 0) return b(Blocks.POLISHED_BLACKSTONE_BRICKS);
            if (ry == 1 && pz <= -33 && apx <= 5) return b(Blocks.POLISHED_BLACKSTONE_BRICKS);
        }
        // trono
        if (px == 0 && pz == -35 && ry == 2) return Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS.defaultBlockState()
                .setValue(StairBlock.FACING, Direction.NORTH);
        if (apx == 2 && pz == -35 && (ry == 2 || ry == 3)) return b(Blocks.YELLOW_CONCRETE);
        if (pz == -36 && apx <= 2 && ry >= 2 && ry <= 9) return b(ry == 9 ? Blocks.YELLOW_CONCRETE : Blocks.POLISHED_BLACKSTONE_BRICKS);
        if (pz == -36 && px == 0 && ry >= 10 && ry <= 12) return b(Blocks.YELLOW_CONCRETE);
        // columnas de cuarzo
        if (apx == 17 && Math.floorMod(pz, 8) == 0 && Math.abs(pz) <= 24)
            return b(ry == 0 || ry == 25 ? Blocks.CHISELED_QUARTZ_BLOCK : Blocks.QUARTZ_PILLAR);
        // lámparas colgantes
        if (apx == 9 && Math.floorMod(pz, 10) == 0 && Math.abs(pz) <= 20) {
            if (ry >= 23 && ry <= 25) return b(Blocks.CHAIN);
            if (ry == 22) return Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
        }
        // braseros junto a la alfombra
        if (ry == 0 && apx == 4 && Math.floorMod(pz + 4, 8) == 0 && pz >= -20 && pz <= 28) return b(Blocks.SOUL_CAMPFIRE);
        return aire();
    }

    // ================= PUERTA DEL JEFE =================
    public static void puerta(ServerLevel l, BlockPos salon, boolean cerrada) {
        BlockState s = cerrada ? b(Blocks.REINFORCED_DEEPSLATE) : aire();
        for (int x = -3; x <= 3; x++)
            for (int y = 0; y <= 6; y++)
                for (int z = AZ + 1; z <= AZ + 2; z++) l.setBlock(salon.offset(x, y, z), s, 2 | 16);
    }

    // ================= COMANDO =================
    public static void comando(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("capimazmorra")
                .executes(ctx -> localizar(ctx.getSource()))
                .then(Commands.literal("ir").requires(s -> s.hasPermission(2)).executes(ctx -> ir(ctx.getSource()))));
    }

    private static int localizar(CommandSourceStack src) {
        if (lugar == null) {
            src.sendFailure(Component.literal("La mazmorra aún no está calculada (el mundo debe estar cargado)."));
            return 0;
        }
        Vec3 pos = src.getPosition();
        int dist = (int) Math.hypot(lugar.c.getX() - pos.x, lugar.c.getZ() - pos.z);
        MutableComponent m = Component.literal("§6Mazmorra del Señor Capibara§r: X " + lugar.c.getX()
                + "  Z " + lugar.c.getZ() + "  (a " + dist + " bloques). La entrada está en el lado sur. ");
        m.append(Component.literal("§a[ir (solo OP)]").withStyle(
                Style.EMPTY.withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/capimazmorra ir"))));
        src.sendSuccess(() -> m, false);
        return 1;
    }

    private static int ir(CommandSourceStack src) {
        try {
            ServerPlayer p = src.getPlayerOrException();
            if (lugar == null || p.level() != nivel0) {
                src.sendFailure(Component.literal("Ve al Overworld primero."));
                return 0;
            }
            int x = lugar.c.getX(), z = lugar.c.getZ() + MEDIO + ZANJA + 20;
            nivel0.getChunk(x >> 4, z >> 4);
            int y = nivel0.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            p.connection.teleport(x + 0.5, y, z + 0.5, 180f, 0f);
            return 1;
        } catch (Exception ex) {
            return 0;
        }
    }
}
