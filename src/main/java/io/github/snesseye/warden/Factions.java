package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

final class Factions extends Base {
  static final String HELP =
      "create invite uninvite join leave kick leader promote demote disband rename open"
          + " announcement chat ally unally show list top map claim unclaim unclaimall sethome home"
          + " stuck deposit withdraw lives livesdeposit liveswithdraw livesrevive";
  static final String ADMIN =
      "systemcreate systemrename systemlist remove claimfor removeclaim clearclaims deathban"
          + " safezone color setdtr setbalance setlives setfreeze forcejoin forcekick forcepromote"
          + " forcedemote forceleader chatspy save";

  record Box(String world, int x, int y, int z, int X, int Y, int Z) {
    static Box of(Location a, Location b) {
      check(
          a != null && b != null && a.getWorld() == b.getWorld(),
          "Select both positions in one world.");
      return new Box(
          a.getWorld().getName(),
          Math.min(a.getBlockX(), b.getBlockX()),
          Math.min(a.getBlockY(), b.getBlockY()),
          Math.min(a.getBlockZ(), b.getBlockZ()),
          Math.max(a.getBlockX(), b.getBlockX()),
          Math.max(a.getBlockY(), b.getBlockY()),
          Math.max(a.getBlockZ(), b.getBlockZ()));
    }

    boolean inside(Location l, boolean height) {
      return l.getWorld().getName().equals(world)
          && l.getBlockX() >= x
          && l.getBlockX() <= X
          && l.getBlockZ() >= z
          && l.getBlockZ() <= Z
          && (!height || l.getBlockY() >= y && l.getBlockY() <= Y);
    }

    int width() {
      return X - x + 1;
    }

    int depth() {
      return Z - z + 1;
    }

    long area() {
      return (long) width() * depth();
    }

    boolean overlaps(Box b, int pad) {
      return world.equals(b.world)
          && x <= b.X + pad
          && X + pad >= b.x
          && z <= b.Z + pad
          && Z + pad >= b.z;
    }

    boolean adjacent(Box b) {
      return overlaps(b, 1)
          && ((x <= b.X && X >= b.x) || (z <= b.Z && Z >= b.z))
          && !overlaps(b, 0);
    }

    Location center() {
      return new Location(Bukkit.getWorld(world), (x + X + 1) / 2.0, y, (z + Z + 1) / 2.0);
    }

    String encode() {
      return x + "," + y + "," + z + "," + X + "," + Y + "," + Z + "," + world;
    }

    static Box parse(String s) {
      String[] a = s.split(",", 7);
      return new Box(
          a[6],
          Integer.parseInt(a[0]),
          Integer.parseInt(a[1]),
          Integer.parseInt(a[2]),
          Integer.parseInt(a[3]),
          Integer.parseInt(a[4]),
          Integer.parseInt(a[5]));
    }
  }

  final Map<String, Location[]> selections = new HashMap<>();
  final Map<Box, String> claims = new LinkedHashMap<>();

  record ChunkKey(String world, int x, int z) {}

  final Map<ChunkKey, List<Box>> chunks = new HashMap<>();
  final List<Box> largeRegions = new ArrayList<>();

  Factions(Warden w) {
    super(w);
    index();
  }

  void index() {
    if (w.preview != null) w.preview.invalidateClaims();
    claims.clear();
    chunks.clear();
    largeRegions.clear();
    for (String t : keys("teams"))
      for (String s : d.getStringList(f(t) + "claims")) {
        Box b = Box.parse(s);
        claims.put(b, t);
        if (b.area() > 1000000 || b.width() > 8192 || b.depth() > 8192) {
          largeRegions.add(b);
          continue;
        }
        for (int x = b.x >> 4; x <= b.X >> 4; x++)
          for (int z = b.z >> 4; z <= b.Z >> 4; z++)
            chunks.computeIfAbsent(new ChunkKey(b.world, x, z), key -> new ArrayList<>()).add(b);
      }
  }

  Box selection(Player p) {
    var s = selections.computeIfAbsent(id(p), k -> new Location[2]);
    return Box.of(s[0], s[1]);
  }

  String at(Location l) {
    ChunkKey k = new ChunkKey(l.getWorld().getName(), l.getBlockX() >> 4, l.getBlockZ() >> 4);
    for (Box b : chunks.getOrDefault(k, List.of())) if (b.inside(l, false)) return claims.get(b);
    for (Box b : largeRegions) if (b.inside(l, false)) return claims.get(b);
    return "";
  }

  boolean safe(Location l) {
    if (l.getWorld() == w.realm.end
        && d.getBoolean("haven.reach")
        && Math.hypot(l.getBlockX() - Realm.E, l.getBlockZ()) < 9) return true;
    String t = at(l);
    return !t.isEmpty()
        && d.getBoolean(f(t) + "safe")
        && (!d.getBoolean("endgame") || t.equals("warden_spawn") || t.equals("crown_spawn"));
  }

