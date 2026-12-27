package io.github.snesseye.warden;

import static org.bukkit.Material.*;

import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.generator.ChunkGenerator.ChunkData;

/** Small tidal pools placed by world coordinates, including when a cabin spans two chunks. */
record Cove(int x, int z, int level, int style) {
  static final int GRID = 288;

  static Cove site(int x, int z) {
    int i = Math.floorDiv(x, GRID), j = Math.floorDiv(z, GRID);
    long key = (i * 83492791L) ^ (j * 2971215073L) ^ ((long) i * j * 6151);
    int cx = i * GRID + 89 + Math.floorMod(key, 103),
        cz = j * GRID + 97 + Math.floorMod(key * 31, 95);
    if (Math.abs(cx) < 108 && Math.abs(cz) < 108
        || Math.abs(cx) < 55 && cz > 0 && cz <= Realm.ROAD + 50) return null;
    if (Math.abs(x - cx) > 64 || Math.abs(z - cz) > 64) return null;
    if (Math.abs(Vale.landform(cx, cz)) > 2) return null;
    return new Cove(cx, cz, Vale.upland(cx, cz), Math.floorMod(i * 11 + j * 7 + 1, 4));
  }

  double radius(int a, int b) {
    int u = a - x, v = b - z;
    return Math.hypot((u + 2.25 * Math.sin(v * .34)) * .87, (v + Math.cos(u * .4) * 1.5) * 1.12)
        + .75 * Math.cos(.53 * u - .34 * v);
  }

  int height(int a, int b, int hill) {
    int delta = Math.max(0, (int) Math.hypot((a - x) * .86, (b - z) * .98) - 21);
    return Math.clamp(hill, level - delta, level + delta);
  }

  boolean sand(ChunkData data, int i, int j, int a, int b) {
    double r = radius(a, b);
    if (r > 18) return false;
    int u = a - x, v = b - z;
    if (r < 10) {
      int d = Math.min(4, 1 + (int) ((10 - r) * .42));
      data.setBlock(i, level - d - 1, j, SANDSTONE);
      data.setBlock(i, level - d, j, (a * 17 + b * 31) % 17 == 0 ? PRISMARINE : SAND);
      if (d > 1) data.setRegion(i, level - d + 1, j, i + 1, level, j + 1, WATER);
      data.setBlock(i, level, j, AIR);
    } else {
      data.setBlock(i, level - 1, j, SANDSTONE);
      data.setBlock(i, level, j, Math.floorMod(a * 13 + b * 7, 23) == 0 ? SMOOTH_SANDSTONE : SAND);
      if (u == -13 && v == 2 && style % 2 == 0) data.setBlock(i, level + 1, j, DEAD_BUSH);
    }
    return true;
  }

  static void decorate(ChunkData data, int cx, int cz) {
    Cove c = site(cx * 16 + 8, cz * 16 + 8);
    if (c == null) return;
    int a = c.x - cx * 16, b = c.z - cz * 16;
    c.palm(data, a - 12, b - 6);
    if (c.style >= 2) c.palm(data, a + 11, b + 8);
    if (c.style % 2 == 0) c.hut(data, a + 1, b + 13);
  }

  static boolean inside(int x, int z) {
    return x >= 0 && x < 16 && z >= 0 && z < 16;
  }

  void put(ChunkData d, int x, int y, int z, Material m) {
    if (inside(x, z)) d.setBlock(x, level + y, z, m);
  }

  void palm(ChunkData d, int x, int z) {
    for (int h = 0; h <= 6; h++) put(d, x + h / 3, h, z, JUNGLE_LOG);
    for (int dir = 0; dir < 8; dir++)
      for (int k = 0; k <= 4; k++) {
        int i = x + 2 + (int) Math.round(k * Math.cos(dir * Math.PI / 4)),
            j = z + (int) Math.round(k * Math.sin(dir * Math.PI / 4));
        put(d, i, 7 + (k == 2 ? 1 : k == 4 ? -1 : 0), j, JUNGLE_LEAVES);
        if (k == 2) put(d, i, 7, j, JUNGLE_LEAVES);
      }
  }

  void hut(ChunkData d, int x, int z) {
    for (int i = -3; i <= 3; i++)
      for (int j = -4; j <= 3; j++) {
        int a = x + i, b = z + j;
        if (!inside(a, b)) continue;
        if (Math.abs(i) == 2 && (j == -4 || j == 2 || j == -2))
          for (int h = -3; h <= 4; h++) put(d, a, h, b, STRIPPED_JUNGLE_LOG);
        if (Math.abs(i) <= 2 && j <= 2) put(d, a, 0, b, OAK_PLANKS);
        if (Math.max(Math.abs(i), Math.abs(j)) == 2
            && !(j == -2 && i == 0)
            && Math.abs(i) + Math.abs(j) < 4)
          for (int h = 1; h <= 3; h++)
            put(d, a, h, b, h == 2 && (i == 0 || j == 0) ? CYAN_STAINED_GLASS : SMOOTH_SANDSTONE);
        if (j == -4 && Math.abs(i) <= 2)
          put(d, a, 4, b, (i & 1) == 0 ? WHITE_WOOL : LIGHT_BLUE_WOOL);
        if (j == -3 && Math.abs(i) == 2) put(d, a, 1, b, LANTERN);
        if (j == -4) continue;
        if (Math.abs(j) == 2)
          for (int h = 4; h < 7 - Math.abs(i); h++) put(d, a, h, b, CUT_SANDSTONE);
        if (i == 0) put(d, a, 7, b, JUNGLE_SLAB);
        else {
          Stairs tile = (Stairs) WAXED_CUT_COPPER_STAIRS.createBlockData();
          tile.setFacing(i > 0 ? BlockFace.WEST : BlockFace.EAST);
          d.setBlock(a, level + 7 - Math.abs(i), b, tile);
        }
      }
  }
}
