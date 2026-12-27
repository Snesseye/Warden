package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;

import io.github.snesseye.warden.Panel.Screen;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

final class Market extends Base {
  final NamespacedKey shopKey;

  Market(Warden w) {
    super(w);
    shopKey = new NamespacedKey(w, "merchant");
  }

  final Map<UUID, Inventory> open = new HashMap<>();

  boolean available(Player p) {
    return p.isOnline() && !p.isDead() && !w.social.locked(p) && !tagged(p) && !w.duels.playing(p);
  }

  void chest(Player p) {
    check(
        on("STORAGE.ENABLED")
            && !w.social.locked(p)
            && (!on("STORAGE.BLOCK_IN_COMBAT") || !tagged(p))
            && !w.duels.playing(p),
        "Storage unavailable.");
    p.closeInventory();
    int rows = storageRows(p);

    Inventory inv = Bukkit.createInventory(p, 54, color(w.getConfig().getString("STORAGE.TITLE")));
    ItemStack[] contents = w.items.read(user(p) + "storage", rows * 9);
    System.arraycopy(p.getEnderChest().getContents(), 0, contents, 0, 27);
    inv.setContents(contents);
    for (int i = rows * 9; i < 54; i++) {
      int row = i / 9 + 1;
      String required = row <= cfg("RANKS.scout.ROWS") ? "Scout" : "Champion";
      var locked =
          named(
              Panel.pane(accent),
              "&c&lLocked &8• &f" + required,
              "&7Requires " + required + " rank.",
              "&7Use /buy to view ranks.");
      var meta = locked.getItemMeta();
      meta.setEnchantmentGlintOverride(true);
      locked.setItemMeta(meta);
      inv.setItem(i, locked);
    }
    if (p.openInventory(inv) != null) {
      open.put(p.getUniqueId(), inv);
      limits.put(p.getUniqueId(), rows * 9);
    }
  }

  final Map<UUID, Integer> limits = new HashMap<>();

