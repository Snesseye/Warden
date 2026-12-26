package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;
import static org.bukkit.Material.*;

import io.github.snesseye.warden.Factions.Box;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.bukkit.inventory.ItemStack;

/** Frontier is a pair of dedicated worlds. A marker prevents adoption of unrelated maps. */
final class Realm extends Base {
  static final int Y = 76, R = 39, E = 192, A = -192, ROAD = 224;
  World main, end;

  Realm(Warden w) {
    super(w);
  }

  static class Frontier extends ChunkGenerator {
    @Override
    public boolean shouldGenerateNoise() {
      return true;
    }

    @Override
    public boolean shouldGenerateSurface() {
      return true;
    }

    @Override
    public boolean shouldGenerateCaves() {
      return true;
    }

    @Override
    public boolean shouldGenerateDecorations(WorldInfo i, Random r, int x, int z) {
      return Math.max(Math.abs(x), Math.abs(z)) > 3 && (x < -1 || x > 0 || z < 0 || z > 14);
    }

    @Override
    public boolean shouldGenerateMobs() {
      return true;
    }

    @Override
    public boolean shouldGenerateStructures() {
      return true;
    }

    @Override
    public Location getFixedSpawnLocation(World world, Random r) {
      return new Location(world, .5, Y + 1, .5);
    }

    @Override
    public void generateSurface(WorldInfo w, Random random, int cx, int cz, ChunkData data) {
      for (int i = 0; i < 16; i++)
        for (int j = 0; j < 16; j++) {
          int x = cx * 16 + i, z = cz * 16 + j;
          int distance =
              Math.min(
                  Math.max(Math.abs(x), Math.abs(z)) - R,
                  Math.max(Math.abs(x) - 5, Math.max(-z, z - ROAD)));
          if (distance > 24) continue;
          int height = data.getMaxHeight() - 1;
          while (height > data.getMinHeight() && data.getType(i, height, j).isAir()) height--;
          int h = (int) Math.round(Y + (height - Y) * Math.max(0, distance) / 25.0);
          if (height > h) data.setRegion(i, h + 1, j, i + 1, height + 1, j + 1, AIR);
          data.setRegion(
              i,
              Math.max(data.getMinHeight(), Math.min(height, h - 5)),
              j,
              i + 1,
              h - 2,
              j + 1,
              STONE);
          data.setBlock(i, h - 2, j, DIRT);
          data.setBlock(i, h - 1, j, DIRT);
          data.setBlock(i, h, j, GRASS_BLOCK);
        }
    }
  }

  static class VoidEnd extends ChunkGenerator {
    @Override
    public Location getFixedSpawnLocation(World world, Random r) {
      return new Location(world, E + .5, Y + 1, .5);
    }
  }

  World world(String name, boolean gardens) throws IOException {
    var root = Bukkit.getWorldContainer().toPath();
    Path marker = w.getDataFolder().toPath().resolve(name + ".owned");
    if (!Files.exists(marker)) {
      Path folder = Bukkit.getWorlds().getFirst().getWorldFolder().toPath();
      if (Files.exists(folder.resolve("dimensions/minecraft/" + name))
          || Files.exists(folder.resolveSibling(name))
          || Files.exists(root.resolve(name))
          || Bukkit.getWorld(name) != null
          || Files.exists(root.resolve("dimensions/minecraft/" + name)))
        throw new IOException("Reserved world already exists: " + name);
      Files.createFile(marker);
    }
    World world =
        new WorldCreator(name)
            .environment(gardens ? World.Environment.THE_END : World.Environment.NORMAL)
            .seed(743290L)
            .generator(gardens ? new VoidEnd() : new Frontier())
            .createWorld();
    Objects.requireNonNull(world, "Could not load " + name);
    String existing = Files.readString(marker).trim();
    if (!existing.isEmpty() && !existing.equals(world.getUID().toString()))
      throw new IOException(
          "Wrong world for " + name + " • restore matching world and plugin backups");
    if (existing.isEmpty()) Files.writeString(marker, world.getUID().toString());
    return world;
  }

  void worlds() throws IOException {
    if (!on("FRONTIER.ENABLED") && !new File(w.getDataFolder(), "warden_frontier.owned").exists())
      return;
    main = world("warden_frontier", false);
    end = world("warden_gardens", true);
  }

