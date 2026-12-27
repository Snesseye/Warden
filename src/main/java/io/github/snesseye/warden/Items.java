package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;

final class Items extends Base {
  record Kit(String type, int delay, ItemStack[] contents) {}

  private Map<String, Kit> hcf = Map.of(), uhcf = Map.of();

  Map<String, Kit> kits() {
    return w.uhcf() ? uhcf : hcf;
  }

  String mode() {
    return w.uhcf() ? "UHCF" : "HCF";
  }

  String kitRoot() {
    return w.uhcf() ? "uhcfKits" : "kits";
  }

  static boolean healing(ItemStack i) {
    return potion(i.getType())
        && i.getItemMeta() instanceof PotionMeta meta
        && (meta.getBasePotionType() == PotionType.HEALING
            || meta.getBasePotionType() == PotionType.STRONG_HEALING);
  }

  static String label(ItemStack i) {
    if (potion(i.getType())
        && i.getItemMeta() instanceof PotionMeta meta
        && meta.getBasePotionType() != null)
      return switch (meta.getBasePotionType()) {
        case STRONG_HEALING -> "Splash Healing II";
        case SWIFTNESS -> "Speed Potion";
        default -> Panel.pretty(meta.getBasePotionType().name()) + " Potion";
      };
    return i.getType() == Material.COOKED_BEEF ? "Steak" : Panel.pretty(i.getType().name());
  }

  static final List<String> PARTS =
      List.of(
          "SWORD", "ROD", "BOW", "HEAL", "WATER", "LAVA", "PEARLS", "PICK", "STEAK", "ARROWS",
          "AXE", "SHOVEL", "FIRE", "SPEED", "INVIS");
  static final List<String> ARMOR = List.of("BOOTS", "LEGS", "CHEST", "HELMET");

  static int slot(String name) {
    int i = PARTS.indexOf(name);
    if (i >= 0) return i;
    check(ARMOR.contains(name), "Unknown kit item " + name);
    return 36 + ARMOR.indexOf(name);
  }

  // Read the original role slots before applying personal inventory overrides. Never sell custom
  // admin items.
  private final Map<String, ItemStack[]> catalog = new HashMap<>();

  Map<String, ItemStack> supplies(String kit) {
    Map<String, ItemStack> result = new LinkedHashMap<>();
    var parts = catalog.get(mode() + "." + kit);
    for (int i = PARTS.size(); i < 36; i++) {
      var item = parts[i];
      if (item == null || healing(item) || item.getType() == Material.STICK) continue;
      if (kit.equals("archer") || kit.equals("rogue") && item.getType() != Material.GOLDEN_SWORD)
        continue;
      result.putIfAbsent(item.getType().name(), item);
    }
    if (kit.equals("bard")) result.putIfAbsent("GHAST_TEAR", new ItemStack(Material.GHAST_TEAR, 8));
    return result;
  }

  ItemStack part(String kit, String name) {
    if (!PARTS.contains(name) && !ARMOR.contains(name)) {
      ItemStack item = supplies(kit).get(name);
      check(item != null, "Unavailable class item.");
      return item.clone();
    }
    ItemStack[] parts = catalog.get(mode() + "." + kit);
    int slot = slot(name);
    check(parts != null && parts[slot] != null, "Unavailable kit item.");
    return parts[slot].clone();
  }

  ItemStack part(String name) {
    return part("diamond", name);
  }

  static void preview(Inventory inv, ItemStack[] contents) {
    Map<ItemStack, Integer> grouped = new LinkedHashMap<>();
    for (var i : contents)
      if (i != null && !i.getType().isAir()) {
        var one = i.clone();
        one.setAmount(1);
        grouped.merge(one, i.getAmount(), Integer::sum);
      }
    int index = 0;
    for (var entry : grouped.entrySet()) {
      if (index == inv.getSize()) break;
      var icon = entry.getKey().clone();
      int count = entry.getValue();
      if (count <= icon.getMaxStackSize()) icon.setAmount(count);
      else {
        var meta = icon.getItemMeta();
        var lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<String>();
        lore.add(color("&c× " + count + " &7in this kit"));
        meta.setLore(lore);
        icon.setItemMeta(meta);
      }
      inv.setItem(index++, icon);
    }
    Panel.fill(inv);
  }

