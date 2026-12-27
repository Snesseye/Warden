package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;

import io.github.snesseye.warden.Panel.Screen;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Container;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

final class Rewards extends Base {
  record Prize(ItemStack item, int weight) {}

  final NamespacedKey dropKey;

  Rewards(Warden w) {
    super(w);
    dropKey = new NamespacedKey(w, "envoy");
    if (!d.contains("airdrop.next")) schedule();
  }

  static void validatePool(List<?> entries) {
    validatePool(entries, name -> mat(name).getMaxStackSize());
  }

  static void validatePool(List<?> entries, java.util.function.ToIntFunction<String> stackSize) {
    check(!entries.isEmpty() && entries.size() <= 45, "Provide 1–45 rewards.");
    for (Object line : entries) {
      String[] parts = line.toString().trim().split(" +");
      check(parts.length == 3, "Use ITEM quantity weight.");
      if (parts[0].startsWith("@")) {
        String token = parts[0].substring(1);
        if (!HarborLoot.catalog.containsKey(token) && !Relics.TOKENS.contains(token))
          Items.slot(basePart(token));
        num(parts[1], 1, 1);
      } else num(parts[1], 1, stackSize.applyAsInt(parts[0]));
      num(parts[2], 1, 100000);
    }
  }

  static String basePart(String token) {
    if (!token.startsWith("ELITE_")) return token;
    String part = token.substring(6);
    check(part.equals("BOW") || Items.ARMOR.contains(part), "Choose elite armor or bow.");
    return part;
  }

  ItemStack prizePart(String token) {
    if (Relics.TOKENS.contains(token)) return w.relics.make(token);
    if (HarborLoot.catalog.containsKey(token)) return HarborLoot.catalog.get(token).make();
    String part = basePart(token);
    ItemStack item = w.items.part(part);
    if (!part.equals(token)) {
      if (part.equals("BOW")) {
        item.addUnsafeEnchantment(Items.ench("power"), 4);
        item.addUnsafeEnchantment(Items.ench("flame"), 1);
      } else item.addUnsafeEnchantment(Items.ench("protection"), 3);
    }
    return item;
  }

  static boolean crateBlock(Material m) {
    return switch (m) {
      case CHEST, TRAPPED_CHEST, ENDER_CHEST, BARREL, BEACON, SHULKER_BOX -> true;
      default -> m.name().endsWith("_SHULKER_BOX");
    };
  }

  Material blockType(String n) {
    var m = mat(w.getConfig().getString(crate(n) + "BLOCK", "CHEST"));
    check(crateBlock(m), "Unsupported crate block.");
    return m;
  }

  void won(Player p, String name, ItemStack reward) {
    var meta = reward.getItemMeta();
    String caption =
        meta != null && meta.hasDisplayName()
            ? org.bukkit.ChatColor.stripColor(meta.getDisplayName())
            : Items.label(reward);
    String message = "&cYou won &f" + reward.getAmount() + " × " + caption;
    p.sendTitle(
        color(message), color("&c" + org.bukkit.ChatColor.stripColor(color(name))), 5, 45, 10);
    direct(p, name + " &8» " + message);
  }

  Set<String> types() {
    return keys(w.getConfig(), "CRATES.TYPES");
  }

  String crate(String n) {
    check(types().contains(n), "Unknown crate.");
    return "CRATES.TYPES." + n + ".";
  }

  List<Prize> prizes(String n) {
    var entries = w.getConfig().getStringList(crate(n) + "REWARDS");
    validatePool(entries);
    List<Prize> out = new ArrayList<>();
    for (String line : entries) {
      String[] a = line.trim().split(" +");
      ItemStack item =
          a[0].startsWith("@")
              ? prizePart(a[0].substring(1))
              : new ItemStack(mat(a[0]), Integer.parseInt(a[1]));
      out.add(new Prize(item, Integer.parseInt(a[2])));
    }
    return out;
  }

  ItemStack roll(String n) {
    List<Prize> pool = prizes(n);
    int roll = ThreadLocalRandom.current().nextInt(pool.stream().mapToInt(Prize::weight).sum());
    for (Prize r : pool) if ((roll -= r.weight) < 0) return r.item.clone();
    throw new IllegalStateException();
  }

  String title(String n) {
    return w.getConfig().getString(crate(n) + "NAME", n);
  }