  void area(String n, String title, World world, int x, int z, int X, int Z, boolean safe) {
    String k = f("warden_" + n);
    d.set(k + "system", true);
    d.set(k + "name", title);
    d.set(k + "color", safe ? "&a" : "&c");
    d.set(k + "safe", safe);
    d.set(k + "deathban", !safe && !n.equals("arena"));
    d.set(
        k + "claims",
        List.of(
            new Box(world.getName(), x, world.getMinHeight(), z, X, world.getMaxHeight() - 1, Z)
                .encode()));
  }

  void start() {
    if (main == null) return;
    if (d.getBoolean("frontier.built")
        && (!main.getUID().toString().equals(d.getString("frontier.main", main.getUID().toString()))
            || !end.getUID()
                .toString()
                .equals(d.getString("frontier.end", end.getUID().toString()))))
      throw new IllegalStateException(
          "Frontier worlds changed. Restore the matching world and plugin backups.");
    if (!d.getBoolean("frontier.built")) {
      if (Files.exists(w.getDataFolder().toPath().resolve("frontier.built")))
        throw new IllegalStateException(
            "Missing Frontier state. Restore the matching world and plugin backups.");
      w.getLogger().info("Building the Frontier citadel, road, gardens and arena");
      build();
      garden();
      w.duels.build();
      area("spawn", "Spawn", main, -R, -R, R, R, true);
      area("road", "South Road", main, -4, R + 1, 4, ROAD, false);
      area("garden", "End Gardens", end, E - 35, -35, E + 35, 35, true);
      area("arena", "Duel Arena", end, A - 36, -36, A + 36, 36, false);
      w.teams.index();
      for (int z : new int[] {59, 88, 122, 155, 183, 213}) {
        Block pos = block(main, z % 2 == 0 ? 2 : -2, 1, z);
        d.set("airdrop.points." + w.rules.blockId(pos), pos.getLocation());
      }
      d.set("exits.END", spawn());
      d.set("exits.NETHER", spawn());
      d.set("exits.OVERWORLD", spawn());
      main.setSpawnLocation(spawn());
      end.setSpawnLocation(gardenSpawn());
      d.set("spawns.OVERWORLD", spawn());
      d.set("frontier.built", true);
      w.save();
    }
    for (int i = -4; i <= 4; i++)
      for (int j = 13; j <= 21; j++)
        if (block(main, i - 20, 0, j).getType() == BEDROCK) put(main, i - 20, 0, j, ore());
    d.set("frontier.main", main.getUID().toString());
    d.set("frontier.end", end.getUID().toString());
    w.duels.gate(0);
    Bukkit.getScheduler().runTaskTimer(w, this::pulse, 4, 4);
  }

  Location spawn() {
    return new Location(main, .5, Y + 1, -3.5, 0, 0);
  }

  Location gardenSpawn() {
    return new Location(end, E + .5, Y + 1, -3.5, 0, 0);
  }

  boolean inside(Location l) {
    return main != null
        && l.getWorld() == main
        && Math.max(Math.abs(l.getBlockX()), Math.abs(l.getBlockZ())) <= R;
  }

  static Block block(World w, int x, int h, int z) {
    return w.getBlockAt(x, Y + h, z);
  }

  static void put(World w, int x, int h, int z, Material type) {
    block(w, x, h, z).setType(type, false);
  }

  static void box(World w, int x, int y, int z, int X, int H, int Z, Material type) {
    for (int a = x; a <= X; a++)
      for (int b = y; b <= H; b++) for (int c = z; c <= Z; c++) put(w, a, b, c, type);
  }

  static void label(World w, double x, double h, double z, String text) {
    w.spawn(
        new Location(w, x + .5, Y + h, z + .5),
        TextDisplay.class,
        t -> {
          t.setText(color(text));
          t.setBillboard(Display.Billboard.CENTER);
          t.setSeeThrough(false);
          t.setPersistent(true);
          t.setInvulnerable(true);
          t.setShadowed(true);
        });
  }

  static void lamp(World w, int x, int z) {
    put(w, x, 1, z, CHISELED_STONE_BRICKS);
    box(w, x, 2, z, x, 3, z, DARK_OAK_FENCE);
    put(w, x, 4, z, OCHRE_FROGLIGHT);
    put(w, x, 5, z, DEEPSLATE_TILE_SLAB);
  }

