package io.github.snesseye.warden;

import static io.github.snesseye.warden.Realm.*;
import static org.bukkit.Material.*;

import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.generator.ChunkGenerator.ChunkData;
import org.bukkit.persistence.PersistentDataType;

final class Road {
  // Nine wide. The seven inner lanes keep a level collision surface even under the lamps.
  static Material tile(int x, int z, int h) {
    int a = Math.abs(x), span = Math.floorMod(z, 32), d = Math.min(span, 32 - span);
    int noise = Math.floorMod(x * 3191 + z * 1193 + x * z * 127 + z * z * 71, 100);
    if (h == 0) {
      if (a == 4) return d <= 1 || d == 16 ? CHISELED_STONE_BRICKS : POLISHED_DEEPSLATE;
      if (d + a == 3 || d == 0 && a == 3) return WAXED_EXPOSED_CUT_COPPER;
      if (d == 0 && a == 0) return OCHRE_FROGLIGHT;
      if (a == 3)
        return noise < 13 ? MOSSY_STONE_BRICKS : noise < 28 ? CRACKED_STONE_BRICKS : STONE_BRICKS;
      if (a == 2)
        return noise < 45
            ? ANDESITE
            : noise < 75 ? COBBLESTONE : noise < 90 ? STONE : MOSSY_COBBLESTONE;
      if (d == 16) return POLISHED_ANDESITE;
      return noise < 40
          ? STONE_BRICKS
          : noise < 64
              ? STONE
              : noise < 80 ? ANDESITE : noise < 92 ? COBBLESTONE : CRACKED_STONE_BRICKS;
    }
    if (a == 4) {
      if (d == 0)
        return switch (h) {
          case 1 -> CHISELED_STONE_BRICKS;
          case 2, 3, 4 -> DARK_OAK_LOG;
          case 5 -> WAXED_CUT_COPPER;
          case 6 -> DEEPSLATE_TILE_SLAB;
          default -> AIR;
        };
      if (d == 16)
        return switch (h) {
          case 1 -> STONE_BRICK_WALL;
          case 2 -> LANTERN;
          default -> AIR;
        };
      if (h == 1 && d % 8 > 1) return noise < 24 ? MOSSY_COBBLESTONE_SLAB : STONE_BRICK_SLAB;
    }
    if (d == 0 && a == 3 && h == 5) return DARK_OAK_PLANKS;
    if (d == 0 && a == 2)
      return switch (h) {
        case 4 -> OCHRE_FROGLIGHT;
        case 5 -> DEEPSLATE_TILE_SLAB;
        default -> AIR;
      };
    return AIR;
  }

  static void pave(ChunkData data, int i, int j, int x, int z) {
    for (int h = 0; h <= 6; h++) {
      Material m = tile(x, z, h);
      if (m != AIR) data.setBlock(i, Y + h, j, m);
    }
  }

  static Material old(int x, int z, int h) {
    int a = Math.abs(x);
    if (h == 0)
      return a == 4
          ? POLISHED_ANDESITE
          : a == 3 ? STONE_BRICKS : z % 32 == 0 ? POLISHED_DEEPSLATE : COBBLESTONE;
    if (a != 4 || z % 32 != 0) return AIR;
    return switch (h) {
      case 1 -> CHISELED_STONE_BRICKS;
      case 2, 3, 4 -> SPRUCE_FENCE;
      case 5 -> OCHRE_FROGLIGHT;
      case 6 -> DEEPSLATE_TILE_SLAB;
      default -> AIR;
    };
  }

  // Upgrade only a matching original road cross-section. Leave containers and player edits alone.
  static void refresh(Warden plugin, Chunk chunk) {
    int cx = chunk.getX(), start = chunk.getZ() * 16;
    if (cx < -1 || cx > 0 || start + 15 <= R || start > ROAD) return;
    var state = chunk.getPersistentDataContainer();
    var flag = new NamespacedKey(plugin, "paving_v5");
    if (state.has(flag, PersistentDataType.BYTE)) return;
    int side = cx == 0 ? 1 : -1;
    for (int z = Math.max(R + 1, start); z <= Math.min(start + 15, ROAD); z++) {
      if (chunk.getBlock((4 * side) & 15, Y, z & 15).getType() != POLISHED_ANDESITE) continue;
      for (int x = cx == 0 ? 0 : -4; x <= (cx == 0 ? 4 : -1); x++) {
        for (int h = 0; h <= 6; h++) {
          Block b = chunk.getBlock(x & 15, Y + h, z & 15);
          Material from = old(x, z, h), to = tile(x, z, h);
          if (from == to) continue;
          if (b.getType() == from || from == COBBLESTONE && b.getType() == ANDESITE)
            b.setType(to, false);
        }
      }
    }
    state.set(flag, PersistentDataType.BYTE, (byte) 1);
  }
}