  ItemStack key(String n, int count) {
    ItemStack key =
        mark(
            named(
                Material.TRIPWIRE_HOOK,
                title(n) + " &fKey",
                "&7Use in /crate or at a matching crate."),
            "key:" + n);
    key.setAmount(count);
    return key;
  }

  void distribute(Player p, String n, int number) {
    give(p, key(n, number));
    prize(p, title(n), number + " × Crate key");
  }

  CrateStyle style(String n) {
    return CrateStyle.of(n, w.getConfig().getString(crate(n) + "STYLE"));
  }

  void open(Player p, String n) {
    open(p, n, p.getLocation().add(0, .8, 0));
  }

  void open(Player p, String n, Location source) {
    check(on("CRATES.ENABLED") && !w.social.locked(p) && !tagged(p), "Crates unavailable.");
    ItemStack reward = roll(n);
    var inv = p.getInventory();
    for (int i = 0; i < 36; i++) {
      ItemStack k = inv.getItem(i);
      if (!tag(k).equals("key:" + n)) continue;
      check(inv.firstEmpty() >= 0 || k.getAmount() == 1, "Free one slot first.");
      if (k.getAmount() == 1) inv.setItem(i, null);
      else k.setAmount(k.getAmount() - 1);
      give(p, reward);
      style(n).award(w, p, source, on("CRATES.PARTICLES"), !d.getBoolean(user(p) + "off.sounds"));
      won(p, title(n), reward);
      return;
    }
    throw new Denied("You need a " + n + " key.");
  }

  void preview(Player p, String n) {
    String mode = w.items.mode();
    List<Prize> pool = prizes(n);
    var theme = style(n);
    int rows = theme.rows(pool.size());
    var slots = theme.slots(pool.size());
    Screen m = new Screen(title(n), rows);
    int total = pool.stream().mapToInt(Prize::weight).sum(), i = 0;
    for (var prize : pool) {
      var item = prize.item;
      var meta = item.getItemMeta();
      List<String> details = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
      details.add(
          color(String.format(Locale.ROOT, "&7Chance &f%.2f%%", 100d * prize.weight / total)));
      meta.setLore(details);
      item.setItemMeta(meta);
      m.inv.setItem(slots.get(i++), item);
    }
    m.button(
        rows * 9 - 5,
        Material.TRIPWIRE_HOOK,
        "Use one key",
        () -> {
          check(mode.equals(w.items.mode()), "Mode changed. Reopen this preview.");
          open(p, n);
          p.closeInventory();
        });
    m.navigate(p, "crate:" + n, () -> preview(p, n));
  }

  static int previewRows(int count) {
    return Math.min(6, 2 + Math.ceilDiv(count, 7));
  }

  // The normal bordered layout fits 28. Larger custom pools still fit on one screen.
  static int previewSlot(int index, int total) {
    if (total <= 28) return Panel.centered(index, total);
    int rows = Math.ceilDiv(total, 9);
    int base = total / rows, extra = total % rows;
    for (int r = 0; r < rows; r++) {
      int n = base + (r < extra ? 1 : 0);
      if (index < n)
        return 9 * (r + 5 - rows) + (9 - n) / 2 + index + (n % 2 == 0 && index >= n / 2 ? 1 : 0);
      index -= n;
    }
    throw new IllegalArgumentException();
  }

  void catalog(Player p, int page) {
    check(staff(p) || Panel.trusted(p), lang("NO_PERMISSION"));
    List<ItemStack> goods = new ArrayList<>();
    for (String token : Relics.TOKENS.stream().sorted().toList()) goods.add(w.relics.make(token));
    for (var item : HarborLoot.catalog.values()) goods.add(item.make());
    for (String n : types()) {
      goods.add(key(n, 1));
      for (Prize entry : prizes(n))
        if (goods.stream().noneMatch(entry.item::equals)) goods.add(entry.item.clone());
    }
    goods.add(w.market.dart());
    goods.add(
        mark(
            named(Material.FIREWORK_ROCKET, "&cEnvoy flare", "&7Right-click to start an envoy."),
            "flare"));
    var visible = goods.stream().skip(page * 28L).limit(28).toList();
    var m =
        new Screen("Special items  ·  " + (page + 1) + " / " + Math.ceilDiv(goods.size(), 28), 6);
    int slot = 0;
    for (ItemStack item : visible) {
      var icon = item.clone();
      var meta = icon.getItemMeta();
      var lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<String>();
      lore.add(color("&aClick to take &f×" + item.getAmount()));
      meta.setLore(lore);
      icon.setItemMeta(meta);
      m.action(
          Panel.centered(slot++, visible.size()),
          icon,
          click -> {
            check(staff(p) || Panel.trusted(p), lang("NO_PERMISSION"));
            check(
                !w.social.locked(p) && !w.duels.playing(p) && !tagged(p),
                "Leave Observe, combat or your duel first.");
            check(p.getInventory().firstEmpty() >= 0, "Free an inventory slot first.");
            give(p, item.clone());
            w.getLogger()
                .info(
                    p.getName()
                        + " took "
                        + item.getAmount()
                        + "x "
                        + item.getType()
                        + " from Special items");
          });
    }
    if (page > 0) m.button(48, Material.ARROW, "Previous", () -> catalog(p, page - 1));
    if ((page + 1) * 28 < goods.size())
      m.button(50, Material.ARROW, "Next", () -> catalog(p, page + 1));
    m.navigate(p, "special-items", () -> catalog(p, page));
  }

