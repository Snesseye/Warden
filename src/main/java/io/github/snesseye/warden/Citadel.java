package io.github.snesseye.warden;

import static io.github.snesseye.warden.Realm.*;
import static org.bukkit.Material.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.block.data.type.Stairs;

/** Sunharbor. Heights here are relative to the walkway. */
final class Citadel {
  final Realm realm;
  final World w;
  final Random rng = new Random(873994);
  final boolean renovation;
  final List<Block> rails = new ArrayList<>();
  static final int[] SIDES = {-1, 1};
  static final Material TILE = WAXED_CUT_COPPER_STAIRS,
      WALL = SMOOTH_SANDSTONE,
      BEAM = STRIPPED_JUNGLE_LOG;
  static final Material[] COLORS = {LIGHT_BLUE_WOOL, CYAN_WOOL, YELLOW_WOOL, ORANGE_WOOL};

  Citadel(Realm r, boolean renovation) {
    realm = r;
    w = r.main;
    this.renovation = renovation;
  }

  void p(int x, int y, int z, Material m) {
    if (Math.max(Math.abs(x), Math.abs(z)) > R)
      throw new IllegalArgumentException("Outside Haven " + x + "," + z);
    Block b = block(w, x, y, z);
    if (m == JUNGLE_LEAVES || m == FLOWERING_AZALEA_LEAVES || m == AZALEA_LEAVES) {
      var leaves = (Leaves) m.createBlockData();
      leaves.setPersistent(true);
      b.setBlockData(leaves, false);
    } else {
      b.setType(m, false);
      if (m == BIRCH_FENCE || m == JUNGLE_FENCE || m == SPRUCE_FENCE || m == IRON_BARS)
        rails.add(b);
    }
  }

  void post(int x, int y, int end, int z, Material m) {
    for (; y <= end; y++) p(x, y, z, m);
  }

  void stair(int x, int y, int z, Material m, BlockFace facing) {
    var stair = (Stairs) m.createBlockData();
    stair.setFacing(facing);
    block(w, x, y, z).setBlockData(stair, false);
  }

  void label(World world, double x, double h, double z, String text) {
    if (!renovation) Realm.label(world, x, h, z, text);
  }

  void build() {
    if (renovation) clearOldSkyline();
    beach();
    bluffs();
    for (int s : SIDES) {
      for (int n : SIDES) {
        pier(s * 48, n * 26, 10, 12);
        // Gables and porches face the cross-island boardwalk.
        villa(
            s * 48,
            n * 29,
            0,
            6,
            6,
            s == n ? 2 : 3,
            -n,
            s > 0 ? CYAN_WOOL : LIGHT_BLUE_WOOL,
            false);
        for (int i = 4; i <= 16; i++) for (int a = -2; a <= 2; a++) deck(s * 48 + a, n * i);
        boat(s * 35, n * 23, s, n);
        for (int i = 1; i <= 13; i++)
          for (int edge : SIDES) {
            int x = s * 48 + edge * 3, z = n * (i + 3);
            if (i % 5 == 1) {
              post(x, -5, 1, z, STRIPPED_SPRUCE_LOG);
              p(x, 2, z, LANTERN);
            } else if (i <= 10) p(x, 1, z, JUNGLE_FENCE);
            deck(x, z);
          }
        // Corner pergolas with planters and a striped cloth roof.
        int u = s * 55, v = n * 21;
        for (int a = -2; a <= 2; a++)
          for (int b = -3; b <= 3; b++) {
            if (Math.abs(a) == 2 && Math.abs(b) == 3) post(u + a, 1, 5, v + b, BEAM);
            p(
                u + a,
                6 - Math.abs(a) / 2,
                v + b,
                b % 2 == 0 ? WHITE_WOOL : s == n ? LIGHT_BLUE_WOOL : ORANGE_WOOL);
            if (a == 2 * s && Math.abs(b) < 3) {
              p(u + a, 1, v + b, JUNGLE_PLANKS);
              p(u + a, 2, v + b, b % 2 == 0 ? FLOWERING_AZALEA_LEAVES : POTTED_ORANGE_TULIP);
            }
          }
        dune(s * 62, n * 57, s, n);
        dune(s * 38, n * 64, s, n);
        umbrella(s * 37, n * 53, COLORS[(s + 1) + (n + 1) / 2]);
        umbrella(s * 46, n * 56, s == n ? CYAN_WOOL : ORANGE_WOOL);
        palm(s * 53, n * 51, -s, 12);
        palm(s * 30, n * 56, s, 10);
        palm(s * 63, n * 13, -s, 14);
        palm(s * 54, n * 9, s, 9);
        palm(s * 11, n * 58, -s, 13);
        lampPost(39 * s, 4 * n);
      }
      for (int i = 12; i <= 60; i += 12) lampPost(s * i, 4);
      for (int z : new int[] {-58, -50, 47, 63}) lampPost(s * 5, z);
      palm(30 * s, -9, -s, 12);
      palm(28 * s, 12, s, 11);
      palm(s * 11, 9, s, 9);
      palm(s * 18, 48, -s, 15);
      // Beach changing huts, open toward the sun deck.
      villa(s * 21, 57, 0, 5, 4, 1, -1, s > 0 ? ORANGE_WOOL : LIGHT_BLUE_WOOL, false);
      for (int i = 0; i < 3; i++) umbrella(s * (14 + 6 * i), 39 + i % 2 * 4, COLORS[i]);
      for (int z = -56; z <= -27; z += 6) lampPost(s * 27, z);
    }
    resort();
    for (int side : SIDES) {
      // Planted edges trim the balconies, with gaps opposite the glass doors.
      for (int level = 1; level < 5; level++) {
        int y = level * 6;
        for (int i = 2; i <= 8; i++) {
          p(i * side, y, -21, JUNGLE_SLAB);
          if ((i + level) % 3 == 0) post(i * side, y - 2, y + 1, -21, FLOWERING_AZALEA_LEAVES);
        }
      }
      for (int z = -44; z <= -31; z += 4)
        for (int j = 0; j < 3; j++) {
          int a = 5 + (z + 44) / 4;
          post(
              a * side,
              41 - a,
              42 - a + j % 2,
              z + j,
              j == 0 ? FLOWERING_AZALEA_LEAVES : AZALEA_LEAVES);
        }
      // Short rails leave space to climb out of the lagoon.
      for (int i = 0; i < 5; i++) {
        int x = side * (40 + i);
        p(x, 1, 3, i == 2 ? LANTERN : BIRCH_FENCE);
        p(x, 1, -3, BIRCH_FENCE);
      }
      for (int i = 0; i < 4; i++) {
        int x = side * (39 + i);
        p(x, 1, 14, JUNGLE_FENCE);
        p(x, 0, 13, OAK_SLAB);
      }
    }
    terrace();
    market();
    shrine();
    cave();
    for (int x = -26; x <= -14; x++)
      for (int z = 10; z <= 12; z++)
        p(x, 7 - Math.abs(z - 11), z, (x & 1) == 0 ? WHITE_WOOL : LIGHT_BLUE_WOOL);
    pavilion();
    for (Block b : rails) {
      if (!(b.getBlockData() instanceof org.bukkit.block.data.MultipleFacing fence)) continue;
      for (BlockFace face : fence.getAllowedFaces()) {
        Material m = b.getRelative(face).getType();
        if (face.getModY() == 0) fence.setFace(face, m == b.getType() || m.isOccluding());
      }
      b.setBlockData(fence, false);
    }
    label(
        w,
        0,
        4,
        8,
        "&6&lHAVEN\n&f←  Crystal Mine     Duels  →\n&7South Road • PvP beyond the gate");
    label(w, 0, 4, 64, "&6&lSOUTH ROAD\n&cLeaving safety • PvP ahead");
    label(w, 0, 3.8, -6, "&6&lHAVEN\n&f←  Market       The Reach  →");
    label(w, 0, 6, -8, "&6&lROYAL VAULT\n&fFive crates  •  /buy");
  }

