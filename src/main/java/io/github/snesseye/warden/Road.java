package io.github.snesseye.warden;

import static io.github.snesseye.warden.Realm.*;
import static org.bukkit.Material.*;

import org.bukkit.Material;
import org.bukkit.generator.ChunkGenerator.ChunkData;

final class Road {
  // Nine wide. The seven inner lanes keep a level collision surface even under the lamps.
  static Material tile(int x, int z, int h) {
    int a = Math.abs(x), span = Math.floorMod(z, 32), d = Math.min(span, 32 - span);
    int noise = Math.floorMod(x * 3191 + z * 1193 + x * z * 127 + z * z * 71, 100);
    if (h == 0) {
      if (a == 4) return d <= 1 || d == 16 ? CHISELED_SANDSTONE : DARK_OAK_PLANKS;
      if (d + a == 3 || d == 0 && a == 3) return WAXED_CUT_COPPER;
      if (d == 0 && a == 0) return OCHRE_FROGLIGHT;
      if (a == 3) return noise < 24 ? CUT_SANDSTONE : SMOOTH_SANDSTONE;
      if (a == 2) return noise < 36 ? BIRCH_PLANKS : OAK_PLANKS;
      if (d == 16) return WAXED_EXPOSED_CUT_COPPER;
      return noise < 38
          ? SANDSTONE
          : noise < 65 ? SMOOTH_SANDSTONE : noise < 85 ? CUT_SANDSTONE : END_STONE_BRICKS;
    }
    if (a == 4) {
      if (d == 0)
        return switch (h) {
          case 1 -> CHISELED_SANDSTONE;
          case 2, 3, 4 -> DARK_OAK_LOG;
          case 5 -> WAXED_CUT_COPPER;
          case 6 -> DARK_OAK_SLAB;
          default -> AIR;
        };
      if (d == 16)
        return switch (h) {
          case 1 -> SANDSTONE_WALL;
          case 2 -> LANTERN;
          default -> AIR;
        };
      if (h == 1 && d % 8 > 1) return noise < 24 ? CUT_SANDSTONE_SLAB : SMOOTH_SANDSTONE_SLAB;
    }
    if (d == 0 && a == 3 && h == 5) return DARK_OAK_PLANKS;
    if (d == 0 && a == 2)
      return switch (h) {
        case 4 -> OCHRE_FROGLIGHT;
        case 5 -> DARK_OAK_SLAB;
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
}