  void menu(Player p, boolean manage) {
    if (manage) permit(p, "configure");
    menu(p, manage, 0);
  }

  void menu(Player p, boolean manage, int page) {
    if (manage) permit(p, "configure");
    Screen m = new Screen("Crates & envoys", manage ? 5 : 4);
    int slot = 0;
    var pageTypes = types().stream().skip(page * 7L).limit(7).toList();
    for (String type : pageTypes) {
      m.action(
          Panel.centered(slot++, pageTypes.size()),
          named(blockType(type), title(type), "&cLEFT CLICK &7= OPEN", "&cRIGHT CLICK &7= VIEW"),
          click -> {
            if (click.isRightClick()) preview(p, type);
            else {
              open(p, type);
              p.closeInventory();
            }
          });
    }
    if (page > 0) m.button(19, Material.ARROW, "Previous", () -> menu(p, manage, page - 1));
    if (types().size() > (page + 1) * 7)
      m.button(20, Material.ARROW, "Next", () -> menu(p, manage, page + 1));
    m.button(
        21,
        Material.COMPASS,
        "Envoy locations",
        () -> info(p),
        "&7"
            + (left("airdrop.until") > 0
                ? "Active • " + fmt(left("airdrop.until"))
                : "Next • " + fmt(left("airdrop.next"))));
    if (manage) {
      m.button(
          23,
          Material.TRIPWIRE_HOOK,
          "Give keys",
          () ->
              w.panel.prompt(
                  p,
                  "Player, crate type and amount • Alex basic 1",
                  s -> w.panel.command(p, "crate", "key " + s),
                  () -> menu(p, true)));
      m.button(
          25,
          Material.BARREL,
          "Bind crate block",
          () ->
              w.panel.choose(
                  p,
                  "Crate type",
                  new ArrayList<>(types()),
                  Material.CHEST,
                  0,
                  n -> w.panel.command(p, "crate", "bind " + n),
                  () -> menu(p, true)),
          "&7Right-click to unlink instead.");
      m.action(
          25,
          m.inv.getItem(25),
          click -> {
            if (click.isRightClick()) w.panel.command(p, "crate", "unbind");
            else
              w.panel.choose(
                  p,
                  "Crate type",
                  new ArrayList<>(types()),
                  Material.CHEST,
                  0,
                  n -> w.panel.command(p, "crate", "bind " + n),
                  () -> menu(p, true));
          });
      m.button(
          28,
          Material.BOOK,
          "Edit reward pools",
          () -> w.panel.browse(p, "config", "CRATES", 0, () -> menu(p, true)));
      m.action(
          30,
          named(
              Material.BEACON,
              "&fEnvoy point",
              "&7Look at a solid floor block.",
              "&aLeft to add &8• &cRight to remove"),
          click -> w.panel.command(p, "envoy", click.isRightClick() ? "remove" : "add"));
      m.button(
          32,
          Material.REDSTONE_TORCH,
          left("airdrop.until") > 0 ? "Stop envoy" : "Start envoy",
          () -> w.panel.command(p, "envoy", left("airdrop.until") > 0 ? "stop" : "start"));
      m.button(
          34,
          Material.COMPARATOR,
          "Envoy settings",
          () -> w.panel.browse(p, "config", "ENVOY", 0, () -> menu(p, true)));
    }
    m.navigate(p, "crates", () -> menu(p, manage, page));
  }