  void tower(int x, int z) {
    for (int i = -3; i <= 3; i++)
      for (int j = -3; j <= 3; j++) {
        int r = Math.max(Math.abs(i), Math.abs(j));
        if (i * i + j * j > 13) continue;
        for (int h = 1; h <= 12; h++) {
          Material type =
              h < 3 || h == 9 || h == 12
                  ? POLISHED_ANDESITE
                  : Math.abs(i) == Math.abs(j) ? STRIPPED_DARK_OAK_LOG : STONE_BRICKS;
          if ((i == 0 || j == 0) && r == 3 && (h == 5 || h == 6 || h == 10)) type = HONEYCOMB_BLOCK;
          put(main, x + i, h, z + j, type);
        }
      }
    for (int h = 0; h <= 8; h++) {
      int r = 4 - h / 2;
      for (int i = -r; i <= r; i++)
        for (int j = -r; j <= r; j++)
          if (i * i + j * j <= r * r + r)
            put(main, x + i, h + 13, z + j, h % 2 == 0 ? DEEPSLATE_TILES : OXIDIZED_CUT_COPPER);
    }
    box(main, x, 22, z, x, 24, z, DARK_OAK_FENCE);
    box(main, x + 1, 23, z, x + 3, 24, z, RED_WOOL);
    put(main, x + 2, 23, z, GOLD_BLOCK);
  }

  void booth(int x, int z, Material trim) {
    for (int a : new int[] {-5, 5})
      for (int b : new int[] {-4, 4}) {
        box(main, x + a, 1, z + b, x + a, 5, z + b, STRIPPED_SPRUCE_LOG);
        put(main, x + a, 1, z + b, STONE_BRICKS);
        put(main, x + a, 4, z + b, OCHRE_FROGLIGHT);
      }
    for (int h = 0; h < 5; h++)
      for (int i = -6 + h; i <= 6 - h; i++)
        for (int j = -5 + h; j <= 5 - h; j++)
          if (Math.abs(i) == 6 - h || Math.abs(j) == 5 - h || h == 4)
            put(
                main,
                x + i,
                5 + h,
                z + j,
                h == 0 ? DARK_OAK_PLANKS : (i & 1) == 0 ? trim : SMOOTH_SANDSTONE);
    box(main, x - 5, 0, z - 4, x + 5, 0, z + 4, SPRUCE_PLANKS);
  }

  void pine(int x, int z, int height) {
    for (int h = 3; h <= height; h++) {
      int r = h == height ? 0 : Math.min(3, 1 + (height - h) / 3) - (h % 2);
      for (int i = -r; i <= r; i++)
        for (int j = -r; j <= r; j++)
          if (i * i + j * j <= r * r + 1) {
            var leaves = (org.bukkit.block.data.type.Leaves) SPRUCE_LEAVES.createBlockData();
            leaves.setPersistent(true);
            block(main, x + i, h, z + j).setBlockData(leaves, false);
          }
    }
    box(main, x, 1, z, x, height - 1, z, SPRUCE_LOG);
  }