  boolean war(Location l) {
    if (l.getWorld() == w.realm.main || l.getWorld() == w.realm.crown) return false;
    int r = cfg("WARZONE_RADIUS." + dim(l.getWorld()));
    return Math.max(Math.abs(l.getBlockX()), Math.abs(l.getBlockZ())) <= r;
  }

  boolean border(Location l) {
    int b = cfg("BORDER_SIZE." + dim(l.getWorld()));
    if (l.getWorld() == w.realm.main && b > 0)
      return l.getX() >= b || l.getZ() >= b || l.getX() < -b || l.getZ() < -b;
    return b > 0 && (Math.abs(l.getX()) > b || Math.abs(l.getZ()) > b);
  }

  String territory(Location l) {
    String t = at(l);
    return t.isEmpty()
        ? w.getConfig().getString("SYSTEM_FACTION_NAMES." + (war(l) ? "WARZONE" : "WILDERNESS"))
        : d.getString(f(t) + "color", "&e") + display(t);
  }

  String land(Player p, Location l) {
    String t = at(l);
    if (t.isEmpty()) return territory(l);
    return (t.equals(party(p))
            ? "&a"
            : allied(t, party(p)) ? "&d" : system(t) ? d.getString(f(t) + "color", "&c") : "&c")
        + display(t);
  }

  String display(String t) {
    return d.getString(f(t) + "name", "None");
  }

  String resolve(String n) {
    String t = low(n);
    if (!t.matches("[a-z0-9_-]+") || !keys("teams").contains(t))
      t = d.getString(find(n) + "team", "");
    check(!t.isEmpty(), "Unknown faction.");
    return t;
  }

  boolean allied(String t, String other) {
    return d.getStringList(f(t) + "allies").contains(other);
  }

  boolean system(String t) {
    return d.getBoolean(f(t) + "system");
  }

  static boolean raidable(boolean system, double dtr) {
    return !system && dtr < 0;
  }

  boolean raid(String t) {
    return !t.isEmpty() && raidable(system(t), d.getDouble(f(t) + "dtr"));
  }

  boolean outsider(Player p, Location l) {
    String t = at(l);
    return !t.isEmpty() && !system(t) && !t.equals(party(p)) && !raid(t);
  }

  boolean protectedAt(Location l) {
    String t = at(l);
    return !t.isEmpty() && !raid(t);
  }

  boolean may(Player p, Location l, boolean place) {
    if (w.realm.inside(l)) return false;
    if (p.hasPermission("warden.bypass")) return !outsider(p, l);
    if (border(l)
        || d.getBoolean(user(p) + "frozen")
        || tagged(p) && !on("COMBAT_TAG." + (place ? "PLACE" : "BREAK") + "_BLOCKS")) return false;
    String t = at(l);
    if (t.isEmpty())
      return !war(l)
          || !place
              && Math.max(Math.abs(l.getBlockX()), Math.abs(l.getBlockZ()))
                  > w.getConfig()
                      .getInt(
                          "FACTION_PLAYER.WARZONE_BREAK_AFTER." + dim(l.getWorld()),
                          Integer.MAX_VALUE);
    return t.equals(party(p)) || raid(t);
  }

  int size(String t) {
    return keys(f(t) + "members").size();
  }

  double max(String t) {
    return size(t) < 2
        ? val("FACTION_DTR.SOLO_FACTION_DTR")
        : Math.min(val("FACTION_DTR.MAX_DTR"), size(t) * val("FACTION_DTR.DTR_PER_PLAYER"));
  }

  int rank(Player p) {
    return d.getInt(f(party(p)) + "members." + id(p));
  }

  void member(String t, String id, int rank) {
    double before = max(t);
    d.set(f(t) + "members." + id, rank == 0 ? null : rank);
    d.set("players." + id + ".team", rank == 0 ? null : t);
    if (rank == 0) d.set("players." + id + ".chat", null);
    if (d.contains(f(t) + "dtr"))
      d.set(
          f(t) + "dtr",
          rank > 0 && left(f(t) + "freeze") == 0 && d.getDouble(f(t) + "dtr") >= before
              ? max(t)
              : Math.min(max(t), d.getDouble(f(t) + "dtr")));
  }

  void remove(String t) {
    for (String u : keys(f(t) + "members")) member(t, u, 0);
    for (String other : keys("teams"))
      for (String k : List.of("allies", "offers")) list(f(other) + k, t, false);
    d.set("teams." + t, null);
    index();
  }

  void rename(String t, String fresh) {
    String key = low(fresh);
    validate(fresh, system(t));
    var old = d.getConfigurationSection("teams." + t);
    d.createSection("teams." + key, old.getValues(false));
    d.set(f(key) + "name", fresh);
    d.set("teams." + t, null);
    for (String u : keys(f(key) + "members")) d.set("players." + u + ".team", key);
    for (String other : keys("teams"))
      for (String k : List.of("allies", "offers"))
        if (d.getStringList(f(other) + k).contains(t)) {
          list(f(other) + k, t, false);
          list(f(other) + k, key, true);
        }
    index();
  }