  void clearOldSkyline() {
    for (int x = -R; x <= R; x++)
      for (int z = -R; z <= R; z++) {
        for (int h = 1; h <= 56; h++) {
          var b = block(w, x, h, z);
          if (b.isEmpty()) continue;
          if (h == 2 && ((Math.abs(x) == 6 && (z == -12 || z == -19)) || x == 0 && z == -22))
            continue;
          if (h == 1 && ((x == -20 && z == -17) || (x == 20 && z == 17))) continue;
          b.setType(AIR, false);
        }
        // Seal the former ponds before cutting the new shoreline.
        if (block(w, x, -1, z).getType() == PRISMARINE
            || block(w, x, -1, z).getType() == SEA_LANTERN) p(x, -1, z, SANDSTONE);
      }
  }

  static int depth(int x, int z) {
    if (x >= -33 && x <= -7 && z >= 9 && z <= 49) return 0;
    double a = Math.abs(x), b = Math.abs(z);
    double coast = Math.min(65 - a + 1.8 * Math.sin(.28 * z), 63 - b);
    double inlet = Math.min(a - 28 + 3 * Math.sin(.17 * z), 48 - b + 4 * Math.cos(x * .18));
    double south = Math.min(a - 8, Math.min(37 - b, b - 23));
    if (z > 0 && x < 0 && a < 34) south = -1; // leave a solid roof above the mine
    if (z > 0 && b > 20 && a <= 28) inlet = Math.min(inlet, b - 34);
    if (z < 0 && b > 23 && a < 29) inlet = -1;
    double water = Math.min(coast, Math.max(inlet, z > 0 ? south : -1));
    return water <= 0 ? 0 : Math.min(6, 1 + (int) (water * .56));
  }

  void beach() {
    for (int x = -R; x <= R; x++)
      for (int z = -R; z <= R; z++) {
        int a = Math.abs(x), b = Math.abs(z), r = x * x + z * z;
        int deep = depth(x, z);
        if (x % 4 == 0 && z % 4 == 0 && a < R && b < R)
          for (int y = Y - 8; y <= Y + 12; y += 4)
            w.setBiome(x, y, z, org.bukkit.block.Biome.WARM_OCEAN);
        if (deep > 0) {
          int n = rng.nextInt(125);
          Material floor =
              deep == 1
                  ? SANDSTONE
                  : n == 0
                      ? SEA_LANTERN
                      : n < 25 ? PRISMARINE : n < 58 ? LIGHT_BLUE_TERRACOTTA : PRISMARINE_BRICKS;
          if (deep >= 3 && n >= 25 && n < 58) floor = LIGHT_BLUE_CONCRETE;
          p(x, -deep, z, floor);
          post(x, 1 - deep, 0, z, WATER);
          if (deep > 2 && n >= 80 && n <= 84) p(x, 1 - deep, z, SEAGRASS);
        } else {
          Material m = rng.nextInt(11) == 0 ? SMOOTH_SANDSTONE : SAND;
          if (a <= 29 && z <= -7 && z >= -53 || a <= 27 && b <= 22 || a <= 8 && z > 5)
            m = rng.nextInt(5) == 0 ? CUT_SANDSTONE : WALL;
          if (m == SAND) p(x, -1, z, SANDSTONE);
          p(x, 0, z, m);
        }
        if (b <= 3 && a > 9 || a <= 4 && z < -48) deck(x, z);
        if (z >= 9 && a <= 4)
          for (int h = 0; h <= Road.TOP; h++) {
            Material m = Road.tile(x, z, h);
            if (m != AIR && (h == 0 || z >= 46)) p(x, h, z, m);
          }
        if (r <= 100) {
          int d = a + b;
          Material m = r > 84 ? WAXED_OXIDIZED_CUT_COPPER : r > 70 ? WHITE_CONCRETE : WALL;
          if (d <= 8 && (a == b || a == 0 || b == 0 || d == 6))
            m = d == 6 ? SEA_LANTERN : WAXED_CUT_COPPER;
          if (r <= 5) m = r == 0 ? OCHRE_FROGLIGHT : GOLD_BLOCK;
          p(x, 0, z, m);
        }
      }
  }

  void deck(int x, int z) {
    p(x, 0, z, (x % 6 == 0 || z % 6 == 0) ? JUNGLE_PLANKS : OAK_PLANKS);
  }