  static boolean potion(Material type) {
    return type == Material.POTION
        || type == Material.SPLASH_POTION
        || type == Material.LINGERING_POTION;
  }

  // Replace only healing potions once per loadout. Never change the stored HCF inventory.
  static ItemStack[] appleKit(ItemStack[] original) {
    ItemStack[] copy = original.clone();
    int first = -1;
    boolean apples = false;
    for (int i = 0; i < copy.length; i++) {
      ItemStack item = copy[i];
      if (item == null) continue;
      if (item.getType() == Material.GOLDEN_APPLE) apples = true;
      if (healing(item)) {
        if (first < 0) first = i;
        copy[i] = null;
      }
    }
    if (!apples && first >= 0) copy[first] = new ItemStack(Material.GOLDEN_APPLE, 32);
    return copy;
  }

  final Map<String, String> active = new HashMap<>(), warming = new HashMap<>();
  final Map<String, Integer> energy = new HashMap<>();

  static final class Menu implements InventoryHolder {
    final String path;
    final boolean edit;
    final Inventory inventory;

    Menu(String path, boolean edit, int size, String title) {
      this.path = path;
      this.edit = edit;
      inventory = Bukkit.createInventory(this, size, color(title));
    }

    @Override
    public Inventory getInventory() {
      return inventory;
    }
  }

  ItemStack resolveItem(String input, int count) {
    String value = w.file("items").getString(low(input), input);
    String[] parts = value.split(" ");
    Material type = mat(parts[0]);
    ItemStack i = new ItemStack(type, count);
    if (parts.length > 1 && i.getItemMeta() instanceof PotionMeta potion) {
      potion.setBasePotionType(PotionType.valueOf(parts[1]));
      i.setItemMeta(potion);
    } else if (parts.length > 1 && type == Material.SPAWNER)
      i = mark(named(type, "&b" + parts[1] + " Spawner"), "spawner:" + parts[1]);
    i.setAmount(count);
    return i;
  }

  Items(Warden w) {
    super(w);
  }

  static Enchantment ench(String s) {
    Enchantment e = Registry.ENCHANTMENT.get(NamespacedKey.minecraft(low(s)));
    check(e != null, "Invalid enchantment.");
    return e;
  }

  static PotionEffectType effect(String n) {
    String key =
        switch (n) {
          case "FAST_DIGGING" -> "haste";
          case "DAMAGE_RESISTANCE" -> "resistance";
          case "SLOW" -> "slowness";
          case "JUMP" -> "jump_boost";
          case "INCREASE_DAMAGE" -> "strength";
          default -> low(n);
        };
    return Registry.EFFECT.get(NamespacedKey.minecraft(key));
  }