  void validate(String n, boolean sys) {
    String k = name(n);
    check(!keys("teams").contains(k), "Name taken.");
    if (!sys)
      check(
          n.length() >= cfg("FACTION_NAME.MINIMUM_LENGTH")
              && n.length() <= cfg("FACTION_NAME.MAXIMUM_LENGTH")
              && w.getConfig().getStringList("FACTION_NAME.DISALLOWED_NAMES").stream()
                  .noneMatch(n::equalsIgnoreCase),
          "Invalid faction name.");
  }

  void create(String n, Player p) {
    validate(n, p == null);
    String k = f(low(n));
    d.set(k + "name", n);
    d.set(k + "system", p == null);
    d.set(k + "deathban", true);
    d.set(k + "balance", cfg("DEFAULT_BALANCE.FACTION"));
    if (p != null) {
      member(low(n), id(p), 4);
      d.set(k + "dtr", max(low(n)));
    }
    all("Faction", "&b" + n + " &7was created.");
  }

  void show(CommandSender p, String t) {
    String k = f(t);
    var members =
        keys(k + "members").stream()
            .sorted(
                java.util.Comparator.comparingInt((String u) -> d.getInt(k + "members." + u))
                    .reversed())
            .map(
                u ->
                    "*".repeat(Math.max(0, d.getInt(k + "members." + u) - 1))
                        + d.getString("players." + u + ".name"))
            .toList();
    say(
        p,
        "Faction",
        "&b"
            + display(t)
            + " &7• "
            + size(t)
            + " members • "
            + d.getInt(k + "points")
            + " points\n&7DTR &f"
            + String.format(Locale.ROOT, "%.2f", d.getDouble(k + "dtr"))
            + (raid(t) ? " &cRaidable" : "")
            + " &7• Freeze "
            + fmt(left(k + "freeze"))
            + " • $"
            + d.getInt(k + "balance")
            + " • "
            + d.getInt(k + "lives")
            + " lives\n&7Home "
            + xyz(d.getLocation(k + "home"))
            + " • "
            + String.join(", ", members)
            + "\n&7Allies "
            + d.getStringList(k + "allies")
            + " • "
            + d.getString(k + "announcement", ""));
  }

  private final Map<String, Long> deadlines = new HashMap<>();

  static int chunkMin(int block) {
    return Math.floorDiv(block, 16) * 16;
  }

  static boolean clearOfRoad(Box plot, Box road) {
    if (!road.world.equals(plot.world)) return true;
    long dx = Math.max(0L, Math.max((long) road.x - plot.X, (long) plot.x - road.X));
    long dz = Math.max(0L, Math.max((long) road.z - plot.Z, (long) plot.z - road.Z));
    return dx >= 100 || dz >= 100 || dx * dx + dz * dz >= 10000;
  }

  boolean isClaimTool(ItemStack item) {
    String key = tag(item);
    return key.startsWith("claim:") || key.startsWith("chunk:");
  }

  void clearTools(Player p) {
    deadlines.remove(id(p));
    var inv = p.getInventory();
    for (int i = 0; i < inv.getSize(); i++) if (isClaimTool(inv.getItem(i))) inv.setItem(i, null);
    if (isClaimTool(p.getItemOnCursor())) p.setItemOnCursor(null);
  }

  @EventHandler
  void dropTool(PlayerDropItemEvent e) {
    if (!isClaimTool(e.getItemDrop().getItemStack())) return;
    e.getItemDrop().remove();
    w.preview.discard(e.getPlayer());
  }

  @EventHandler
  void protectTool(org.bukkit.event.player.PlayerInteractEntityEvent e) {
    if (isClaimTool(e.getPlayer().getInventory().getItem(e.getHand()))) e.setCancelled(true);
  }

  @EventHandler
  void protectStand(org.bukkit.event.player.PlayerArmorStandManipulateEvent e) {
    if (isClaimTool(e.getPlayerItem())) e.setCancelled(true);
  }

  @EventHandler
  void swapTool(org.bukkit.event.player.PlayerSwapHandItemsEvent e) {
    if (isClaimTool(e.getOffHandItem())) e.setCancelled(true);
  }

  @EventHandler(priority = org.bukkit.event.EventPriority.HIGHEST)
  void transferTool(InventoryClickEvent e) {
    var p = e.getWhoClicked();
    int slot = e.getHotbarButton();
    if (!(isClaimTool(e.getCurrentItem())
        || isClaimTool(e.getCursor())
        || slot >= 0 && isClaimTool(p.getInventory().getItem(slot))
        || e.getClick() == org.bukkit.event.inventory.ClickType.SWAP_OFFHAND
            && isClaimTool(p.getInventory().getItemInOffHand()))) return;
    if (e.getView().getType() != InventoryType.CRAFTING
        || e.getClickedInventory() != p.getInventory()
        || e.getSlot() == 40
        || e.getClick() == org.bukkit.event.inventory.ClickType.SWAP_OFFHAND
        || e.getClick().isCreativeAction()
        || e.getAction().name().contains("BUNDLE")) e.setCancelled(true);
  }