  void info(CommandSender s) {
    if (s instanceof Player p) p.closeInventory();
    String active =
        left("airdrop.until") > 0
            ? "Active for " + fmt(left("airdrop.until"))
            : "Next in " + fmt(left("airdrop.next"));
    say(s, "Crates", "&bEnvoy &7• " + active + " • " + keys("airdrop.live").size() + " left");
    for (String key : keys("airdrop.live"))
      say(s, "Crates", xyz(d.getLocation("airdrop.live." + key)));
  }

  void schedule() {
    timer("airdrop.next", Math.max(30, cfg("ENVOY.INTERVAL")));
  }

  String tier() {
    List<String> entries = w.getConfig().getStringList("ENVOY.TIERS");
    int total = 0;
    Map<String, Integer> weights = new LinkedHashMap<>();
    for (String line : entries) {
      String[] a = line.trim().split(" +");
      check(a.length == 2, "Use crate name and weight.");
      prizes(a[0]);
      int n = num(a[1], 1, 10000);
      weights.merge(a[0], n, Integer::sum);
      total += n;
    }
    check(total > 0, "No envoy tiers.");
    int draw = ThreadLocalRandom.current().nextInt(total);
    for (var e : weights.entrySet()) if ((draw -= e.getValue()) < 0) return e.getKey();
    throw new Denied("Invalid tier settings.");
  }

  String drop(Block b) {
    if (b.getType() != Material.BARREL || !(b.getState() instanceof Barrel barrel)) return "";
    return barrel.getPersistentDataContainer().getOrDefault(dropKey, PersistentDataType.STRING, "");
  }

  // Reserve distant drops without blocking the main thread to generate terrain.
  boolean loaded(Location l) {
    return l != null && l.getWorld().isChunkLoaded(l.getBlockX() >> 4, l.getBlockZ() >> 4);
  }

  boolean placeDrop(Location l, String type) {
    Block b = l.getBlock();
    if (!b.isEmpty() && drop(b).isEmpty()
        || !b.getRelative(BlockFace.DOWN).getType().isSolid()
        || !types().contains(type)) return false;
    b.setType(Material.BARREL, false);
    Barrel barrel = (Barrel) b.getState();
    barrel.getPersistentDataContainer().set(dropKey, PersistentDataType.STRING, type);
    barrel.setCustomName(color(title(type)));
    barrel.update(true, false);
    return true;
  }

  void remove(String key) {
    String path = "airdrop.live." + key;
    Location l = d.getLocation(path);
    if (l != null) {
      if (!loaded(l)) {
        if (!d.contains("airdrop.pending." + key)) d.set("airdrop.cleanup." + key, l);
      } else if (!drop(l.getBlock()).isEmpty()) l.getBlock().setType(Material.AIR, false);
    }
    d.set("airdrop.pending." + key, null);
    d.set(path, null);
  }

  void reconcile() {
    for (String key : keys("airdrop.cleanup")) {
      Location l = d.getLocation("airdrop.cleanup." + key);
      if (!loaded(l)) continue;
      if (!drop(l.getBlock()).isEmpty()) l.getBlock().setType(Material.AIR, false);
      d.set("airdrop.cleanup." + key, null);
    }
    if (left("airdrop.until") <= 0) return;
    for (String key : keys("airdrop.pending")) {
      Location l = d.getLocation("airdrop.live." + key);
      if (!loaded(l)) continue;
      if (!placeDrop(l, d.getString("airdrop.pending." + key))) remove(key);
      d.set("airdrop.pending." + key, null);
    }
    if (keys("airdrop.live").isEmpty()) finish();
  }

  void finish() {
    for (String key : keys("airdrop.live")) remove(key);
    d.set("airdrop.until", null);
    schedule();
    all("Envoy", "Supply drops ended.");
  }

  void start() {
    check(
        on("ENVOY.ENABLED") && !d.contains("airdrop.until"), "Envoy disabled or already running.");
    var points = new ArrayList<>(keys("airdrop.points"));
    Collections.shuffle(points);
    int count = 0;
    for (String key : points) {
      if (count >= cfg("ENVOY.MAX_CRATES")) break;
      Location l = d.getLocation("airdrop.points." + key);
      if (l == null) continue;
      String type = tier();
      if (loaded(l)) {
        if (!placeDrop(l, type)) continue;
        d.set("airdrop.cleanup." + key, null);
      } else d.set("airdrop.pending." + key, type);
      d.set("airdrop.live." + key, l);
      count++;
    }
    check(count > 0, "Add a clear drop point with /envoy add.");
    timer("airdrop.until", Math.max(10, cfg("ENVOY.DURATION")));
    w.save();
    all("Envoy", "&f" + count + " supply drops landed. &b/envoy");
  }

