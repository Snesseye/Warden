package io.github.snesseye.warden;

import static io.github.snesseye.warden.Realm.*;
import static org.bukkit.Material.*;

import java.util.Random;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Stairs;

/** The Crown courtyard, observatory, outer wards and crystal drift. */
final class Citadel {
  final Realm realm;
  final World w;
  final Random rng = new Random(873994);

  Citadel(Realm r) {
    realm = r;
    w = r.main;
  }

  void p(int x, int y, int z, Material m) {
    put(w, x, y, z, m);
  }

  void post(int x, int y, int end, int z, Material m) {
    box(w, x, y, z, x, end, z, m);
  }

  Material masonry() {
    return switch (rng.nextInt(14)) {
      case 0 -> CRACKED_STONE_BRICKS;
      case 1 -> MOSSY_STONE_BRICKS;
      case 2, 3 -> ANDESITE;
      default -> STONE_BRICKS;
    };
  }

  void stair(int x, int y, int z, Material m, BlockFace facing) {
    var stair = (Stairs) m.createBlockData();
    stair.setFacing(facing);
    block(w, x, y, z).setBlockData(stair, false);
  }

  void build() {
    for (int x = -R; x <= R; x++)
      for (int z = -R; z <= R; z++) {
        int a = Math.abs(x), b = Math.abs(z), r = x * x + z * z;
        int edge = Math.max(a, b);
        Material ground = GRASS_BLOCK;
        if (a <= 4
            || b <= 4
            || Math.abs(a - b) < 4
            || edge >= 63
            || Math.abs(a - 42) <= 3
            || Math.abs(b - 42) <= 3
            || a < 30 && b < 25) ground = rng.nextInt(7) == 0 ? POLISHED_ANDESITE : STONE_BRICKS;
        if ((a == 4 || b == 4 || Math.abs(a - b) == 4) && edge >= 12) ground = DEEPSLATE_TILES;
        if (r <= 145) ground = SMOOTH_SANDSTONE;
        if (r < 170 && r > 132 || r < 62 && r > 46) ground = POLISHED_BLACKSTONE_BRICKS;
        if (r <= 148 && (a == b || a == 0 || b == 0 || a + b == 10)) ground = CUT_COPPER;
        if (r == 0 || a + b == 10 && (a == 0 || b == 0) || a == b && a == 6) ground = SEA_LANTERN;
        p(x, 0, z, ground);
        if (ground == GRASS_BLOCK && rng.nextInt(11) == 0)
          p(x, 1, z, rng.nextBoolean() ? AZURE_BLUET : ALLIUM);
      }
    for (int sign : new int[] {-1, 1}) {
      for (boolean side : new boolean[] {false, true}) {
        for (int i = -68; i <= 68; i++) {
          int u = Math.abs(i), x = side ? sign * 68 : i, z = side ? i : sign * 68;
          int start = u < 5 ? 11 - Math.max(0, u - 2) : 1;
          int h = u <= 8 ? 13 : u % 8 == 0 ? 10 : 8;
          for (int y = start; y <= h; y++)
            p(
                x,
                y,
                z,
                y == h || y == 2 ? POLISHED_DEEPSLATE : y == 6 ? POLISHED_ANDESITE : masonry());
          if (i % 2 == 0) p(x, h + 1, z, STONE_BRICKS);
          if (i % 8 == 0) p(x, h + 2, z, OCHRE_FROGLIGHT);
          if (u >= 5 && u % 8 == 0) {
            int xx = side ? x - sign : x, zz = side ? z : z - sign;
            post(xx, 1, h - 2, zz, CHISELED_STONE_BRICKS);
            p(xx, h - 1, zz, SOUL_LANTERN);
          }
        }
        for (int n : new int[] {-1, 1})
          tower(side ? sign * 65 : n * 10, side ? n * 10 : sign * 65, 4, 19);
      }
      tower(sign * 62, 62, 6, 26);
      tower(sign * 62, -62, 6, 26);
      tower(sign * 15, -48, 5, 27);
      for (int n : new int[] {-1, 1}) {
        for (int i = 14; i < 61; i += 10) {
          lamp(w, sign * 5, n * i);
          lamp(w, sign * i, n * 5);
        }
        for (int[] loc :
            new int[][] {{32, 10}, {12, 32}, {55, 17}, {35, 55}, {57, 34}, {24, 58}, {48, 29}})
          realm.pine(loc[0] * sign, loc[1] * n, 10 + rng.nextInt(8));
        fountain(sign * 34, n * 34);
        house(sign * 51, n * 12, sign == n);
        house(sign * 51, n * 49, sign != n);
        house(sign * 31, n * 49, sign == n);
        for (int k = 0; k < 4; k++) {
          int x = sign * (30 + k * 4), z = n * (20 + k % 2 * 4);
          if (sign < 0 && n > 0) continue;
          post(x, 1, 2, z, FLOWERING_AZALEA_LEAVES);
        }
      }
    }
    // A tall arch frames the floating star on the south axis, without obstructing the road.
    for (int s : new int[] {-1, 1}) {
      for (int i = 0; i < 3; i++) {
        int x = s * (6 + i), h = 19 - i * 2;
        post(x, 1, h, 25, i == 1 ? STRIPPED_WARPED_STEM : QUARTZ_PILLAR);
        for (int y : new int[] {1, 3, h - 2, h})
          p(x, y, 25, y == h ? GOLD_BLOCK : CHISELED_QUARTZ_BLOCK);
        post(x, h + 1, h + 3, 25, END_ROD);
      }
      for (int i = 0; i <= 6; i++) {
        int y = 22 - i * i / 6;
        post(s * i, y - 1, y, 25, OXIDIZED_CUT_COPPER);
        p(s * i, y + 1, 25, GOLD_BLOCK);
      }
    }
    for (int i = -6; i <= 6; i++)
      for (int j = -6; j <= 6; j++) {
        int r = i * i + j * j;
        if (r >= 26 && r <= 35) p(i, 13 + j, 25, i * j == 0 ? SEA_LANTERN : GOLD_BLOCK);
      }
    crystal(0, 13, 25, 4);
    for (int x = -12; x <= 12; x++) {
      int a = Math.abs(x);
      for (int y = 1; y <= 17; y++) {
        if (a <= 4 && y <= 11 - a * a / 4) continue;
        p(
            x,
            y,
            -48,
            y == 17 || y == 4
                ? POLISHED_DEEPSLATE
                : a % 4 == 0
                    ? QUARTZ_PILLAR
                    : a % 4 == 2 && y > 5 && y < 14 ? CYAN_STAINED_GLASS : masonry());
        if (a % 4 == 2 && y > 5 && y < 14) p(x, y, -49, SEA_LANTERN);
      }
      if (a % 2 == 0) p(x, 18, -48, STONE_BRICKS);
      if (a <= 7) post(x, 18, 26 - a, -48, a == 0 ? GOLD_BLOCK : OXIDIZED_CUT_COPPER);
    }
    crystal(0, 17, -46, 3);
    for (int x : new int[] {-5, 5})
      for (int y = 8; y <= 15; y++) p(x, y, -47, y == 12 ? GOLD_BLOCK : CYAN_WOOL);
    label(
        w,
        0,
        4,
        7,
        "&6&lTHE CROWN\n&f←  Crystal Mine     Duels  →\n&7Behind you • Market, Alchemist & End");
    label(w, 0, 4, 64, "&6&lSOUTH ROAD\n&cLeaving safety • PvP ahead");
    label(w, 0, 4, -10, "&d&lNORTH COURT\n&f←  Market     The Reach  →");
    cave();
  }