  void pier(int x, int z, int rx, int rz) {
    for (int i = -rx; i <= rx; i++)
      for (int j = -rz; j <= rz; j++) {
        int u = x + i, v = z + j;
        deck(u, v);
        if (Math.abs(i) == rx || Math.abs(j) == rz) {
          boolean piling = (Math.abs(i) == rx && j % 6 == 0) || (Math.abs(j) == rz && i % 5 == 0);
          if (piling) post(u, -6, 0, v, STRIPPED_SPRUCE_LOG);
          if (Math.abs(i) <= 2 || Math.abs(j) <= 2) continue;
          p(u, 1, v, piling ? JUNGLE_LOG : JUNGLE_FENCE);
          if (piling) p(u, 2, v, LANTERN);
        }
      }
  }

  // Weathered sandstone ledges along the outer strand. Leave the cross-island paths open.
  void bluffs() {
    for (int x = -71; x <= 71; x++)
      for (int z = -71; z <= 71; z++) {
        int a = Math.abs(x), b = Math.abs(z);
        if (a <= 9 || b <= 6) continue;
        double ridge =
            Math.max(
                7.8 - Math.hypot((a - 67) * 1.5, (b - 35) * .48),
                6.7 - Math.hypot((a - 51) * .49, (b - 68) * 1.65));
        double wave =
            1.1 * Math.sin(.63 * x + .26 * z) + .8 * Math.sin(.49 * z) + .6 * Math.cos(.72 * x);
        int y = (int) Math.floor(ridge + wave);
        if (y < 1) continue;
        post(x, -depth(x, z), y, z, SANDSTONE);
        if (y > 3) p(x, y - 2, z, wave > 0 ? CUT_SANDSTONE : WHITE_TERRACOTTA);
        p(x, y, z, wave > .7 ? GRASS_BLOCK : SAND);
        int key = Math.floorMod(x * 319 + z * 13, 23);
        if (key < 4) p(x, y + 1, z, key == 2 ? FLOWERING_AZALEA_LEAVES : AZALEA_LEAVES);
        if (key == 4) p(x, y + 1, z, SMOOTH_SANDSTONE_SLAB);
      }
  }

  void dune(int x, int z, int s, int n) {
    for (int i = -7; i <= 7; i++)
      for (int j = -6; j <= 6; j++) {
        int a = x + i, b = z + j;
        double r = Math.hypot(i, j * 1.25);
        int h = (int) Math.floor(3.1 - r * .43 + .35 * Math.cos(a * 1.2));
        if (h <= 0) continue;
        post(a, 1, h, b, SANDSTONE);
        p(a, h, b, SAND);
        if (rng.nextInt(9) == 0) {
          p(a, h, b, GRASS_BLOCK);
          p(a, h + 1, b, rng.nextBoolean() ? FLOWERING_AZALEA : SHORT_GRASS);
        }
      }
    palm(x, z, -s, n == s ? 13 : 9);
  }

  void lampPost(int x, int z) {
    p(x, 1, z, CHISELED_SANDSTONE);
    post(x, 2, 3, z, JUNGLE_FENCE);
    p(x, 4, z, OCHRE_FROGLIGHT);
    p(x, 5, z, WAXED_CUT_COPPER_SLAB);
  }

  void umbrella(int x, int z, Material m) {
    post(x, 1, 3, z, BIRCH_FENCE);
    for (int i = -2; i <= 2; i++)
      for (int j = -2; j <= 2; j++) {
        int r = i * i + j * j;
        if (r > 6) continue;
        p(x + i, r <= 1 ? 5 : 4, z + j, (Math.abs(i) > Math.abs(j)) ? m : WHITE_WOOL);
      }
    for (int i : SIDES) {
      p(x + i, 1, z, SMOOTH_SANDSTONE_SLAB);
      p(x + i, 1, z + 1, SMOOTH_SANDSTONE_SLAB);
      stair(x + i, 1, z + 2, JUNGLE_STAIRS, BlockFace.SOUTH);
    }
  }

  void palm(int x, int z, int sign, int high) {
    int tip = x;
    for (int i = 1; i <= high; i++) {
      tip = x + sign * (i / 5);
      p(tip, i, z, JUNGLE_LOG);
      if (i % 5 == 0) p(tip - sign, i, z, JUNGLE_WOOD);
    }
    for (int ray = 0; ray < 9; ray++) {
      double t = ray * Math.PI * 2 / 9 + high * .5;
      int len = 4 + rng.nextInt(3);
      for (int k = 0; k <= len; k++) {
        int i = tip + (int) Math.round(k * Math.cos(t)), j = z + (int) Math.round(k * Math.sin(t));
        int h = high + 1 + (int) Math.round(1.7 * Math.sin(k * .65)) - k / 4;
        p(i, h, j, JUNGLE_LEAVES);
        if (k < len) p(i, h - 1, j, JUNGLE_LEAVES);
        if (k > 1 && k < len)
          p(i + (int) Math.round(Math.sin(t)), h, j - (int) Math.round(Math.cos(t)), AZALEA_LEAVES);
      }
    }
    for (int s : SIDES) p(tip + s, high - 1, z, BROWN_TERRACOTTA);
  }

  void boat(int x, int z, int s, int n) {
    for (int i = -6; i <= 6; i++) {
      int width = Math.abs(i) >= 5 ? 0 : Math.abs(i) >= 3 ? 1 : 2;
      for (int j = -width; j <= width; j++) {
        p(x + j, 0, z + i, SPRUCE_PLANKS);
        p(x + j, 1, z + i, Math.abs(j) == width ? JUNGLE_PLANKS : OAK_SLAB);
        if (width == 0) p(x, 2, z + i, JUNGLE_SLAB);
      }
    }
    post(x, 1, 16, z, STRIPPED_SPRUCE_LOG);
    for (int h = 3; h <= 14; h++) {
      int bend = (int) Math.round(Math.sin((h - 3) * Math.PI / 11) * 1.5);
      for (int i = 1; i <= 1 + (14 - h) * .48; i++)
        p(x + s * bend, h, z + i, h == 5 || i == 1 ? CYAN_WOOL : WHITE_WOOL);
      for (int i = 1; i <= 1 + (12 - h) * .45; i++)
        p(x - s * bend, h, z - i, h == 4 ? ORANGE_WOOL : WHITE_WOOL);
    }
    p(x, 16, z + n, ORANGE_WOOL);
    p(x, 16, z + 2 * n, YELLOW_WOOL);
  }