  void build() {
    Random r = new Random(71);
    for (int x = -R; x <= R; x++)
      for (int z = -R; z <= R; z++) {
        int a = Math.abs(x), b = Math.abs(z), dist = x * x + z * z;
        int top = main.getHighestBlockYAt(x, z);
        for (int y = Y + 1; y <= top; y++) main.getBlockAt(x, y, z).setType(AIR, false);
        Material tile = GRASS_BLOCK;
        if (a <= 4
            || b <= 4
            || dist <= 155
            || a >= 34
            || b >= 34
            || a >= 12 && a <= 28 && b >= 10 && b <= 24)
          tile = r.nextInt(5) == 0 ? ANDESITE : STONE_BRICKS;
        if (dist >= 99 && dist < 124 || a == 4 && b >= 10 || b == 4 && a >= 10)
          tile = POLISHED_BLACKSTONE_BRICKS;
        if (dist <= 72) tile = a == b || a == 0 || b == 0 ? CUT_COPPER : SMOOTH_SANDSTONE;
        if (dist <= 6) tile = CHISELED_POLISHED_BLACKSTONE;
        if (dist == 0 || a + b == 10) tile = SEA_LANTERN;
        put(main, x, 0, z, tile);
        if (tile == GRASS_BLOCK && r.nextInt(8) == 0)
          put(main, x, 1, z, r.nextBoolean() ? POPPY : AZURE_BLUET);
        if ((a == 37 && b > 4 || b == 37 && a > 4)) {
          int column = a == 37 ? b : a;
          box(main, x, 1, z, x, 5, z, STONE_BRICKS);
          put(main, x, 4, z, POLISHED_ANDESITE);
          if (column % 2 == 0) put(main, x, 6, z, STONE_BRICKS);
          if (column % 6 == 0) put(main, x, 7, z, LANTERN);
        }
      }
    for (int s : new int[] {-1, 1}) {
      for (int t : new int[] {-1, 1}) {
        tower(34 * s, 34 * t);
        lamp(main, s * 8, t * 8);
        lamp(main, s * 12, t * 12);
        lamp(main, s * 5, t * 26);
        pine(s * 29, t * 11, 12);
        pine(s * 15, t * 29, 10);
        pine(s * 26, t * 28, 14);
        for (int i = 6; i <= 28; i++)
          if (i % 6 == 0) {
            lamp(main, s * 33, t * i);
            lamp(main, s * i, t * 33);
          }
      }
      for (int i = -5; i <= 5; i++) {
        int h = Math.abs(i) == 5 ? 1 : Math.abs(i) == 4 ? 5 : 6;
        box(main, i, h, s * 37, i, 7, s * 37, STONE_BRICKS);
        box(main, s * 37, h, i, s * 37, 7, i, STONE_BRICKS);
        put(main, i, 8, s * 37, DEEPSLATE_TILES);
        put(main, s * 37, 8, i, DEEPSLATE_TILES);
      }
    }
    for (int z = R + 1; z <= ROAD; z++) {
      for (int x = -4; x <= 4; x++) {
        int h = main.getHighestBlockYAt(x, z);
        for (int y = Y + 1; y <= h; y++) main.getBlockAt(x, y, z).setType(AIR, false);
        put(
            main,
            x,
            0,
            z,
            Math.abs(x) == 4
                ? POLISHED_ANDESITE
                : Math.abs(x) == 3 ? STONE_BRICKS : r.nextInt(5) == 0 ? GRAVEL : COBBLESTONE);
      }
      if (z % 16 == 0) for (int x : new int[] {-4, 4}) lamp(main, x, z);
    }
    label(main, 0, 4, 34, "&6&lSOUTH ROAD\n&cPvP ahead &7• &fClaim either side");
    label(
        main, 0, 3.8, 7, "&6&lTHE FRONTIER\n&f←  Quarry     Duels  →\n&7Behind you • Market & End");
    booth(-20, -17, RED_WOOL);
    booth(20, -17, CYAN_WOOL);
    for (int i = -4; i <= 4; i++) for (int j = 13; j <= 21; j++) put(main, -20 + i, 0, j, ore());
    for (int i : new int[] {-26, -14}) for (int z : new int[] {12, 22}) lamp(main, i, z);
    label(main, -20, 3.3, 12, "&6&lQUARRY\n&fRenewing ores");
    w.market.spawn("outfitter", new Location(main, -22.5, Y + 1, -16.5), "server");
    w.market.spawn("provisions", new Location(main, -16.5, Y + 1, -16.5), "server");
    String[] stock = {
      "IRON_PICKAXE",
      "DIAMOND_PICKAXE",
      "DIAMOND_SWORD",
      "IRON_HELMET",
      "IRON_CHESTPLATE",
      "IRON_LEGGINGS",
      "IRON_BOOTS",
      "RAW_IRON",
      "DIAMOND",
      "RAW_GOLD",
      "COAL",
      "EMERALD",
      "REDSTONE",
      "LAPIS_LAZULI"
    };
    int[] prices = {40, 400, 320, 75, 120, 105, 60, 30, 120, 40, 8, 90, 6, 9};
    for (int i = 0; i < stock.length; i++)
      w.market.offer("outfitter", i, new ItemStack(mat(stock[i])), prices[i]);
    int i = 0;
    for (Material m :
        List.of(COOKED_BEEF, ENDER_PEARL, GOLDEN_APPLE, WHEAT, CARROT, POTATO, BEETROOT, OAK_LOG))
      w.market.offer(
          "provisions",
          i++,
          new ItemStack(m, 8),
          m == GOLDEN_APPLE ? 400 : m == ENDER_PEARL ? 160 : 32);
    put(main, -20, 1, -17, ENDER_CHEST);
    label(main, -20, 3.2, -12, "&6&lMARKET\n&fBuy & sell • Storage");
    for (int x : new int[] {-7, 7}) {
      String n = x < 0 ? "basic" : "rare";
      put(main, x, 1, -6, CHISELED_STONE_BRICKS);
      put(main, x, 2, -6, CHEST);
      d.set("crateBlocks." + w.rules.blockId(block(main, x, 2, -6)), n);
      label(main, x, 3.5, -6, w.rewards.title(n) + "\n&7Shift-click to preview");
    }
    portal(main, 20, -17, "End Gardens");
    booth(20, 17, RED_WOOL);
    for (int x = 15; x <= 25; x++)
      for (int z = 13; z <= 21; z++)
        if ((Math.abs(x - 20) == 5 || Math.abs(z - 17) == 4)
            && !(Math.abs(z - 17) < 2 || Math.abs(x - 20) < 2))
          box(main, x, 1, z, x, 3, z, IRON_BARS);
    put(main, 20, 1, 17, CHEST);
    label(main, 20, 3.2, 17, "&6&lDUEL CAGE\n&fRight-click • 1v1 with your gear");
  }