  void crystal(int x, int y, int z, int size) {
    for (int a = -size; a <= size; a++)
      for (int b = -size; b <= size; b++)
        for (int j = -size; j <= size; j++)
          if (2 * (Math.abs(a) + Math.abs(b)) + Math.abs(j) <= size)
            p(
                x + a,
                y + j,
                z + b,
                Math.abs(j) == size || a == 0 && b == 0
                    ? SEA_LANTERN
                    : j < 0 ? AMETHYST_BLOCK : LIGHT_BLUE_STAINED_GLASS);
  }

  void tower(int x, int z, int radius, int height) {
    for (int i = -radius - 1; i <= radius + 1; i++)
      for (int j = -radius - 1; j <= radius + 1; j++) {
        double r = Math.hypot(i, j);
        if (r <= radius + .4 && r >= radius - 1.1) {
          boolean rib = i == 0 || j == 0;
          for (int h = 1; h <= height; h++) {
            boolean window = rib && h % 7 >= 3 && h % 7 <= 5;
            Material m = window ? HONEYCOMB_BLOCK : rib ? STRIPPED_DARK_OAK_LOG : masonry();
            if (h <= 2 || h == height - 3 || h == height) m = POLISHED_DEEPSLATE;
            if (h == height - 2) m = CUT_COPPER;
            p(x + i, h, z + j, m);
            if (window)
              p(
                  x + Integer.signum(i) * (radius - 2),
                  h,
                  z + Integer.signum(j) * (radius - 2),
                  OCHRE_FROGLIGHT);
          }
        }
        if (r <= radius + 1.4 && r >= radius - 1)
          post(x + i, height, height + 1, z + j, DEEPSLATE_TILE_SLAB);
      }
    for (int y = 0; y < radius * 3; y++) {
      double r = (radius + 1) * Math.pow(1 - y / (radius * 3d), 1.45);
      int bound = (int) Math.ceil(r);
      for (int i = -bound; i <= bound; i++)
        for (int j = -bound; j <= bound; j++) {
          double d = Math.hypot(i, j);
          if (d > r + .5 || d < r - 1.1) continue;
          p(
              x + i,
              height + 2 + y,
              z + j,
              y == 0 || y == radius
                  ? CUT_COPPER
                  : i == 0 || j == 0 ? WARPED_PLANKS : OXIDIZED_CUT_COPPER);
        }
    }
    int tip = height + radius * 3 + 2;
    post(x, tip, tip + 4, z, DARK_OAK_FENCE);
    p(x, tip + 5, z, GOLD_BLOCK);
    for (int i = 1; i <= 5; i++)
      for (int j = 0; j < 3; j++)
        if (i < 5 || j != 1)
          p(x + i, tip + 2 + j - i / 4, z, i == 2 && j == 1 ? GOLD_BLOCK : CYAN_WOOL);
  }