  // A local front axis lets the same architectural details face either side of the water.
  void villa(
      int x,
      int z,
      int base,
      int width,
      int depth,
      int floors,
      int front,
      Material accent,
      boolean arcade) {
    int eave = base + floors * 6;
    int face = z + front * depth;
    for (int f = 0; f < floors; f++) {
      int y = base + 6 * f;
      for (int i = -width; i <= width; i++)
        for (int j = -depth; j <= depth; j++) {
          boolean end = Math.abs(j) == depth, edge = Math.abs(i) == width;
          int u = x + i, v = z + front * j;
          if (f > 0 || base > 0) p(u, y, v, i == 0 || j == 0 ? JUNGLE_PLANKS : BIRCH_PLANKS);
          if (!end && !edge) continue;
          int a = Math.abs(end ? i : j);
          boolean rib = end && edge || a == width - 1 && end && f == 0;
          boolean opening = end && a <= 1 && (f > 0 || arcade || j > 0);
          boolean openGround = arcade && f == 0 && !rib;
          boolean window = a >= 2 && a <= 4;
          for (int k = 1; k <= 6; k++) {
            if (openGround && k < 6) continue;
            if (opening && k <= 3) continue;
            Material m =
                k == 6
                    ? JUNGLE_PLANKS
                    : rib ? BEAM : k == 1 ? CUT_SANDSTONE : f % 2 == 0 ? WALL : WHITE_CONCRETE;
            if (!rib && window && k >= 2 && k <= 4)
              m =
                  a == 4
                      ? STRIPPED_WARPED_STEM
                      : k == 4 ? LIGHT_BLUE_STAINED_GLASS : CYAN_STAINED_GLASS;
            p(u, y + k, v, m);
          }
        }
      if (!(arcade && f == 0)) {
        for (int s : SIDES) {
          for (int i = 2; i <= Math.min(width - 1, 4); i++) {
            int u = x + s * i;
            p(u, y + 1, face + front, JUNGLE_PLANKS);
            if (i == 2 || i == 4) p(u, y + 2, face + front, FLOWERING_AZALEA_LEAVES);
            if (i == 3) p(u, y + 2, face + front, POTTED_RED_TULIP);
            p(u, y + 5, face + front, JUNGLE_SLAB);
            p(u, y + 3, face - front, OCHRE_FROGLIGHT);
          }
          p(x + s, y + 4, face + front, LANTERN);
          post(x + s * (width - 1), y + 1, y + 5, face + front, STRIPPED_BIRCH_LOG);
        }
        if (f > 0) {
          for (int a = -width; a <= width; a++)
            for (int k = 1; k <= 3; k++) {
              p(x + a, y, face + front * k, k == 3 ? JUNGLE_PLANKS : OAK_PLANKS);
              if (k == 3 || Math.abs(a) == width) p(x + a, y + 1, face + front * k, BIRCH_FENCE);
            }
          for (int s : SIDES) {
            int u = x + s * width;
            post(u, y - 5, y + 1, face + front * 3, BEAM);
            p(u, y + 2, face + front * 3, LANTERN);
            for (int j = 0; j < 3; j++)
              post(
                  u - s * j,
                  y - 1 - (j + f) % 3,
                  y - 1,
                  face + front * 3,
                  j == 0 ? FLOWERING_AZALEA_LEAVES : AZALEA_LEAVES);
          }
        }
      }
      if (!arcade || f > 0) bays(x, y, z, width, depth, front, accent, f);
      if (f == 1 || floors == 1 || arcade && f == 0)
        awning(x, face, y + 5, width - 1, front, accent);
      if (f > 0 && !arcade && f + 1 < floors) {
        for (int k = 1; k <= 6; k++) {
          int u = x + 3 - k, v = z + front * (depth - 2);
          post(u, y + k + 1, y + k + 3, v, AIR);
          stair(u, y + k, v, JUNGLE_STAIRS, BlockFace.WEST);
        }
      }
      if (f == 0 && !arcade) {
        for (int s : SIDES) {
          post(x + s * (width - 1), y + 1, y + 4, z - front * (depth - 1), BOOKSHELF);
          p(x + s * (width - 2), y + 1, z - front * (depth - 1), CRAFTING_TABLE);
          p(x + s * (width - 2), y + 2, z - front * (depth - 1), LANTERN);
          for (int i = 1; i <= 3; i++)
            stair(
                x + s * (width - 1),
                y + 1,
                z + front * i,
                JUNGLE_STAIRS,
                s == 1 ? BlockFace.EAST : BlockFace.WEST);
        }
        p(x, y + 1, z, OAK_FENCE);
        p(x, y + 2, z, OAK_PRESSURE_PLATE);
        if (floors > 1)
          for (int k = 1; k <= 6; k++) {
            int u = x - 3 + k, v = z - front * (depth - 2);
            for (int h = 1; h <= 3; h++) p(u, y + k + h, v, AIR);
            stair(u, y + k, v, JUNGLE_STAIRS, BlockFace.EAST);
          }
      }
    }
    roof(x, z, eave, width, depth, front, accent);
  }

  void bays(int x, int y, int z, int width, int depth, int face, Material color, int floor) {
    // Project window boxes, lintels and buttresses beyond both side walls.
    for (int side : SIDES) {
      int a = x + side * (width + 1);
      for (int b = -depth; b <= depth; b++) {
        int v = z + b;
        if (Math.abs(b) == depth || b == 0) {
          if (floor == 0) post(a, -4, 0, v, STRIPPED_JUNGLE_LOG);
          post(a, y + 1, y + 5, v, BEAM);
          p(a, y + 1, v, CHISELED_SANDSTONE);
          p(a, y + 5, v, STRIPPED_BIRCH_LOG);
          stair(a + side, y + 5, v, JUNGLE_STAIRS, side > 0 ? BlockFace.WEST : BlockFace.EAST);
        }
        p(a, y + 6, v, JUNGLE_PLANKS);
        if (Math.abs(b) >= 2 && Math.abs(b) <= Math.min(4, depth - 1)) {
          p(a, y + 1, v, JUNGLE_PLANKS);
          p(a, y + 2, v, Math.abs(b) == 3 ? POTTED_ORANGE_TULIP : FLOWERING_AZALEA_LEAVES);
          p(a, y + 5, v, b % 2 == 0 ? WHITE_WOOL : color);
          p(a + side, y + 5, v, WAXED_CUT_COPPER_SLAB);
          if (Math.abs(b) == 2) p(a + side, y + 4, v, LANTERN);
        }
      }
      int rear = z - face * (depth + 1);
      for (int i = 1; i <= width; i++) {
        int u = x + side * i;
        p(u, y + 6, rear, STRIPPED_JUNGLE_LOG);
        if (i == width || i == 1) post(u, y + 1, y + 5, rear, STRIPPED_BIRCH_LOG);
        if (i >= 2 && i <= 4) {
          p(u, y + 1, rear, CUT_SANDSTONE);
          p(u, y + 5, rear, JUNGLE_SLAB);
          p(u, y + 2, rear, i == 3 ? POTTED_AZURE_BLUET : AZALEA_LEAVES);
        }
      }
    }
  }