  int storageRows(Player p) {
    int rows = Math.clamp(w.store.rows(p), 3, 6);
    for (int i = 6; i > rows; i--)
      if (!p.isOp()
          && p.isPermissionSet("warden.storage." + i)
          && p.hasPermission("warden.storage." + i)) return i;
    return rows;
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  void chestClick(org.bukkit.event.inventory.InventoryClickEvent e) {
    var id = e.getWhoClicked().getUniqueId();
    if (!e.getInventory().equals(open.get(id))) return;
    if (e.getRawSlot() >= limits.get(id) && e.getRawSlot() < 54
        || e.getAction() == org.bukkit.event.inventory.InventoryAction.COLLECT_TO_CURSOR)
      e.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  void chestDrag(org.bukkit.event.inventory.InventoryDragEvent e) {
    var id = e.getWhoClicked().getUniqueId();
    if (e.getInventory().equals(open.get(id))
        && e.getRawSlots().stream().anyMatch(i -> i >= limits.get(id) && i < 54))
      e.setCancelled(true);
  }

  void sync(Player p, Inventory inv) {
    ItemStack[] contents = inv.getContents();
    p.getEnderChest().setContents(Arrays.copyOf(contents, 27));
    String path = user(p) + "storage.";
    for (int i = 27; i < limits.getOrDefault(p.getUniqueId(), 27); i++)
      d.set(path + i, contents[i] == null ? null : contents[i].clone());
  }

  @EventHandler
  void close(InventoryCloseEvent e) {
    if (e.getPlayer() instanceof Player p && open.remove(p.getUniqueId(), e.getInventory())) {
      sync(p, e.getInventory());
      limits.remove(p.getUniqueId());
    }
  }

  @EventHandler(priority = EventPriority.LOW)
  void physical(PlayerInteractEvent e) {
    Block b = e.getClickedBlock();
    if (!on("STORAGE.ENABLED")
        || b == null
        || b.getType() != Material.ENDER_CHEST
        || !w.rewards.bound(b).isEmpty()
        || e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
    e.setCancelled(true);
    Player p = e.getPlayer();
    if (e.getHand() == EquipmentSlot.HAND) w.panel.guard(p, () -> chest(p));
  }

  @EventHandler
  void npc(PlayerInteractEntityEvent e) {
    Player p = e.getPlayer();
    Entity q = e.getRightClicked();
    String n = q.getPersistentDataContainer().get(shopKey, PersistentDataType.STRING);
    if (n != null) {
      e.setCancelled(true);
      if (e.getHand() == EquipmentSlot.HAND) w.panel.guard(p, () -> browse(p, n));
    } else if (q instanceof Player other
        && p.isSneaking()
        && on("TRADING.SHIFT_RIGHT_CLICK")
        && on("TRADING.ENABLED")
        && e.getHand() == EquipmentSlot.HAND) {
      e.setCancelled(true);
      w.panel.guard(p, () -> request(p, other));
    }
  }

  ItemStack dart() {
    return mark(
        named(Material.FLINT, "&5Wither Dart", "&7Trade at the spawn Alchemist."), "wither_dart");
  }

  void barter(Player p) {
    check(available(p), "Unavailable in combat.");
    Screen m = new Screen("Alchemist", 4);
    for (int i = 0; i < 3; i++) {
      String key = List.of("BONES", "RODS", "DARTS").get(i);
      int amount = cfg("FACTION_SHOP.BARTER." + key);
      if (amount < 1 || amount > 64) continue;
      ItemStack payment =
          i == 2 ? dart() : new ItemStack(i == 0 ? Material.BONE : Material.BLAZE_ROD);
      payment.setAmount(amount);
      String effect = List.of("SWIFTNESS", "FIRE_RESISTANCE", "INVISIBILITY").get(i);
      ItemStack result = w.items.resolveItem("POTION " + effect, 1);
      String cost = amount + " " + Panel.pretty(key);
      var icon = result.clone();
      var meta = icon.getItemMeta();
      meta.setDisplayName(color("&d" + (i == 0 ? "Speed" : Panel.pretty(effect))));
      meta.setLore(List.of(color("&7Trade &f" + cost)));
      icon.setItemMeta(meta);
      m.inv.setItem(11 + i * 2, payment.clone());
      m.action(
          20 + i * 2,
          icon,
          click -> {
            check(available(p) && cfg("FACTION_SHOP.BARTER." + key) == amount, "Reopen the shop.");
            var inv = p.getInventory();
            check(inv.containsAtLeast(payment, amount), "Bring " + cost + ".");
            check(inv.firstEmpty() >= 0, "Free one slot.");
            inv.removeItem(payment.clone());
            give(p, result);
            say(p, "Shop", "Traded " + cost + " for " + Panel.pretty(effect) + ".");
          });
    }
    m.navigate(p, "alchemy", () -> barter(p));
  }

  void factionShop(Player p) {
    check(available(p), "Shop unavailable during combat.");
    Screen m = new Screen("Faction Shop  ·  $" + w.wallet.display(p), 5);
    int slot = 0;
    for (String category : keys(w.getConfig(), "FACTION_SHOP.BUY")) {
      String path = "FACTION_SHOP.BUY." + category;
      var goods = stock(path);
      if (goods.isEmpty()) continue;
      int pos = 10 + (slot / 6) * 9 + slot % 6 + (slot % 6 >= 3 ? 1 : 0);
      m.button(
          pos,
          mat(goods.getFirst()),
          "&c" + Panel.pretty(category),
          () -> catalogue(p, category),
          "&7" + goods.size() + " items • Buy or sell");
      if (++slot >= 12) break;
    }
    m.button(
        31,
        Material.DIAMOND_SWORD,
        "Buy kit items",
        () -> parts(p),
        "&7" + w.items.mode() + " • Individual equipment");
    m.button(29, Material.BLAZE_POWDER, "Class supplies", () -> supplies(p));
    m.button(33, Material.EMERALD, "Shopkeepers", () -> shops(p, false));
    m.navigate(p, "shop", () -> factionShop(p));
  }

  List<String> stock(String path) {
    return keys(w.getConfig(), path).stream()
        .filter(n -> cfg(path + "." + n) > 0 && cfg(path + "." + n) <= 100000)
        .toList();
  }

  void catalogue(Player p, String category) {
    catalogue(p, category, 0);
  }

  void catalogue(Player p, String category, int page) {
    check(available(p), "Shop unavailable.");
    String root = "FACTION_SHOP.BUY." + category;
    var offered = stock(root);
    var visible = offered.stream().skip(page * 28L).limit(28).toList();
    int rows = Math.max(3, 2 + (visible.size() + 6) / 7);
    Screen m = new Screen(Panel.pretty(category) + "  ·  $" + w.wallet.display(p), rows);
    int i = 0;
    for (String name : visible) {
      String path = root + "." + name;
      m.button(
          Panel.centered(i++, visible.size()),
          mat(name),
          Panel.pretty(name),
          () -> quantity(p, path, mat(name), 1, 1),
          "&aBuy $" + cfg(path) + " &8• &6Sell $" + sellPrice(mat(name), cfg(path), 1),
          "&7Click to choose quantity");
    }
    if (page > 0)
      m.button(rows * 9 - 6, Material.ARROW, "Previous", () -> catalogue(p, category, page - 1));
    if ((page + 1) * 28 < offered.size())
      m.button(rows * 9 - 4, Material.ARROW, "Next", () -> catalogue(p, category, page + 1));
    m.navigate(p, root, () -> catalogue(p, category, page));
  }

  static int total(int price, int count, int max) {
    check(
        price > 0 && price <= 100000 && count > 0 && count <= Math.min(64, max),
        "Invalid purchase.");
    return price * count;
  }

  void quantity(Player p, String path, Material material, int count, int bundle) {
    check(available(p), "Shop unavailable.");
    int price = cfg(path),
        max = Math.min(64, material.getMaxStackSize()),
        cost = Math.ceilDiv(total(price, count, max), bundle);
    String label = Panel.pretty(material.name());
    var m = new Screen("Quantity  ·  $" + w.wallet.display(p), 5);
    var preview =
        named(
            material,
            "&f" + count + " × " + label,
            (bundle == 1 ? "&7Unit price &a$" : "&7Price for " + bundle + " &a$") + price,
            "&7Total &a$" + cost);
    preview.setAmount(count);
    m.inv.setItem(13, preview);
    for (int delta : new int[] {-16, -8, -1, 1, 8, 16}) {
      int next = Math.clamp(count + delta, 1, max);
      if (next == count) continue;
      int step = Math.abs(delta) == 16 ? 3 : Math.abs(delta) == 8 ? 2 : 1;
      m.button(
          13 + Integer.signum(delta) * step,
          delta < 0 ? Material.RED_CONCRETE : Material.LIME_CONCRETE,
          (delta < 0 ? "&c" : "&a+") + Math.abs(delta),
          () -> quantity(p, path, material, next, bundle),
          "&7Set quantity to " + next);
    }
    if (max > 1) {
      m.button(20, Material.PAPER, "One", () -> quantity(p, path, material, 1, bundle));
      m.button(
          24,
          Material.CHEST,
          "Full stack • " + max,
          () -> quantity(p, path, material, max, bundle));
    }
    m.button(
        22,
        Material.EMERALD,
        "&aBuy " + count + " for $" + cost,
        () -> {
          check(available(p) && price == cfg(path), "Reopen the shop.");
          check(w.wallet.money(p) >= cost, "Insufficient funds.");
          Inventory stage = Bukkit.createInventory(null, 36);
          var contents = p.getInventory().getStorageContents();
          for (int i = 0; i < contents.length; i++)
            if (contents[i] != null) stage.setItem(i, contents[i].clone());
          check(
              stage.addItem(new ItemStack(material, count)).isEmpty(),
              "Free inventory space first.");
          w.wallet.adjust(p, -cost);
          p.getInventory().setStorageContents(stage.getContents());
          say(p, "Shop", "Bought &f" + count + " × " + label + " &7for &a$" + cost + ".");
          quantity(p, path, material, count, bundle);
        },
        "&7" + label);
    int offer = sellPrice(material, price, bundle);
    if (offer > 0) {
      int held = ordinaryCount(p, material);
      m.button(
          30,
          Material.GOLD_NUGGET,
          "&6Sell " + count + " for $" + offer * count,
          () -> sell(p, path, material, count, bundle, price, offer, false),
          "&7You have " + held + " matching items.");
      m.button(
          32,
          Material.GOLD_INGOT,
          "&6Sell all " + held + " for $" + (long) offer * held,
          () -> sell(p, path, material, count, bundle, price, offer, true),
          "&7All plain " + label.toLowerCase(Locale.ROOT) + " in your inventory.",
          "&7Named and enchanted items stay with you.");
    }
    m.navigate(p, path, () -> quantity(p, path, material, count, bundle));
  }

  void parts(Player p) {
    check(available(p), "Unavailable in combat.");
    Screen m = new Screen(w.items.mode() + "  ·  Kit items  ·  $" + w.wallet.display(p), 6);
    int slot = 0;
    for (String name : Items.PARTS) {
      part(m, p, slot / 3 * 9 + slot % 3, "diamond", name, "FACTION_SHOP.ITEMS." + name, 1);
      slot++;
    }
    int row = 0;
    for (String role : List.of("diamond", "builder", "bard", "archer", "rogue")) {
      String material = w.items.part(role, "CHEST").getType().name().split("_")[0];
      int first = row * 9 + 5;
      for (int i = 0; i < 4; i++)
        part(m, p, first + i, role, Items.ARMOR.get(3 - i), "FACTION_SHOP.SETS." + material, 4);
      row++;
    }
    m.button(
        49,
        Material.BLAZE_POWDER,
        "Class supplies",
        () -> supplies(p),
        "&7Archer, Bard, Rogue and Builder");
    m.navigate(p, "gear", () -> parts(p));
  }

  void supplies(Player p) {
    check(available(p), "Unavailable in combat.");
    record Supply(String role, String name, String key) {}
    List<Supply> all = new ArrayList<>();
    all.add(new Supply("archer", "BOW", "ARCHER_BOW"));
    for (String role : List.of("archer", "bard", "rogue", "builder"))
      for (String key : w.items.supplies(role).keySet())
        if (cfg("FACTION_SHOP.SUPPLIES." + key) > 0) all.add(new Supply(role, key, key));
    var m =
        new Screen(w.items.mode() + "  ·  Class supplies", Math.max(3, 2 + (all.size() + 6) / 7));
    int slot = 0;
    for (Supply entry : all)
      part(
          m,
          p,
          Panel.centered(slot++, all.size()),
          entry.role(),
          entry.name(),
          "FACTION_SHOP.SUPPLIES." + entry.key(),
          1);
    m.navigate(p, "supplies", () -> supplies(p));
  }

  static String builderHint(String name) {
    return switch (name) {
      case "REPEATER" -> "Delay or extend a redstone signal.";
      case "REDSTONE_BLOCK" -> "Power adjacent pistons and circuits.";
      case "STONE_BRICKS" -> "Build walls and defensive towers.";
      case "STONE" -> "Line tunnels and hide entrances.";
      case "STRING" -> "Link tripwire hooks to detect players.";
      case "STICKY_PISTON" -> "Pull blocks back to reset a trap.";
      case "OAK_LOG" -> "Craft planks, doors and ladders.";
      case "LEVER" -> "Toggle a circuit or open a piston door.";
      case "PISTON" -> "Push a block to seal an entrance.";
      case "GLASS" -> "Watch approaches through a clear wall.";
      default -> "Use for faction construction.";
    };
  }

  static String effectName(String key) {
    return switch (key) {
      case "DAMAGE_RESISTANCE" -> "Resistance";
      case "INCREASE_DAMAGE" -> "Strength";
      case "JUMP" -> "Jump Boost";
      default -> Panel.pretty(key);
    };
  }

  String classDetails(String role, Material type, List<String> lore) {
    var c = w.file("classes");
    if (role.equals("archer")) {
      String root = "ARCHER_CLASS.ARCHER_TAG.";
      lore.add(color("&7Wear full leather and shoot a player."));
      lore.add(
          color(
              "&7Tagged enemies take &f" + c.getDouble(root + "DAMAGE_MULTIPLIER") + "× &7damage"));
      lore.add(color("&7for &f" + c.getInt(root + "DURATION") + "s&7."));
      return "Archer • Marking Bow";
    }
    if (role.equals("rogue")) {
      String root = "ROGUE_CLASS.BACKSTAB.";
      lore.add(color("&7Wear full chainmail. Strike from behind."));
      lore.add(
          color("&7Backstab • &f" + c.getDouble(root + "DAMAGE") + " hearts &7before mitigation"));
      lore.add(color("&7Consumes the sword • &f" + c.getInt(root + "COOLDOWN") + "s &7cooldown"));
      if (c.getBoolean(root + "EFFECTS_ENABLED"))
        lore.add(color("&7Applies a short penalty to you."));
      return "Rogue • Backstab Blade";
    }
    String title = Panel.pretty(type.name());
    lore.add(color("&7Full gold • PvP active • Outside spawn"));
    for (String kind : List.of("HOLDABLE_ITEMS", "CLICKABLE_ITEMS")) {
      String root = "BARD_CLASS." + kind;
      for (String effect : keys(c, root)) {
        String k = root + "." + effect + ".";
        if (!type.name().equals(c.getString(k + "MATERIAL"))) continue;
        title = effectName(effect);
        boolean click = kind.startsWith("CLICK"), enemy = c.getBoolean(k + "APPLY_TO_ENEMY");
        String targets =
            enemy
                ? "Enemies"
                : c.getBoolean(k + "CAN_BARD_HIMSELF") ? "You and teammates" : "Teammates";
        lore.add(
            color(
                (click ? "&bRight-click" : "&aHold")
                    + " &8» &f"
                    + title
                    + " "
                    + c.getInt(k + "LEVEL")
                    + " &7• "
                    + c.getInt(k + "DURATION")
                    + "s"));
        lore.add(color("&7" + targets + " within " + c.getInt(k + "DISTANCE") + " blocks"));
        if (click)
          lore.add(
              color(
                  "&7Costs 1 item + &f"
                      + c.getInt(k + "ENERGY_NEEDED")
                      + " energy &7• "
                      + c.getInt(k + "COOLDOWN")
                      + "s cooldown"));
      }
    }
    for (String other : List.of("ARCHER", "ROGUE")) {
      String root = other + "_CLASS.CLICKABLE_POTION_EFFECTS";
      for (String key : keys(c, root)) {
        String k = root + "." + key + ".";
        if (type.name().equals(c.getString(k + "MATERIAL")))
          lore.add(
              color(
                  "&7"
                      + Panel.pretty(other)
                      + " • Right-click for "
                      + effectName(key)
                      + " "
                      + c.getInt(k + "LEVEL")
                      + " ("
                      + c.getInt(k + "DURATION")
                      + "s)"));
      }
    }
    return "Bard • " + title;
  }

  void part(Screen m, Player p, int slot, String role, String name, String path, int divisor) {
    int price = cfg(path);
    if (price <= 0) return;
    String mode = w.items.mode();
    int cost = Math.ceilDiv(price, divisor);
    boolean supplies = path.startsWith("FACTION_SHOP.SUPPLIES.");
    var goods = w.items.part(role, name);
    if (supplies && role.equals("builder")) {
      Material block = goods.getType();
      int bundle = goods.getAmount();
      m.button(
          slot,
          block,
          "&cBuilder &8• &f" + Panel.pretty(block.name()),
          () -> quantity(p, path, block, 1, bundle),
          "&7" + builderHint(name),
          "&a$" + price + " &7per " + bundle,
          "&7Click to choose quantity");
      return;
    }
    var icon = goods.clone();
    var meta = icon.getItemMeta();
    String line = goods.getAmount() + " × " + Items.label(goods);
    var lore = new ArrayList<String>();
    lore.add(color("&f" + line));
    if (supplies) {
      String title = classDetails(role, goods.getType(), lore);
      meta.setDisplayName(color("&c" + title));
    }
    lore.add(color("&cClick to buy &7• &a$" + cost));
    meta.setLore(lore);
    icon.setItemMeta(meta);
    m.action(
        slot,
        icon,
        click -> {
          check(
              available(p)
                  && mode.equals(w.items.mode())
                  && cfg(path) == price
                  && goods.equals(w.items.part(role, name)),
              "Reopen the shop.");
          check(p.getInventory().firstEmpty() >= 0, "Free an inventory slot.");
          check(w.wallet.money(p) >= cost, "Insufficient funds.");
          w.wallet.adjust(p, -cost);
          give(p, goods.clone());
          say(p, "Shop", "Bought &f" + line + " &7for &a$" + cost + ".");
          if (supplies) supplies(p);
          else parts(p);
        });
  }

  int sellPrice(Material type, int buy, int bundle) {
    // Refuse to pay more than the lowest per-unit price of this lot.
    int unit = buy / bundle;
    return Math.clamp(
        w.getConfig().getInt("FACTION_SHOP.SELL." + type.name(), Math.max(1, unit / 3)),
        0,
        Math.min(unit, 100000));
  }

  int ordinaryCount(Player p, Material type) {
    var plain = new ItemStack(type);
    return Arrays.stream(p.getInventory().getStorageContents())
        .filter(plain::isSimilar)
        .mapToInt(ItemStack::getAmount)
        .sum();
  }

  void sell(
      Player p,
      String path,
      Material type,
      int selected,
      int bundle,
      int price,
      int offer,
      boolean all) {
    check(
        available(p) && cfg(path) == price && offer > 0 && offer == sellPrice(type, price, bundle),
        "Reopen the shop.");
    int held = ordinaryCount(p, type), count = all ? held : selected;
    check(count > 0 && held >= count, "You need more plain " + Panel.pretty(type.name()) + ".");
    long sum = (long) count * offer;
    check(
        sum <= Integer.MAX_VALUE && w.wallet.money(p) + sum <= cfg("MAX_BALANCE"),
        "Account limit reached.");
    var inv = p.getInventory();
    var stage = Bukkit.createInventory(null, 36);
    var contents = inv.getStorageContents();
    for (int i = 0; i < contents.length; i++)
      if (contents[i] != null) stage.setItem(i, contents[i].clone());
    var plain = new ItemStack(type);
    for (int left = count; left > 0; ) {
      int n = Math.min(left, plain.getMaxStackSize());
      plain.setAmount(n);
      check(stage.removeItem(plain.clone()).isEmpty(), "Inventory changed.");
      left -= n;
    }
    w.wallet.adjust(p, (int) sum);
    inv.setStorageContents(stage.getContents());
    say(p, "Shop", "Sold " + count + " × " + Panel.pretty(type.name()) + " for &a$" + sum + ".");
    quantity(p, path, type, selected, bundle);
  }

  void menu(Player p) {
    Screen m = new Screen("Market  ·  $" + w.wallet.display(p), 3);
    m.button(11, Material.EMERALD, "Shops", () -> shops(p, false));
    m.button(
        13,
        Material.VILLAGER_SPAWN_EGG,
        "Open a shop",
        () -> create(p, false),
        "&7Stand inside your claim.");
    m.button(15, Material.GOLD_INGOT, "Trade", () -> nearby(p));

    m.navigate(p, "market", () -> menu(p));
  }

  void shopAdmin(Player p) {
    permit(p, "configure");
    Screen m = new Screen("Shopkeepers", 3);
    m.button(11, Material.VILLAGER_SPAWN_EGG, "Create server shop", () -> create(p, true));
    m.button(13, Material.EMERALD, "Manage", () -> shops(p, true));
    m.button(
        15,
        Material.COMPARATOR,
        "Settings",
        () -> w.panel.browse(p, "config", "SHOPS", 0, () -> shopAdmin(p)));

    m.navigate(p, "shops-admin", () -> shopAdmin(p));
  }

  void shops(Player p, boolean manage) {
    w.panel.choose(
        p,
        "Shopkeepers",
        new ArrayList<>(keys("shops")),
        Material.EMERALD,
        0,
        n -> {
          if (manage) edit(p, n);
          else browse(p, n);
        },
        () -> {
          if (manage) shopAdmin(p);
          else menu(p);
        });
  }

  String root(String n) {
    return "shops." + n + ".";
  }

  boolean owner(Player p, String n) {
    return id(p).equals(d.getString(root(n) + "owner"));
  }

  boolean manager(Player p, String n) {
    return owner(p, n) || Panel.trusted(p);
  }

  void create(Player p, boolean server) {
    w.panel.prompt(
        p,
        "Shop name (one word)",
        s -> {
          String n = name(s);
          check(
              !keys("shops").contains(n) && available(p) && on("SHOPS.ENABLED"),
              "Shop name taken or unavailable.");
          if (server) permit(p, "configure");
          else {
            check(
                on("SHOPS.PLAYER_SHOPS")
                    && !party(p).isBlank()
                    && party(p).equals(w.teams.at(p.getLocation())),
                "Stand in your faction claim.");
            check(
                keys("shops").stream().filter(k -> owner(p, k)).count() < cfg("SHOPS.LIMIT"),
                "Shop limit reached.");
          }
          spawn(n, p.getLocation(), server ? "server" : id(p));
          edit(p, n);
        },
        () -> menu(p));
  }

  void spawn(String n, Location at, String owner) {
    String k = root(n);
    Villager v =
        at.getWorld()
            .spawn(
                at,
                Villager.class,
                a -> {
                  a.setAI(false);
                  a.setSilent(true);
                  a.setCollidable(false);
                  a.setInvulnerable(true);
                  a.setPersistent(true);
                  a.setRemoveWhenFarAway(false);
                  a.setProfession(Villager.Profession.TOOLSMITH);
                  a.setCustomName(
                      color(
                          "&6&l"
                              + Panel.pretty(
                                  owner.equals("server")
                                      ? n.replaceFirst(
                                          "^(alchemist|provisions|outfitter)[0-9]+$", "$1")
                                      : n)));
                  a.setCustomNameVisible(true);
                  a.getPersistentDataContainer().set(shopKey, PersistentDataType.STRING, n);
                });
    d.set(k + "entity", v.getUniqueId().toString());
    d.set(k + "at", at);
    d.set(k + "owner", owner);
  }

  void offer(String n, int i, ItemStack item, int price) {
    String k = root(n) + "slots." + i + ".";
    d.set(k + "part", null);
    d.set(k + "item", item.clone());
    d.set(k + "price", price);
  }

  void valid(Player p, String n) {
    check(on("SHOPS.ENABLED") && available(p) && keys("shops").contains(n), "Shop unavailable.");
  }

  void browse(Player p, String n) {
    valid(p, n);
    if ((n.equals(d.getString("crown.alchemist", "alchemist"))
            || n.equals(d.getString("haven.previousAlchemist")))
        && "server".equals(d.getString(root(n) + "owner"))) {
      barter(p);
      return;
    }
    String k = root(n);
    boolean server = "server".equals(d.getString(k + "owner"));
    var offers = keys(k + "slots");
    int lines = Math.max(1, (offers.size() + 6) / 7);
    int rows = Math.min(6, lines + 2);
    Screen m = new Screen(Panel.pretty(n) + "  ·  $" + w.wallet.display(p), rows);
    int index = 0;
    for (String slot : offers) {
      String path = k + "slots." + slot + ".";
      ItemStack saved = d.getItemStack(path + "item").clone();
      String part = d.getString(path + "part");
      ItemStack goods = part == null ? saved.clone() : w.items.part(part);
      int cost = d.getInt(path + "price");
      ItemStack icon = goods.clone();
      ItemMeta meta = icon.getItemMeta();
      List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
      lore.add(color("&aBuy for $" + cost));
      if (server) {
        lore.add(color("&7Right click to sell for $" + cost / 2));
        lore.add(color("&7Shift + right click to sell all full lots."));
      } else lore.add(color("&7In stock: " + d.getInt(path + "stock")));
      meta.setLore(lore);
      icon.setItemMeta(meta);
      m.action(
          Panel.centered(index++, offers.size()),
          icon,
          click -> {
            valid(p, n);
            check(
                saved.equals(d.getItemStack(path + "item"))
                    && java.util.Objects.equals(part, d.getString(path + "part"))
                    && (part == null || goods.equals(w.items.part(part)))
                    && cost == d.getInt(path + "price")
                    && cost > 0
                    && server == "server".equals(d.getString(k + "owner")),
                "Offer changed.");
            if (click.isRightClick() && server) {
              check(
                  cost >= 2 && p.getInventory().containsAtLeast(goods, goods.getAmount()),
                  "You need the listed items.");
              int held =
                  Arrays.stream(p.getInventory().getStorageContents())
                      .filter(goods::isSimilar)
                      .mapToInt(ItemStack::getAmount)
                      .sum();
              int lots = click.isShiftClick() ? held / goods.getAmount() : 1;
              long payout = (long) lots * (cost / 2);
              check(
                  held >= goods.getAmount()
                      && payout > 0
                      && payout <= Integer.MAX_VALUE
                      && w.wallet.money(p) + payout <= cfg("MAX_BALANCE"),
                  "Check your items and balance limit.");
              w.wallet.adjust(p, (int) payout);
              for (int i = 0; i < lots; i++) p.getInventory().removeItem(goods.clone());
              say(
                  p,
                  "Shop",
                  "Sold "
                      + lots * goods.getAmount()
                      + " × "
                      + Panel.pretty(goods.getType().name())
                      + " for &a$"
                      + payout
                      + ".");
            } else {
              check(
                  !owner(p, n)
                      && (server
                          || d.getInt(path + "stock") > 0
                              && (long) d.getInt(k + "income") + cost <= 1000000000L),
                  "Unavailable or out of stock.");
              check(p.getInventory().firstEmpty() >= 0, "Free an inventory slot.");
              w.wallet.adjust(p, -cost);
              give(p, goods);
              if (!server) {
                add(path + "stock", -1);
                add(k + "income", cost);
              }
            }
            browse(p, n);
          });
    }
    if (owner(p, n))
      m.button(rows * 9 - 5, Material.WRITABLE_BOOK, "Manage shop", () -> edit(p, n));

    m.navigate(p, "trader:" + n, () -> browse(p, n));
  }

  void edit(Player p, String n) {
    valid(p, n);
    check(manager(p, n), "Not your shop.");
    String k = root(n);
    boolean server = "server".equals(d.getString(k + "owner"));
    Screen m = new Screen("Edit  ·  " + n, 4);
    Runnable refresh = () -> edit(p, n);
    m.bottom =
        (slot, click) -> {
          ItemStack item = p.getInventory().getItem(slot);
          if (item == null || item.getType().isAir() || w.teams.isClaimTool(item)) return;
          ItemStack copy = item.clone();
          w.panel.prompt(
              p,
              "Price for this stack (default "
                  + cfg("SHOPS.DEFAULT_PRICE")
                  + ", enter 0 for default)",
              s -> {
                valid(p, n);
                check(
                    manager(p, n)
                        && copy.equals(p.getInventory().getItem(slot))
                        && server == "server".equals(d.getString(k + "owner")),
                    "Item or shop changed.");
                int index = 0;
                while (d.contains(k + "slots." + index)) index++;
                check(index < 27, "No empty offers.");
                int price = amount(s.equals("0") ? "" + cfg("SHOPS.DEFAULT_PRICE") : s);
                offer(n, index, copy, price);
                if (!server) {
                  p.getInventory().setItem(slot, null);
                  d.set(k + "slots." + index + ".stock", 1);
                }
                refresh.run();
              },
              refresh);
        };
    for (String slot : keys(k + "slots")) {
      String path = k + "slots." + slot;
      ItemStack goods = d.getItemStack(path + ".item").clone();
      ItemStack icon = goods.clone();
      var meta = icon.getItemMeta();
      meta.setLore(
          List.of(
              color(
                  "&a$"
                      + d.getInt(path + ".price")
                      + "  &7"
                      + (server ? "Unlimited" : "Stock " + d.getInt(path + ".stock"))),
              color("&7Left to restock • Right to remove")));
      icon.setItemMeta(meta);
      m.action(
          Integer.parseInt(slot),
          icon,
          c -> {
            valid(p, n);
            check(
                manager(p, n)
                    && goods.equals(d.getItemStack(path + ".item"))
                    && server == "server".equals(d.getString(k + "owner")),
                "Shop changed.");
            if (c.isRightClick()) {
              if (!server && d.getInt(path + ".stock") > 0) {
                check(owner(p, n) && p.getInventory().firstEmpty() >= 0, "Owner needs space.");
                give(p, goods);
                add(path + ".stock", -1);
              }
              if (d.getInt(path + ".stock") == 0) d.set(path, null);
            } else if (!server) {
              check(
                  p.getInventory().containsAtLeast(goods, goods.getAmount()),
                  "You need a matching stack.");
              p.getInventory().removeItem(goods.clone());
              add(path + ".stock", 1);
            }
            refresh.run();
          });
    }
    m.inv.setItem(30, named(Material.PAPER, "&fClick your inventory to list a stack"));
    if (owner(p, n))
      m.button(
          31,
          Material.GOLD_INGOT,
          "Collect $" + d.getInt(k + "income"),
          () -> {
            valid(p, n);
            check(owner(p, n) && d.getInt(k + "income") > 0, "No earnings.");
            w.wallet.adjust(p, d.getInt(k + "income"));
            d.set(k + "income", 0);
            refresh.run();
          });
    m.button(
        35,
        Material.BARRIER,
        "Remove shop",
        () ->
            w.panel.confirm(
                p,
                "Remove " + n + "?",
                () -> {
                  valid(p, n);
                  check(
                      manager(p, n) && d.getInt(k + "income") == 0 && keys(k + "slots").isEmpty(),
                      "Remove offers and collect earnings first.");
                  d.getLocation(k + "at").getChunk().load();
                  Entity entity = Bukkit.getEntity(UUID.fromString(d.getString(k + "entity")));
                  if (entity != null) entity.remove();
                  d.set("shops." + n, null);
                },
                refresh));

    m.navigate(p, "edit:" + n, () -> edit(p, n));
  }

  record Invite(Player from, long expires) {}

  final Map<Player, Invite> invites = new HashMap<>();
  final Map<Player, Deal> deals = new HashMap<>();

  boolean can(Player p, Player q) {
    return p != q
        && on("TRADING.ENABLED")
        && available(p)
        && available(q)
        && p.canSee(q)
        && q.canSee(p)
        && p.getWorld() == q.getWorld()
        && p.getLocation().distanceSquared(q.getLocation()) <= Math.pow(cfg("TRADING.DISTANCE"), 2)
        && (on("TRADING.ALLOW_CREATIVE")
            || p.getGameMode() == GameMode.SURVIVAL && q.getGameMode() == GameMode.SURVIVAL);
  }

  void nearby(Player p) {
    w.panel.choose(
        p,
        "Nearby players",
        Bukkit.getOnlinePlayers().stream().filter(q -> can(p, q)).map(Player::getName).toList(),
        Material.PLAYER_HEAD,
        0,
        n -> {
          p.closeInventory();
          request(p, online(n));
        },
        () -> menu(p));
  }

  void request(Player p, Player q) {
    check(
        can(p, q) && !deals.containsKey(p) && !deals.containsKey(q),
        "Both players must be nearby, available and out of combat.");
    Invite prior = invites.get(p);
    if (prior != null && prior.from == q && prior.expires > now()) {
      invites.remove(p);
      Deal deal = new Deal(p, q);
      deals.put(p, deal);
      deals.put(q, deal);
      deal.show();
      return;
    }
    invites.put(q, new Invite(p, now() + 30));
    say(q, "Shop", "&f" + p.getName() + " &7wants to trade. &a/trade accept &7or &c/trade deny");
    say(p, "Shop", "Trade request sent.");
  }

  static final class Offer {
    final Player p;
    final Map<Integer, ItemStack> items = new LinkedHashMap<>();
    int money;
    boolean ready;
    Screen screen;

    Offer(Player p) {
      this.p = p;
    }
  }

  final class Deal {
    final Offer a, b;
    long ends = now() + Math.max(15, cfg("TRADING.TIMEOUT")), done;

    Deal(Player p, Player q) {
      a = new Offer(p);
      b = new Offer(q);
    }

    void show() {
      screen(a, b);
      screen(b, a);
      draw();
    }

    void screen(Offer mine, Offer other) {
      Screen m = mine.screen = new Screen("Trade  ·  " + other.p.getName(), 5);
      m.closed = () -> stop("Trade cancelled.");
      m.bottom =
          (slot, c) -> {
            ItemStack i = mine.p.getInventory().getItem(slot);
            if (mine.items.remove(slot) == null
                && i != null
                && !i.getType().isAir()
                && !w.teams.isClaimTool(i)
                && mine.items.size() < 12) mine.items.put(slot, i.clone());
            reset();
          };
      m.show(mine.p);
    }

    void reset() {
      a.ready = b.ready = false;
      done = 0;
      draw();
    }

    void draw() {
      draw(a, b);
      draw(b, a);
    }

    void draw(Offer mine, Offer other) {
      Screen m = mine.screen;
      m.inv.clear();
      m.clicks.clear();
      int i = 0;
      for (int slot : mine.items.keySet()) {
        int pos = i++;
        m.action(
            pos / 4 * 9 + pos % 4,
            mine.items.get(slot),
            click -> {
              mine.items.remove(slot);
              reset();
            });
      }
      i = 0;
      for (var item : other.items.values()) {
        int pos = i++;
        m.inv.setItem(pos / 4 * 9 + pos % 4 + 5, item);
      }
      for (int x = 4; x <= 31; x += 9)
        m.inv.setItem(x, named(Material.GRAY_STAINED_GLASS_PANE, "&7You  |  Them"));
      int step = Math.clamp(cfg("TRADING.CURRENCY_STEP"), 1, 1000000);
      m.action(
          28,
          named(Material.GOLD_NUGGET, "&a$" + mine.money, "&7Left +" + step + " • Right −" + step),
          c -> {
            mine.money =
                Math.clamp(
                    (long) mine.money + (c.isRightClick() ? -step : step),
                    0,
                    (int) Math.min(100000000, w.wallet.money(mine.p)));
            reset();
          });
      m.inv.setItem(34, named(Material.GOLD_NUGGET, "&a$" + other.money));
      m.button(
          37,
          mine.ready ? Material.LIME_CONCRETE : Material.YELLOW_CONCRETE,
          mine.ready ? "Ready • Click to undo" : "Ready",
          () -> {
            check(
                !a.items.isEmpty() || !b.items.isEmpty() || a.money != b.money,
                "Select items or money first.");
            mine.ready = !mine.ready;
            done = a.ready && b.ready ? now() + Math.max(2, cfg("TRADING.COUNTDOWN")) : 0;
            draw();
          },
          "&7Select stacks in your inventory.");
      m.inv.setItem(
          43,
          named(
              other.ready ? Material.LIME_DYE : Material.GRAY_DYE,
              other.ready ? "&aReady" : "&7Waiting"));
      m.button(
          40,
          Material.BARRIER,
          done == 0 ? "Cancel" : "Cancel • " + fmt(done - now()),
          () -> stop("Trade cancelled."));
      Panel.fill(m.inv);
    }

    void stop(String msg) {
      if (!deals.remove(a.p, this)) return;
      deals.remove(b.p, this);
      for (Offer o : List.of(a, b)) {
        if (o.screen == null) continue;
        o.screen.closed = null;
        o.screen.clicks.clear();
        o.screen.bottom = null;
        say(o.p, "Shop", msg);
        Bukkit.getScheduler()
            .runTask(
                w,
                () -> {
                  if (o.p.getOpenInventory().getTopInventory().getHolder() == o.screen)
                    o.p.closeInventory();
                });
      }
    }

    ItemStack[] stage(Offer mine, Offer other) {
      Inventory temp = Bukkit.createInventory(null, 36);
      temp.setContents(mine.p.getInventory().getStorageContents());
      for (var e : mine.items.entrySet()) {
        check(e.getValue().equals(temp.getItem(e.getKey())), "Inventory changed.");
        temp.clear(e.getKey());
      }
      for (ItemStack item : other.items.values())
        check(temp.addItem(item.clone()).isEmpty(), "Not enough space.");
      return temp.getContents();
    }

    void update() {
      if (!can(a.p, b.p) || now() >= ends) {
        stop("Trade expired.");
        return;
      }
      if (done == 0) return;
      if (done > now()) {
        draw();
        return;
      }
      try {
        ItemStack[] first = stage(a, b), second = stage(b, a);
        int net = a.money - b.money;
        if (net != 0) {
          Player from = net > 0 ? a.p : b.p, to = net > 0 ? b.p : a.p;
          int amount = Math.abs(net);
          w.wallet.adjust(from, -amount);
          try {
            w.wallet.adjust(to, amount);
          } catch (RuntimeException ex) {
            w.wallet.adjust(from, amount);
            throw ex;
          }
        }
        a.p.getInventory().setStorageContents(first);
        b.p.getInventory().setStorageContents(second);
        stop("&aTrade complete.");
      } catch (Denied e) {
        stop(e.getMessage());
      }
    }
  }

  @Override
  void tick() {
    invites.values().removeIf(x -> !x.from.isOnline() || x.expires <= now());
    for (Deal deal : new HashSet<>(deals.values())) deal.update();
    for (Player p : Bukkit.getOnlinePlayers())
      if (open.containsKey(p.getUniqueId())) {
        if (limits.get(p.getUniqueId()) != storageRows(p) * 9
            || w.social.locked(p)
            || tagged(p) && on("STORAGE.BLOCK_IN_COMBAT")) p.closeInventory();
        else sync(p, open.get(p.getUniqueId()));
      }
  }

  @EventHandler
  void quit(PlayerQuitEvent e) {
    Player p = e.getPlayer();
    invites.remove(p);
    if (deals.containsKey(p)) deals.get(p).stop("Trade cancelled.");
  }

  void shutdown() {
    for (Player p : Bukkit.getOnlinePlayers())
      if (open.containsKey(p.getUniqueId())) p.closeInventory();
    for (Deal deal : deals.values()) {
      deal.a.screen.closed = null;
      deal.b.screen.closed = null;
    }
    deals.clear();
  }

  @Override
  boolean command(CommandSender s, String c, String[] a) {
    if (c.equals("shop")) {
      factionShop(player(s));
      return true;
    }
    if (!Set.of("storage", "trade", "shopkeeper").contains(c)) return false;
    Player p = player(s);
    String op = low(arg(a, 0));
    if (c.equals("storage")) chest(p);
    else if (c.equals("trade"))
      switch (op) {
        case "" -> nearby(p);
        case "cancel", "deny" -> {
          if (deals.containsKey(p)) deals.get(p).stop("Trade cancelled.");
          invites.remove(p);
          invites.values().removeIf(i -> i.from == p);
          say(p, "Shop", "Requests cleared.");
        }
        case "accept" -> {
          Invite i = invites.get(p);
          check(i != null && i.expires > now(), "No pending trade.");
          request(p, i.from);
        }
        default -> request(p, online(op));
      }
    else
      switch (op) {
        case "admin" -> shopAdmin(p);
        case "create" -> create(p, false);
        case "list" -> shops(p, false);
        case "edit", "remove" -> edit(p, name(arg(a, 1)));
        default -> menu(p);
      }
    return true;
  }
}