  void load() {
    for (String n : List.of("kits", "uhcf-kits")) {
      try (var stream = w.getResource(n + ".yml")) {
        var stock =
            org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(
                new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8));
        for (String role : stock.getKeys(false)) {
          var original = loadSlots(stock.getConfigurationSection(role));
          var custom = w.file(n).getConfigurationSection(role);
          if (custom != null) {
            var selected = loadSlots(custom);
            for (int i = 0; i < original.length; i++)
              if (original[i] != null
                  && selected[i] != null
                  && original[i].getType() == selected[i].getType()
                  && (!potion(original[i].getType())
                      || label(original[i]).equals(label(selected[i])))) original[i] = selected[i];
          }
          catalog.put((n.equals("kits") ? "HCF." : "UHCF.") + role, original);
        }
      } catch (java.io.IOException e) {
        throw new IllegalStateException(e);
      }
    }
    var normal = loadProfile("kits", "kits", Map.of());
    var ultra = loadProfile("uhcf-kits", "uhcfKits", normal);
    ultra.replaceAll((key, kit) -> new Kit(kit.type, kit.delay, appleKit(kit.contents)));
    hcf = normal;
    uhcf = ultra;
  }

  private Map<String, Kit> loadProfile(String fileName, String root, Map<String, Kit> fallback) {
    var file = w.file(fileName);
    var next = new LinkedHashMap<String, Kit>();
    for (String n : file.getKeys(false)) {
      var k = file.getConfigurationSection(n);
      ItemStack[] items = loadSlots(k);
      next.put(name(n), new Kit(k.getString("type"), k.getInt("delay"), items));
    }
    fallback.forEach(next::putIfAbsent);
    for (String n : keys(root)) {
      String k = root + "." + n + ".";
      if (d.getBoolean(k + "removed")) {
        next.remove(n);
        continue;
      }
      Kit base = next.getOrDefault(n, new Kit("NORMAL", 60, new ItemStack[41]));
      next.put(
          n,
          new Kit(
              base.type,
              d.getInt(k + "delay", base.delay),
              d.contains(k + "inventory") ? read(k + "inventory", 41) : base.contents));
    }
    return next;
  }

  private ItemStack[] loadSlots(org.bukkit.configuration.ConfigurationSection k) {
    ItemStack[] items = new ItemStack[41];
    for (String slot : keys(k, "slots")) {
      var x = k.getConfigurationSection("slots." + slot);
      Material m = mat(x.getString("material"));
      ItemStack i = x.contains("name") ? named(m, x.getString("name")) : new ItemStack(m);
      i.setAmount(x.getInt("amount", 1));
      if (x.contains("potion")) {
        PotionMeta meta = (PotionMeta) i.getItemMeta();
        meta.setBasePotionType(PotionType.valueOf(x.getString("potion")));
        i.setItemMeta(meta);
      }
      for (String key : keys(x, "enchants"))
        i.addUnsafeEnchantment(ench(key), x.getInt("enchants." + key));
      items[num(slot, 0, 40)] = i;
    }
    return items;
  }

  void store(String path, ItemStack[] items) {
    d.createSection(path);
    for (int i = 0; i < items.length; i++)
      if (items[i] != null && !items[i].getType().isAir()) d.set(path + "." + i, items[i].clone());
  }

  ItemStack[] read(String path, int size) {
    ItemStack[] items = new ItemStack[size];
    for (int i = 0; i < size; i++) {
      ItemStack v = d.getItemStack(path + "." + i);
      if (v != null) items[i] = v.clone();
    }
    return items;
  }

  boolean canEquip(Player p, String n) {
    Kit k = kits().get(n);
    return k != null
        && (k.type.equals("KITMAP") && on("KITMAP_MODE.ENABLED")
            || admin(p)
            || p.hasPermission("warden.kit." + n)
            || w.menus.kits != null
                && p.hasPermission("essentials.kit")
                && p.hasPermission("essentials.kits." + n));
  }

  void equip(Player p, String n, boolean force) {
    Kit k = kits().get(n);
    check(k != null, "Unknown kit. Use /warden kits.");
    if (!force) {
      check(!tagged(p) && !w.social.locked(p), "Unavailable right now.");
      check(canEquip(p, n), lang("NO_PERMISSION"));
      String path = user(p) + "kits." + n;
      ready(path);
      timer(path, k.delay < 0 ? 315360000L : k.delay);
    }
    boolean empty = p.getInventory().isEmpty();
    for (int i = 0; i < k.contents.length; i++) {
      ItemStack item = k.contents[i];
      if (item == null) continue;
      if (empty || p.getInventory().getItem(i) == null) p.getInventory().setItem(i, item.clone());
      else give(p, item);
    }
    say(p, "Kits", "Equipped &b" + mode() + " " + Panel.pretty(n) + "&7.");
  }

  void clearClass(Player p) {
    active.remove(id(p));
    warming.remove(id(p));
    energy.remove(id(p));
  }

  String wearing(Player p) {
    ItemStack[] armor = p.getInventory().getArmorContents();
    if (armor[0] == null) return "";
    String prefix = armor[0].getType().name().split("_")[0];
    for (ItemStack item : armor)
      if (item == null || !item.getType().name().startsWith(prefix + "_")) return "";
    return switch (prefix) {
      case "GOLDEN" -> "BARD";
      case "IRON" -> "MINER";
      case "LEATHER" -> "ARCHER";
      case "CHAINMAIL" -> "ROGUE";
      default -> "";
    };
  }

  String role(Player p) {
    return active.getOrDefault(id(p), "");
  }

  void passives(Player p, String path) {
    var c = w.file("classes");
    for (String key : keys(c, path))
      p.addPotionEffect(
          new PotionEffect(
              effect(key),
              key.equals("NIGHT_VISION") ? 240 : 50,
              c.getInt(path + "." + key) - 1,
              true,
              false));
  }

  @Override
  void tick() {
    var c = w.file("classes");
    for (Player p : Bukkit.getOnlinePlayers()) {
      String r = wearing(p), i = id(p), u = user(p), k = r + "_CLASS.";
      if (p.isDead() || r.isEmpty() || !c.getBoolean(k + "ENABLED")) {
        clearClass(p);
        continue;
      }
      if (w.social.locked(p)) continue;
      if (!r.equals(role(p))) {
        if (!r.equals(warming.get(i))) {
          clearClass(p);
          warming.put(i, r);
          timer(u + "warm", c.getInt(k + "WARMUP"));
          continue;
        }
        if (left(u + "warm") > 0) continue;
        int limit = cfg("FACTION_PVP_CLASS_LIMIT." + r);
        if (limit >= 0
            && !party(p).isEmpty()
            && Bukkit.getOnlinePlayers().stream()
                    .filter(q -> team(p, q) && role(q).equals(r))
                    .count()
                >= limit) continue;
        active.put(i, r);
        warming.remove(i);
        say(
            p,
            "Kits",
            r.equals("BARD")
                ? "&c&lBard &7» Hold supplies near teammates. Right-click for a burst. &f/shop &7•"
                    + " Class supplies"
                : r + " class active.");
      }
      passives(p, k + "PASSIVE_EFFECTS");
      if (r.equals("MINER")) {
        String path = k + "POTION_EFFECT_REWARDS";
        for (String n : keys(c, path))
          if (d.getInt(u + "diamonds") >= Integer.parseInt(n))
            passives(p, path + "." + n + ".EFFECTS");
      }
      if (r.equals("BARD")) {
        energy.put(i, Math.min(c.getInt(k + "MAX_ENERGY"), energy.getOrDefault(i, 0) + 1));
        ability(p, p.getInventory().getItemInMainHand(), false);
      }
    }
  }

  boolean ability(Player p, ItemStack item, boolean click) {
    if (item == null
        || item.getType().isAir()
        || role(p).isEmpty()
        || w.social.locked(p)
        || !role(p).equals(wearing(p))
        || !tag(item).isEmpty()) return false;
    var c = w.file("classes");
    boolean bard = role(p).equals("BARD");
    String path =
        role(p)
            + "_CLASS."
            + (bard ? click ? "CLICKABLE_ITEMS" : "HOLDABLE_ITEMS" : "CLICKABLE_POTION_EFFECTS");
    for (String key : keys(c, path)) {
      String k = path + "." + key + ".";
      if (!item.getType().name().equals(c.getString(k + "MATERIAL"))) continue;
      if (protectedPvp(p) || safe(p.getLocation())) {
        if (click && bard)
          say(
              p,
              "Kits",
              safe(p.getLocation())
                  ? "Leave the safe zone to use Bard effects."
                  : "Bard effects require active PvP. Use /pvp enable to end protection.");
        return bard;
      }
      var potion =
          new PotionEffect(effect(key), c.getInt(k + "DURATION") * 20, c.getInt(k + "LEVEL") - 1);
      boolean self =
          !bard || c.getBoolean(k + "CAN_BARD_HIMSELF") && !c.getBoolean(k + "APPLY_TO_ENEMY");
      var targets = new java.util.ArrayList<Player>();
      if (self) targets.add(p);
      if (bard)
        for (Player q : p.getWorld().getPlayers())
          if (p != q
              && !q.isDead()
              && p.getLocation().distanceSquared(q.getLocation())
                  <= Math.pow(c.getInt(k + "DISTANCE"), 2)
              && team(p, q) != c.getBoolean(k + "APPLY_TO_ENEMY")
              && !safe(q.getLocation())
              && !protectedPvp(q)
              && !w.social.locked(q)
              && !w.duels.playing(q)
              && !w.duels.playing(p)) targets.add(q);
      if (click) {
        if (targets.isEmpty()) {
          say(
              p,
              "Kits",
              "No eligible "
                  + (c.getBoolean(k + "APPLY_TO_ENEMY") ? "enemies" : "teammates")
                  + " in range.");
          return true;
        }
        int cost = c.getInt(k + "ENERGY_NEEDED");
        String timer = user(p) + "ability";
        if (left(timer) > 0 || energy.getOrDefault(id(p), 0) < cost) {
          say(
              p,
              "Kits",
              left(timer) > 0
                  ? "Ability ready in " + fmt(left(timer)) + "."
                  : "Bard energy "
                      + energy.getOrDefault(id(p), 0)
                      + "/"
                      + cost
                      + " • Hold the item for passive effects.");
          return true;
        }
        timer(timer, c.getInt(k + "COOLDOWN"));
        if (bard) {
          energy.put(id(p), energy.getOrDefault(id(p), 0) - cost);
          if (c.getBoolean("BARD_CLASS.COMBAT_TAG_ON_CLICKABLE_ITEM"))
            timer(user(p) + "combat", cfg("COMBAT_TAG.DURATION"));
        }
        var remaining = item.clone();
        remaining.setAmount(item.getAmount() - 1);
        p.getInventory().setItemInMainHand(remaining.getAmount() == 0 ? null : remaining);
        if (bard)
          say(
              p,
              "Kits",
              "&c&lBard &7» &f"
                  + Panel.pretty(key)
                  + " "
                  + (potion.getAmplifier() + 1)
                  + " &7• "
                  + targets.size()
                  + " affected • "
                  + energy.get(id(p))
                  + " energy left");
      }
      for (Player target : targets) target.addPotionEffect(potion);
      return true;
    }
    return false;
  }

  void hit(Player p, Player a, EntityDamageByEntityEvent e) {
    var c = w.file("classes");
    String ar = "ARCHER_CLASS.ARCHER_TAG.";
    String back = "ROGUE_CLASS.BACKSTAB.";
    if (left(user(p) + "archer") > 0)
      e.setDamage(e.getDamage() * c.getDouble(ar + "DAMAGE_MULTIPLIER"));
    if (e.getDamager() instanceof Arrow
        && role(a).equals("ARCHER")
        && (!role(p).equals("ARCHER") || c.getBoolean(ar + "CAN_TAG_OTHER_ARCHERS"))) {
      timer(user(p) + "archer", c.getInt(ar + "DURATION"));
      say(
          a,
          "Kits",
          "Tagged "
              + (p.hasPotionEffect(effect("INVISIBILITY")) || p.isInvisible()
                  ? "&kUnknown&r"
                  : p.getName()));
    }
    var item = a.getInventory().getItemInMainHand();
    if (e.getDamager() == a
        && role(a).equals("ROGUE")
        && item.getType().name().equals(c.getString(back + "ITEM"))
        && left(user(a) + "backstab") == 0
        && p.getLocation()
                .getDirection()
                .dot(a.getLocation().toVector().subtract(p.getLocation().toVector()).normalize())
            < -.5) {
      timer(user(a) + "backstab", c.getInt(back + "COOLDOWN"));
      item.setAmount(0);
      e.setDamage(2 * c.getDouble(back + "DAMAGE"));
      if (c.getBoolean(back + "EFFECTS_ENABLED"))
        for (String n : keys(c, back + "EFFECTS"))
          a.addPotionEffect(
              new PotionEffect(
                  effect(n),
                  20 * c.getInt(back + "EFFECTS." + n + ".DURATION"),
                  c.getInt(back + "EFFECTS." + n + ".LEVEL") - 1));
    }
    PotionEffect strength = a.getPotionEffect(effect("INCREASE_DAMAGE"));
    if (!w.legacy() && strength != null && on("STRENGTH_NERF.ENABLED") && e.getDamager() == a)
      e.setDamage(
          Math.max(
              0,
              e.getDamage()
                  - 3
                      * (strength.getAmplifier() + 1)
                      * val(
                          "STRENGTH_NERF.STRENGTH_"
                              + (strength.getAmplifier() == 0 ? 1 : 2)
                              + "_NERF_PERCENTAGE")
                      / 100));
  }

  ItemStack bottle(int n) {
    return mark(
        named(
            Material.EXPERIENCE_BOTTLE,
            w.getConfig().getString("BOTTLE.NAME"),
            "&b" + n + " experience levels",
            "&7Right-click to redeem"),
        "xp:" + n);
  }

  void trophy(Player p, Player killer, List<ItemStack> drops) {
    if (on("DEATH_SIGN.ENABLED"))
      drops.add(
          named(
              Material.OAK_SIGN,
              w.getConfig().getString("DEATH_SIGN.NAME"),
              "&a" + killer.getName(),
              "killed",
              "&c" + p.getName(),
              LocalDate.now().toString()));
    ItemStack weapon = killer.getInventory().getItemInMainHand();
    if (!on("STAT_TRAK.ENABLED")
        || !w.getConfig()
            .getStringList("STAT_TRAK.TRACKING_ITEMS")
            .contains(weapon.getType().name())) return;
    var m = weapon.getItemMeta();
    var key = new NamespacedKey(w, "kills");
    int kills = m.getPersistentDataContainer().getOrDefault(key, PersistentDataType.INTEGER, 0) + 1;
    m.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, kills);
    List<String> lore = m.hasLore() ? m.getLore() : new ArrayList<>();
    String line =
        color(w.getConfig().getString("STAT_TRAK.KILLS_FORMAT").replace("<kills>", "" + kills));
    if (kills > 1 && !lore.isEmpty()) lore.set(0, line);
    else lore.addFirst(line);
    m.setLore(lore);
    weapon.setItemMeta(m);
  }

  @EventHandler
  void use(PlayerInteractEvent e) {
    if (e.getHand() != EquipmentSlot.HAND || !e.getAction().name().startsWith("RIGHT")) return;
    Player p = e.getPlayer();
    ItemStack i = e.getItem();
    String t = tag(i);
    if (t.startsWith("xp:")) {
      e.setCancelled(true);
      p.giveExpLevels(amount(t.substring(3)));
      i.setAmount(i.getAmount() - 1);
    } else if (ability(p, p.getInventory().getItemInMainHand(), true)) e.setCancelled(true);
  }

  void open(Player p, String path, String title, int size, boolean edit) {
    Inventory inv = new Menu(path, edit, size, title).inventory;
    inv.setContents(read(path, size));
    if (!edit) Panel.fill(inv);
    p.openInventory(inv);
  }

  void gui(Player p, boolean settings, String who) {
    String k = settings ? "PLAYER_SETTINGS." : "STATS_COMMAND.",
        path = k + (settings ? "SETTINGS" : "INVENTORY_ITEMS");
    var c = w.getConfig();
    var screen =
        new Panel.Screen(
            c.getString(k + "INVENTORY_NAME")
                .replace("<player>", d.getString(who + "name", p.getName())),
            cfg(k + "INVENTORY_SIZE") / 9);
    Inventory inv = screen.inv;
    for (String key : keys(c, path)) {
      String prefix = path + "." + key + ".";
      String label = c.getString(prefix + "NAME");
      String field =
          c.getString(prefix + (settings ? "SETTING" : "REPLACE")).replaceAll("[<>]", "");
      if (field.equals("publicchat")) field = "chat";
      String[] lore =
          settings
              ? c.getStringList(
                      prefix
                          + (d.getBoolean(who + "off." + field)
                              ? "TOGGLED_OFF_LORE"
                              : "TOGGLED_ON_LORE"))
                  .toArray(String[]::new)
              : new String[0];
      ItemStack i =
          named(
              mat(c.getString(prefix + "MATERIAL")),
              label + (settings ? "" : d.getInt(who + field)),
              lore);
      int slot = cfg(prefix + "SLOT") - 1;
      String option = field;
      if (settings)
        screen.action(
            slot,
            i,
            click -> {
              flip(user(p) + "off." + option);
              gui(p, true, who);
            });
      else inv.setItem(slot, i);
    }
    screen.navigate(p, k, () -> gui(p, settings, who));
  }

  @EventHandler
  void click(InventoryClickEvent e) {
    Menu m = e.getInventory().getHolder() instanceof Menu menu ? menu : null;
    if (m == null || m.edit) return;
    e.setCancelled(true);
  }

  @EventHandler
  void drag(InventoryDragEvent e) {
    Menu m = e.getInventory().getHolder() instanceof Menu menu ? menu : null;
    if (m != null && !m.edit) e.setCancelled(true);
  }

  @EventHandler
  void closed(InventoryCloseEvent e) {
    Menu m = e.getInventory().getHolder() instanceof Menu menu ? menu : null;
    if (m != null && m.edit) store(m.path, e.getInventory().getContents());
  }

  @Override
  boolean command(CommandSender s, String c, String[] a) {
    String x = low(arg(a, 0)), y = low(arg(a, 1)), z = arg(a, 2);
    switch (c) {
      case "loadout" -> {
        if (x.equals("list") || x.isBlank()) {
          say(s, "Kits", mode() + " kits • " + String.join(", ", kits().keySet()));
          return true;
        }
        if (!Set.of("create", "edit", "delay", "setdelay", "give", "remove").contains(x)) {
          equip(player(s), name(x), false);
          return true;
        }
        permit(s, "kit.admin");
        String k = kitRoot() + "." + name(y) + ".";
        if (x.equals("give")) {
          equip(online(y), name(z), true);
          return true;
        }
        check(x.equals("create") != kits().containsKey(y), "Check kit name.");
        switch (x) {
          case "create", "edit" -> {
            Player owner = player(s);
            if (x.equals("create")) {
              int delay = num(z, -1, 31536000);
              d.set(kitRoot() + "." + y, null);
              d.set(k + "delay", delay);
            }
            ItemStack[] contents = owner.getInventory().getContents();
            store(k + "inventory", w.uhcf() ? appleKit(contents) : contents);
          }
          case "remove" -> d.set(k + "removed", true);
          default -> d.set(k + "delay", num(z, -1, 31536000));
        }
        load();
        say(s, "Kits", mode() + " kit updated.");
      }
      case "mapkit" -> {
        boolean edit = x.equals("edit");
        if (edit) permit(s, "mapkit.edit");
        String path = w.uhcf() ? "uhcfMapkit" : "mapkit";
        int size = cfg("MAPKIT.INVENTORY_SIZE");
        Inventory menu =
            new Menu(
                    path,
                    edit,
                    size,
                    w.getConfig().getString("MAPKIT.INVENTORY_NAME") + " · " + mode())
                .inventory;
        // An editable chest only holds actual deposited items, never preview copies.
        ItemStack[] contents =
            !edit && !d.contains(path) && kits().containsKey("diamond")
                ? java.util.Arrays.copyOf(kits().get("diamond").contents, size)
                : read(path, size);
        if (edit) menu.setContents(contents);
        else preview(menu, w.uhcf() ? appleKit(contents) : contents);
        player(s).openInventory(menu);
      }
      case "stats", "settings" -> {
        Player p = player(s);
        gui(p, c.equals("settings"), x.isEmpty() || c.equals("settings") ? user(p) : find(x));
      }
      case "minereffect" -> {
        String k = "MINER_CLASS.POTION_EFFECT_REWARDS";
        for (String n : keys(w.file("classes"), k))
          say(
              s,
              "Kits",
              n
                  + " diamonds • "
                  + w.file("classes").getString(k + "." + n + ".NAME")
                  + " "
                  + keys(w.file("classes"), k + "." + n + ".EFFECTS"));
      }
      case "lastdeaths" -> {
        var history = d.getStringList((x.isEmpty() ? user(player(s)) : find(x)) + "deathsLog");
        say(
            s,
            "Kits",
            history.isEmpty()
                ? "No deaths recorded."
                : "Recent deaths • " + String.join("\n", history));
      }
      case "bottle" -> {
        Player p = player(s);
        check(p.getLevel() > 0, "Earn at least one experience level before bottling.");
        check(!x.isBlank(), "Use /bottle <levels>. You have " + p.getLevel() + " levels.");
        int n = num(x, 1, p.getLevel());
        p.giveExpLevels(-n);
        give(p, bottle(n));
        say(p, "Kits", "Bottled " + n + " experience levels.");
      }
      case "filter" -> {
        String u = user(player(s));
        switch (x) {
          case "toggle" -> flip(u + "filterOn");
          case "add", "remove" -> list(u + "filter", mat(y).name(), x.equals("add"));
          case "clear" -> d.set(u + "filter", null);
          default -> {}
        }
        say(
            s,
            "Kits",
            "Filter " + d.getBoolean(u + "filterOn") + " • " + d.getStringList(u + "filter"));
      }
      default -> {
        return false;
      }
    }
    return true;
  }
}
