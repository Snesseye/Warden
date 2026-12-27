package io.github.snesseye.warden;

import java.nio.file.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.event.*;
import org.bukkit.event.world.ChunkLoadEvent;

/** Match untouched pre-cove columns before completing a partly generated beach. */
final class CoveRepair implements Listener {
  final Warden w;
  final World world;
  final NamespacedKey mark;
  final Set<Cove> pending = new HashSet<>();

  CoveRepair(Warden w) {
    this.w = w;
    world = w.realm.main;
    mark = new NamespacedKey(w, "shore9");
  }

  void start() {
    Bukkit.getPluginManager().registerEvents(this, w);
    for (var chunk : world.getLoadedChunks()) consider(chunk);
    Path file = w.getDataFolder().toPath().resolve("repair-coves.txt");
    if (!Files.isRegularFile(file)) return;
    try {
      for (String line : Files.readAllLines(file).stream().limit(16).toList()) {
        String[] parts = line.trim().split(" +");
        if (parts.length != 2) continue;
        int x = Integer.parseInt(parts[0]), z = Integer.parseInt(parts[1]);
        if (Math.abs((long) x) > 30000000 || Math.abs((long) z) > 30000000) continue;
        Cove c = Cove.site(x, z);
        if (c == null || c.x() != x || c.z() != z) continue;
        for (int i = (x - 26) >> 4; i <= (x + 26) >> 4; i++)
          for (int j = (z - 26) >> 4; j <= (z + 26) >> 4; j++)
            if (world.isChunkGenerated(i, j)) world.getChunkAt(i, j);
        inspect(c);
      }
      world.save();
      Files.delete(file);
    } catch (Exception ex) {
      w.getLogger().log(java.util.logging.Level.WARNING, "Could not finish shore repair", ex);
    }
  }

  @EventHandler
  void load(ChunkLoadEvent e) {
    if (e.getWorld() == world) consider(e.getChunk());
  }

  void consider(Chunk chunk) {
    Cove c = Cove.site(chunk.getX() * 16 + 8, chunk.getZ() * 16 + 8);
    if (c == null
        || Math.abs(chunk.getX() * 16 + 8 - c.x()) > 36
        || Math.abs(chunk.getZ() * 16 + 8 - c.z()) > 36
        || !pending.add(c)) return;
    Bukkit.getScheduler()
        .runTaskLater(
            w,
            () -> {
              pending.remove(c);
              inspect(c);
            },
            2);
  }

  void inspect(Cove c) {
    // No neighboring generation from the load listener. A marker on the sand side is required.
    List<Chunk> old = new ArrayList<>();
    int sand = 0;
    for (int i = (c.x() - 26) >> 4; i <= (c.x() + 26) >> 4; i++)
      for (int j = (c.z() - 26) >> 4; j <= (c.z() + 26) >> 4; j++) {
        if (!world.isChunkLoaded(i, j)) continue;
        var chunk = world.getChunkAt(i, j);
        boolean grass = false;
        for (int a = 0; a < 16; a++)
          for (int b = 0; b < 16; b++) {
            int x = i * 16 + a, z = j * 16 + b;
            double r = c.radius(x, z);
            if (r > 18) continue;
            int h = Vale.upland(x, z);
            if (chunk.getBlock(a, h, b).getType() == Material.GRASS_BLOCK) grass = true;
            if (r >= 10
                && chunk.getBlock(a, c.level() - 1, b).getType() == Material.SANDSTONE
                && chunk.getBlock(a, c.level(), b).getType() == Material.SAND) sand++;
          }
        if (grass
            && !chunk
                .getPersistentDataContainer()
                .has(mark, org.bukkit.persistence.PersistentDataType.BYTE)) old.add(chunk);
      }
    if (sand < 8 || old.isEmpty()) return;
    int changed = 0;
    for (Chunk chunk : old) {
      changed += patch(c, chunk);
      chunk
          .getPersistentDataContainer()
          .set(mark, org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1);
    }
    w.getLogger()
        .info(
            "Cove "
                + c.x()
                + ", "
                + c.z()
                + " • restored "
                + changed
                + " blocks across "
                + old.size()
                + " legacy chunks");
  }

  @SuppressWarnings("deprecation")
  int patch(Cove c, Chunk chunk) {
    int cx = chunk.getX(), cz = chunk.getZ(), changed = 0;
    var old = Bukkit.createChunkData(world);
    var fresh = Bukkit.createChunkData(world);
    Vale.generate(world, cx, cz, old, false);
    Vale.generate(world, cx, cz, fresh, true);
    for (int a = 0; a < 16; a++)
      column:
      for (int b = 0; b < 16; b++) {
        int x = cx * 16 + a, z = cz * 16 + b;
        if (Math.hypot((x - c.x()) * .86, (z - c.z()) * .98) > 29
            || !w.teams.at(new Location(world, x, c.level(), z)).isEmpty()) continue;
        int low = Math.min(Vale.upland(x, z) - 1, c.level() - 5);
        int high = Math.max(Vale.upland(x, z), c.level()) + 19;
        // A single changed block protects the entire column. Ignore leaf distance updates.
        for (int y = low; y <= high; y++) {
          var actual = chunk.getBlock(a, y, b);
          if (actual.getType() != old.getType(a, y, b)) continue column;
          if (!actual.getType().name().endsWith("_LEAVES")
              && !actual.getBlockData().equals(old.getBlockData(a, y, b))) continue column;
        }
        for (int y = low; y <= high; y++) {
          var previous = old.getType(a, y, b);
          var next = fresh.getType(a, y, b);
          if (previous == next) continue;
          if (y < Math.min(Vale.upland(x, z), Vale.height(x, z))
              && c.radius(x, z) > 18
              && next != Material.STRIPPED_JUNGLE_LOG) continue;
          if (y < c.level() - 1
              && c.radius(x, z) >= 10
              && next != Material.STRIPPED_JUNGLE_LOG
              && y < Math.min(Vale.upland(x, z), Vale.height(x, z))) continue;
          chunk.getBlock(a, y, b).setBlockData(fresh.getBlockData(a, y, b), false);
          changed++;
        }
      }
    return changed;
  }
}