  @EventHandler
  void dragTool(InventoryDragEvent e) {
    if (isClaimTool(e.getOldCursor())
        || e.getNewItems().values().stream().anyMatch(this::isClaimTool)) e.setCancelled(true);
  }

  @EventHandler
  void hopper(org.bukkit.event.inventory.InventoryMoveItemEvent e) {
    if (isClaimTool(e.getItem())) e.setCancelled(true);
  }

  @EventHandler
  void hopperDrop(org.bukkit.event.inventory.InventoryPickupItemEvent e) {
    if (isClaimTool(e.getItem().getItemStack())) e.setCancelled(true);
  }

  @EventHandler
  void storeTool(org.bukkit.event.inventory.InventoryOpenEvent e) {
    if (e.getPlayer() instanceof Player p && isClaimTool(p.getItemOnCursor())) e.setCancelled(true);
  }

  void finishClaim(Player p, String t, boolean chunk) {
    check(!w.social.locked(p) && !w.duels.playing(p), "Claiming unavailable.");
    if (chunk) {
      var at = p.getLocation();
      Location start =
          new Location(
              at.getWorld(), chunkMin(at.getBlockX()), at.getBlockY(), chunkMin(at.getBlockZ()));
      selections.put(id(p), new Location[] {start, start.clone().add(15, 0, 15)});
    }
    buy(p, t);
    w.preview.discard(p);
  }

  void wand(Player p, String t) {
    if (!t.isEmpty()) {
      check(!w.social.locked(p) && !w.duels.playing(p), "Claiming unavailable.");
      w.preview.discard(p);
      var inv = p.getInventory();
      String rule = "&8&m" + " ".repeat(56) + "&r";
      direct(
          p,
          rule
              + "\n"
              + "&c&lClaim &7» &f/f claim chunk &7or right-click the Eye here.\n"
              + "&7Hoe &fLeft + right corners &7• &fShift-left to buy\n"
              + "&7Faction bank first, then your balance.\n"
              + "&7Stay &f100 blocks &7from the road • &f/f claim cancel\n"
              + rule);
      check(
          Arrays.stream(inv.getStorageContents())
                  .filter(i -> i == null || i.getType().isAir())
                  .count()
              >= 2,
          "Free two slots or use /f claim chunk.");
      deadlines.put(id(p), now() + 300);
      inv.addItem(
          mark(
              named(
                  Material.GOLDEN_HOE,
                  w.getConfig().getString("CLAIM_WAND.NAME"),
                  w.getConfig().getStringList("CLAIM_WAND.LORE").toArray(String[]::new)),
              "claim:" + t),
          mark(
              named(
                  Material.ENDER_EYE,
                  "&cClaim chunk",
                  "&7Right-click to buy the 16 × 16 chunk underfoot.",
                  "&7At least 100 blocks from the road."),
              "chunk:" + t));
      return;
    }
    say(p, "Faction", "Left and right click opposite corners.");
    give(
        p,
        mark(
            named(
                Material.GOLDEN_HOE,
                w.getConfig().getString("SELECTION_WAND.NAME"),
                w.getConfig().getStringList("SELECTION_WAND.LORE").toArray(String[]::new)),
            "select"));
  }

  @EventHandler
  void select(PlayerInteractEvent e) {
    Player p = e.getPlayer();
    String tool = tag(e.getItem());
    if (!tool.equals("select") && !tool.startsWith("claim:") && !tool.startsWith("chunk:")) return;
    e.setCancelled(true);
    if (e.getHand() != EquipmentSlot.HAND) return;
    if (w.social.locked(p)) return;
    boolean left = e.getAction().name().startsWith("LEFT");
    try {
      if (!tool.equals("select") && !deadlines.containsKey(id(p))) {
        w.preview.discard(p);
        return;
      }
      if (tool.startsWith("chunk:")) {
        if (e.getAction().name().startsWith("RIGHT")) finishClaim(p, tool.substring(6), true);
        return;
      }
      if (p.isSneaking() && left && tool.startsWith("claim:")) {
        finishClaim(p, tool.substring(6), false);
        return;
      }
      if (!e.hasBlock()) {
        if (!left) {
          w.preview.clear(p);
          selections.remove(id(p));
          say(p, "Faction", "Selection cleared.");
        }
        return;
      }
      var sel = selections.computeIfAbsent(id(p), k -> new Location[2]);
      sel[left ? 0 : 1] = e.getClickedBlock().getLocation();
      Bukkit.getScheduler()
          .runTask(
              w,
              () -> {
                if (p.isOnline() && selections.get(id(p)) == sel) w.preview.show(p, sel);
              });
      say(
          p,
          "Faction",
          "Corner "
              + (left ? 1 : 2)
              + " at "
              + xyz(sel[left ? 0 : 1])
              + (sel[0] != null && sel[1] != null ? " • $" + price(selection(p)) : ""));
    } catch (Denied ex) {
      say(p, "Claim", ex.getMessage());
    }
  }

  long price(Box b) {
    return (long) Math.ceil(b.area() * val("FACTION_CLAIM.CLAIM_PRICE_PER_BLOCK"));
  }