  void awning(int x, int z, int y, int width, int front, Material color) {
    for (int a = -width; a <= width; a++)
      for (int j = 1; j <= 3; j++)
        p(x + a, y - (j == 3 ? 1 : 0), z + front * j, Math.abs(a) % 2 == 0 ? color : WHITE_WOOL);
    for (int s : SIDES) {
      p(x + s * width, y - 2, z + 3 * front, LANTERN);
      p(x + s * width, y, z + 3 * front, JUNGLE_SLAB);
    }
  }

  void roof(int x, int z, int eave, int width, int depth, int front, Material accent) {
    for (int a = -width - 2; a <= width + 2; a++) {
      int edge = Math.abs(a), h = eave + width + 1 - edge;
      for (int b = -depth - 2; b <= depth + 2; b++) {
        boolean trim = Math.abs(b) == depth + 2;
        int u = x + a, v = z + front * b;
        if (Math.abs(b) == depth && edge <= width) {
          for (int y = eave + 1; y < h; y++)
            p(
                u,
                y,
                v,
                edge == 0 || edge == width + eave - y
                    ? BEAM
                    : edge <= 2 && y <= eave + 3 ? LIGHT_BLUE_STAINED_GLASS : WALL);
        }
        if (edge == 0) {
          p(u, h, v, JUNGLE_PLANKS);
          p(u, h + 1, v, trim ? WAXED_CUT_COPPER : WAXED_CUT_COPPER_SLAB);
        } else {
          Material m = trim ? JUNGLE_STAIRS : edge == width + 2 ? ACACIA_STAIRS : TILE;
          stair(u, h, v, m, a < 0 ? BlockFace.EAST : BlockFace.WEST);
        }
        if (trim || edge == width + 2) p(u, h - 1, v, JUNGLE_PLANKS);
        if (edge == width + 1 && b % 4 == 0) p(u, h - 2, v, LANTERN);
      }
    }
    int out = z + front * (depth + 2);
    for (int a = -width + 1; a < width; a++) p(x + a, eave, out, JUNGLE_PLANKS);
    for (int s : SIDES) {
      post(x + 3 * s, eave + 1, eave + Math.max(1, width - 3), out, BEAM);
      for (int i = 0; i < 4; i++)
        post(
            x + (width - i) * s,
            eave - (i == 0 ? 4 : i),
            eave + i / 2,
            out + front,
            i % 2 == 1 ? AZALEA_LEAVES : FLOWERING_AZALEA_LEAVES);
    }
    p(x, eave + 2, out, OCHRE_FROGLIGHT);
    p(x, eave + 3, out, accent);
  }

  void resort() {
    // Recessed portico keeps the central walkway open from the plaza to the north shore.
    villa(0, -34, 0, 10, 9, 5, 1, CYAN_WOOL, true);
    for (int s : SIDES) {
      villa(s * 18, -39, 0, 6, 8, 4, 1, LIGHT_BLUE_WOOL, true);
      villa(s * 18, -51, 0, 5, 4, 2, -1, ORANGE_WOOL, false);
      for (int z = -42; z <= -26; z += 4)
        for (int x : new int[] {7, 13, 23}) {
          post(s * x, 1, 6, z, QUARTZ_PILLAR);
          p(s * x, 1, z, CHISELED_SANDSTONE);
          p(s * x, 5, z, OCHRE_FROGLIGHT);
        }
      // Deep loggias flank the lighthouse and give players a climbable sea view.
      for (int h = 0; h <= 24; h += 6) {
        for (int x = 11; x <= 25; x++)
          for (int z = -30; z <= -27; z++) {
            p(s * x, h, z, JUNGLE_PLANKS);
            if (h > 0 && z == -27) p(s * x, h + 1, z, BIRCH_FENCE);
          }
        if (h > 0)
          for (int z = -46; z <= -27; z++) {
            p(s * 25, h, z, JUNGLE_PLANKS);
            p(s * 26, h, z, JUNGLE_PLANKS);
            p(s * 26, h + 1, z, BIRCH_FENCE);
          }
      }
      for (int level = 0; level < 4; level++) {
        int y = 6 * level, dir = level % 2 == 0 ? 1 : -1;
        for (int i = 0; i < 6; i++) {
          int x = s * (25 + level % 2), z = dir == 1 ? -40 + i : -35 - i;
          post(x, y + i + 2, y + i + 4, z, AIR);
          stair(x, y + i + 1, z, JUNGLE_STAIRS, dir == 1 ? BlockFace.SOUTH : BlockFace.NORTH);
        }
        for (int x = 25; x <= 26; x++)
          for (int z : new int[] {-42, -41, -34, -33}) p(s * x, y + 6, z, JUNGLE_PLANKS);
      }
      for (int z = -42; z <= -33; z++)
        for (int y = 1; y <= 25; y++) {
          if ((y - 1) % 6 == 0) p(s * 27, y, z, BIRCH_FENCE);
          if (z == -42 || z == -33) p(s * 27, y, z, BEAM);
        }
      for (int z : new int[] {-47, -32, -27}) {
        post(s * 25, 1, 25, z, BEAM);
        for (int y = 5; y <= 25; y += 6) p(s * 25, y, z, SEA_LANTERN);
      }
      for (int z : new int[] {-12, -19, -24}) {
        int x = s * 9;
        post(x, 1, 9, z, QUARTZ_PILLAR);
        p(x, 1, z, CHISELED_SANDSTONE);
        p(x, 7, z, BEAM);
        p(x, 8, z, OCHRE_FROGLIGHT);
      }
      for (int z = -24; z <= -10; z++) {
        post(s * 9, 9, 10, z, BEAM);
        if (z % 3 == 0) post(s * 10, 8, 10, z, FLOWERING_AZALEA_LEAVES);
      }
    }
    // A fan of glass around a gold sun above the treasure hall.
    roof(0, -17, 10, 9, 7, 1, LIGHT_BLUE_WOOL);
    for (int i = -5; i <= 5; i++)
      for (int j = -5; j <= 5; j++) {
        int r = i * i + j * j;
        if (r <= 24)
          p(
              i,
              15 + j,
              -8,
              r <= 4
                  ? GOLD_BLOCK
                  : r < 9
                      ? OCHRE_FROGLIGHT
                      : r >= 17
                          ? WAXED_OXIDIZED_CUT_COPPER
                          : Math.abs(i) == Math.abs(j) || i * j == 0
                              ? YELLOW_WOOL
                              : CYAN_STAINED_GLASS);
      }
    for (int i = -9; i <= 9; i++) {
      int h = 9 - i * i / 17;
      if (Math.abs(i) > 4) post(i, h, 9, -10, SMOOTH_SANDSTONE);
      p(i, 10, -10, JUNGLE_PLANKS);
      if (Math.abs(i) > 4) post(i, 7, 8, -9, Math.abs(i) % 2 == 0 ? WHITE_WOOL : CYAN_WOOL);
    }
    for (int z = -23; z <= -11; z++)
      for (int i = -7; i <= 7; i++)
        p(
            i,
            0,
            z,
            Math.abs(i) == 3 || z == -16
                ? WAXED_OXIDIZED_CUT_COPPER
                : Math.abs(i) == 4 ? SEA_LANTERN : SMOOTH_QUARTZ);
    lighthouse();
  }