  void fountain(int x, int z) {
    for (int a = -6; a <= 6; a++)
      for (int b = -6; b <= 6; b++) {
        int r = a * a + b * b;
        if (r > 36) continue;
        p(
            x + a,
            0,
            z + b,
            r >= 25 ? CHISELED_QUARTZ_BLOCK : r % 4 == 0 ? SEA_LANTERN : PRISMARINE_BRICKS);
        p(x + a, 1, z + b, r >= 25 ? SMOOTH_QUARTZ_SLAB : WATER);
      }
    post(x, 1, 3, z, SEA_LANTERN);
    crystal(x, 6, z, 3);
  }

  void house(int x, int z, boolean teal) {
    for (int i = -6; i <= 6; i++)
      for (int j = -5; j <= 5; j++) {
        int a = Math.abs(i), b = Math.abs(j);
        if (a <= 5 && b <= 4) {
          p(x + i, 0, z + j, SPRUCE_PLANKS);
          if (a == 5 || b == 4)
            for (int y = 1; y <= 8; y++) {
              boolean door = a <= 1 && b == 4 && y <= 3;
              boolean beam = y == 4 || y == 8 || a == 5 && (b == 4 || b == 0) || b == 4 && a == 2;
              p(
                  x + i,
                  y,
                  z + j,
                  door
                      ? AIR
                      : beam
                          ? DARK_OAK_LOG
                          : y == 1
                              ? COBBLESTONE
                              : (a == 3 || b == 2) && (y == 2 || y == 6)
                                  ? OCHRE_FROGLIGHT
                                  : SMOOTH_SANDSTONE);
            }
          if (b == 4) post(x + i, 9, 13 - a, z + j, a == 0 ? STRIPPED_DARK_OAK_LOG : CALCITE);
        }
        if (a == 0) p(x, 14, z + j, DEEPSLATE_TILES);
        else
          stair(
              x + i,
              14 - a,
              z + j,
              b == 5 ? DARK_OAK_STAIRS : teal ? WARPED_STAIRS : DEEPSLATE_TILE_STAIRS,
              i < 0 ? BlockFace.EAST : BlockFace.WEST);
      }
    post(x + 3, 10, 14, z + 1, BRICKS);
    p(x + 3, 15, z + 1, BRICK_SLAB);
  }