  static boolean personalCharge(long cost, int bank, double player) {
    check(cost >= 0 && cost <= Integer.MAX_VALUE, "Invalid claim price.");
    if (bank >= cost) return false;
    check(
        player >= cost,
        "This claim costs $"
            + cost
            + ". Your faction or personal balance must cover the full price. Retry after funding"
            + " either account.");
    return true;
  }

  void buy(Player p, String t) {
    check(
        keys("teams").contains(t)
            && (admin(p)
                || p.hasPermission("warden.f.admin")
                || party(p).equals(t) && rank(p) >= 2),
        "You cannot claim for that faction.");
    Box b = selection(p);
    String k = f(t);
    String opt = "FACTION_CLAIM.";
    boolean sys = system(t);
    String payment = "";
    boolean connected = d.getStringList(k + "claims").isEmpty();
    if (w.realm.crown != null && b.world.equals(w.realm.main.getName())) {
      boolean oldLand = false, here = false;
      for (var entry : claims.entrySet())
        if (t.equals(entry.getValue())) {
          oldLand |= entry.getKey().world.equals(w.realm.crown.getName());
          here |= entry.getKey().world.equals(b.world);
        }
      connected |= oldLand && !here;
    }
    for (var e : claims.entrySet()) {
      if (!sys
          && (e.getValue().equals("crown_road")
              || system(e.getValue()) && e.getValue().contains("road")))
        check(
            clearOfRoad(b, e.getKey()),
            "The entire claim must be at least 100 blocks from the road.");
      boolean own = t.equals(e.getValue());
      int gap =
          sys || own || on(opt + "CLAIM_BUFFER_IGNORE_ROADS") && e.getValue().contains("road")
              ? 0
              : cfg(opt + "CLAIM_BUFFER");
      check(!b.overlaps(e.getKey(), gap), "Overlaps another claim or its buffer.");
      connected |= own && b.adjacent(e.getKey());
    }
    if (!sys) {
      for (var area : w.mines.areas.values()) check(!area.overlaps(b, 0), "Public mine.");
      check(!raid(t), "Cannot claim while raidable.");
      int min = cfg(opt + "MIN_CLAIM_SIZE"), max = cfg(opt + "MAX_CLAIM_SIZE");
      check(
          Math.min(b.width(), b.depth()) >= min && Math.max(b.width(), b.depth()) <= max,
          "Sides must be " + min + "–" + max + " blocks.");
      int r = cfg("WARZONE_RADIUS." + dim(b.center().getWorld()));
      check(
          (b.center().getWorld() == w.realm.main
                  || b.center().getWorld() == w.realm.crown
                  || !b.overlaps(new Box(b.world, -r, 0, -r, r, 0, r), 0))
              && !border(selections.get(id(p))[0])
              && !border(selections.get(id(p))[1]),
          "Outside wilderness.");
      check(connected || !on(opt + "MUST_BE_CONNECTED"), "Claims must share an edge.");
      check(
          d.getStringList(k + "claims").size()
              < Math.min(cfg(opt + "MAX_CLAIMS"), size(t) * cfg(opt + "CLAIMS_PER_PLAYER")),
          "Claim limit reached.");
      long cost = price(b);
      int bank = d.getInt(k + "balance");
      boolean personal = personalCharge(cost, bank, bank < cost ? w.wallet.money(p) : 0);
      if (personal) w.wallet.adjust(p, -(int) cost);
      else add(k + "balance", -(int) cost);
      payment = " &7• &f$" + cost + " &7from " + (personal ? "your balance" : "the faction bank");
    }
    list(k + "claims", b.encode(), true);
    index();
    say(p, "Claim", "Land claimed for " + display(t) + payment + ".");
  }

  void unclaim(String t, Location l, boolean refund) {
    String k = f(t);
    for (String s : d.getStringList(k + "claims")) {
      Box b = Box.parse(s);
      if (l != null && !b.inside(l, false)) continue;
      list(k + "claims", s, false);
      claims.remove(b);
      Location h = d.getLocation(k + "home");
      if (h != null && b.inside(h, false)) d.set(k + "home", null);
      if (refund && !system(t))
        add(k + "balance", (int) (price(b) * val("FACTION_CLAIM.UNCLAIM_PRICE_MULTIPLIER")));
    }
    index();
  }

  void promote(String t, String u, String op, int authority) {
    String k = f(t) + "members.";
    int current = d.getInt(k + u);
    check(current > 0 && current < authority && current < 4, "Invalid member or rank.");
    if (op.equals("leader")) {
      check(authority >= 4, "Leader only.");
      for (String id : keys(f(t) + "members")) if (d.getInt(k + id) == 4) member(t, id, 3);
      member(t, u, 4);
    } else if (op.equals("kick")) member(t, u, 0);
    else {
      int next = current + (op.equals("promote") ? 1 : -1);
      check(next >= 1 && next < Math.min(4, authority), "Rank limit.");
      member(t, u, next);
    }
  }