  void lighthouse() {
    int z = -51;
    for (int y = 1; y <= 60; y++) {
      double radius =
          y <= 42 ? 7.2 - y * .078 : y <= 44 ? 6 : y <= 50 ? 4.3 : Math.max(.5, 6 - (y - 51) * .65);
      for (int a = -8; a <= 8; a++)
        for (int b = -8; b <= 8; b++) {
          double r = Math.hypot(a, b);
          if (r > radius + .35 || (r < radius - 1.25 && y != 43 && y != 51)) continue;
          if (y <= 7 && Math.abs(a) < 3) continue;
          boolean band = y % 12 < 3;
          Material m =
              y >= 51
                  ? WAXED_CUT_COPPER
                  : y > 44
                      ? (a * b == 0 ? BEAM : YELLOW_STAINED_GLASS)
                      : y >= 42
                          ? JUNGLE_PLANKS
                          : band
                              ? WAXED_OXIDIZED_CUT_COPPER
                              : y % 12 == 3 ? CUT_SANDSTONE : WHITE_CONCRETE;
          if (y < 42 && a * b == 0 && y % 12 >= 6 && y % 12 <= 9) m = LIGHT_BLUE_STAINED_GLASS;
          p(a, y, z + b, m);
          if (y == 44 && r > 5) p(a, 45, z + b, BIRCH_FENCE);
        }
    }
    for (int x = -2; x <= 2; x++)
      for (int dz = -2; dz <= 2; dz++)
        if (x * x + dz * dz <= 4) post(x, 45, 50, z + dz, SHROOMLIGHT);
    post(0, 60, 67, z, BEAM);
    for (int i = 1; i <= 8; i++)
      for (int k = 0; k < 4; k++)
        if (i < 7 || k == 0 || k == 3)
          p(i, 67 - k - i / 4, z + (i / 3) % 2, k == 1 ? WHITE_WOOL : LIGHT_BLUE_WOOL);
  }

  // Raised arrival deck with two broad stair flights. Cross traffic can pass below the deck.
  void terrace() {
    for (int x = -9; x <= 9; x++)
      for (int z = 24; z <= 34; z++) {
        int a = Math.abs(x);
        if (a + Math.abs(z - 29) > 12) continue;
        int r = x * x + (z - 29) * (z - 29);
        p(
            x,
            7,
            z,
            r <= 4
                ? GOLD_BLOCK
                : r <= 15
                    ? SMOOTH_QUARTZ
                    : r < 22
                        ? WAXED_OXIDIZED_CUT_COPPER
                        : a == 8 || z == 24 || z == 34 ? JUNGLE_PLANKS : BIRCH_PLANKS);
        if (a > 4 && (z == 24 || z == 34 || a == 9 || a + Math.abs(z - 29) == 12))
          p(x, 8, z, BIRCH_FENCE);
        if (a == 6 && (z == 24 || z == 29 || z == 34)) {
          post(x, -4, 8, z, BEAM);
          p(x, 9, z, LANTERN);
        }
      }
    for (int s : SIDES)
      for (int i = 1; i <= 7; i++) {
        int z = 29 + s * (5 + i), h = 8 - i;
        for (int x = -5; x <= 5; x++) {
          if (Math.abs(x) == 5) {
            post(x, 1, h, z, SMOOTH_SANDSTONE);
            p(x, h + 1, z, i % 3 == 1 ? SEA_LANTERN : JUNGLE_SLAB);
          } else {
            stair(x, h, z, SMOOTH_SANDSTONE_STAIRS, s == 1 ? BlockFace.NORTH : BlockFace.SOUTH);
            p(x, h - 1, z, (i == 1 || i == 7) ? JUNGLE_PLANKS : WALL);
          }
        }
      }
    for (int s : SIDES) {
      for (int z : new int[] {26, 32}) {
        post(s * 8, -3, 13, z, BEAM);
        p(s * 8, 12, z, OCHRE_FROGLIGHT);
      }
      for (int x = 6; x <= 10; x++)
        for (int z = 25; z <= 33; z++)
          p(s * x, 15 - Math.abs(x - 8) / 2, z, z % 2 == 0 ? CYAN_WOOL : WHITE_WOOL);
    }
    // A wide, open customs arch at the wilderness boundary.
    for (int s : SIDES) {
      for (int z = 67; z <= 69; z++)
        for (int x = 6; x <= 8; x++) {
          post(s * x, 1, 13, z, x == 7 ? BEAM : WALL);
          p(s * x, 1, z, CHISELED_SANDSTONE);
          p(s * x, 11, z, SEA_LANTERN);
        }
      for (int x = 0; x <= 8; x++) {
        int y = 15 - x * x / 9;
        post(s * x, y, 16, 68, SMOOTH_QUARTZ);
        p(s * x, 16, 68, JUNGLE_PLANKS);
        for (int z = 65; z <= 71; z++)
          p(s * x, 17 + (3 - Math.abs(z - 68)) / 2, z, WAXED_CUT_COPPER);
        p(s * x, y - 1, 68, x % 2 == 0 ? CYAN_WOOL : WHITE_WOOL);
      }
    }
  }

