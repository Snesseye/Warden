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
  static final int Y = 76, R = 72, E = 192, A = -192, ROAD = 1800;
  World main, end, previous, oldEnd, crown;
  boolean maintainCoast;

  final org.bukkit.NamespacedKey rushKey;
  final Map<UUID, org.bukkit.scheduler.BukkitTask> rushes = new HashMap<>();

  Realm(Warden w) {
    super(w);
    rushKey = new org.bukkit.NamespacedKey(w, "mine_rush");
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
                  Math.max(Math.abs(x), Math.abs(z)) - 39,
                  Math.max(Math.abs(x) - 5, Math.max(-z, z - 224)));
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
    var creator =
        new WorldCreator(name)
            .environment(gardens ? World.Environment.THE_END : World.Environment.NORMAL)
            .seed(743290L);
    // Keep Haven independent of the vanilla noise pipeline, including Paper's 26.4 terrain
    // stage.
    if (name.equals("warden_haven"))
      creator
          .type(org.bukkit.WorldType.FLAT)
          .generatorSettings(
              "{\"layers\":[{\"height\":1,\"block\":\"minecraft:bedrock\"}],\"biome\":\"minecraft:plains\"}");
    World world =
        creator
            .generator(
                gardens
                    ? new VoidEnd()
                    : !name.equals("warden_frontier") ? new Vale() : new Frontier())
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
    if (new File(w.getDataFolder(), "warden_frontier.owned").exists()) {
      previous = world("warden_frontier", false);
      oldEnd = world("warden_gardens", true);
    }
    if (new File(w.getDataFolder(), "warden_crown.owned").exists())
      crown = world("warden_crown", false);
    if (!on("FRONTIER.ENABLED")
        && crown == null
        && !new File(w.getDataFolder(), "warden_haven.owned").exists()) return;
    main = world("warden_haven", false);
    end = world("warden_reach", true);
  }

  void area(String n, String title, World world, int x, int z, int X, int Z, boolean safe) {
    String k = f("crown_" + n);
    d.set(k + "system", true);
    d.set(k + "name", title);
    d.set(k + "color", safe ? "&a" : "&c");
    d.set(k + "safe", safe);
    d.set(k + "deathban", !safe && !n.equals("arena"));
    var claims = d.getStringList(k + "claims");
    claims.add(
        new Box(world.getName(), x, world.getMinHeight(), z, X, world.getMaxHeight() - 1, Z)
            .encode());
    d.set(k + "claims", claims);
  }

  void border() {
    if (main == null) return;
    int radius = cfg("BORDER_SIZE.OVERWORLD");
    var border = main.getWorldBorder();
    if (radius <= 0) {
      border.reset();
      return;
    }
    border.setCenter(0, 0);
    border.setSize(2.0 * radius);
    border.setWarningDistance(10);
  }

  @EventHandler
  void loaded(org.bukkit.event.world.WorldLoadEvent e) {
    silence(e.getWorld());
  }

  @SuppressWarnings("unchecked")
  void silence(World world) {
    // Paper retains the legacy field. Newer Spigot renamed it on GameRule.
    for (String field : List.of("SHOW_ADVANCEMENT_MESSAGES", "ANNOUNCE_ADVANCEMENTS")) {
      try {
        var rule =
            (org.bukkit.GameRule<Boolean>) org.bukkit.GameRule.class.getField(field).get(null);
        if (Boolean.FALSE.equals(world.getGameRuleValue(rule)) || world.setGameRule(rule, false))
          return;
      } catch (ReflectiveOperationException ignored) {
      }
    }
    w.getLogger().warning("Could not silence advancement messages in " + world.getName());
  }

  void start() {
    Bukkit.getWorlds().forEach(this::silence);
    if (main == null) return;
    border();
    if (previous != null
        && Files.exists(w.getDataFolder().toPath().resolve("frontier.built"))
        && !d.getBoolean("frontier.built"))
      throw new IllegalStateException("Restore original Frontier data before upgrading.");
    boolean upgrading = d.getBoolean("crown.built") && !d.getBoolean("haven.built");
    if (upgrading && crown == null)
      throw new IllegalStateException(
          "Restore the Crown world and ownership marker before upgrading.");
    if (d.getBoolean("crown.built")
        && (!(upgrading ? crown : main)
                .getUID()
                .toString()
                .equals(d.getString("crown.main", main.getUID().toString()))
            || !end.getUID().toString().equals(d.getString("crown.end", end.getUID().toString()))))
      throw new IllegalStateException(
          "Frontier worlds changed. Restore the matching world and plugin backups.");
    if (!d.getBoolean("haven.built")) {
      if (Files.exists(w.getDataFolder().toPath().resolve("haven.built"))
          || !upgrading && Files.exists(w.getDataFolder().toPath().resolve("crown.built")))
        throw new IllegalStateException(
            "Missing Frontier state. Restore the matching world and plugin backups.");
      w.getLogger().info("Building Haven, South Road, Reach and duel arena");
      if (previous != null) {
        for (String key : keys("airdrop.points")) {
          Location loc = d.getLocation("airdrop.points." + key);
          if (loc != null
              && loc.getWorld() == previous
              && Math.abs(loc.getBlockX()) == 2
              && List.of(59, 88, 122, 155, 183, 213).contains(loc.getBlockZ()))
            d.set("airdrop.points." + key, null);
        }
      }
      if (upgrading) {
        d.set("haven.previous", crown.getUID().toString());
        d.set("haven.previousAlchemist", d.getString("crown.alchemist"));
        d.set("crown.cratesV5", false);
        for (int z : new int[] {114, 198, 325, 510, 745, 910, 1160, 1390}) {
          int x = z % 2 == 0 ? 2 : -2;
          d.set("airdrop.points." + crown.getUID() + "_" + x + "_" + (Y + 1) + "_" + z, null);
        }
      } else {
        for (String key : List.of("crown_spawn", "crown_road", "crown_garden", "crown_arena"))
          if (keys("teams").contains(key))
            throw new IllegalStateException("Reserved system faction already exists: " + key);

        w.duels.build();

        area("arena", "Duel Arena", end, A - 36, -36, A + 36, 36, false);
      }
      expandReach(upgrading);
      build();
      area("spawn", "Spawn", main, -R, -R, R, R, true);
      area("road", "South Road", main, -Road.HALF, R + 1, Road.HALF, ROAD, false);
      w.teams.index();
      for (int z : new int[] {114, 198, 325, 510, 745, 910, 1160, 1390}) {
        int x = z % 2 == 0 ? 2 : -2;
        d.set(
            "airdrop.points." + main.getUID() + "_" + x + "_" + (Y + 1) + "_" + z,
            new Location(main, x, Y + 1, z));
      }
      d.set("exits.END", spawn());
      d.set("exits.NETHER", spawn());
      d.set("exits.OVERWORLD", spawn());
      main.setSpawnLocation(spawn());
      end.setSpawnLocation(gardenSpawn());
      d.set("spawns.OVERWORLD", spawn());
      d.set("crown.main", main.getUID().toString());
      d.set("crown.end", end.getUID().toString());
      d.set("crown.built", true);
      crates();
      d.set("haven.built", true);
      d.set("haven.coast", true);
      d.set("haven.cliffs", true);
      maintainCoast = true;
      w.save();
    } else {
      Path request = w.getDataFolder().toPath().resolve("rebuild-haven.flag");
      if (!d.getBoolean("haven.cliffs") && Files.isRegularFile(request)) {
        try {
          if (!Files.readString(request).trim().equals(main.getUID().toString()))
            throw new IllegalStateException("Haven rebuild request does not match this world.");
          w.getLogger().info("Restyling the protected Haven plaza and South Road");
          expandReach(true);
          d.set(f("crown_road") + "claims", null);
          area("road", "South Road", main, -Road.HALF, R + 1, Road.HALF, ROAD, false);
          w.teams.index();
          new Citadel(this, true).build();
          portal(main, 20, -17, null);
          put(main, 20, 1, 17, CHEST);
          put(main, -20, 1, -17, ENDER_CHEST);
          for (int[] at : new int[][] {{-6, -12}, {6, -12}, {-6, -19}, {6, -19}, {0, -22}})
            put(main, at[0], 1, at[1], CHISELED_SANDSTONE);
          maintainCoast = true;
          main.setSpawnLocation(spawn());
          d.set("spawns.OVERWORLD", spawn());
          for (String dim : List.of("OVERWORLD", "NETHER", "END")) d.set("exits." + dim, spawn());
          d.set("haven.coast", true);
          d.set("haven.cliffs", true);
          d.set("haven.retiled", true);
          renovateRoad();
          main.save();
          end.save();
          w.save();
          Files.delete(request);
        } catch (IOException ex) {
          throw new IllegalStateException("Could not read the rebuild request", ex);
        }
      }
      maintainCoast = d.getBoolean("haven.coast");

      crates();
    }

    for (String key : keys("crown.ore")) {
      String[] coords = key.split("_");
      Block cell =
          block(
              main,
              Integer.parseInt(coords[0]),
              Integer.parseInt(coords[1]),
              Integer.parseInt(coords[2]));
      cells.add(cell);
      if (cell.getType() == BEDROCK) cell.setType(ore(), false);
    }
    d.set("crown.main", main.getUID().toString());
    d.set("crown.end", end.getUID().toString());
    w.duels.gate(0);
    Bukkit.getScheduler().runTaskTimer(w, this::pulse, 4, 4);
  }

  Location spawn() {
    return d.getBoolean("haven.built") && !d.getBoolean("haven.coast") && !maintainCoast
        ? new Location(main, .5, Y + 1, 3.5, 180, 0)
        : new Location(main, .5, Y + 8, 29.5, 180, -9);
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

  String shopId(String name) {
    String id = name;
    for (int i = 1; keys("shops").contains(id); i++) id = name + i;
    return id;
  }

  void crates() {
    if (main == null) return;
    boolean first = !d.getBoolean("crown.cratesV5");
    if (first) {
      for (String n : keys("shops")) {
        String root = w.market.root(n);
        Location at = d.getLocation(root + "at");
        if (at == null
            || !main.equals(at.getWorld())
            || at.getBlockZ() != -17
            || !"server".equals(d.getString(root + "owner"))) continue;
        if (at.getBlockX() == -17) {
          adapt(root, 0, COOKED_BEEF, 8, "STEAK", 80);
          adapt(root, 1, ENDER_PEARL, 8, "PEARLS", 320);
          adapt(root, 2, GOLDEN_APPLE, 8, "HEAL", 50);
        }
        if (at.getBlockX() == -23) {
          adapt(root, 1, DIAMOND_PICKAXE, 1, "PICK", 450);
          adapt(root, 2, DIAMOND_SWORD, 1, "SWORD", 500);
        }
      }
    }
    for (var site :
        List.of(
            new Site("basic", -6, -12),
            new Site("rare", 6, -12),
            new Site("forge", -6, -19),
            new Site("mystic", 6, -19),
            new Site("royal", 0, -22))) {
      if (!w.rewards.types().contains(site.type)) continue;
      Block base = block(main, site.x, 1, site.z), top = block(main, site.x, 2, site.z);
      String key = "crateBlocks." + w.rules.blockId(top);
      Material material = w.rewards.blockType(site.type);
      if (site.type.equals(d.getString(key)) && Rewards.crateBlock(top.getType())) {
        if (top.getType() == material) continue;
        if (top.getState() instanceof org.bukkit.block.Container container
            && !container.getInventory().isEmpty()) continue;
      } else if (first && top.isEmpty() && base.isEmpty() && !d.contains(key)) {
        base.setType(CHISELED_SANDSTONE, false);
        d.set(key, site.type);
      } else continue;
      top.setType(material, false);
      if (top.getBlockData() instanceof org.bukkit.block.data.Directional dir
          && dir.getFaces().contains(org.bukkit.block.BlockFace.SOUTH)) {
        dir.setFacing(org.bukkit.block.BlockFace.SOUTH);
        top.setBlockData(dir, false);
      }
    }
    d.set("crown.cratesV5", true);
  }

  record Site(String type, int x, int z) {}

  private void adapt(String root, int slot, Material type, int amount, String part, int price) {
    String path = root + "slots." + slot + ".";
    if (!new ItemStack(type, amount).equals(d.getItemStack(path + "item"))) return;
    d.set(path + "part", part);
    d.set(path + "price", price);
  }

  void build() {
    new Citadel(this, false).build();

    String alchemy = shopId("alchemist"),
        outfit = shopId("outfitter"),
        provisions = shopId("provisions");
    d.set("crown.alchemist", alchemy);
    w.market.spawn(alchemy, new Location(main, -12.5, Y + 1, -16.5), "server");
    label(main, -13, 3.8, -17, "&d&lALCHEMIST\n&fEnd drops for potions");
    w.market.spawn(outfit, new Location(main, -22.5, Y + 1, -16.5), "server");
    w.market.spawn(provisions, new Location(main, -16.5, Y + 1, -16.5), "server");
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
      w.market.offer(outfit, i, new ItemStack(mat(stock[i])), prices[i]);
    int i = 0;
    for (Material m :
        List.of(COOKED_BEEF, ENDER_PEARL, GOLDEN_APPLE, WHEAT, CARROT, POTATO, BEETROOT, OAK_LOG))
      w.market.offer(
          provisions,
          i++,
          new ItemStack(m, 8),
          m == GOLDEN_APPLE ? 400 : m == ENDER_PEARL ? 160 : 32);
    put(main, -20, 1, -17, ENDER_CHEST);
    label(main, -20, 3.2, -12, "&6&lMARKET\n&fBuy & sell • Storage");
    portal(main, 20, -17, "&5&lTHE REACH");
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
    if (title != null) label(world, x, 2.7, z, "&d&l" + title + "\n&fStep into the portal");
  }

  static int reachHeight(int i, int j) {
    double r = Math.hypot(i, j), farm = Math.hypot(Math.abs(i) - 50, Math.abs(j) - 50);
    double fade = Math.clamp(Math.min((r - 20) / 18, (farm - 10) / 13), 0, 1);
    return (int)
        Math.round(
            fade
                * (2.5 * Math.sin(i * .115)
                    + 2.2 * Math.cos(j * .14)
                    + 1.7 * Math.sin((i + j) * .18)
                    + 1.8));
  }

  void expandReach(boolean existing) {
    var region = new Box(end.getName(), E - 92, 0, -92, E + 92, 255, 92);
    var road = new Box(main.getName(), -Road.HALF, -64, R + 1, Road.HALF, 319, ROAD);
    w.teams.index();
    w.teams.claims.forEach(
        (claim, n) -> {
          if (!w.teams.system(n) && (claim.overlaps(region, 0) || claim.overlaps(road, 0)))
            throw new IllegalStateException("Player claim overlaps new protected area.");
        });
    if (existing) {
      for (int x = (E - 62) >> 4; x <= (E + 62) >> 4; x++)
        for (int z = -4; z <= 4; z++)
          for (var entity : end.getChunkAt(x, z).getEntities())
            if (entity instanceof TextDisplay label
                && (label.getLocation().distanceSquared(new Location(end, E, Y + 4, 0)) < 32 * 32
                    || (Math.abs(label.getLocation().getBlockZ()) == 50
                        && Math.abs(label.getLocation().getBlockX() - E) == 43))) label.remove();
    }
    for (int i = -90; i <= 90; i++)
      for (int j = -90; j <= 90; j++) {
        double r = Math.hypot(i, j), edge = 86 + 2 * Math.cos(i * .21) + 2 * Math.sin(j * .23);
        if (r > edge) continue;
        int x = E + i, h = reachHeight(i, j);
        if (existing && r < 32) box(end, x, h + 1, j, x, 10, j, AIR);
        box(end, x, h - 3 - (int) ((edge - r) * .13), j, x, h - 1, j, END_STONE);
        int lane = Math.abs(Math.abs(i) - Math.abs(j));
        Material surface =
            r < 9 || Math.abs(i) <= 2 && j > 0 && j <= 16 ? END_STONE_BRICKS : END_STONE;
        if (r < 9 && r > 7 || lane == 3 && r < 70) surface = PURPUR_BLOCK;
        if (lane <= 2 && r < 70) surface = END_STONE_BRICKS;
        if (lane == 3 && Math.abs(i + j * 3) % 13 == 0 && r < 70) surface = SEA_LANTERN;
        put(end, x, h, j, surface);
        if (r > edge - 1.6) {
          put(end, x, h + 1, j, PURPUR_PILLAR);
          if ((i + j) % 7 == 0) put(end, x, h + 2, j, END_ROD);
        }
      }
    for (int s : new int[] {-1, 1})
      for (int n : new int[] {-1, 1})
        for (int k : new int[] {0, 1}) {
          int a = s * (k == 0 ? 25 : 60), b = n * (k == 1 ? 25 : 60);
          for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++) {
              int radius = dx * dx + dz * dz;
              if (radius > 4) continue;
              int h = reachHeight(a + dx, b + dz),
                  tip = h + 16 + Math.floorMod(a + 3 * b, 5) - 3 * radius;
              box(
                  end,
                  E + a + dx,
                  h + 1,
                  b + dz,
                  E + a + dx,
                  tip,
                  b + dz,
                  radius == 1 ? CRYING_OBSIDIAN : OBSIDIAN);
              put(end, E + a + dx, tip + 1, b + dz, radius == 0 ? SEA_LANTERN : AMETHYST_BLOCK);
            }
        }
    chamber(E - 50, 50, org.bukkit.entity.EntityType.BLAZE, "&6Blazes", "Blaze rods");
    chamber(E + 50, 50, org.bukkit.entity.EntityType.SKELETON, "&fSkeletons", "Bones");
    chamber(
        E - 50,
        -50,
        org.bukkit.entity.EntityType.WITHER_SKELETON,
        "&5Wither skeletons",
        "Wither darts");
    portal(end, E, 15, "Return to Spawn");
    label(
        end,
        E,
        3,
        3,
        "&d&lTHE REACH\n"
            + "&fSW • Blazes   SE • Skeletons\n"
            + "&7NW • Wither skeletons\n"
            + "&cPvP beyond the landing");
    d.set(f("crown_garden") + "claims", null);
    area("garden", "The Reach", end, E - 92, -92, E + 92, 92, false);
    d.set("haven.reach", true);
  }

  void chamber(int x, int z, org.bukkit.entity.EntityType type, String name, String drops) {
    new Sanctum(end, x, z).build(type);
    for (int shift : new int[] {-3, 3}) {
      Block cage = block(end, x, 2, z + shift);
      cage.setType(SPAWNER, false);
      var mob = (org.bukkit.block.CreatureSpawner) cage.getState();
      mob.setSpawnedType(type);
      mob.setMinSpawnDelay(80);
      mob.setMaxSpawnDelay(160);
      mob.setRequiredPlayerRange(16);
      mob.setSpawnRange(4);
      mob.setMaxNearbyEntities(8);
      mob.setDelay(30);
      mob.update(true, false);
    }
    label(end, x - Integer.signum(x - E) * 7, 3, z, name + "\n&7" + drops);
  }

  void vein(int x, int h, int z) {
    d.set("crown.ore." + x + "_" + h + "_" + z, true);
    put(main, x, h, z, ore());
  }

  Material ore() {
    var ores = Mines.palette(w.getConfig().getStringList("FRONTIER.ORE_WEIGHTS"));
    return Mines.pick(
        ores, ThreadLocalRandom.current().nextInt(ores.stream().mapToInt(Mines.Ore::weight).sum()));
  }

  final List<Block> cells = new java.util.ArrayList<>();
  final Map<Block, Integer> hot = new HashMap<>();
  int clock;

  static int efficiencyBonus(int level) {
    return level * level + 1;
  }

  org.bukkit.attribute.AttributeInstance mining(Player p) {
    var attr =
        org.bukkit.Registry.ATTRIBUTE.get(org.bukkit.NamespacedKey.minecraft("mining_efficiency"));
    if (attr == null)
      attr =
          org.bukkit.Registry.ATTRIBUTE.get(
              org.bukkit.NamespacedKey.minecraft("player.mining_efficiency"));
    return attr == null ? null : p.getAttribute(attr);
  }

  void boost(Player p) {
    stopRush(p);
    for (String effect : List.of("haste", "speed"))
      p.addPotionEffect(new org.bukkit.potion.PotionEffect(Items.effect(effect), 1200, 3));
    int level = Math.clamp(cfg("FRONTIER.RUSH_EFFICIENCY"), 1, 30);
    var instance = mining(p);
    if (instance != null)
      instance.addModifier(
          new org.bukkit.attribute.AttributeModifier(
              rushKey,
              efficiencyBonus(level),
              org.bukkit.attribute.AttributeModifier.Operation.ADD_NUMBER,
              org.bukkit.inventory.EquipmentSlotGroup.ANY));
    rushes.put(p.getUniqueId(), Bukkit.getScheduler().runTaskLater(w, () -> stopRush(p), 1200));
    prize(p, "&c&lMine rush", "&fEfficiency " + level + " + Haste IV + Speed IV • 60s");
  }

  void stopRush(Player p) {
    var task = rushes.remove(p.getUniqueId());
    if (task != null) task.cancel();
    var instance = mining(p);
    if (instance != null)
      for (var modifier : instance.getModifiers())
        if (rushKey.equals(modifier.getKey())) instance.removeModifier(modifier);
  }

  @EventHandler
  void joinRush(org.bukkit.event.player.PlayerJoinEvent e) {
    stopRush(e.getPlayer());
  }

  @EventHandler
  void deathRush(org.bukkit.event.entity.PlayerDeathEvent e) {
    stopRush(e.getEntity());
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  void leaveRush(org.bukkit.event.player.PlayerTeleportEvent e) {
    if (rushes.containsKey(e.getPlayer().getUniqueId())
        && (e.getTo() == null || !inside(e.getTo()) || e.getTo().getY() > Y - 5))
      stopRush(e.getPlayer());
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  void rushDamage(org.bukkit.event.block.BlockDamageEvent e) {
    var b = e.getBlock();
    if (!rushes.containsKey(e.getPlayer().getUniqueId())
        || b.getWorld() != main
        || !b.getType().name().endsWith("_ORE")
        || !e.getItemInHand().getType().name().endsWith("_PICKAXE")
        || w.social.locked(e.getPlayer())
        || !d.getBoolean("crown.ore." + b.getX() + "_" + (b.getY() - Y) + "_" + b.getZ())) return;
    if (!b.getDrops(e.getItemInHand(), e.getPlayer()).isEmpty()) e.setInstaBreak(true);
  }

  void glitter() {
    if (main == null || cells.isEmpty()) return;
    if (++clock % 50 == 0) {
      var random = ThreadLocalRandom.current();
      for (Player p : main.getPlayers()) {
        if (!inside(p.getLocation()) || p.getLocation().getY() > Y - 5 || hot.size() >= 10)
          continue;
        int offset = random.nextInt(cells.size());
        for (int i = 0; i < cells.size(); i++) {
          Block b = cells.get((i + offset) % cells.size());
          double dist = b.getLocation().distanceSquared(p.getLocation());
          if (dist > 100
              || dist < 4
              || hot.containsKey(b)
              || !b.getType().name().endsWith("_ORE")
              || !b.getRelative(0, 1, 0).isEmpty()) continue;
          hot.put(b, clock + 30);
          break;
        }
      }
    }
    hot.values().removeIf(until -> until <= clock);
    for (Block b : hot.keySet())
      for (int k = 0; k < 4; k++) {
        double angle = (clock * 4 + k) * .28;
        main.spawnParticle(
            org.bukkit.Particle.END_ROD,
            b.getLocation()
                .add(
                    .5 + .32 * Math.cos(angle),
                    1.1 + (clock * 4 + k) % 24 * .055,
                    .5 + .32 * Math.sin(angle)),
            1,
            0,
            0,
            0,
            0);
      }
  }

  boolean harvest(BlockBreakEvent e) {
    Block b = e.getBlock();
    Player p = e.getPlayer();
    if (b.getWorld() != main
        || !d.getBoolean("crown.ore." + b.getX() + "_" + (b.getY() - Y) + "_" + b.getZ()))
      return false;
    if (w.social.locked(p)
        || !b.getType().name().endsWith("_ORE")
        || p.getInventory().firstEmpty() < 0) {
      e.setCancelled(true);
      if (p.getInventory().firstEmpty() < 0) say(p, "Spawn", "Free one slot before mining.");
      return true;
    }
    var drops = b.getDrops(p.getInventory().getItemInMainHand(), p);
    if (drops.isEmpty() || p.getGameMode() != org.bukkit.GameMode.SURVIVAL) {
      e.setCancelled(true);
      say(p, "Spawn", "Mine in survival with a suitable pickaxe.");
      return true;
    }
    boolean bonus = hot.containsKey(b);
    e.setDropItems(false);
    Bukkit.getScheduler()
        .runTask(
            w,
            () -> {
              if (e.isCancelled() || !b.isEmpty()) return;
              b.setType(BEDROCK, false);
              for (ItemStack item : drops) give(p, item);
              if (bonus && hot.remove(b) != null) {
                if (p.isOnline() && !p.isDead() && inside(p.getLocation())) boost(p);
              }
              Bukkit.getScheduler()
                  .runTaskLater(
                      w,
                      () -> {
                        if (b.getType() == BEDROCK) b.setType(ore(), false);
                      },
                      20L * Math.max(1, cfg("FRONTIER.ORE_SECONDS")));
            });
    return true;
  }

  boolean pad(Location l) {
    boolean surface = l.getWorld() == main || l.getWorld() == previous || l.getWorld() == crown;
    int x = surface ? 20 : E, z = surface ? -17 : 15;
    return main != null
        && (surface || l.getWorld() == end || l.getWorld() == oldEnd)
        && Math.abs(l.getBlockX() - x) <= 1
        && Math.abs(l.getBlockZ() - z) <= 1
        && l.getY() >= Y - .2
        && l.getY() < Y + 1.25;
  }

  void travel(Player p) {
    if (!tagged(p) && !w.social.locked(p) && !w.duels.playing(p))
      p.teleport(
          p.getWorld() == main || p.getWorld() == previous || p.getWorld() == crown
              ? gardenSpawn()
              : spawn());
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

  // Some Paper builds preload a corridor without posting a ChunkLoadEvent. Read only
  // the two reserved chunk strips before anyone joins the new map.
  void renovateRoad() {
    int count = 0;
    for (int cz = (R + 1) >> 4; cz <= ROAD >> 4; cz++)
      for (int cx = -1; cx <= 0; cx++) {

        var chunk = main.getChunkAt(cx, cz);
        count++;
        for (int x = cx < 0 ? -Road.HALF : 0; x <= (cx < 0 ? -1 : Road.HALF); x++)
          for (int z = Math.max(R + 1, cz * 16); z <= Math.min(ROAD, cz * 16 + 15); z++) {
            for (int h = 0; h <= Road.TOP; h++) {
              var b = chunk.getBlock(x & 15, Y + h, z & 15);
              Material target = Road.tile(x, z, h);
              if (b.getType() == target
                  || b.getType() == BARREL
                  || b.getType() == CHEST
                  || b.getType() == ENDER_CHEST) continue;
              if (z > 1500 && h > 0 && b.getType().name().endsWith("_LEAVES"))
                b.setType(AIR, false);
              if (z > 1500 && h == 0)
                for (int fill = Y - 1; fill >= Y - 12; fill--) {
                  var below = chunk.getBlock(x & 15, fill, z & 15);
                  if (!below.isEmpty() && !Road.oldDecoration(below.getType())) break;
                  below.setType(SANDSTONE, false);
                }
              if (h > 0
                  && !b.isEmpty()
                  && !Road.oldDecoration(b.getType())
                  && !(z > 1500
                      && (b.getType() == GRASS_BLOCK
                          || b.getType() == DIRT
                          || b.getType() == STONE
                          || b.getType().name().endsWith("_LOG")))) continue;
              b.setType(target, false);
            }
          }
      }
    w.getLogger().info("South Road • resurfaced " + count + " existing chunks");
  }

  final Set<UUID> sunny = new HashSet<>();

  void restoreSky(Player p) {
    if (sunny.remove(p.getUniqueId())) {
      p.resetPlayerTime();
      p.resetPlayerWeather();
    }
  }

  void pulse() {
    glitter();
    for (Player p : Bukkit.getOnlinePlayers()) {
      if (rushes.containsKey(p.getUniqueId())
          && (!inside(p.getLocation()) || p.getLocation().getY() > Y - 5)) stopRush(p);
      if (maintainCoast
          && inside(p.getLocation())
          && w.getConfig().getBoolean("FRONTIER.SUNNY_SPAWN", true)) {
        if (sunny.add(p.getUniqueId())) {
          p.setPlayerTime(5200, false);
          p.setPlayerWeather(org.bukkit.WeatherType.CLEAR);
        }
      } else restoreSky(p);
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
    stopRush(e.getPlayer());
    restoreSky(e.getPlayer());
    walls.remove(e.getPlayer().getUniqueId());
  }

  void close() {
    Bukkit.getOnlinePlayers().forEach(this::stopRush);
    Bukkit.getOnlinePlayers().forEach(this::restoreSky);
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