  @Override
  boolean command(CommandSender s, String c, String[] a) {
    if (c.equals("endportal")) {
      permit(s, "endportal");
      Box region = selection(player(s));
      check(
          region.width() == 5 && region.depth() == 5 && region.y() == region.Y(),
          "Select opposite corners of a horizontal 5×5 portal frame.");
      World world = region.center().getWorld();
      for (int x = region.x() + 1; x < region.X(); x++)
        for (int z = region.z() + 1; z < region.Z(); z++) {
          Block b = world.getBlockAt(x, region.y(), z);
          check(
              b.isEmpty() || b.getType() == Material.END_PORTAL,
              "Clear the portal interior first.");
        }
      for (int i = 1; i <= 3; i++)
        for (int side : new int[] {0, 4})
          check(
              world.getBlockAt(region.x() + side, region.y(), region.z() + i).getType()
                      == Material.END_PORTAL_FRAME
                  && world.getBlockAt(region.x() + i, region.y(), region.z() + side).getType()
                      == Material.END_PORTAL_FRAME,
              "Missing portal frames.");
      for (int x = region.x() + 1; x < region.X(); x++)
        for (int z = region.z() + 1; z < region.Z(); z++)
          world.getBlockAt(x, region.y(), z).setType(Material.END_PORTAL, false);
      say(s, "Faction", "End portal activated.");
      return true;
    }
    if (c.equals("wand")) {
      permit(s, "events");
      wand(player(s), "");
      return true;
    }
    if (!Set.of("f", "fhome", "fstuck").contains(c)) return false;
    String op = c.equals("f") ? low(arg(a, 0)) : c.substring(1), x = arg(a, 1), y = arg(a, 2);
    op =
        switch (op) {
          case "i" -> "invite";
          case "j" -> "join";
          case "d" -> "deposit";
          case "w" -> "withdraw";
          case "l" -> "list";
          case "h" -> "home";
          case "m" -> "map";
          default -> op;
        };
    String t = s instanceof Player p ? party(p) : "", k = f(t);
    final boolean top = op.equals("top"), systems = op.equals("systemlist");
    if (op.isEmpty() || op.equals("help")) {
      String[] pages = {
        "&bMembership\n"
            + "&7/f create <name>  •  invite <player>  •  join <team>\n"
            + "&7/f leave  •  kick  •  leader  •  promote  •  demote\n"
            + "&7/f uninvite  •  open  •  rename  •  disband",
        "&bTerritory and banking\n"
            + "&7/f claim [chunk]  •  unclaim  •  unclaimall  •  map\n"
            + "&7/f sethome  •  home  •  stuck  •  deposit  •  withdraw\n"
            + "&7/f lives  •  livesdeposit  •  liveswithdraw  •  livesrevive",
        "&bDiplomacy\n"
            + "&7/f show [team]  •  list  •  top  •  announcement\n"
            + "&7/f ally  •  unally  •  chat [faction|ally|public]",
        "&cAdministration\n&7" + ADMIN
      };
      int max = admin(s) || s.hasPermission("warden.f.admin") ? 4 : 3;
      int page = x.isEmpty() ? 1 : num(x, 1, max);
      say(
          s,
          "Faction",
          pages[page - 1] + "\n&8──── &7/f help <1–" + max + ">  •  Page " + page + "/" + max);
      return true;
    }
    if (Set.of("top", "list", "systemlist").contains(op)) {
      say(
          s,
          "Faction",
          keys("teams").stream()
              .filter(n -> system(n) == systems)
              .sorted(
                  java.util.Comparator.comparingInt(
                          (String n) -> top ? d.getInt(f(n) + "points") : size(n))
                      .reversed())
              .map(n -> display(n) + " (" + (top ? d.getInt(f(n) + "points") : size(n)) + ")")
              .collect(Collectors.joining(", ", "Factions • ", "")));
      return true;
    }
    if (Set.of("show", "who", "info", "s").contains(op) || op.equals("lives") && !x.isEmpty()) {
      String target =
          !x.isEmpty()
              ? resolve(x)
              : t.isEmpty() && s instanceof Player viewer ? at(viewer.getLocation()) : t;
      if (x.isEmpty()
          && s instanceof Player viewer
          && w.preview.inspecting.containsKey(viewer.getUniqueId())) {
        w.preview.clear(viewer);
        say(viewer, "Claim", "Claim glass hidden.");
        return true;
      }
      check(!target.isEmpty(), "Stand in a claim or use /f show <faction>.");
      show(s, target);
      if (s instanceof Player viewer && !op.equals("lives")) w.preview.claims(viewer, target);
      return true;
    }
    if (Arrays.asList(ADMIN.split(" ")).contains(op)) {
      permit(s, "f.admin");
      switch (op) {
        case "save" -> w.save();
        case "chatspy" -> say(s, "Faction", "Chat spy " + flip(user(player(s)) + "chatspy"));
        case "systemcreate" -> create(x, null);
        case "systemrename" -> {
          String n = resolve(x);
          check(system(n), "System only.");
          rename(n, y);
        }
        case "claimfor" -> wand(player(s), resolve(x));
        case "removeclaim" -> {
          Location l = player(s).getLocation();
          unclaim(at(l), l, false);
        }
        case "forcejoin" -> {
          Player p = y.isBlank() ? player(s) : online(y);
          check(party(p).isEmpty() && !system(resolve(x)), "Player must be factionless.");
          member(resolve(x), id(p), 1);
        }
        case "forcepromote", "forcedemote", "forceleader", "forcekick" ->
            promote(resolvePlayer(x), uid(find(x)), op.substring(5), 5);
        default -> {
          String n = resolve(x), path = f(n);
          switch (op) {
            case "clearclaims" -> unclaim(n, null, false);
            case "remove" -> remove(n);
            case "safezone", "deathban" -> {
              check(system(n), "System only.");
              say(s, "Faction", op + " " + flip(path + op));
            }
            case "color" -> {
              check(y.matches("&[0-9a-f]"), "Use & followed by a color code.");
              d.set(path + "color", y);
            }
            case "setdtr" -> {
              double v = Double.parseDouble(y);
              check(Double.isFinite(v), "Invalid DTR.");
              d.set(path + "dtr", v);
            }
            case "setfreeze" -> timer(path + "freeze", y.equals("0") ? 0 : time(y));
            case "setbalance", "setlives" -> d.set(path + op.substring(3), num(y, 0, 100000000));
          }
        }
      }
      say(s, "Faction", "Faction administration complete.");
      return true;
    }
    Player p = player(s);
    String u = user(p);
    switch (op) {
      case "create" -> {
        check(t.isEmpty(), "Leave your faction first.");
        ready(u + "create");
        create(x, p);
        timer(u + "create", cfg("FACTION_CREATE_COOLDOWN"));
        return true;
      }
      case "join" -> {
        String n = resolve(x), q = f(n);
        check(
            t.isEmpty() && !system(n) && size(n) < cfg("FACTION_PLAYER.FACTION_LIMIT"),
            "Cannot join.");
        check(
            d.getBoolean(q + "open") || d.getStringList(q + "invites").contains(id(p)),
            "Invitation required.");
        check(on("FACTION_PLAYER.JOIN_WHILE_FROZEN") || left(q + "freeze") == 0, "Frozen.");
        member(n, id(p), 1);
        list(q + "invites", id(p), false);
        show(p, n);
        return true;
      }
      case "map" -> {
        int radius = cfg("FACTION_MAP_RADIUS");
        Location l = p.getLocation();
        List<String> lines = new ArrayList<>();
        claims.forEach(
            (b, n) -> {
              if (b.overlaps(Box.of(l, l), radius))
                lines.add(display(n) + " [" + b.x + "," + b.z + " → " + b.X + "," + b.Z + "]");
            });
        say(p, "Faction", territory(l) + " • " + String.join(" | ", lines));
        return true;
      }
      case "stuck" -> {
        Location l = p.getLocation();
        check(
            !at(l).isEmpty() && !system(at(l)) && !at(l).equals(t), "Use inside enemy territory.");
        for (int i = 1; i <= 128; i++)
          for (int[] v : new int[][] {{i, 0}, {-i, 0}, {0, i}, {0, -i}}) {
            Location b = l.clone().add(v[0], 0, v[1]);
            if (at(b).isEmpty() && !border(b)) {
              b.setY(b.getWorld().getHighestBlockYAt(b) + 1);
              if (b.clone().subtract(0, 1, 0).getBlock().getType().isSolid()) {
                w.combat.wait(p, b, cfg("STUCK_WARMUP"), "stuck");
                return true;
              }
            }
          }
        throw new Denied("No safe exit found.");
      }
    }
    if (op.equals("claim") && x.equalsIgnoreCase("cancel")) {
      w.preview.discard(p);
      say(p, "Faction", "Claim cancelled.");
      return true;
    }
    if (op.equals("claim") && (t.isEmpty() || rank(p) < 2)) w.preview.discard(p);
    check(!t.isEmpty(), "Join or create a faction first.");
    int r = rank(p);
    boolean frozen = left(k + "freeze") > 0;
    switch (op) {
      case "home" ->
          w.combat.wait(
              p, loc(d.getLocation(k + "home")), cfg("HOME_WARMUP." + dim(p.getWorld())), "home");
      case "chat", "c" -> {
        String mode = x.isEmpty() ? (d.contains(u + "chat") ? "p" : "f") : low(x);
        d.set(u + "chat", mode.startsWith("a") ? "ally" : mode.startsWith("f") ? "faction" : null);
        say(p, "Faction", "Channel " + d.getString(u + "chat", "public"));
        return true;
      }
      case "leave" -> {
        check(
            r < 4
                && (!frozen || on("FACTION_PLAYER.LEAVE_WHILE_FROZEN"))
                && (on("FACTION_PLAYER.LEAVE_WHILE_IN_OWN_CLAIM")
                    || !at(p.getLocation()).equals(t)),
            "Cannot leave here or while leader/frozen.");
        member(t, id(p), 0);
      }
      case "lives" -> say(p, "Faction", "Faction lives " + d.getInt(k + "lives"));
      case "deposit", "withdraw", "livesdeposit", "liveswithdraw" -> {
        boolean put = op.endsWith("deposit");
        check(put || r >= 3, "Co-leader required.");
        String field = op.startsWith("lives") ? "lives" : "balance";
        String from = (put ? u : k) + field;
        if (field.equals("balance")) w.wallet.faction(p, k, put, x);
        else
          change(
              d,
              from,
              (put ? k : u) + field,
              x.equalsIgnoreCase("all") ? d.getInt(from) : amount(x),
              cfg("MAX_BALANCE"));
        say(p, "Faction", "Faction " + field + " " + d.getInt(k + field));
      }
      default -> {
        check(r >= 2, "Captain required.");
        switch (op) {
          case "claim" -> {
            switch (low(x)) {
              case "chunk" -> finishClaim(p, t, true);
              case "confirm" -> finishClaim(p, t, false);
              case "" -> wand(p, t);
              default -> throw new Denied("Use /f claim [chunk|confirm|cancel].");
            }
          }
          case "invite", "uninvite", "deinvite" -> {
            String target = find(x);
            list(k + "invites", uid(target), op.equals("invite"));
            Player q = Bukkit.getPlayerExact(x);
            if (q != null && op.equals("invite")) say(q, "Faction", "Join with &b/f join " + t);
          }
          case "sethome" -> {
            check(t.equals(at(p.getLocation())), "Stand in your claim.");
            d.set(k + "home", p.getLocation());
          }
          case "announcement" -> d.set(k + "announcement", join(a, 1));
          case "kick", "leader", "demote", "promote" -> promote(t, uid(find(x)), op, r);
          default -> {
            check(r >= 3, "Co-leader required.");
            switch (op) {
              case "livesrevive" -> {
                check(
                    resolvePlayer(x).equals(t) && d.getInt(k + "lives") > 0,
                    "Member and faction life required.");
                w.combat.revive(find(x));
                add(k + "lives", -1);
              }
              case "open" -> say(p, "Faction", "Open " + flip(k + "open"));
              case "disband" -> {
                check(
                    r == 4 && (!frozen || on("FACTION_PLAYER.DISBAND_WHILE_FROZEN")),
                    "Cannot disband.");
                remove(t);
                all("Faction", t + " disbanded.");
              }
              case "unclaim", "unclaimall" -> {
                check(!frozen || on("FACTION_PLAYER.UNCLAIM_WHILE_FROZEN"), "Frozen.");
                check(op.endsWith("all") || t.equals(at(p.getLocation())), "Outside claim.");
                unclaim(t, op.endsWith("all") ? null : p.getLocation(), true);
              }
              case "rename" -> {
                check(r == 4, "Leader only.");
                ready(u + "rename");
                rename(t, x);
                timer(u + "rename", cfg("FACTION_RENAME_COOLDOWN"));
              }
              case "ally", "unally" -> {
                String n = resolve(x);
                check(!t.equals(n) && !system(n), "Invalid ally.");
                String other = f(n);
                boolean ally = op.equals("ally");
                int limit = cfg("FACTION_MAX_ALLIES");
                if (ally) {
                  check(
                      limit < 0
                          || d.getStringList(k + "allies").size() < limit
                              && d.getStringList(other + "allies").size() < limit,
                      "Ally limit.");
                  if (!d.getStringList(other + "offers").contains(t)) {
                    list(k + "offers", n, true);
                    say(p, "Faction", "Alliance requested.");
                    return true;
                  }
                }
                list(k + "allies", n, ally);
                list(other + "allies", t, ally);
                list(k + "offers", n, false);
                list(other + "offers", t, false);
              }
              default -> throw new Denied("/f help");
            }
          }
        }
      }
    }
    if (!Set.of(
            "home", "deposit", "withdraw", "claim", "show", "map", "create", "help", "list", "top")
        .contains(op)) say(p, "Faction", "&a" + Panel.pretty(op) + " &7completed.");
    return true;
  }

  String resolvePlayer(String n) {
    String t = d.getString(find(n) + "team", "");
    check(!t.isEmpty(), "No faction.");
    return t;
  }

  int seconds;

  @Override
  void tick() {
    if (!deadlines.isEmpty())
      for (Player p : Bukkit.getOnlinePlayers())
        if (deadlines.getOrDefault(id(p), Long.MAX_VALUE) <= now()) {
          w.preview.discard(p);
          say(p, "Faction", "Claim expired. Use /f claim to start again.");
        }
    if (++seconds % 60 == 0)
      for (String t : keys("teams"))
        if (!system(t) && left(f(t) + "freeze") == 0) {
          String k = f(t) + "dtr";
          d.set(
              k,
              Math.min(
                  max(t),
                  Math.round((d.getDouble(k) + val("FACTION_DTR.REGEN_PER_MINUTE")) * 1000)
                      / 1000d));
        }
  }
}
