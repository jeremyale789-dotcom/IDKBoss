package com.capijefe;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public class Mazmorra {
    public static final int RADIO = 30, PROFUNDIDAD = 26, ALTO = 20;

    public static void construir(ServerPlayer jugador) {
        ServerLevel l = jugador.serverLevel();
        int y = Math.max(jugador.blockPosition().getY(), l.getMinBuildHeight() + 30);
        BlockPos c = new BlockPos(jugador.getBlockX(), y, jugador.getBlockZ());
        int r = RADIO + 1, fondo = -PROFUNDIDAD - 2;

        // Arena de dos pisos
        for (int x = -r; x <= r; x++)
            for (int z = -r; z <= r; z++)
                for (int h = fondo; h <= ALTO; h++) {
                    boolean pared = Math.abs(x) == r || Math.abs(z) == r;
                    boolean piso = h == -1 || h == -2 || h <= -PROFUNDIDAD - 1;
                    Block b = Blocks.AIR;
                    if (pared) b = (h % 7 == 3 && (x + z) % 5 == 0) ? Blocks.SEA_LANTERN : Blocks.REINFORCED_DEEPSLATE;
                    else if (h == ALTO) b = (x % 8 == 0 && z % 8 == 0) ? Blocks.SEA_LANTERN : Blocks.DEEPSLATE_BRICKS;
                    else if (piso) {
                        if (x % 8 == 0 && z % 8 == 0) b = Blocks.SEA_LANTERN;
                        else b = Math.max(Math.abs(x), Math.abs(z)) % 6 == 0 ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.DEEPSLATE_TILES;
                    }
                    poner(l, c.offset(x, h, z), b);
                }

        // Pasillo y antecámara al sur
        sala(l, c, -3, 3, r, r + 24, 7);
        sala(l, c, -10, 10, r + 24, r + 44, 11);
        for (int x = -2; x <= 2; x++)
            for (int h = 0; h <= 5; h++) {
                poner(l, c.offset(x, h, r), Blocks.AIR);
                poner(l, c.offset(x, h, r + 24), Blocks.AIR);
            }

        CapibaraEntity jefe = CapiJefe.CAPIBARA.get().create(l);
        if (jefe != null) {
            jefe.moveTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 0, 0);
            jefe.configurarMazmorra(c);
            l.addFreshEntity(jefe);
        }
        jugador.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + r + 38.5);
        jugador.sendSystemMessage(Component.literal("§cEl Señor Capibara te espera..."));
    }

    private static void sala(ServerLevel l, BlockPos c, int x1, int x2, int z1, int z2, int alto) {
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++)
                for (int h = -1; h <= alto; h++) {
                    boolean borde = x == x1 || x == x2 || z == z1 || z == z2 || h == -1 || h == alto;
                    Block b = !borde ? Blocks.AIR
                            : (x % 4 == 0 && z % 4 == 0) ? Blocks.SEA_LANTERN : Blocks.DEEPSLATE_BRICKS;
                    poner(l, c.offset(x, h, z), b);
                }
    }

    private static void poner(ServerLevel l, BlockPos p, Block b) {
        l.setBlock(p, b.defaultBlockState(), 2);
    }
}