  void portal(World world, int x, int z, String title) {
    for (int i = -2; i <= 2; i++)
      for (int j = -2; j <= 2; j++) {
        int a = Math.abs(i), b = Math.abs(j);
        put(
            world,
            x + i,
            0,
            z + j,
            a == 2 && b == 2 ? SEA_LANTERN : Math.max(a, b) == 2 ? END_PORTAL_FRAME : END_PORTAL);
      }
    label(world, x, 2.7, z, "&d&l" + title + "\n&fStep into the portal");
  }

  void garden() {
    for (int i = -31; i <= 31; i++)
      for (int j = -31; j <= 31; j++) {
        int r = i * i + j * j;
        if (r > 940) continue;
        int x = E + i;
        box(end, x, -1 - (940 - r) / 85, j, x, -1, j, END_STONE);
        put(
            end,
            x,
            0,
            j,
            r > 820 || Math.abs(i) < 4 || Math.abs(j) < 4 ? PURPUR_BLOCK : END_STONE_BRICKS);
        if (r > 860) {
          put(end, x, 1, j, PURPUR_PILLAR);
          if ((i + j) % 5 == 0) put(end, x, 2, j, END_ROD);
        }
      }
    int index = 0;
    for (int i : new int[] {-13, 13})
      for (int j : new int[] {-13, 13}) {
        Material crop = List.of(WHEAT, CARROTS, POTATOES, BEETROOTS).get(index++);
        for (int x = -5; x <= 5; x++)
          for (int z = -5; z <= 5; z++) {
            int a = E + i + x, b = j + z;
            if (Math.max(Math.abs(x), Math.abs(z)) == 5) {
              put(end, a, 0, b, STRIPPED_BIRCH_LOG);
              if (x * x + z * z == 50) lamp(end, a, b);
              continue;
            }
            if (x == 0 && z == 0) {
              put(end, a, 0, b, WATER);
              put(end, a, 1, b, LILY_PAD);
              continue;
            }
            var soil = (org.bukkit.block.data.type.Farmland) FARMLAND.createBlockData();
            soil.setMoisture(soil.getMaximumMoisture());
            block(end, a, 0, b).setBlockData(soil, false);
            grow(block(end, a, 1, b), crop);
          }
        for (int h = 1; h <= 8; h++)
          put(end, E + i * 3 / 2, h, j * 3 / 2, h == 8 ? SEA_LANTERN : CHISELED_QUARTZ_BLOCK);
      }
    portal(end, E, 15, "Return to Spawn");
    label(end, E, 3, 3, "&d&lEND GARDENS\n&fHarvest the four fields");
  }

  void grow(Block b, Material m) {
    Ageable plant = (Ageable) m.createBlockData();
    plant.setAge(plant.getMaximumAge());
    b.setBlockData(plant, false);
  }

  Material ore() {
    var ores = Mines.palette(w.getConfig().getStringList("FRONTIER.ORE_WEIGHTS"));
    return Mines.pick(
        ores, ThreadLocalRandom.current().nextInt(ores.stream().mapToInt(Mines.Ore::weight).sum()));
  }

  boolean crop(Block b) {
    return b.getWorld() == end
        && b.getY() == Y + 1
        && Math.abs(Math.abs(b.getX() - E) - 13) <= 4
        && Math.abs(Math.abs(b.getZ()) - 13) <= 4;
  }