  final Map<String, org.bukkit.entity.TextDisplay> labels = new LinkedHashMap<>();

  record DisplaySite(Location center, CrateStyle style) {}

  final List<DisplaySite> visible = new ArrayList<>();
  int frame;

  void animate() {
    if (visible.isEmpty() || !on("CRATES.PARTICLES") || !on("CRATES.ENABLED")) return;
    frame = (frame + 1) % 24000;
    for (var site : visible) {
      var at = site.center;
      var world = at.getWorld();
      if (world != null && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4))
        site.style.ambient(at, frame);
    }
  }

  void visuals() {
    visible.clear();
    var remaining = new java.util.HashSet<>(labels.keySet());
    if (on("CRATES.ENABLED"))
      for (String id : keys("crateBlocks")) {
        String[] parts = id.split("_");
        if (parts.length != 4) continue;
        var world = Bukkit.getWorld(java.util.UUID.fromString(parts[0]));
        if (world == null) continue;
        int x = Integer.parseInt(parts[1]),
            y = Integer.parseInt(parts[2]),
            z = Integer.parseInt(parts[3]);
        if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
        Location at = new Location(world, x + .5, y + 1.25, z + .5);
        if (world.getPlayers().stream()
            .noneMatch(p -> p.getLocation().distanceSquared(at) < 48 * 48)) continue;
        String type = bound(world.getBlockAt(x, y, z));
        if (!types().contains(type)) continue;
        if (on("CRATES.PARTICLES"))
          visible.add(new DisplaySite(at.clone().subtract(0, .78, 0), style(type)));
        if (!on("CRATES.LABELS")) continue;
        remaining.remove(id);
        var tag = labels.get(id);
        if (tag == null || !tag.isValid()) {
          tag =
              world.spawn(
                  at,
                  org.bukkit.entity.TextDisplay.class,
                  t -> {
                    t.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
                    t.setShadowed(true);
                    t.setPersistent(false);
                    t.setInvulnerable(true);
                  });
          labels.put(id, tag);
        }
        String message =
            color(
                "&c&l"
                    + org.bukkit.ChatColor.stripColor(color(title(type)))
                    + "\n&cLEFT CLICK &7= OPEN\n&cRIGHT CLICK &7= VIEW");
        if (!message.equals(tag.getText())) tag.setText(message);
      }
    for (String id : remaining) labels.remove(id).remove();
  }

  @Override
  void tick() {
    reconcile();
    visuals();
    if (d.contains("airdrop.until")) {
      if (left("airdrop.until") == 0) {
        finish();
        return;
      }
      if (now() % 3 == 0)
        for (String key : keys("airdrop.live")) {
          Location l = d.getLocation("airdrop.live." + key);
          if (l != null && l.getWorld().isChunkLoaded(l.getBlockX() >> 4, l.getBlockZ() >> 4))
            l.getWorld()
                .spawnParticle(Particle.END_ROD, l.clone().add(.5, 1.2, .5), 12, .3, .55, .3, .03);
        }
    } else if (on("ENVOY.ENABLED")
        && cfg("ENVOY.INTERVAL") > 0
        && left("airdrop.next") == 0
        && Bukkit.getOnlinePlayers().size() >= cfg("ENVOY.MIN_PLAYERS")
        && !keys("airdrop.points").isEmpty()) {
      try {
        start();
      } catch (Denied e) {
        timer("airdrop.next", 60);
        w.getLogger().warning(e.getMessage());
      }
    }
  }

  String bound(Block b) {
    if (!crateBlock(b.getType())) return "";
    return d.getString("crateBlocks." + w.rules.blockId(b), "");
  }

  @EventHandler(priority = EventPriority.LOWEST)
  void use(PlayerInteractEvent e) {
    Player p = e.getPlayer();
    boolean leftClick = e.getAction() == org.bukkit.event.block.Action.LEFT_CLICK_BLOCK;
    if (!leftClick && !e.getAction().name().startsWith("RIGHT")) return;
    Block b = e.getClickedBlock();
    if (leftClick && (b == null || bound(b).isEmpty())) return;
    boolean flare = !leftClick && tag(e.getItem()).equals("flare");
    if (!flare && (b == null || bound(b).isEmpty() && drop(b).isEmpty())) return;
    e.setCancelled(true);
    if (e.getHand() != EquipmentSlot.HAND) return;
    w.panel.guard(
        p,
        () -> {
          check(!w.social.locked(p), "Unavailable.");
          if (flare) {
            start();
            e.getItem().setAmount(e.getItem().getAmount() - 1);
            return;
          }
          String n = drop(b);
          if (n.isEmpty()) {
            if (leftClick) open(p, bound(b), b.getLocation().add(.5, .8, .5));
            else preview(p, bound(b));
            return;
          }
          String key = w.rules.blockId(b);
          check(
              d.contains("airdrop.live." + key)
                  && !d.contains("airdrop.pending." + key)
                  && left("airdrop.until") > 0,
              "Envoy expired.");
          ready(user(p) + "envoy");
          check(p.getInventory().firstEmpty() >= 0, "Free one inventory slot.");
          ItemStack reward = roll(n);
          remove(key);
          give(p, reward);
          won(p, "&cEnvoy • " + title(n), reward);
          timer(user(p) + "envoy", cfg("ENVOY.PICKUP_DELAY"));
          all("Envoy", "&f" + p.getName() + " &7claimed a " + n + " drop.");
          if (keys("airdrop.live").isEmpty()) finish();
        });
  }

  boolean protect(Block b) {
    return !bound(b).isEmpty() || !drop(b).isEmpty();
  }

  @EventHandler
  void breakBlock(BlockBreakEvent e) {
    if (protect(e.getBlock())) e.setCancelled(true);
  }

  @EventHandler
  void explode(EntityExplodeEvent e) {
    e.blockList().removeIf(this::protect);
  }

  @EventHandler
  void explode(BlockExplodeEvent e) {
    e.blockList().removeIf(this::protect);
  }

  @EventHandler
  void hopper(InventoryMoveItemEvent e) {
    for (Inventory inv : List.of(e.getSource(), e.getDestination()))
      if (inv.getHolder() instanceof Container container && protect(container.getBlock()))
        e.setCancelled(true);
  }

  @Override
  boolean command(CommandSender s, String c, String[] a) {
    if (!Set.of("crate", "envoy").contains(c)) return false;
    String op = low(arg(a, 0)), n = low(arg(a, 1));
    boolean crate = c.equals("crate");
    if (crate && (op.isEmpty() || op.equals("list"))) {
      menu(player(s), false);
      return true;
    }
    if (!crate && (op.isEmpty() || op.equals("info"))) {
      info(s);
      return true;
    }
    if (crate && (op.equals("preview") || op.equals("open"))) {
      if (op.equals("open")) open(player(s), n);
      else preview(player(s), n);
      return true;
    }
    if (!s.hasPermission("warden.configure")) permit(s, c + ".admin");
    if (crate)
      switch (op) {
        case "key" -> distribute(online(n), name(arg(a, 2)), num(arg(a, 3), 1, 64));
        case "bind", "unbind" -> {
          Block b = player(s).getTargetBlockExact(6);
          check(
              b != null && crateBlock(b.getType()) && drop(b).isEmpty(),
              "Look at a chest, barrel, beacon or shulker box.");
          if (op.equals("bind")) {
            crate(n);
            if (b.getState() instanceof Container container)
              check(container.getInventory().isEmpty(), "Empty the container first.");
          }
          d.set("crateBlocks." + w.rules.blockId(b), op.equals("bind") ? n : null);
        }
        default ->
            throw new Denied(
                "/crate preview|open|bind <type> or /crate key <player> <type> <amount>");
      }
    else
      switch (op) {
        case "add", "remove" -> {
          Block floor = player(s).getTargetBlockExact(8);
          check(floor != null && floor.getType().isSolid(), "Look at the ground.");
          Block b = floor.getRelative(BlockFace.UP);
          d.set("airdrop.points." + w.rules.blockId(b), op.equals("add") ? b.getLocation() : null);
        }
        case "start" -> start();
        case "stop" -> finish();
        case "flare" ->
            give(
                n.isEmpty() ? player(s) : online(n),
                mark(named(Material.REDSTONE_TORCH, "&bEnvoy flare"), "flare"));
        default -> throw new Denied("/envoy add|remove|start|stop|flare|info");
      }
    say(s, "Crates", "Updated " + c + ".");
    return true;
  }
}
