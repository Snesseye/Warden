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

  record Inspection(String team, Location origin) {}

  final Map<UUID, Inspection> inspecting = new HashMap<>();
  final Map<UUID, View> views = new HashMap<>();

  Preview(Warden w) {
    super(w);
  }

  void clear(Player p) {
    inspecting.remove(p.getUniqueId());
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

  void claims(Player p, String team) {
    var old = inspecting.get(p.getUniqueId());
    clear(p);
    if (!on("CLAIM_PREVIEW.ENABLED")) return;
    if (old != null && old.team.equals(team)) {
      say(p, "Claim", "Claim glass hidden.");
      return;
    }
    int seconds = Math.clamp(cfg("CLAIM_PREVIEW.SHOW_SECONDS"), 1, 600);
    outline(p, team, now() + seconds, true);
  }

  void outline(Player p, String team, long expires, boolean announce) {
    Location here = p.getLocation();
    Map<Location, String> blocks = new LinkedHashMap<>();
    int cx = here.getBlockX(), cz = here.getBlockZ();
    Factions.Box nearest = null;
    long distance = Long.MAX_VALUE;
    for (var entry : w.teams.claims.entrySet()) {
      if (!entry.getValue().equals(team)) continue;
      var b = entry.getKey();
      if (!here.getWorld().getName().equals(b.world())) continue;
      long dx = Math.clamp(cx, b.x(), b.X()) - cx, dz = Math.clamp(cz, b.z(), b.Z()) - cz;
      if (dx * dx + dz * dz < distance) {
        nearest = b;
        distance = dx * dx + dz * dz;
      }
      if (Math.abs(dx) > 64 || Math.abs(dz) > 64) continue;
      for (int x = Math.max(b.x(), cx - 64); x <= Math.min(b.X(), cx + 64); x++)
        for (int z : new int[] {b.z(), b.Z()})
          surface(here, blocks, x, z, x == b.x() || x == b.X(), seam(x));
      for (int z = Math.max(b.z() + 1, cz - 64); z <= Math.min(b.Z() - 1, cz + 64); z++)
        for (int x : new int[] {b.x(), b.X()}) surface(here, blocks, x, z, false, seam(z));
    }
    if (nearest == null) {
      if (announce) say(p, "Claim", "No claims in this world.");
      return;
    }
    if (announce)
      say(
          p,
          "Claim",
          "&7Claim &f"
              + nearest.x()
              + ", "
              + nearest.z()
              + " &7to &f"
              + nearest.X()
              + ", "
              + nearest.Z()
              + (blocks.isEmpty()
                  ? " &7• Move closer to the boundary to see glass."
                  : " &7• Private glass for &f"
                      + (expires - now())
                      + "s&7. Repeat &f/f show &7to hide."));
    inspecting.put(p.getUniqueId(), new Inspection(team, here));
    views.put(p.getUniqueId(), new View(blocks, expires));
    render(p, blocks);
  }

  // Project stored X/Z bounds at the viewer's elevation. Do not fetch unexplored chunks.
  void surface(
      Location here, Map<Location, String> blocks, int x, int z, boolean corner, boolean seam) {
    World world = here.getWorld();
    if (blocks.size() >= 2048
        || Math.abs(x - here.getBlockX()) > 64
        || Math.abs(z - here.getBlockZ()) > 64
        || !world.isChunkLoaded(x >> 4, z >> 4)) return;
    int base = Math.clamp(here.getBlockY() - 1, world.getMinHeight(), world.getMaxHeight() - 2);
    int y = base;
    if (world.getBlockAt(x, y, z).getType().isSolid()) {
      while (y < Math.min(world.getMaxHeight() - 2, base + 8)
          && world.getBlockAt(x, y + 1, z).getType().isSolid()) y++;
      if (y == base + 8) y = base;
    } else {
      while (y > Math.max(world.getMinHeight(), base - 8)
          && !world.getBlockAt(x, y, z).getType().isSolid()) y--;
      if (!world.getBlockAt(x, y, z).getType().isSolid()) y = base;
    }
    blocks.put(new Location(world, x, y, z), corner ? "CORNERS" : seam ? "CHUNKS" : "EDGES");
    if (corner)
      for (int i = 1; i <= 2 && y + i < world.getMaxHeight(); i++)
        blocks.put(new Location(world, x, y + i, z), "CORNERS");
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

  void invalidateClaims() {
    for (Player p : Bukkit.getOnlinePlayers())
      if (inspecting.containsKey(p.getUniqueId())) clear(p);
  }

  void discard(Player p) {
    clear(p);
    w.teams.selections.remove(id(p));
    w.teams.clearTools(p);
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
    e.getDrops().removeIf(w.teams::isClaimTool);
    discard(e.getEntity());
  }

  @Override
  void tick() {
    for (Player p : Bukkit.getOnlinePlayers()) {
      View v = views.get(p.getUniqueId());
      if (v != null) {
        if (v.expires <= now()) clear(p);
        else {
          Inspection check = inspecting.get(p.getUniqueId());
          if (check != null
              && (check.origin.getWorld() != p.getWorld()
                  || check.origin.distanceSquared(p.getLocation()) >= 16)) {
            clear(p);
            outline(p, check.team, v.expires, false);
          } else if (now() % 4 == 0) render(p, v.blocks);
        }
      }
    }
  }

  @Override
  boolean command(CommandSender s, String c, String[] a) {
    return false;
  }
}