  void pavilion() {
    for (int x = 15; x <= 25; x++)
      for (int z = 13; z <= 21; z++) {
        int a = Math.abs(x - 20), b = Math.abs(z - 17);
        deck(x, z);
        if (a == 5 && b == 4) {
          post(x, 1, 6, z, BEAM);
          p(x, 4, z, OCHRE_FROGLIGHT);
        } else if ((a == 5 || b == 4) && a >= 2 && b >= 2) post(x, 1, 3, z, BIRCH_FENCE);
        if (a == 5 || b == 4) p(x, 6, z, JUNGLE_PLANKS);
      }
    for (int x = -6; x <= 6; x++)
      for (int z = -5; z <= 5; z++) {
        int r = Math.max(Math.abs(x) - 1, Math.abs(z));
        p(
            20 + x,
            10 - r / 2,
            17 + z,
            r == 5 ? JUNGLE_PLANKS : x % 2 == 0 ? LIGHT_BLUE_WOOL : WHITE_WOOL);
      }
    post(20, 11, 14, 17, BEAM);
    p(21, 14, 17, ORANGE_WOOL);
    p(22, 14, 17, ORANGE_WOOL);
  }

  void market() {
    // The forge, pantry and apothecary share a timber arcade, with individual shopfronts.
    for (int x = -27; x <= -10; x++)
      for (int z = -22; z <= -14; z++) {
        p(x, 0, z, z == -14 ? JUNGLE_PLANKS : SPRUCE_PLANKS);
        if (z == -22 || x == -27) {
          post(x, 1, 7, z, x % 3 == 0 ? JUNGLE_LOG : SMOOTH_SANDSTONE);
          if (x % 3 != 0) post(x, 3, 4, z, ORANGE_STAINED_GLASS);
        }
        if (z == -14 || z == -22) p(x, 7, z, JUNGLE_LOG);
      }
    for (int x : new int[] {-27, -20, -15, -10}) {
      post(x, 1, 7, -14, STRIPPED_JUNGLE_LOG);
      p(x, 1, -14, CHISELED_SANDSTONE);
      p(x, 5, -14, OCHRE_FROGLIGHT);
      p(x, 6, -14, WAXED_CUT_COPPER);
    }
    for (int x = -28; x <= -10; x++)
      for (int dz = -6; dz <= 6; dz++) {
        int y = 13 - Math.abs(dz);
        if (dz == 0) p(x, y, -18, JUNGLE_LOG);
        else
          stair(
              x,
              y,
              -18 + dz,
              (x + 28) % 6 == 0 ? JUNGLE_STAIRS : WAXED_CUT_COPPER_STAIRS,
              dz < 0 ? BlockFace.SOUTH : BlockFace.NORTH);
      }
    for (int x = -26; x <= -11; x++) {
      Material color = x < -20 ? ORANGE_WOOL : x < -15 ? LIGHT_BLUE_WOOL : CYAN_WOOL;
      for (int i = 0; i < 3; i++) p(x, 6 - i / 2, -14 + i, x % 2 == 0 ? WHITE_WOOL : color);
    }
    for (int x = -25; x <= -21; x++) {
      post(x, 1, 5, -21, DEEPSLATE_BRICKS);
      if (Math.abs(x + 23) <= 1) {
        p(x, 2, -20, BLAST_FURNACE);
        p(x, 3, -20, SHROOMLIGHT);
      }
      p(x, 1, -20, WAXED_OXIDIZED_CUT_COPPER);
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
    if (!renovation)
      for (int x = -14; x <= -11; x++) {
        post(x, 1, 4, -21, BOOKSHELF);
        p(x, 1, -19, STRIPPED_JUNGLE_LOG);
        p(x, 2, -19, x == -12 ? BREWING_STAND : AMETHYST_BLOCK);
      }
    p(-11, 1, -16, CAULDRON);
    for (int x : new int[] {-26, -21, -16, -11})
      for (int i = 0; i < 3; i++)
        post(x + i % 2, 7 - i, 8, -12 - i, i == 0 ? FLOWERING_AZALEA_LEAVES : AZALEA_LEAVES);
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
              r < 5 ? WAXED_OXIDIZED_CUT_COPPER : r < 6 ? PRISMARINE_BRICKS : END_STONE_BRICKS);
        if (r > 6.5 && r <= 7.5) post(20 + a, 9, 10, -17 + b, CHISELED_SANDSTONE);
        if (r <= 7.5 && r >= 6.5 && Math.abs(a * b) >= 9 && Math.abs(a) == Math.abs(b)) {
          post(20 + a, 1, 13, -17 + b, QUARTZ_PILLAR);
          for (int y : new int[] {2, 7, 10, 12})
            p(20 + a, y, -17 + b, y == 7 ? PEARLESCENT_FROGLIGHT : CRYING_OBSIDIAN);
          p(20 + a, 14, -17 + b, END_ROD);
        }
        int band = (int) Math.floor(r);
        if (band >= 2 && band <= 7)
          p(20 + a, 17 - band, -17 + b, band % 2 == 0 ? QUARTZ_PILLAR : WAXED_OXIDIZED_CUT_COPPER);
      }
    crystal(20, 10, -17, 5);
    for (int x : new int[] {14, 26})
      for (int z : new int[] {-17, -14, -20}) {
        post(x, 1, 2, z, END_STONE_BRICKS);
        p(x, 3, z, AMETHYST_BLOCK);
        p(x, 4, z, END_ROD);
      }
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

