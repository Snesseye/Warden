package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/** A bounded, viewer-only outline. No world block is replaced. */
final class Preview extends Base {
  record View(Map<Location, String> blocks, long expires) {}

  final Map<UUID, View> views = new HashMap<>();

  Preview(Warden w) {
    super(w);
  }

  void clear(Player p) {
    var old = views.remove(p.getUniqueId());
    if (old != null)
      for (Location l : old.blocks.keySet())
        if (l.getWorld() == p.getWorld()
            && l.getWorld().isChunkLoaded(l.getBlockX() >> 4, l.getBlockZ() >> 4))
          p.sendBlockChange(l, l.getBlock().getBlockData());
  }

  static boolean seam(int n) {
    return Math.floorMod(n, 16) == 0 || Math.floorMod(n, 16) == 15;
  }

  void show(Player p, Location[] sel) {
    clear(p);
    if (!on("CLAIM_PREVIEW.ENABLED") || sel[0] == null && sel[1] == null) return;
    Location one = sel[0] != null ? sel[0] : sel[1], two = sel[1] != null ? sel[1] : one;
    if (one.getWorld() != two.getWorld() || one.getWorld() != p.getWorld()) return;
    var b = Factions.Box.of(one, two);
    int y = one.getBlockY();
    Map<Location, String> blocks = new LinkedHashMap<>();
    int cx = p.getLocation().getBlockX(), cz = p.getLocation().getBlockZ();
    for (int x = Math.max(b.x(), cx - 64); x <= Math.min(b.X(), cx + 64); x++)
      for (int z : new int[] {b.z(), b.Z()})
        markPoint(p, blocks, x, y, z, seam(x) ? "CHUNKS" : "EDGES");
    for (int z = Math.max(b.z(), cz - 64); z <= Math.min(b.Z(), cz + 64); z++)
      for (int x : new int[] {b.x(), b.X()})
        markPoint(p, blocks, x, y, z, seam(z) ? "CHUNKS" : "EDGES");
    for (int x : new int[] {b.x(), b.X()})
      for (int z : new int[] {b.z(), b.Z()})
        for (int h = 0; h < 3; h++) markPoint(p, blocks, x, y + h, z, "CORNERS");
    markPoint(p, blocks, two.getBlockX(), two.getBlockY(), two.getBlockZ(), "CORNERS");
    View view = new View(blocks, now() + Math.max(3, cfg("CLAIM_PREVIEW.SECONDS")));
    views.put(p.getUniqueId(), view);
    render(p, blocks);
    // A digging client can predict a break after the first packet. Reassert the selection after its
    // acknowledgement.
    Bukkit.getScheduler()
        .runTaskLater(
            w,
            () -> {
              if (p.isOnline() && views.get(p.getUniqueId()) == view) render(p, blocks);
            },
            20);
  }

  void render(Player p, Map<Location, String> blocks) {
    var data = new HashMap<String, org.bukkit.block.data.BlockData>();
    blocks.forEach(
        (l, k) ->
            p.sendBlockChange(
                l,
                data.computeIfAbsent(
                    k,
                    key -> {
                      Material m =
                          Material.matchMaterial(
                              w.getConfig().getString("CLAIM_PREVIEW." + key, "GLASS"));
                      return (m != null && m.name().endsWith("GLASS") ? m : Material.GLASS)
                          .createBlockData();
                    })));
  }

  void markPoint(Player p, Map<Location, String> blocks, int x, int y, int z, String k) {
    World world = p.getWorld();
    if (y >= world.getMinHeight()
        && y < world.getMaxHeight()
        && Math.abs(p.getLocation().getX() - x) <= 65
        && Math.abs(p.getLocation().getZ() - z) <= 65
        && world.isChunkLoaded(x >> 4, z >> 4)) blocks.put(new Location(world, x, y, z), k);
  }

  void discard(Player p) {
    clear(p);
    w.teams.selections.remove(id(p));
  }

  @EventHandler
  void quit(PlayerQuitEvent e) {
    discard(e.getPlayer());
  }

  @EventHandler
  void changed(PlayerChangedWorldEvent e) {
    discard(e.getPlayer());
  }

  @EventHandler
  void death(PlayerDeathEvent e) {
    discard(e.getEntity());
  }

  @Override
  void tick() {
    for (Player p : Bukkit.getOnlinePlayers()) {
      View v = views.get(p.getUniqueId());
      if (v != null) {
        if (v.expires <= now()) clear(p);
        else if (now() % 4 == 0) render(p, v.blocks);
      }
    }
  }

  @Override
  boolean command(CommandSender s, String c, String[] a) {
    return false;
  }
}