  void cave() {
    int cx = -20;
    // The daylight shaft grows into a winding geode lined with permanent, renewable veins.
    for (int x = -14; x <= 14; x++)
      for (int z = 21; z <= 50; z++) {
        double dist = Math.hypot(x * .94, z - 35) + 1.4 * Math.sin(x * .65) * Math.cos(z * .54);
        if (dist > 12) continue;
        int floor = -13 + (int) Math.max(0, (dist - 8) * .55),
            roof = floor + 5 + (int) ((12 - dist) * .48) + rng.nextInt(2);
        p(cx + x, floor, z, dist > 6 ? TUFF : COBBLED_DEEPSLATE);
        post(cx + x, floor + 1, roof, z, AIR);
        p(cx + x, roof + 1, z, rng.nextInt(6) == 0 ? AMETHYST_BLOCK : DEEPSLATE);
        if (dist > 5 && rng.nextInt(4) == 0) realm.vein(cx + x, floor, z);
        if (dist > 9 && rng.nextInt(5) == 0) realm.vein(cx + x, floor + 1, z);
        if (dist < 8 && rng.nextInt(25) == 0) p(cx + x, roof, z, PEARLESCENT_FROGLIGHT);
      }
    for (int side : new int[] {-1, 1}) {
      for (int z : new int[] {30, 36, 41}) {
        int x = cx + side * 7;
        post(x, -13, -10, z, AMETHYST_BLOCK);
        p(x, -9, z, PEARLESCENT_FROGLIGHT);
        p(x, -8, z, AMETHYST_CLUSTER);
      }
      post(cx + side * 4, 1, 5, 11, STRIPPED_SPRUCE_LOG);
      p(cx + side * 4, 4, 10, LANTERN);
    }
    box(w, cx - 5, 6, 11, cx + 5, 6, 11, DARK_OAK_LOG);
    label(w, cx, 3.8, 11, "&6&lCRYSTAL MINE\n&fOres go straight to your inventory");
    for (int i = 0; i <= 17; i++) {
      int z = 12 + i, h = -Math.min(13, i + 1);
      for (int x = -3; x <= 3; x++) {
        int width = Math.abs(x);
        post(cx + x, h + 1, i < 8 ? 1 : h + 5, z, AIR);
        if (i < 13) stair(cx + x, h, z, SPRUCE_STAIRS, BlockFace.NORTH);
        else p(cx + x, h, z, SPRUCE_PLANKS);
        if (width == 3 && i % 4 == 0) {
          post(cx + x, h + 1, h + 5, z, STRIPPED_DARK_OAK_LOG);
          p(cx + x, h + 3, z, LANTERN);
        }
      }
      if (i % 4 == 0) box(w, cx - 3, h + 5, z, cx + 3, h + 5, z, DARK_OAK_LOG);
      if (i < 8) for (int side : new int[] {-1, 1}) p(cx + side * 4, 1, z, SPRUCE_FENCE);
    }
    for (int x = -4; x <= 4; x++) realm.vein(cx + x, -13, 34);
    label(w, cx, -9, 32, "&d&lRENEWING VEINS\n&7Use your pickaxe");
  }
}
