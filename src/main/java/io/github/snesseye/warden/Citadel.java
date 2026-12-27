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
        if (Math.abs(x) <= 4 && z > 12) ground = Road.tile(x, z, 0);
        if (ground == STONE_BRICKS && edge < 63)
          ground = rng.nextInt(8) < 3 ? CUT_SANDSTONE : SMOOTH_SANDSTONE;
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
      lagoon(sign);
      for (int n : new int[] {-1, 1}) {
        for (int i = 14; i < 61; i += 10) {
          if (n > 0 || i > 44) lamp(w, sign * 5, n * i);
          lamp(w, sign * i, n * 5);
        }
        for (int[] loc :
            new int[][] {{32, 10}, {12, 32}, {55, 17}, {35, 55}, {57, 34}, {24, 58}, {48, 29}})
          if (loc[0] == 32 || loc[0] == 12 && n > 0 || loc[0] == 24)
            palm(loc[0] * sign, loc[1] * n, sign);
          else if (loc[0] != 48 && loc[0] != 12)
            realm.pine(loc[0] * sign, loc[1] * n, 10 + rng.nextInt(8));
        fountain(sign * 34, n * 34);
        house(sign * 51, n * 12, sign == n);
        house(sign * 51, n * 49, sign != n);
        house(sign * 31, n * 49, sign == n);
        for (int k = 0; k < 4; k++) {
          int x = sign * (30 + k * 4), z = n * (20 + k % 2 * 4);
          if (sign < 0 && n > 0 || x * sign >= 38) continue;
          post(x, 1, 2, z, FLOWERING_AZALEA_LEAVES);
        }
      }
    }
    // A tall arch frames the floating star on the south axis, without obstructing the road.
    for (int s : new int[] {-1, 1}) {
      for (int i = 0; i < 3; i++) {
        int x = s * (6 + i), h = 19 - i * 2;
        post(x, 1, h, 25, i == 1 ? STRIPPED_DARK_OAK_LOG : QUARTZ_PILLAR);
        for (int y : new int[] {1, 3, h - 2, h})
          p(x, y, 25, y == h ? GOLD_BLOCK : CHISELED_QUARTZ_BLOCK);
        post(x, h + 1, h + 3, 25, END_ROD);
      }
      for (int i = 0; i <= 6; i++) {
        int y = 22 - i * i / 6;
        post(s * i, y - 1, y, 25, WAXED_CUT_COPPER);
        p(s * i, y + 1, 25, GOLD_BLOCK);
      }
    }
    for (int i = -6; i <= 6; i++)
      for (int j = -6; j <= 6; j++) {
        int r = i * i + j * j;
        if (r >= 26 && r <= 35) p(i, 13 + j, 25, i * j == 0 ? SEA_LANTERN : GOLD_BLOCK);
      }
    crystal(0, 13, 25, 4);
    palace();
    market();
    shrine();
    label(
        w,
        0,
        4,
        8,
        "&6&lHAVEN\n&f←  Crystal Mine     Duels  →\n&7South Road • PvP beyond the gate");
    label(w, 0, 4, 64, "&6&lSOUTH ROAD\n&cLeaving safety • PvP ahead");
    label(w, 0, 3.8, -6, "&6&lHAVEN\n&f←  Market       The Reach  →");
    cave();
  }

  // Three receding roof lines leave the vault open to the square and frame the north exit.
  void palace() {
    for (int s : new int[] {-1, 1}) {
      tower(12 * s, -30, 3, 21);
      tower(13 * s, -43, 4, 29);
      for (int z = -44; z <= -27; z += 4) {
        post(s * 10, 1, 25, z, QUARTZ_PILLAR);
        post(s * 11, 1, 15, z, STRIPPED_DARK_OAK_LOG);
      }
    }
    for (int x = -10; x <= 10; x++)
      for (int z = -46; z <= -26; z++) {
        int a = Math.abs(x);
        if (a != 10 && z != -46 && z != -26) continue;
        int span = a == 10 ? Math.abs(z + 46) : a;
        for (int y = 1; y <= 28; y++) {
          if (a <= 4 && y <= 11 - a * a / 4) continue;
          int tier = (y - 1) % 9;
          boolean pilaster = span % 4 == 2;
          boolean window = tier >= 2 && tier <= 6 && span % 4 == 0;
          Material m =
              tier == 8
                  ? DARK_OAK_LOG
                  : tier == 0
                      ? CHISELED_SANDSTONE
                      : pilaster
                          ? QUARTZ_PILLAR
                          : window
                              ? (tier == 6 ? OCHRE_FROGLIGHT : ORANGE_STAINED_GLASS)
                              : SMOOTH_SANDSTONE;
          p(x, y, z, m);
          if (z == -26 && (pilaster || tier == 8)) {
            p(
                x,
                y,
                z + 1,
                tier == 8
                    ? DARK_OAK_PLANKS
                    : tier == 0 || tier == 7 ? WAXED_CUT_COPPER : STRIPPED_SPRUCE_LOG);
          }
          if (window && z == -26) p(x, y, z - 1, OCHRE_FROGLIGHT);
        }
      }
    roof(0, -36, 28, 12, 12, WAXED_CUT_COPPER_STAIRS);
    for (int s : new int[] {-1, 1}) {
      for (int j = 0; j <= 5; j++) {
        post(s * 5, 30, 34, -42 + j * 3, STRIPPED_DARK_OAK_LOG);
      }
      post(0, 40, 44, -36 + s * 11, DARK_OAK_FENCE);
      p(0, 45, -36 + s * 11, GOLD_BLOCK);
    }
    for (int x = -9; x <= 9; x++)
      for (int z = -25; z <= -9; z++) {
        int a = Math.abs(x);
        p(
            x,
            0,
            z,
            a <= 2
                ? RED_NETHER_BRICKS
                : a == 3 || z == -10 || z == -24
                    ? WAXED_CUT_COPPER
                    : (x + z) % 2 == 0 ? SMOOTH_QUARTZ : CALCITE);
        if ((a == 9 && (z + 25) % 4 == 0) || (a == 4 && z == -9)) {
          post(x, 1, 10, z, QUARTZ_PILLAR);
          for (int y : new int[] {1, 2, 8, 10})
            p(x, y, z, y == 8 ? GOLD_BLOCK : CHISELED_SANDSTONE);
          if (a == 9) p(x - Integer.signum(x), 6, z, OCHRE_FROGLIGHT);
        }
        if (a == 9 || z == -9) p(x, 10, z, DARK_OAK_LOG);
        if (z == -9) {
          int bottom = a <= 4 ? 10 - a * a / 5 : 8;
          post(x, bottom, 11, z, a == 4 || a == 9 ? STRIPPED_SPRUCE_LOG : SMOOTH_SANDSTONE);
          post(
              x,
              12,
              20 - a,
              z,
              a == 0 || a == 5 ? DARK_OAK_LOG : a < 3 ? YELLOW_STAINED_GLASS : SMOOTH_SANDSTONE);
          if (a <= 2) p(x, 14, z - 1, OCHRE_FROGLIGHT);
        }
      }
    roof(0, -17, 10, 11, 9, WAXED_CUT_COPPER_STAIRS);
    for (int x : new int[] {-7, 7})
      for (int z : new int[] {-12, -19}) {
        int sign = Integer.signum(x);
        p(x + sign, 1, z, CHISELED_QUARTZ_BLOCK);
        post(x + sign, 2, 4, z, GILDED_BLACKSTONE);
        p(x + sign, 5, z, OCHRE_FROGLIGHT);
      }
    for (int z : new int[] {-14, -21}) {
      post(0, 10, 20, z, DARK_OAK_FENCE);
      for (int j = -2; j <= 2; j++) {
        p(j, 10, z, DARK_OAK_FENCE);
        p(0, 10, z + j, DARK_OAK_FENCE);
        if (Math.abs(j) == 2) {
          p(j, 9, z, LANTERN);
          p(0, 9, z + j, LANTERN);
        }
      }
      p(0, 9, z, OCHRE_FROGLIGHT);
    }
    for (int i = -3; i <= 3; i++)
      for (int j = -3; j <= 3; j++) {
        int d = Math.abs(i) + Math.abs(j);
        if (d == 3 || d == 0) p(i, 15 + j, -8, d == 0 ? SEA_LANTERN : GOLD_BLOCK);
      }
    label(w, 0, 6, -8, "&6&lROYAL VAULT\n&fFive crates  •  /buy");
  }

  void roof(int cx, int cz, int eave, int width, int depth, Material tile) {
    for (int x = -width; x <= width; x++)
      for (int z = -depth; z <= depth; z++) {
        int a = Math.abs(x), b = Math.abs(z), y = eave + width - a;
        boolean rib = b == depth || b == depth - 1 || z == 0 || b == depth / 2;
        if (a == 0) {
          p(cx, y, cz + z, DARK_OAK_PLANKS);
          p(cx, y + 1, cz + z, rib ? GOLD_BLOCK : DARK_OAK_SLAB);
        } else
          stair(
              cx + x,
              y,
              cz + z,
              rib ? DARK_OAK_STAIRS : tile,
              x < 0 ? BlockFace.EAST : BlockFace.WEST);
        if (a == width || b == depth)
          p(cx + x, y - 1, cz + z, a == width && b % 4 == 0 ? OCHRE_FROGLIGHT : DARK_OAK_LOG);
        if (a > 0 && a < width && b == depth - 1)
          p(cx + x, y - 1, cz + z, rib ? STRIPPED_DARK_OAK_LOG : OAK_PLANKS);
      }
  }

  void market() {
    // The forge, pantry and apothecary share a timber arcade, with individual shopfronts.
    for (int x = -27; x <= -10; x++)
      for (int z = -22; z <= -14; z++) {
        p(x, 0, z, z == -14 ? DARK_OAK_PLANKS : SPRUCE_PLANKS);
        if (z == -22 || x == -27) {
          post(x, 1, 7, z, x % 3 == 0 ? DARK_OAK_LOG : SMOOTH_SANDSTONE);
          if (x % 3 != 0) post(x, 3, 4, z, ORANGE_STAINED_GLASS);
        }
        if (z == -14 || z == -22) p(x, 7, z, DARK_OAK_LOG);
      }
    for (int x : new int[] {-27, -20, -15, -10}) {
      post(x, 1, 7, -14, STRIPPED_DARK_OAK_LOG);
      p(x, 1, -14, CHISELED_SANDSTONE);
      p(x, 5, -14, OCHRE_FROGLIGHT);
      p(x, 6, -14, WAXED_CUT_COPPER);
    }
    for (int x = -28; x <= -10; x++)
      for (int dz = -6; dz <= 6; dz++) {
        int y = 13 - Math.abs(dz);
        if (dz == 0) p(x, y, -18, DARK_OAK_LOG);
        else
          stair(
              x,
              y,
              -18 + dz,
              (x + 28) % 6 == 0 ? DARK_OAK_STAIRS : WAXED_CUT_COPPER_STAIRS,
              dz < 0 ? BlockFace.SOUTH : BlockFace.NORTH);
      }
    for (int x = -26; x <= -11; x++) {
      Material color = x < -20 ? RED_WOOL : x < -15 ? LIME_WOOL : PURPLE_WOOL;
      for (int i = 0; i < 3; i++) p(x, 6 - i / 2, -14 + i, x % 2 == 0 ? WHITE_WOOL : color);
    }
    for (int x = -25; x <= -21; x++) {
      post(x, 1, 5, -21, DEEPSLATE_BRICKS);
      if (Math.abs(x + 23) <= 1) {
        p(x, 2, -20, BLAST_FURNACE);
        p(x, 3, -20, SHROOMLIGHT);
      }
      p(x, 1, -20, POLISHED_BLACKSTONE_BRICKS);
    }
    post(-25, 5, 15, -20, BRICKS);
    p(-25, 16, -20, BRICK_SLAB);
    p(-25, 1, -16, ANVIL);
    p(-21, 1, -16, SMITHING_TABLE);
    for (int i = 0; i < 4; i++) {
      p(-19 + i, 1, -20, OAK_PLANKS);
      p(-19 + i, 2, -20, i % 2 == 0 ? MELON : PUMPKIN);
      p(-19 + i, 3, -20, HAY_BLOCK);
    }
    for (int x = -14; x <= -11; x++) {
      post(x, 1, 4, -21, BOOKSHELF);
      p(x, 1, -19, STRIPPED_DARK_OAK_LOG);
      p(x, 2, -19, x == -12 ? BREWING_STAND : AMETHYST_BLOCK);
    }
    p(-11, 1, -16, CAULDRON);
    label(w, -23, 3.8, -17, "&6&lOUTFITTER\n&fWeapons & armor");
    label(w, -17, 3.8, -17, "&a&lPROVISIONS\n&fSupplies & healing");
  }

  void shrine() {
    for (int a = -7; a <= 7; a++)
      for (int b = -7; b <= 7; b++) {
        double r = Math.hypot(a, b);
        if (r <= 7.5)
          p(
              20 + a,
              0,
              -17 + b,
              r < 5 ? POLISHED_BLACKSTONE_BRICKS : r < 6 ? PURPUR_BLOCK : END_STONE_BRICKS);
        if (r > 6.5 && r <= 7.5) post(20 + a, 9, 10, -17 + b, CHISELED_POLISHED_BLACKSTONE);
        if (r <= 7.5 && r >= 6.5 && Math.abs(a * b) >= 9 && Math.abs(a) == Math.abs(b)) {
          post(20 + a, 1, 13, -17 + b, OBSIDIAN);
          for (int y : new int[] {2, 7, 10, 12})
            p(20 + a, y, -17 + b, y == 7 ? PEARLESCENT_FROGLIGHT : CRYING_OBSIDIAN);
          p(20 + a, 14, -17 + b, END_ROD);
        }
        int band = (int) Math.floor(r);
        if (band >= 2 && band <= 7)
          p(20 + a, 17 - band, -17 + b, band % 2 == 0 ? PURPUR_PILLAR : POLISHED_BLACKSTONE_BRICKS);
      }
    crystal(20, 10, -17, 5);
    for (int x : new int[] {14, 26})
      for (int z : new int[] {-17, -14, -20}) {
        post(x, 1, 2, z, END_STONE_BRICKS);
        p(x, 3, z, AMETHYST_BLOCK);
        p(x, 4, z, END_ROD);
      }
  }

  void lagoon(int side) {
    int cx = side * 48;
    for (int i = -10; i <= 10; i++)
      for (int j = -13; j <= 13; j++) {
        double r = Math.hypot(i, j * .76);
        if (r > 10) continue;
        int x = cx + i, z = side * 28 + j;
        post(x, 1, 4, z, AIR);
        p(x, 0, z, r > 9 ? SMOOTH_SANDSTONE : WATER);
        p(x, -1, z, r > 9 ? SANDSTONE : (i * i + j * j) % 19 == 0 ? SEA_LANTERN : PRISMARINE);
        if (Math.abs(j) <= 1) {
          p(x, 0, z, OAK_PLANKS);
          if (Math.abs(j) == 1 && i % 4 == 0) {
            p(x, 1, z, DARK_OAK_FENCE);
            p(x, 2, z, LANTERN);
          }
        }
      }
    int z = side * 28 + 6;
    for (int i = -5; i <= 5; i++) {
      int size = Math.abs(i) > 3 ? 0 : 1;
      for (int j = -size; j <= size; j++) p(cx + i, 1, z + j, DARK_OAK_PLANKS);
      if (size == 0) p(cx + i, 2, z, SPRUCE_SLAB);
    }
    post(cx, 2, 12, z, STRIPPED_SPRUCE_LOG);
    for (int y = 3; y <= 10; y++)
      for (int i = 1; i <= (11 - y) * .57 + 1; i++)
        p(cx - i, y, z + (y < 5 || y > 8 ? 0 : 1), y == 5 ? ORANGE_WOOL : WHITE_WOOL);
    for (int y = 3; y < 9; y++) for (int i = 1; i <= (9 - y) * .5; i++) p(cx + i, y, z, WHITE_WOOL);
    p(cx + 1, 12, z, RED_WOOL);
    p(cx + 2, 12, z, RED_WOOL);
  }

  void palm(int x, int z, int sign) {
    for (int k = 1; k <= 10; k++) p(x + k / 5 * sign, k, z, JUNGLE_LOG);
    int tip = x + sign * 2;
    var leaves = (org.bukkit.block.data.type.Leaves) JUNGLE_LEAVES.createBlockData();
    leaves.setPersistent(true);
    for (int ray = 0; ray < 8; ray++)
      for (int i = 0; i <= 5; i++) {
        double theta = ray * Math.PI / 4;
        int a = (int) Math.round(Math.cos(theta) * i), b = (int) Math.round(Math.sin(theta) * i);
        int y = 11 + i / 2 - i * i / 6;
        block(w, tip + a, y, z + b).setBlockData(leaves, false);
        if (i > 0 && i < 5) block(w, tip + a, y - 1, z + b).setBlockData(leaves, false);
      }
    p(tip, 11, z, JUNGLE_LOG);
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
                  : i == 0 || j == 0 ? DARK_OAK_PLANKS : WAXED_CUT_COPPER);
        }
    }
    int tip = height + radius * 3 + 2;
    post(x, tip, tip + 4, z, DARK_OAK_FENCE);
    p(x, tip + 5, z, GOLD_BLOCK);
    for (int i = 1; i <= 5; i++)
      for (int j = 0; j < 3; j++)
        if (i < 5 || j != 1)
          p(x + i, tip + 2 + j - i / 4, z, i == 2 && j == 1 ? GOLD_BLOCK : RED_WOOL);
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
              b == 5 ? DARK_OAK_STAIRS : teal ? WAXED_CUT_COPPER_STAIRS : DARK_OAK_STAIRS,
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
