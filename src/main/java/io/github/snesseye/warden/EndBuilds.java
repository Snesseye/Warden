package io.github.snesseye.warden;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.block.data.BlockData;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;

final class EndBuilds implements Listener {
  private final Warden plugin;
  private final Map<Block, Entry> active = new HashMap<>();

  private record Entry(BlockData original, Material placed) {}

  EndBuilds(Warden plugin) {
    this.plugin = plugin;
  }

  static boolean end(Block b) {
    return b.getWorld().getEnvironment() == World.Environment.THE_END;
  }

  static boolean reserve(int x, int z) {
    int a = x - Realm.E;
    return Math.hypot(a, z) <= 9
        || Math.abs(a) <= 4 && Math.abs(z - 15) <= 4
        || (Math.abs(a + 50) <= 13 && Math.abs(Math.abs(z) - 50) <= 14)
        || Math.abs(a - 50) <= 13 && Math.abs(z - 50) <= 17;
  }

  boolean field(Block b) {
    return b.getWorld() == plugin.realm.end
        && "crown_garden".equals(plugin.teams.at(b.getLocation()));
  }

  boolean temporary(Block b) {
    return active.containsKey(b);
  }

  List<BlockState> before(BlockPlaceEvent event) {
    return event instanceof BlockMultiPlaceEvent multi
        ? multi.getReplacedBlockStates()
        : List.of(event.getBlockReplacedState());
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  void restrict(BlockPlaceEvent event) {
    if (!end(event.getBlock())) return;
    for (BlockState state : before(event)) {
      Block b = state.getBlock();
      if (!state.getType().isAir() && !temporary(b)
          || b.getState() instanceof TileState
          || b.getType() == Material.TNT
          || b.getType() == Material.PISTON
          || b.getType() == Material.STICKY_PISTON
          || b.getType().name().endsWith("_BED")
          || b.getType().name().endsWith("_SAPLING")
          || b.getWorld() == plugin.realm.end
              && (plugin.duels.arena(b.getLocation()) || reserve(b.getX(), b.getZ()))) {
        event.setCancelled(true);
        Base.say(
            event.getPlayer(), "End", "Use temporary building blocks outside protected landmarks.");
        return;
      }
    }
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  void track(BlockPlaceEvent event) {
    if (!end(event.getBlock())) return;
    for (BlockState state : before(event)) {
      Block b = state.getBlock();
      Entry old = active.get(b);
      Entry entry = new Entry(old == null ? state.getBlockData() : old.original(), b.getType());
      active.put(b, entry);
      Bukkit.getScheduler().runTaskLater(plugin, () -> expire(b, entry), 300L);
    }
  }

  void expire(Block block, Entry entry) {
    if (active.get(block) != entry) return;
    active.remove(block);
    if (block.getType() == entry.placed()) {
      block.setBlockData(entry.original(), false);
      plugin.data.set("placed." + plugin.rules.blockId(block), null);
    }
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  void mined(BlockBreakEvent e) {
    active.remove(e.getBlock());
  }

  @EventHandler(ignoreCancelled = true)
  void fall(EntityChangeBlockEvent e) {
    if (temporary(e.getBlock())) e.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true)
  void spread(BlockSpreadEvent e) {
    if (temporary(e.getSource())) e.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true)
  void grow(BlockGrowEvent e) {
    if (temporary(e.getBlock())) e.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true)
  void form(BlockFormEvent e) {
    if (temporary(e.getBlock())) e.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true)
  void wet(PlayerBucketEmptyEvent e) {
    if (end(e.getBlock())) e.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true)
  void push(BlockPistonExtendEvent e) {
    if (e.getBlocks().stream().anyMatch(this::temporary)) e.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true)
  void pull(BlockPistonRetractEvent e) {
    if (e.getBlocks().stream().anyMatch(this::temporary)) e.setCancelled(true);
  }

  void close() {
    new HashMap<>(active).forEach(this::expire);
  }
}