  void sinkhole(int cx) {
    // Widen the original stair trench into an asymmetric daylight shaft with exposed rock strata.
    for (int x = -32; x <= -9; x++)
      for (int z = 12; z <= 32; z++) {
        double dx = x - cx + 1.3 + 1.7 * Math.sin(z * .39), dz = z - 21;
        double r =
            Math.hypot(dx * 1.1, dz * .89)
                + .58 * Math.sin(x * 1.4 + z * .87)
                + .42 * Math.cos(z * 1.22);
        if (r > 10 || Math.abs(x - cx) <= 3 && z < 29) continue;
        int lip =
            (int)
                Math.max(
                    0, Math.floor(3.2 - Math.abs(r - 8.3) * 2 + .75 * Math.sin(x * .65 - z * .24)));
        int low = (int) Math.max(-10, Math.floor(2.35 * (r - 8)));
        if (r < 5.4 && z >= 21) low = -11;
        for (int y = -10; y <= lip; y++) {
          if (y > low && r < 7.9) {
            p(x, y, z, AIR);
            continue;
          }
          double band = Math.sin(x * .72 + z * .42 + y * .9);

          Material rock =
              y >= 0
                  ? SMOOTH_SANDSTONE
                  : y >= -3
                      ? (band > 0 ? SANDSTONE : CUT_SANDSTONE)
                      : y >= -6
                          ? (band > .45 ? ANDESITE : STONE)
                          : (band > .2 ? TUFF : COBBLED_DEEPSLATE);
          if (y < -6 && r > 7.5 && z >= 20) continue;
          if (y < -6 && r >= 6 && z >= 24) continue;
          p(x, y, z, rock);
        }
        if (r >= 7.9) {
          p(x, lip, z, SAND);
          if (Math.floorMod(x * 3 + z, 9) == 0) p(x, lip + 1, z, FLOWERING_AZALEA_LEAVES);
        } else if (low > -8 && low < -1 && Math.floorMod(x * 7 + z, 9) == 0)
          p(x, low + 1, z, low < -4 ? AMETHYST_BLOCK : AZALEA_LEAVES);
      }
    for (int[] at : new int[][] {{-29, 23}, {-13, 24}, {-26, 15}}) {
      int x = at[0], z = at[1];
      post(x, -7, 3, z, STRIPPED_SPRUCE_LOG);
      int dir = x < cx ? 1 : -1;
      for (int a = 0; a <= 2; a++) p(x + dir * a, 3, z, JUNGLE_LOG);
      post(x + 2 * dir, 1, 2, z, IRON_BARS);
      p(x + 2 * dir, 0, z, LANTERN);
    }
  }

  void cave() {
    int cx = -20;
    realm.d.set("crown.ore", null);
    for (int x = -58; x <= 1; x++)
      for (int z = 15; z <= 65; z++) {
        double dist =
            Math.hypot((x + 28) * .88, (z - 40) * 1.03)
                + 1.2 * Math.sin(x * .45) * Math.cos(z * .44);
        if (dist > 24) continue;
        double formation =
            Math.sin(x * .43 + z * .35) + Math.sin(z * .73 - x * .15) + .4 * Math.cos(x * 1.32);
        if (dist > 19 && formation > 0) {
          for (int h = -16; h <= -8; h++) {
            double edge = 23.2 - formation * 1.6 - .9 * Math.sin(x * .35 + h * .91 + z * .43);
            if (dist > edge) p(x, h, z, h > -10 ? TUFF : formation > 1.3 ? DEEPSLATE : ANDESITE);
          }
          if (dist > 23.2 - formation * 1.6) continue;
        }
        int floor =
            -13 - (int) Math.min(3, Math.max(0, (Math.abs(x + 20) + Math.max(0, z - 35) - 10) / 5));
        int roof = depth(x, z) > 0 ? -9 : -6 - (int) (dist / 10);
        boolean aisle = Math.abs(x + 20) <= 4 && z < 32;
        p(x, floor, z, dist > 13 ? TUFF : COBBLED_DEEPSLATE);
        post(x, floor + 1, roof, z, AIR);
        p(x, roof + 1, z, rng.nextInt(5) == 0 ? AMETHYST_BLOCK : DEEPSLATE);
        if (!aisle && rng.nextInt(3) == 0) realm.vein(x, floor, z);
        if (!aisle && dist > 21 && rng.nextInt(3) == 0) realm.vein(x, floor + 1, z);
        if (Math.floorMod(23 * x + 11 * z + z * z, 29) == 0) p(x, roof, z, PEARLESCENT_FROGLIGHT);
        else if (!aisle && dist > 12 && formation < -1.5)
          post(x, roof - 1, roof, z, AMETHYST_BLOCK);
      }
    for (int x : new int[] {-48, -37, -9})
      for (int z : new int[] {30, 42, 52}) {
        if (Math.hypot(x + 28, z - 40) > 22) continue;
        post(x, -16, -9, z, AMETHYST_BLOCK);
        p(x, -10, z, PEARLESCENT_FROGLIGHT);
        for (int side : new int[] {-1, 1}) {
          realm.vein(x + side, -13, z);
          realm.vein(x, -13, z + side);
          post(x + side, -16, -14, z, TUFF);
          post(x, -16, -14, z + side, TUFF);
        }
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
    box(w, cx - 5, 6, 11, cx + 5, 6, 11, JUNGLE_LOG);
    label(w, cx, 3.8, 11, "&6&lCRYSTAL MINE\n&fOres go straight to your inventory");
    sinkhole(cx);
    for (int i = 0; i <= 17; i++) {
      int z = 12 + i, h = -Math.min(13, i + 1);
      for (int x = -3; x <= 3; x++) {
        int width = Math.abs(x);
        post(cx + x, h + 1, i < 8 ? 1 : h + 5, z, AIR);
        if (i < 13) stair(cx + x, h, z, SPRUCE_STAIRS, BlockFace.NORTH);
        else p(cx + x, h, z, SPRUCE_PLANKS);
        if (width == 3 && i % 4 == 0) {
          post(cx + x, h + 1, h + 5, z, STRIPPED_JUNGLE_LOG);
          p(cx + x, h + 3, z, LANTERN);
        }
      }
      if (i % 4 == 0) box(w, cx - 3, h + 5, z, cx + 3, h + 5, z, JUNGLE_LOG);
    }
    for (int x = -4; x <= 4; x++) realm.vein(cx + x, -13, 34);
    label(w, cx, -9, 32, "&d&lRENEWING VEINS\n&7Use your pickaxe");
  }
}
