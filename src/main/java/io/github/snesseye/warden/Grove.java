package io.github.snesseye.warden;

import static io.github.snesseye.warden.Realm.*;
import static org.bukkit.Material.*;

import java.util.Random;
import org.bukkit.Material;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.generator.ChunkGenerator.ChunkData;

/**
 * Recompute adjacent tree origins from the world seed so crowns cross chunk seams in either load
 * order.
 */
record Grove(ChunkData data, int originX, int originZ) {
  static void grow(ChunkData data, int cx, int cz, long seed) {
    var grove = new Grove(data, cx << 4, cz << 4);
    for (int gx = cx - 1; gx <= cx + 1; gx++)
      for (int gz = cz - 1; gz <= cz + 1; gz++) {
        Random r = new Random(seed + gx * 73428767L + gz * 91293141L);
        double cover = Math.sin(gx * .43) + Math.cos(gz * .63) + .5 * Math.sin((gx - gz) * .7);
        if (r.nextDouble() > .42 + cover * .27) continue;
        int x = gx * 16 + r.nextInt(3, 13), z = gz * 16 + r.nextInt(3, 13);
        if (Math.abs(x - grove.originX - 8) > 15 || Math.abs(z - grove.originZ - 8) > 15) continue;
        if (Math.max(Math.abs(x), Math.abs(z)) <= R + 10
            || Math.abs(x) <= 12 && z > 0 && z <= ROAD + 9) continue;
        int y = Vale.height(x, z);
        if (y < Y - 9 || y > Y + 15) continue;
        grove.tree(x, y, z, r);
      }
  }

  void log(int x, int y, int z, Material type) {
    int i = x - originX, j = z - originZ;
    if (i >= 0 && i < 16 && j >= 0 && j < 16) data.setBlock(i, y, j, type);
  }

  void tuft(int x, int y, int z, int radius, int depth, Material type, Random r) {
    Leaves leaves = (Leaves) type.createBlockData();
    for (int a = -radius; a <= radius; a++)
      for (int b = -radius; b <= radius; b++)
        for (int c = -depth; c <= depth; c++) {
          double shape =
              (a * a + b * b) / Math.pow(radius + .4, 2) + (c * c) / Math.pow(depth + .55, 2);
          if (shape > 1.0 + r.nextDouble() * .24) continue;
          int i = x + a - originX, j = z + b - originZ;
          if (i < 0
              || i > 15
              || j < 0
              || j > 15
              || y + c <= Vale.height(x + a, z + b) + 2
              || !data.getType(i, y + c, j).isAir()) continue;
          leaves.setDistance(Math.clamp(Math.abs(a) + Math.abs(b) + Math.abs(c), 1, 6));
          data.setBlock(i, y + c, j, leaves);
        }
  }

  void tree(int x, int y, int z, Random r) {
    int kind = r.nextInt(12);
    if (kind < 4) {
      int h = r.nextInt(8, 18);
      for (int k = 1; k < h; k++) log(x, y + k, z, SPRUCE_LOG);
      for (int k = 3; k < h; k += 2)
        tuft(x, y + k, z, Math.min(4, 1 + (h - k) / 4), 1, SPRUCE_LEAVES, r);
      tuft(x, y + h, z, 1, 1, SPRUCE_LEAVES, r);
      return;
    }
    boolean cherry = kind == 4, birch = kind == 5 || kind == 6, old = kind == 7 || kind == 8;
    var wood = cherry ? CHERRY_LOG : birch ? BIRCH_LOG : old ? DARK_OAK_LOG : OAK_LOG;
    var foliage =
        cherry ? CHERRY_LEAVES : birch ? BIRCH_LEAVES : old ? DARK_OAK_LEAVES : OAK_LEAVES;
    int h = old ? r.nextInt(9, 13) : birch ? r.nextInt(6, 11) : r.nextInt(6, 9);
    for (int k = 1; k <= h; k++) log(x, y + k, z, wood);
    int branches = old ? 5 : cherry ? 4 : birch ? 1 : 2;
    double angle = r.nextDouble() * Math.PI;
    for (int l = 0; l < branches; l++) {
      angle += Math.PI * 2 / branches;
      int len = old || cherry ? r.nextInt(2, 5) : r.nextInt(1, 3);
      int base = y + h - Math.max(2, len) + r.nextInt(2);
      int tx = x, tz = z, ty = base;
      for (int t = 1; t <= len; t++) {
        tx = x + (int) Math.round(t * Math.cos(angle));
        tz = z + (int) Math.round(t * Math.sin(angle));
        ty = base + t / 2;
        log(tx, ty, tz, wood);
      }
      tuft(tx, ty, tz, old || cherry ? 3 : 2, old ? 2 : 1, foliage, r);
    }
    tuft(x, y + h, z, birch ? 2 : old ? 4 : 3, birch ? 3 : 2, foliage, r);
  }
}
