package io.github.snesseye.warden;

import static org.bukkit.Material.*;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.EntityType;

/** Local +X faces away from the island center. Keep the space between ribs clear for fighting. */
record Sanctum(World world, int x, int z) {
  void put(int a, int y, int b, Material m) {
    Realm.put(world, x + a * Integer.signum(x - Realm.E), y, z + b, m);
  }

  void column(int a, int bottom, int top, int b, Material m) {
    for (int h = bottom; h <= top; h++) put(a, h, b, m);
  }

  void build(EntityType type) {
    boolean fire = type == EntityType.BLAZE, bone = type == EntityType.SKELETON;
    for (int a = -12; a <= 12; a++)
      for (int b = -12; b <= 12; b++) {
        double r = Math.hypot(a, b) + .6 * Math.sin(a * .67 + b * .94);
        if (Math.abs(a) <= 6 && Math.abs(b) <= 6) column(a, 1, 8, b, AIR);
        if (r > 10) continue;
        int vein = Math.floorMod(7 * a + 11 * b + a * b, 9);
        Material base =
            fire
                ? (vein < 4 ? BASALT : BLACKSTONE)
                : bone
                    ? (vein < 4 ? END_STONE : SMOOTH_SANDSTONE)
                    : (vein < 4 ? SOUL_SOIL : POLISHED_BLACKSTONE_BRICKS);
        put(a, 0, b, base);
        if (r > 8.5 && !(a < 0 && Math.abs(b) < 4)) {
          column(a, 1, 1 + vein % 3, b, fire ? POLISHED_BASALT : bone ? SANDSTONE : BLACKSTONE);
        }
      }
    if (bone) fossil();
    else if (fire) caldera();
    else necropolis();
  }

  void fossil() {
    // A spine rises from a trailing tail, arches over the farm and joins a low skull.
    for (int b = -16; b <= 8; b++) {
      int height = b < -6 ? Math.max(0, b + 15) : 9 - Math.max(0, b - 4);
      int a = b < -6 ? (int) Math.round(2 * Math.sin((b + 6) * .41)) : 0;
      column(a, height - 1, height, b, BONE_BLOCK);
      if (b % 2 == 0) put(a, height + 1, b, QUARTZ_SLAB);
      if (height > 2) for (int side : new int[] {-1, 1}) put(a + side, height - 1, b, BONE_BLOCK);
    }
    for (int j = -6; j <= 6; j += 3)
      for (int side : new int[] {-1, 1}) {
        int span = 6 - Math.abs(j) / 5;
        for (int a = 1; a <= span; a++) {
          int y = 9 - a * a / 9 - Math.abs(j) / 4;
          column(side * a, y - 1, y, j, BONE_BLOCK);
        }
        int low = side == 1 || j != 0 ? 0 : 4;
        column(side * span, low, 6 - Math.abs(j) / 4, j, BONE_BLOCK);
        if (low == 0) put(side * (span - 1), 0, j, BONE_BLOCK);
      }
    for (int b = 7; b <= 13; b++) {
      int width = b < 11 ? 3 : 2;
      for (int a = -width; a <= width; a++) {
        put(a, 0, b, BONE_BLOCK);
        put(a, 1, b, SMOOTH_QUARTZ);
        int roof = b < 11 ? 6 : 4;
        column(a, roof - 1, roof, b, BONE_BLOCK);
        if (b < 11 && Math.abs(a) == width)
          column(a, 2, 4, b, b == 9 ? BLACK_CONCRETE : BONE_BLOCK);
        if (Math.abs(a) == width && b % 2 == 1) put(a, 3, b, QUARTZ_STAIRS);
        if (b == 13 && Math.abs(a) == 1) put(a, 4, b, BLACK_CONCRETE);
      }
    }
    for (int side : new int[] {-1, 1})
      for (int k = 0; k < 6; k++) {
        int a = side * (7 + k / 2);
        put(a, 1, -4 + k, BONE_BLOCK);
        put(a, 0, -4 + k, QUARTZ_BLOCK);
      }
  }

  void caldera() {
    for (int i = 0; i < 16; i++) {
      double angle = i * Math.PI / 8;
      int a = (int) Math.round(Math.cos(angle) * 8), b = (int) Math.round(Math.sin(angle) * 8);
      if (a < 0 && Math.abs(b) <= 3) continue;
      int h = 6 + i % 4 + (a > 0 ? 4 : 0);
      for (int u = -1; u <= 1; u++)
        for (int v = -1; v <= 1; v++) {
          int tip = h - 2 * (Math.abs(u) + Math.abs(v));
          column(a + u, 0, tip, b + v, u == 0 || v == 0 ? BASALT : BLACKSTONE);
          put(a + u, tip + 1, b + v, i % 3 == 0 ? MAGMA_BLOCK : GILDED_BLACKSTONE);
        }
      if (i % 2 == 0) column(a, h + 2, h + 4, b, ORANGE_STAINED_GLASS);
    }
    for (int a = -7; a <= 7; a++)
      for (int b = -7; b <= 7; b++) {
        double r = Math.hypot(a, b);
        if (r > 7.5) continue;
        int h = 10 - (int) (r * .5);
        put(a, h, b, r < 3 ? MAGMA_BLOCK : BLACKSTONE);
        if (r < 3) put(a, h + 1, b, SHROOMLIGHT);
        if (r > 6 && Math.abs(b) % 3 == 0) column(a, h - 2, h - 1, b, IRON_BARS);
      }
  }

  void necropolis() {
    for (int b : new int[] {-6, 0, 6}) {
      int h = b == 0 ? 14 : 10;
      for (int a = 5; a <= 8; a++)
        for (int j = -2; j <= 2; j++) {
          column(a, 0, h, b + j, POLISHED_BLACKSTONE_BRICKS);
          if (a == 5 && (j == 0 || Math.abs(j) == 2))
            column(a, 1, h - 4, b + j, CHISELED_POLISHED_BLACKSTONE);
          if (a == 5 && Math.abs(j) == 1) put(a, h - 1, b + j, SOUL_LANTERN);
          if (a == 5 && Math.abs(j) < 2) put(a, h - 3, b + j, BLACK_CONCRETE);
          if (a == 5 && Math.abs(j) == 2) column(a, h + 1, h + 3, b + j, OBSIDIAN);
        }
    }
    for (int b : new int[] {-6, 6})
      for (int a = -6; a < 6; a++) {
        int top = 9 - Math.abs(a) / 2;
        if (a % 3 == 0) column(a, 0, top, b, POLISHED_BASALT);
        column(a, top - 1, top, b, BLACKSTONE);
        if (a % 3 == 0) put(a, top + 1, b, SOUL_LANTERN);
      }
    for (int a = -5; a <= 5; a++)
      for (int b = -6; b <= 6; b++) {
        int y = 9 - Math.abs(a) / 2 + 2 - Math.abs(b) / 3;
        if (a * a + b * b < 55)
          put(a, y, b, Math.abs(b) % 3 == 0 ? POLISHED_BASALT : DEEPSLATE_TILES);
      }
  }
}
