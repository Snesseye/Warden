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
  static final int Y = 76, R = 72, E = 192, A = -192, ROAD = 1500;
  World main, end, previous, oldEnd, crown;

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

  void start() {
    if (main == null) return;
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
        garden();
        w.duels.build();
        area("garden", "The Reach", end, E - 35, -35, E + 35, 35, true);
        area("arena", "Duel Arena", end, A - 36, -36, A + 36, 36, false);
      }
      build();
      area("spawn", "Spawn", main, -R, -R, R, R, true);
      area("road", "South Road", main, -4, R + 1, 4, ROAD, false);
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
      w.save();
    } else crates();

    for (String key : keys("crown.ore")) {
      String[] coords = key.split("_");
      Block cell =
          block(
              main,
              Integer.parseInt(coords[0]),
              Integer.parseInt(coords[1]),
              Integer.parseInt(coords[2]));
      if (cell.getType() == BEDROCK) cell.setType(ore(), false);
    }
    d.set("crown.main", main.getUID().toString());
    d.set("crown.end", end.getUID().toString());
    w.duels.gate(0);
    Bukkit.getScheduler().runTaskTimer(w, this::pulse, 4, 4);
  }

  Location spawn() {
    return new Location(main, .5, Y + 1, 3.5, 180, 0);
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
        base.setType(CHISELED_STONE_BRICKS, false);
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
    new Citadel(this).build();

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
    chamber(E - 18, 0, org.bukkit.entity.EntityType.BLAZE, "&6Blazes", "Blaze rods");
    chamber(E + 18, 0, org.bukkit.entity.EntityType.SKELETON, "&fSkeletons", "Bones");
    chamber(
        E, -18, org.bukkit.entity.EntityType.WITHER_SKELETON, "&5Wither skeletons", "Wither darts");
    portal(end, E, 15, "Return to Spawn");
    label(end, E, 3, 3, "&d&lTHE REACH\n&f← Blazes   •   Skeletons →\n&7North • Wither skeletons");
  }

  void chamber(int x, int z, org.bukkit.entity.EntityType type, String name, String drops) {
    for (int i = -6; i <= 6; i++)
      for (int j = -6; j <= 6; j++) {
        int edge = Math.max(Math.abs(i), Math.abs(j));
        put(end, x + i, 0, z + j, edge == 6 ? GILDED_BLACKSTONE : POLISHED_BLACKSTONE_BRICKS);
        if (edge == 6) {
          boolean slit =
              x != E
                  ? i == -6 * Integer.signum(x - E) && Math.abs(j) <= 3
                  : j == 6 && Math.abs(i) <= 3;
          box(
              end,
              x + i,
              1,
              z + j,
              x + i,
              6,
              z + j,
              Math.abs(i) == Math.abs(j) ? POLISHED_BASALT : DEEPSLATE_TILES);
          if (slit) {
            int offset = x == E ? i : j;
            box(end, x + i, 1, z + j, x + i, Math.abs(offset) <= 1 ? 3 : 1, z + j, AIR);
          }
          if (Math.abs(i) + Math.abs(j) == 12) put(end, x + i, 8, z + j, SOUL_LANTERN);
        }
        put(end, x + i, 7, z + j, edge == 6 ? PURPUR_PILLAR : OBSIDIAN);
      }
    Block cage = block(end, x, 2, z);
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
    label(end, x - Integer.signum(x - E) * 7, 3, z - Integer.signum(z) * 7, name + "\n&7" + drops);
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
      if (p.getInventory().firstEmpty() < 0) say(p, "Free one slot before mining.");
      return true;
    }
    var drops = b.getDrops(p.getInventory().getItemInMainHand(), p);
    if (drops.isEmpty() || p.getGameMode() != org.bukkit.GameMode.SURVIVAL) {
      e.setCancelled(true);
      say(p, "Mine in survival with a suitable pickaxe.");
      return true;
    }
    e.setDropItems(false);
    Bukkit.getScheduler()
        .runTask(
            w,
            () -> {
              if (e.isCancelled() || !b.isEmpty()) return;
              b.setType(BEDROCK, false);
              for (ItemStack item : drops) give(p, item);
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
