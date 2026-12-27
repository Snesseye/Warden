package io.github.snesseye.warden;

import static io.github.snesseye.warden.Realm.*;
import static org.bukkit.Material.*;

import org.bukkit.Material;
import org.bukkit.generator.ChunkGenerator.ChunkData;

/** Continuous boardwalk. All details derive from world coordinates, even across chunk seams. */
final class Road {
  static final int TOP = 9, HALF = 6;

  static Material tile(int x, int z, int h) {
    int a = Math.abs(x), phase = Math.floorMod(z - 80, 96);
    int d = Math.abs(Math.floorMod(phase + 12, 24) - 12);
    int stripe = Math.abs(Math.floorMod(z + 6, 12) - 6);
    if (h == 0) {
      if (a == HALF) return d == 0 ? CHISELED_SANDSTONE : d == 12 ? SEA_LANTERN : JUNGLE_PLANKS;
      if (a == HALF - 1) return d < 2 ? WAXED_CUT_COPPER : SMOOTH_SANDSTONE;
      if (stripe + a == 2) return WAXED_OXIDIZED_CUT_COPPER;
      if (stripe == 0 && a == 0) return OCHRE_FROGLIGHT;
      if (a == 4 || a == 2) return z % 4 == 0 ? OAK_PLANKS : BIRCH_PLANKS;
      return z % 6 == 0
          ? CUT_SANDSTONE
          : Math.floorMod(x * 11 + z * 13, 9) < 3 ? SANDSTONE : SMOOTH_SANDSTONE;
    }
    if (phase == 4 && a == HALF && z >= 80 && z <= ROAD - 4) {
      if (h <= 5) return h == 1 ? CHISELED_SANDSTONE : STRIPPED_JUNGLE_LOG;
      if (h == 6) return JUNGLE_PLANKS;
    }
    if (a == HALF) {
      if (d == 0)
        return switch (h) {
          case 1 -> CHISELED_SANDSTONE;
          case 2, 3, 4, 5 -> STRIPPED_JUNGLE_LOG;
          case 6 -> JUNGLE_PLANKS;
          case 7 -> WAXED_CUT_COPPER_SLAB;
          default -> AIR;
        };
      if (d == 12)
        return switch (h) {
          case 1 -> SANDSTONE_WALL;
          case 2 -> LANTERN;
          default -> AIR;
        };
      if (h == 1 && d % 6 >= 2 && d % 6 <= 4) return SMOOTH_SANDSTONE_SLAB;
    }
    if (d == 0 && a == HALF - 1 && h == 6) return JUNGLE_PLANKS;
    if (d == 0 && a == HALF - 2 && h == 5) return OCHRE_FROGLIGHT;
    if (d == 0 && a == HALF - 2 && h == 6) return JUNGLE_SLAB;
    // The trade winds stretch a striped shade sail across every fourth pair of lamps.
    if (phase <= 4 && z >= 80 && z <= ROAD - 4) {
      if (phase == 0 && h == 7) return JUNGLE_PLANKS;
      if (h == 9 - (a + 1) / 3 && phase != 0) return (x & 1) == 0 ? WHITE_WOOL : LIGHT_BLUE_WOOL;
      if (phase == 1 && a == HALF && h == 6) return JUNGLE_PLANKS;
    }
    return AIR;
  }

  static boolean oldDecoration(Material m) {
    return switch (m) {
      case STRIPPED_JUNGLE_LOG,
          JUNGLE_PLANKS,
          JUNGLE_SLAB,
          WAXED_CUT_COPPER_SLAB,
          WHITE_WOOL,
          LIGHT_BLUE_WOOL,
          SHORT_GRASS,
          DANDELION,
          POPPY,
          OXEYE_DAISY,
          CORNFLOWER,
          AZURE_BLUET,
          ALLIUM,
          WHITE_TULIP,
          CHISELED_SANDSTONE,
          DARK_OAK_LOG,
          WAXED_CUT_COPPER,
          DARK_OAK_SLAB,
          SANDSTONE_WALL,
          LANTERN,
          CUT_SANDSTONE_SLAB,
          SMOOTH_SANDSTONE_SLAB,
          DARK_OAK_PLANKS,
          OCHRE_FROGLIGHT ->
          true;
      default -> false;
    };
  }

  static void pave(ChunkData data, int i, int j, int x, int z) {
    for (int h = 0; h <= TOP; h++) {
      Material m = tile(x, z, h);
      if (m != AIR) data.setBlock(i, Y + h, j, m);
    }
  }
}
