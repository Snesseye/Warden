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
    int hill = upland(x, z);
    var c = Cove.site(x, z);
    return c == null ? hill : c.height(x, z, hill);
  }

  static int upland(int x, int z) {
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
    return Y + (int) Math.round((hill * .72 + .62 * landform(x, z)) * fade * fade * (3 - 2 * fade));
  }

  @Override
  public Location getFixedSpawnLocation(World w, Random random) {
    return new Location(w, .5, Y + 1, 3.5, 180, 0);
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
        return Math.max(Math.abs(x), Math.abs(z)) < R - 3 ? Biome.WARM_OCEAN : Biome.PLAINS;
      }

      @Override
      public List<Biome> getBiomes(WorldInfo info) {
        return List.of(Biome.PLAINS, Biome.WARM_OCEAN);
      }
    };
  }

  // One offset feature in each large region. The edge falls to zero before the next region.
  static double landform(int x, int z) {
    int cell = 384, a = Math.floorDiv(x, cell), b = Math.floorDiv(z, cell);
    long key = (a * 319391L + b * 91771L) ^ ((long) a * b * 7351L);
    int dx = Math.floorMod(x, cell) - 145 - Math.floorMod(key, 95);
    int dz = Math.floorMod(z, cell) - 165 - Math.floorMod(key * 61, 73);
    if (Math.abs(dx) > 95 || Math.abs(dz) > 95) return 0;
    double radius = Math.hypot(dx + 5 * Math.sin(.08 * dz), dz + 4 * Math.sin(.07 * dx));
    if (Math.floorMod(a + 2 * b, 3) == 1) {
      double t = Math.min(1, radius / 32);
      double rim = Math.max(0, 1 - Math.abs(radius - 34) / 15);
      return -16 * (1 - t * t) * (1 - t * t) + 5 * rim * rim * (3 - 2 * rim);
    }
    double t = Math.min(1, radius / (74 + Math.floorMod(key, 15)));
    return (27 + Math.floorMod(key, 9)) * (1 - t * t) * (1 - t * t);
  }

  static final Material[] BLOOMS = {
    DANDELION, POPPY, OXEYE_DAISY, CORNFLOWER, AZURE_BLUET, ALLIUM, WHITE_TULIP
  };

  @Override
  public void generateNoise(WorldInfo world, Random ignored, int cx, int cz, ChunkData data) {
    generate(world, cx, cz, data, true);
  }

  static void generate(WorldInfo world, int cx, int cz, ChunkData data, boolean coves) {
    int min = data.getMinHeight();
    Random rand = new Random(world.getSeed() ^ cx * 32165239L ^ cz * 138248947L);
    data.setRegion(0, min, 0, 16, min + 1, 16, BEDROCK);
    if (min < 0) data.setRegion(0, min + 1, 0, 16, 0, 16, DEEPSLATE);
    for (int i = 0; i < 16; i++)
      for (int j = 0; j < 16; j++) {
        int x = cx * 16 + i, z = cz * 16 + j, h = coves ? height(x, z) : upland(x, z);
        boolean wild = Math.max(Math.abs(x), Math.abs(z)) > R + 4;
        boolean rock = wild && h > Y + 15 && Math.sin(.24 * x) + Math.cos(.22 * z) > 1.4;
        int soil = rock ? 0 : 3 + rand.nextInt(3);
        data.setRegion(i, Math.max(0, min + 1), j, i + 1, h - soil, j + 1, STONE);
        if (min < 0) {
          data.setRegion(i, min, j, i + 1, min + 1 + rand.nextInt(4), j + 1, BEDROCK);
          data.setRegion(i, 0, j, i + 1, 1 + rand.nextInt(7), j + 1, DEEPSLATE);
        }
        if (rock)
          data.setBlock(
              i, h, j, rand.nextInt(6) == 0 ? GRAVEL : rand.nextBoolean() ? STONE : ANDESITE);
        else {
          data.setRegion(i, h - soil, j, i + 1, h, j + 1, DIRT);
          data.setBlock(i, h, j, GRASS_BLOCK);
        }
        Cove coast = coves ? Cove.site(x, z) : null;
        if (coast != null && coast.sand(data, i, j, x, z)) {
          // The cove surface replaces ground cover. Underground caves still continue through it.
        } else if (z > R && z <= ROAD && Math.abs(x) <= Road.HALF) Road.pave(data, i, j, x, z);
        else if (wild && !rock) {
          double patch = Math.sin(.14 * x) + Math.cos(.17 * z) + Math.sin(.067 * (x - z));
          double roll = rand.nextDouble();
          if (roll < .007 + (patch > 1.75 ? .13 : 0))
            data.setBlock(
                i,
                h + 1,
                j,
                BLOOMS[
                    Math.floorMod(
                        Math.floorDiv(x, 20) + Math.floorDiv(z, 17) * 3 + rand.nextInt(2),
                        BLOOMS.length)]);
          else if (roll < .14 + patch * .036) data.setBlock(i, h + 1, j, SHORT_GRASS);
        }
        if (wild) {
          for (int level : new int[] {34, 6, -29}) {
            int y = level + (int) (6 * Math.sin(.042 * x + level) + 5 * Math.cos(.047 * z - level));
            double channel =
                Math.abs(
                    Math.cos(x * .054 + level)
                        + Math.sin(z * .072 - level)
                        + .3 * Math.sin((x + z) * .12));
            if (channel < .22 && y > min + 5 && y + 7 < h - soil)
              data.setRegion(i, y, j, i + 1, y + 3 + (int) (13 * (.22 - channel)), j + 1, AIR);
          }
        }
      }
    geology(data, rand);
    Grove.grow(data, cx, cz, world.getSeed(), coves);
    if (coves) Cove.decorate(data, cx, cz);
  }

  record Vein(Material shallow, Material deep, int bottom, int top, int tries, int size) {}

  static final List<Vein> VEINS =
      List.of(
          new Vein(ANDESITE, TUFF, -55, 78, 11, 45),
          new Vein(GRANITE, TUFF, -54, 74, 8, 36),
          new Vein(DIORITE, CALCITE, 0, 75, 7, 30),
          new Vein(GRAVEL, GRAVEL, -53, 59, 6, 36),
          new Vein(DIRT, TUFF, 8, 67, 5, 26),
          new Vein(COAL_ORE, DEEPSLATE_COAL_ORE, 1, 100, 23, 12),
          new Vein(COPPER_ORE, DEEPSLATE_COPPER_ORE, -8, 76, 15, 10),
          new Vein(IRON_ORE, DEEPSLATE_IRON_ORE, -44, 93, 26, 8),
          new Vein(IRON_ORE, DEEPSLATE_IRON_ORE, 5, 36, 7, 7),
          new Vein(LAPIS_ORE, DEEPSLATE_LAPIS_ORE, -48, 42, 7, 6),
          new Vein(GOLD_ORE, DEEPSLATE_GOLD_ORE, -57, 25, 9, 7),
          new Vein(REDSTONE_ORE, DEEPSLATE_REDSTONE_ORE, -59, 13, 14, 9),
          new Vein(DIAMOND_ORE, DEEPSLATE_DIAMOND_ORE, -59, 12, 6, 5),
          new Vein(DIAMOND_ORE, DEEPSLATE_DIAMOND_ORE, -59, -39, 3, 4),
          new Vein(EMERALD_ORE, DEEPSLATE_EMERALD_ORE, 36, 92, 3, 3));

  static void geology(ChunkData data, Random rand) {
    for (Vein vein : VEINS)
      for (int k = 0; k < vein.tries; k++) {
        int x = rand.nextInt(16), y = rand.nextInt(vein.bottom, vein.top), z = rand.nextInt(16);
        for (int step = 0; step < vein.size; step++) {
          if (y <= data.getMinHeight() || y >= data.getMaxHeight()) break;
          var hit = data.getType(x, y, z);
          if (hit == STONE || hit == DEEPSLATE)
            data.setBlock(x, y, z, hit == STONE ? vein.shallow : vein.deep);
          int delta = rand.nextBoolean() ? 1 : -1;
          switch (rand.nextInt(3)) {
            case 0 -> x = Math.clamp(x + delta, 0, 15);
            case 1 -> z = Math.clamp(z + delta, 0, 15);
            default -> y += delta;
          }
        }
      }
  }
}
