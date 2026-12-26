package io.github.snesseye.warden;

import static io.github.snesseye.warden.Realm.*;
import static org.bukkit.Material.*;

import java.util.List;
import java.util.Random;
import org.bukkit.*;
import org.bukkit.block.Biome;
import org.bukkit.generator.*;

/** Column heights are independent of chunk order. The protected road is generated lazily. */
final class Vale extends ChunkGenerator {
  static int height(int x, int z) {
    double hill =
        3 * Math.sin(x * .038 + Math.cos(z * .035))
            + 2 * Math.sin(z * .06)
            + 3.6 * Math.cos((x + z) * .021)
            + 1.2 * Math.sin((x - z) * .08);
    int d =
        Math.min(
            Math.max(Math.abs(x), Math.abs(z)) - R,
            Math.max(Math.abs(x) - 6, Math.max(-z, z - ROAD)));
    double fade = Math.clamp(d / 52d, 0., 1.);
    return Y + (int) Math.round(hill * fade * fade * (3 - 2 * fade));
  }

  @Override
  public Location getFixedSpawnLocation(World w, Random random) {
    return new Location(w, .5, Y + 1, -3.5);
  }

  @Override
  public boolean shouldGenerateMobs() {
    return true;
  }

  @Override
  public BiomeProvider getDefaultBiomeProvider(WorldInfo w) {
    return new BiomeProvider() {
      @Override
      public Biome getBiome(WorldInfo info, int x, int y, int z) {
        return Biome.PLAINS;
      }

      @Override
      public List<Biome> getBiomes(WorldInfo info) {
        return List.of(Biome.PLAINS);
      }
    };
  }

  @Override
  public void generateNoise(WorldInfo world, Random ignored, int cx, int cz, ChunkData data) {
    int min = data.getMinHeight();
    Random rand = new Random(world.getSeed() ^ cx * 32165239L ^ cz * 138248947L);
    data.setRegion(0, min, 0, 16, min + 1, 16, BEDROCK);
    if (min < 0) data.setRegion(0, min + 1, 0, 16, 0, 16, DEEPSLATE);
    for (int i = 0; i < 16; i++)
      for (int j = 0; j < 16; j++) {
        int x = cx * 16 + i, z = cz * 16 + j, h = height(x, z);
        data.setRegion(i, Math.max(0, min + 1), j, i + 1, h - 3, j + 1, STONE);
        data.setRegion(i, h - 3, j, i + 1, h, j + 1, DIRT);
        data.setBlock(i, h, j, GRASS_BLOCK);
        if (z > R && z <= ROAD && Math.abs(x) <= 4) {
          int a = Math.abs(x);
          data.setBlock(
              i,
              h,
              j,
              a == 4
                  ? POLISHED_ANDESITE
                  : a == 3
                      ? STONE_BRICKS
                      : z % 32 == 0
                          ? POLISHED_DEEPSLATE
                          : rand.nextInt(5) == 0 ? ANDESITE : COBBLESTONE);
          if (z % 32 == 0 && a == 4) {
            data.setBlock(i, h + 1, j, CHISELED_STONE_BRICKS);
            data.setRegion(i, h + 2, j, i + 1, h + 5, j + 1, SPRUCE_FENCE);
            data.setBlock(i, h + 5, j, OCHRE_FROGLIGHT);
            data.setBlock(i, h + 6, j, DEEPSLATE_TILE_SLAB);
          }
        } else if (Math.max(Math.abs(x), Math.abs(z)) > R + 4
            && Math.abs(x) > 8
            && rand.nextInt(39) == 0)
          data.setBlock(i, h + 1, j, rand.nextBoolean() ? SHORT_GRASS : DANDELION);
        if (Math.max(Math.abs(x), Math.abs(z)) > R + 6) {
          int y = 24 + (int) (7 * Math.sin(.047 * x) + 4 * Math.cos(.045 * z));
          if (Math.abs(Math.cos(x * .063) + Math.sin(z * .067)) < .2)
            data.setRegion(i, y, j, i + 1, y + 4, j + 1, AIR);
        }
      }
    for (int v = 0; v < 95; v++) {
      int x = rand.nextInt(2, 14), z = rand.nextInt(2, 14), y = rand.nextInt(min + 5, 57);
      Material ore =
          y < 0
              ? (rand.nextInt(6) == 0
                  ? DEEPSLATE_DIAMOND_ORE
                  : rand.nextBoolean() ? DEEPSLATE_REDSTONE_ORE : DEEPSLATE_GOLD_ORE)
              : rand.nextBoolean() ? IRON_ORE : COAL_ORE;
      for (int k = 0; k < 6; k++) {
        int i = x + rand.nextInt(-1, 2), j = z + rand.nextInt(-1, 2), h = y + rand.nextInt(2);
        if (data.getType(i, h, j) == STONE || data.getType(i, h, j) == DEEPSLATE)
          data.setBlock(i, h, j, ore);
      }
    }
    if (rand.nextInt(4) == 0) return;
    int i = rand.nextInt(3, 13), j = rand.nextInt(3, 13), x = cx * 16 + i, z = cz * 16 + j;
    if (Math.max(Math.abs(x), Math.abs(z)) <= R + 8 || Math.abs(x) <= 12 && z > 0 && z <= ROAD + 5)
      return;
    int y = height(x, z);
    for (int h = 3; h <= 6; h++)
      for (int a = -2; a <= 2; a++)
        for (int b = -2; b <= 2; b++)
          if (a * a + b * b <= (h >= 5 ? 2 : 5)) data.setBlock(i + a, y + h, j + b, OAK_LEAVES);
    data.setRegion(i, y + 1, j, i + 1, y + 6, j + 1, OAK_LOG);
  }
}