  boolean harvest(BlockBreakEvent e) {
    Block b = e.getBlock();
    Player p = e.getPlayer();
    boolean quarry =
        b.getWorld() == main
            && b.getY() == Y
            && Math.abs(b.getX() + 20) <= 4
            && Math.abs(b.getZ() - 17) <= 4;
    if (!quarry && !crop(b)) return false;
    Material type = b.getType();
    if (w.social.locked(p)
        || quarry && type == BEDROCK
        || !quarry && !(b.getBlockData() instanceof Ageable)) {
      e.setCancelled(true);
      return true;
    }
    Bukkit.getScheduler()
        .runTask(
            w,
            () -> {
              if (e.isCancelled() || !b.isEmpty()) return;
              if (quarry) b.setType(BEDROCK, false);
              else b.setType(type, false);
              Bukkit.getScheduler()
                  .runTaskLater(
                      w,
                      () -> {
                        if (quarry && b.getType() == BEDROCK) b.setType(ore(), false);
                        if (!quarry && b.getType() == type) grow(b, type);
                      },
                      20L
                          * Math.max(
                              1,
                              cfg(quarry ? "FRONTIER.ORE_SECONDS" : "FRONTIER.HARVEST_SECONDS")));
            });
    return true;
  }

  boolean pad(Location l) {
    int x = l.getWorld() == main ? 20 : E, z = l.getWorld() == main ? -17 : 15;
    return main != null
        && (l.getWorld() == main || l.getWorld() == end)
        && Math.abs(l.getBlockX() - x) <= 1
        && Math.abs(l.getBlockZ() - z) <= 1
        && l.getY() >= Y - .2
        && l.getY() < Y + 1.25;
  }

  void travel(Player p) {
    if (!tagged(p) && !w.social.locked(p) && !w.duels.playing(p))
      p.teleport(p.getWorld() == main ? gardenSpawn() : spawn());
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  void portal(PlayerPortalEvent e) {
    if (pad(e.getFrom())) {
      e.setCancelled(true);
      Bukkit.getScheduler()
          .runTask(
              w,
              () -> {
                if (pad(e.getPlayer().getLocation())) travel(e.getPlayer());
              });
    }
  }

  final Map<UUID, Set<Block>> walls = new HashMap<>();

  void pulse() {
    for (Player p : Bukkit.getOnlinePlayers()) {
      Location l = p.getLocation();
      if (pad(l)) {
        travel(p);
        continue;
      }
      Set<Block> before = walls.getOrDefault(p.getUniqueId(), Set.of());
      Set<Block> next = new HashSet<>();
      int x = l.getBlockX(), z = l.getBlockZ();
      if (tagged(p)
          && p.getWorld() == main
          && !inside(l)
          && Math.max(Math.abs(x), Math.abs(z)) < R + 11) {
        for (int sign : new int[] {-R, R})
          for (int shift = -9; shift <= 9; shift++)
            for (int h = -2; h <= 5; h++) {
              if (Math.abs(x - sign) < 11 && Math.abs(z + shift) <= R)
                next.add(main.getBlockAt(sign, l.getBlockY() + h, z + shift));
              if (Math.abs(z - sign) < 11 && Math.abs(x + shift) <= R)
                next.add(main.getBlockAt(x + shift, l.getBlockY() + h, sign));
            }
        next.removeIf(b -> !b.isPassable());
      }
      for (Block b : before)
        if (!next.contains(b) && p.getWorld() == main)
          p.sendBlockChange(b.getLocation(), b.getBlockData());
      if (next.isEmpty()) walls.remove(p.getUniqueId());
      else {
        Material type = Material.matchMaterial(w.getConfig().getString("FRONTIER.GLASS"));
        var glass =
            (type != null && type.name().endsWith("GLASS") ? type : RED_STAINED_GLASS)
                .createBlockData();
        for (Block b : next) if (!before.contains(b)) p.sendBlockChange(b.getLocation(), glass);
        walls.put(p.getUniqueId(), next);
      }
    }
  }

  @EventHandler
  void quit(PlayerQuitEvent e) {
    walls.remove(e.getPlayer().getUniqueId());
  }

  void close() {
    walls.forEach(
        (id, blocks) -> {
          Player p = Bukkit.getPlayer(id);
          if (p != null)
            for (Block b : blocks) p.sendBlockChange(b.getLocation(), b.getBlockData());
        });
    walls.clear();
  }

  @Override
  boolean command(CommandSender s, String c, String[] a) {
    return false;
  }
}
