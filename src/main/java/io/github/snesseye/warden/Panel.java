package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/** Holder identity, rather than a translated title, determines menu ownership. */
final class Panel extends Base {
  record Route(String key, Runnable render, Route parent) {
    Route next(String name, Runnable open) {
      for (Route r = this; r != null; r = r.parent)
        if (r.key.equals(name)) return new Route(name, open, r.parent);
      return new Route(name, open, this);
    }
  }

  static final class Screen implements InventoryHolder {
    Route route;
    // Confirmations and chat prompts can close the inventory while navigating.
    private static final Map<UUID, Route> returning = new HashMap<>();

    static void resume(Player p, Route route, Runnable action) {
      UUID id = p.getUniqueId();
      Route last = returning.put(id, route);
      try {
        action.run();
      } finally {
        if (last == null) returning.remove(id);
        else returning.put(id, last);
      }
    }

    static Route current(Player p) {
      return p.getOpenInventory().getTopInventory().getHolder() instanceof Screen s
          ? s.route
          : returning.get(p.getUniqueId());
    }

    void navigate(Player p, String name, Runnable render) {
      Route origin = current(p);
      route = origin == null ? new Route(name, render, null) : origin.next(name, render);
      if (route.parent != null) {
        for (int slot = inv.getSize() - 9; slot < inv.getSize(); slot++) {
          var item = inv.getItem(slot);
          if (!clicks.containsKey(slot)
              && (item == null
                  || item.getType() == pane(accent) && item.getItemMeta().isHideTooltip())) {
            button(slot, Material.ARROW, "&cBack", route.parent.render);
            break;
          }
        }
      }
      show(p);
    }

    final Inventory inv;
    final Map<Integer, Consumer<ClickType>> clicks = new HashMap<>();
    Runnable closed;
    BiConsumer<Integer, ClickType> bottom;

    Screen(String title, int rows) {
      inv = Bukkit.createInventory(this, rows * 9, color("&8" + title));
    }

    @Override
    public Inventory getInventory() {
      return inv;
    }

    void action(int slot, ItemStack icon, Consumer<ClickType> click) {
      inv.setItem(slot, icon);
      clicks.put(slot, click);
    }

    void button(int slot, Material icon, String text, Runnable run, String... lore) {
      action(slot, named(icon, "&f" + text, lore), click -> run.run());
    }

    void show(Player p) {
      fill(inv);
      p.openInventory(inv);
    }
  }

  static Material pane(String code) {
    String dye =
        switch (code) {
          case "0" -> "BLACK";
          case "1", "9" -> "BLUE";
          case "2" -> "GREEN";
          case "3" -> "CYAN";
          case "4", "c" -> "RED";
          case "5" -> "PURPLE";
          case "6" -> "ORANGE";
          case "7" -> "LIGHT_GRAY";
          case "8" -> "GRAY";
          case "a" -> "LIME";
          case "b" -> "LIGHT_BLUE";
          case "d" -> "MAGENTA";
          case "e" -> "YELLOW";
          default -> "WHITE";
        };
    return Material.valueOf(dye + "_STAINED_GLASS_PANE");
  }

  static void fill(Inventory inv) {
    var pane = new ItemStack(pane(accent));
    var meta = pane.getItemMeta();
    meta.setHideTooltip(true);
    pane.setItemMeta(meta);
    for (int i = 0; i < inv.getSize(); i++) if (inv.getItem(i) == null) inv.setItem(i, pane);
  }

  record Input(Consumer<String> send, Runnable cancel, long expires, Route route) {}

  final Map<UUID, Input> prompts = new ConcurrentHashMap<>();

  Panel(Warden w) {
    super(w);
  }

  static boolean trusted(Player p) {
    return admin(p) || p.hasPermission("warden.configure");
  }

  void guard(Player p, Runnable action) {
    try {
      if (p.isOnline()) action.run();
    } catch (Denied | IllegalArgumentException ex) {
      say(p, "Menu", "&c" + ex.getMessage());
    } catch (Exception ex) {
      w.getLogger().log(java.util.logging.Level.SEVERE, "Panel error", ex);
      say(p, "Menu", "&cAction failed. Check the console.");
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  void click(InventoryClickEvent e) {
    if (!(e.getInventory().getHolder() instanceof Screen menu)) return;
    e.setCancelled(true);
    if (!(e.getWhoClicked() instanceof Player p) || d.getBoolean(user(p) + "frozen")) return;
    ClickType type = e.getClick();
    if (!type.isLeftClick() && !type.isRightClick()) return;
    int slot = e.getRawSlot(), index = e.getSlot();
    if (slot < 0) return;
    Bukkit.getScheduler()
        .runTask(
            w,
            () ->
                guard(
                    p,
                    () -> {
                      if (p.getOpenInventory().getTopInventory().getHolder() != menu) return;
                      if (slot >= menu.inv.getSize()) {
                        if (menu.bottom != null
                            && index >= 0
                            && index < 36
                            && !w.teams.isClaimTool(p.getInventory().getItem(index)))
                          menu.bottom.accept(index, type);
                      } else if (menu.clicks.containsKey(slot)) menu.clicks.get(slot).accept(type);
                    }));
  }

  @EventHandler
  void drag(InventoryDragEvent e) {
    if (e.getInventory().getHolder() instanceof Screen) e.setCancelled(true);
  }

  @EventHandler
  void close(InventoryCloseEvent e) {
    if (e.getInventory().getHolder() instanceof Screen m && m.closed != null) m.closed.run();
  }

  @EventHandler
  void quit(PlayerQuitEvent e) {
    prompts.remove(e.getPlayer().getUniqueId());
  }

  @EventHandler(priority = EventPriority.LOWEST)
  void input(AsyncPlayerChatEvent e) {
    Player p = e.getPlayer();
    Input in = prompts.remove(p.getUniqueId());
    if (in == null) return;
    e.setCancelled(true);
    String value = e.getMessage().trim();
    Bukkit.getScheduler()
        .runTask(
            w,
            () ->
                guard(
                    p,
                    () -> {
                      Screen.resume(
                          p,
                          in.route,
                          () -> {
                            if (value.equalsIgnoreCase("cancel") || in.expires < now())
                              in.cancel.run();
                            else in.send.accept(value);
                          });
                    }));
  }

  void prompt(Player p, String label, Consumer<String> send, Runnable cancel) {
    Input input = new Input(send, cancel, now() + 60, Screen.current(p));
    p.closeInventory();
    prompts.put(p.getUniqueId(), input);
    say(p, "Menu", "&f" + label + "\n&7Type in chat within 60 seconds or type &fcancel&7.");
    Bukkit.getScheduler()
        .runTaskLater(
            w,
            () -> {
              if (prompts.remove(p.getUniqueId(), input) && p.isOnline())
                say(p, "Menu", "Input expired.");
            },
            1200);
  }

  void shutdown() {
    prompts.clear();
    for (Player p : Bukkit.getOnlinePlayers())
      if (p.getOpenInventory().getTopInventory().getHolder() instanceof Screen) p.closeInventory();
  }

  void confirm(Player p, String title, Runnable ok, Runnable back) {
    Screen m = new Screen(title, 3);
    m.button(
        11,
        Material.LIME_CONCRETE,
        "&aConfirm",
        () -> {
          p.closeInventory();
          Screen.resume(p, m.route, ok);
        });
    m.button(15, Material.RED_CONCRETE, "&cCancel", back);
    m.navigate(p, "confirm", () -> back.run());
  }

  // Reserve the perimeter for glass and navigation. Balance short rows across the middle.
  static int centered(int index, int total) {
    int rows = (total + 6) / 7;
    int base = total / rows, extra = total % rows;
    for (int row = 0; row < rows; row++) {
      int n = base + (row < extra ? 1 : 0);
      if (index < n)
        return 9 * (row + 1) + (9 - n) / 2 + index + (n % 2 == 0 && index >= n / 2 ? 1 : 0);
      index -= n;
    }
    throw new IllegalArgumentException("Invalid item index.");
  }

  static String pretty(String key) {
    String s = low(key).replace('_', ' ');
    return s.isBlank() ? "—" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
  }

  static String shortText(Object value) {
    String v = String.valueOf(value);
    return v.length() > 48 ? v.substring(0, 45) + "…" : v;
  }

  void command(Player p, String cmd, String args) {
    var pluginCommand = w.getCommand(cmd);
    check(pluginCommand != null, "Unavailable.");
    p.closeInventory();
    pluginCommand.execute(p, cmd, args.isBlank() ? new String[0] : args.trim().split(" +"));
  }

  void home(Player p) {
    prompts.remove(p.getUniqueId());
    Screen m = new Screen("Warden  ·  " + (w.uhcf() ? "UHCF" : "HCF"), 4);
    m.button(
        10,
        Material.SHIELD,
        "Faction",
        () -> command(p, "f", party(p).isBlank() ? "help" : "show"),
        "&7" + w.teams.display(party(p)));
    m.button(11, Material.DIAMOND_CHESTPLATE, "Class kits", () -> kits(p));
    m.button(12, Material.ENDER_CHEST, "Ender chest", () -> w.market.chest(p));
    m.button(13, Material.EMERALD, "Market", () -> w.market.menu(p));
    m.button(14, Material.TRIPWIRE_HOOK, "Crates & envoys", () -> w.rewards.menu(p, false));
    m.button(15, Material.PAPER, "Statistics", () -> w.items.gui(p, false, user(p)));
    m.button(16, Material.COMPARATOR, "My settings", () -> w.items.gui(p, true, user(p)));
    m.button(
        19,
        Material.COMPASS,
        "Return to spawn",
        () -> {
          check(w.market.available(p), "Unavailable.");
          p.closeInventory();
          w.combat.toSpawn(p);
        },
        "&7Instant outside combat.");
    m.button(20, Material.NETHER_STAR, "Ranks & daily rewards", () -> w.store.menu(p));
    m.button(21, Material.AMETHYST_SHARD, "My perks", () -> w.store.perks(p));
    m.button(23, Material.GOLD_INGOT, "Faction shop", () -> w.market.factionShop(p));
    m.button(24, Material.GOLDEN_SWORD, "Duels", () -> w.duels.menu(p));

    m.button(
        22,
        Material.CHEST,
        "Auction house",
        () -> w.auctions.browse(p, false, 0),
        "&7Buy from players or sell your held stack.");
    if (w.menus.warps != null)
      m.button(25, Material.ENDER_PEARL, "Warps", () -> w.menus.warps.open(p, 0));
    m.navigate(p, "main", () -> home(p));
  }

  void kits(Player p) {
    kits(p, 0);
  }

  void kits(Player p, int page) {
    String mode = w.items.mode();
    var entries = new ArrayList<>(w.items.kits().entrySet());
    Screen m = new Screen(mode + "  ·  Class kits", entries.size() <= 7 ? 3 : 6);
    int start = page * 45;
    for (int i = start; i < Math.min(start + 45, entries.size()); i++) {
      var entry = entries.get(i);
      String name = entry.getKey();
      var kit = entry.getValue();
      Material icon =
          switch (name) {
            case "archer" -> Material.BOW;
            case "diamond" -> Material.DIAMOND_CHESTPLATE;
            case "bard" -> Material.GOLDEN_HELMET;
            case "rogue" -> Material.GOLDEN_SWORD;
            case "builder" -> Material.DIAMOND_PICKAXE;
            case "king" -> Material.NETHER_STAR;
            case "starter" -> Material.COOKED_BEEF;
            default -> Material.CHEST;
          };
      int apples = 0, potions = 0;
      for (var item : kit.contents())
        if (item != null) {
          if (Items.healing(item)) potions += item.getAmount();
          if (item.getType() == Material.GOLDEN_APPLE) apples += item.getAmount();
        }
      String healing =
          apples > 0
              ? "&6" + apples + " golden apples"
              : potions > 0 ? "&d" + potions + " healing splashes" : "&7Utility kit";
      m.action(
          entries.size() <= 7 ? i + 10 : i - start,
          named(
              icon,
              "&f" + pretty(name),
              healing,
              "&7Left-click to claim",
              "&7Right-click to preview"),
          click -> {
            if (!mode.equals(w.items.mode())) {
              kits(p);
              return;
            }
            if (click.isRightClick()) {
              var current = w.items.kits().get(name);
              if (current == null) {
                kits(p);
                return;
              }
              Screen view = new Screen(mode + "  ·  " + pretty(name), 6);
              Items.preview(view.inv, current.contents());
              view.navigate(p, "preview:" + name, () -> kits(p, page));
            } else {
              w.items.equip(p, name, false);
              p.closeInventory();
            }
          });
    }

    if (page > 0) m.button(48, Material.ARROW, "Previous", () -> kits(p, page - 1));
    if (start + 45 < entries.size()) m.button(50, Material.ARROW, "Next", () -> kits(p, page + 1));
    if (w.menus.kits != null)
      m.button(
          m.inv.getSize() - 5, Material.CHEST, "Essentials kits", () -> w.menus.kits.open(p, 0));
    m.navigate(p, "kits", () -> kits(p, page));
  }

  void choose(
      Player p,
      String title,
      List<String> options,
      Material icon,
      int page,
      Consumer<String> choose,
      Runnable back) {
    Screen m = new Screen(title, 6);
    int start = page * 45;
    for (int i = start; i < Math.min(start + 45, options.size()); i++) {
      String v = options.get(i);
      m.button(i - start, icon, v, () -> choose.accept(v));
    }
    if (options.isEmpty()) m.inv.setItem(22, named(Material.PAPER, "&7Nothing here yet"));

    if (page > 0)
      m.button(
          48,
          Material.ARROW,
          "Previous",
          () -> choose(p, title, options, icon, page - 1, choose, back));
    if (start + 45 < options.size())
      m.button(
          50,
          Material.ARROW,
          "Next",
          () -> choose(p, title, options, icon, page + 1, choose, back));
    m.navigate(p, "choose:" + title, () -> choose(p, title, options, icon, page, choose, back));
  }

  void adminHome(Player p) {
    permit(p, "configure");
    prompts.remove(p.getUniqueId());
    Screen m = new Screen("Administration", 6);
    m.button(
        10,
        Material.GRASS_BLOCK,
        "Mode &a" + (w.uhcf() ? "UHCF" : "HCF"),
        () -> switchRule(p, "SERVER_MODE", w.uhcf() ? "HCF" : "UHCF"),
        "&7HCF • Potion kits",
        "&7UHCF • Golden apple kits",
        "&7Existing inventory stays untouched.");
    m.button(30, Material.NAME_TAG, "Player ranks", () -> w.store.ranks(p));
    m.button(28, Material.CHEST, "Kit settings", () -> kitSettings(p));
    m.button(
        32,
        Material.SLIME_BALL,
        "PvP knockback",
        () -> browse(p, "config", "PVP_KNOCKBACK", 0, () -> adminHome(p)),
        "&7Tune legacy and modern melee.");
    m.button(
        11,
        Material.IRON_SWORD,
        "Combat &a" + (w.legacy() ? "1.7" : "1.9+"),
        () -> switchRule(p, "COMBAT_STYLE", w.legacy() ? "MODERN" : "LEGACY"),
        "&71.7 rapid attacks or 1.9+ cooldowns");
    m.button(12, Material.DIAMOND_PICKAXE, "Mines", () -> w.mines.menu(p));
    m.button(13, Material.TRIPWIRE_HOOK, "Crates & envoys", () -> w.rewards.menu(p, true));
    m.button(14, Material.EMERALD, "Shopkeepers", () -> w.market.shopAdmin(p));
    m.button(15, Material.FILLED_MAP, "Claims & events", () -> tools(p));
    m.button(16, Material.BOOK, "All settings", () -> files(p));
    m.button(19, Material.PINK_DYE, "&cSystem color", () -> colors(p));
    m.button(
        25,
        Material.NETHER_STAR,
        "Store",
        () -> browse(p, "config", "STORE", 0, () -> adminHome(p)));
    m.button(
        29,
        Material.GOLDEN_HELMET,
        "Ranks",
        () -> browse(p, "config", "RANKS", 0, () -> adminHome(p)));
    m.button(
        33,
        Material.GRASS_BLOCK,
        "Frontier",
        () -> browse(p, "config", "FRONTIER", 0, () -> adminHome(p)));
    m.button(
        34, Material.IRON_BARS, "Duels", () -> browse(p, "config", "DUELS", 0, () -> adminHome(p)));
    m.button(
        20,
        Material.ENDER_PEARL,
        "Pearls",
        () -> browse(p, "config", "ENDER_PEARL", 0, () -> adminHome(p)));
    m.button(
        21,
        Material.NETHER_STAR,
        "Kill effects",
        () -> browse(p, "config", "KILL_EFFECTS", 0, () -> adminHome(p)));
    m.button(
        22, Material.OAK_SIGN, "Sidebar", () -> browse(p, "scoreboard", "", 0, () -> adminHome(p)));
    m.button(
        23,
        Material.ENDER_CHEST,
        "Storage",
        () -> browse(p, "config", "STORAGE", 0, () -> adminHome(p)));
    m.button(
        24,
        Material.GOLD_INGOT,
        "Trading",
        () -> browse(p, "config", "TRADING", 0, () -> adminHome(p)));

    m.button(
        38,
        Material.BARREL,
        "Auction house",
        () -> browse(p, "config", "AUCTION_HOUSE", 0, () -> adminHome(p)));
    m.button(31, Material.SPYGLASS, "Search settings", () -> search(p));
    m.button(
        37,
        Material.ENCHANTED_BOOK,
        "Special items",
        () -> w.rewards.catalog(p, 0),
        "&7Click any reward to take it.");
    if (staff(p)) m.button(39, Material.SPYGLASS, "Staff tools", () -> w.social.controls.home(p));
    m.button(
        41,
        Material.GOLD_BLOCK,
        "Shop prices",
        () -> browse(p, "config", "FACTION_SHOP", 0, () -> adminHome(p)));
    if (admin(p))
      m.button(
          40,
          Material.REPEATER,
          "GitHub updates",
          () -> browse(p, "config", "UPDATES", 0, () -> adminHome(p)),
          "&7" + w.updates.status);
    if (admin(p))
      m.button(
          42,
          Material.CLOCK,
          "Check for updates",
          () -> w.updates.checkNow(p),
          "&7" + w.updates.status);
    if (admin(p))
      m.button(43, Material.REPEATER, "Reload configuration", () -> command(p, "admin", "reload"));
    var listing = w.motd.current();
    m.button(
        49,
        Material.OAK_HANGING_SIGN,
        "Server MOTD",
        () -> motd(p),
        listing.top(),
        listing.bottom(),
        "&7Edit the multiplayer server listing.");
    m.navigate(p, "admin", () -> adminHome(p));
  }

  void motd(Player p) {
    permit(p, "configure");
    var view = w.motd.current();
    Screen m = new Screen("Server MOTD", 3);
    Runnable refresh = () -> motd(p);
    m.button(
        10,
        view.enabled() ? Material.LIME_DYE : Material.GRAY_DYE,
        view.enabled() ? "&aEnabled" : "&7Disabled",
        () -> edit(p, "config", "MOTD.ENABLED", refresh),
        "&7Disable to show the server default.");
    for (int row = 0; row < 2; row++) {
      String key = row == 0 ? "MOTD.TITLE" : "MOTD.SUBTITLE";
      m.action(
          row == 0 ? 12 : 14,
          named(
              row == 0 ? Material.OAK_SIGN : Material.WRITABLE_BOOK,
              row == 0 ? "&fTitle" : "&fSubtitle",
              row == 0 ? view.top() : view.bottom(),
              "&7Use <mode>, <map>, <ip> and color codes.",
              "&eEdit &8• &7Right-click to restore default"),
          click -> {
            if (click.isRightClick()) reset(p, "config", key, refresh);
            else edit(p, "config", key, refresh);
          });
    }
    m.button(
        16,
        Material.COMPASS,
        "Preview",
        () -> {
          direct(p, view.message());
        },
        view.top(),
        view.bottom(),
        "&7Click for a chat preview.");
    m.navigate(p, "motd", refresh);
  }

  void kitSettings(Player p) {
    permit(p, "configure");
    Screen m = new Screen("Kit settings", 3);
    m.button(
        11,
        Material.SPLASH_POTION,
        "HCF kits",
        () -> browse(p, "kits", "", 0, () -> kitSettings(p)));
    m.button(
        13,
        Material.GOLDEN_APPLE,
        "UHCF kits",
        () -> browse(p, "uhcf-kits", "", 0, () -> kitSettings(p)));
    m.button(
        15,
        Material.CLOCK,
        "Healing & cooldowns",
        () -> browse(p, "config", "UHCF", 0, () -> kitSettings(p)));

    m.navigate(p, "kit-settings", () -> kitSettings(p));
  }

  void colors(Player p) {
    Screen m = new Screen("System color", 3);
    int slot = 1;
    for (String dye :
        List.of(
            "BLACK",
            "BLUE",
            "GREEN",
            "CYAN",
            "BROWN",
            "PURPLE",
            "ORANGE",
            "LIGHT_GRAY",
            "GRAY",
            "LIGHT_BLUE",
            "LIME",
            "CYAN",
            "RED",
            "PINK",
            "YELLOW",
            "WHITE")) {
      String code = Integer.toHexString(slot - 1);
      ChatColor tone = ChatColor.getByChar(code.charAt(0));
      m.button(
          slot++,
          Material.valueOf(dye + "_DYE"),
          tone + pretty(tone.name()),
          () -> {
            permit(p, "configure");
            write("config", "SYSTEM_COLOR", code);
            adminHome(p);
          });
    }

    m.navigate(p, "colors", () -> colors(p));
  }

  void switchRule(Player p, String key, String value) {
    confirm(
        p,
        "Switch to " + value + "?",
        () -> {
          permit(p, "configure");
          write("config", key, value);
          all("Menu", pretty(key) + " &f" + value);
          adminHome(p);
        },
        () -> adminHome(p));
  }

  void files(Player p) {
    choose(
        p,
        "Configuration",
        w.files.keySet().stream().sorted().toList(),
        Material.BOOK,
        0,
        n -> browse(p, n, "", 0, () -> files(p)),
        () -> adminHome(p));
  }

  void search(Player p) {
    prompt(
        p,
        "Find a setting by name",
        text -> {
          List<String> found = new ArrayList<>();
          for (var entry : w.files.entrySet())
            for (String key : entry.getValue().getKeys(true))
              if (low(key).replace('_', ' ').contains(low(text).replace('_', ' '))
                  && !entry.getValue().isConfigurationSection(key))
                found.add(entry.getKey() + "/" + key);
          choose(
              p,
              "Search results",
              found,
              Material.PAPER,
              0,
              s -> {
                String[] parts = s.split("/", 2);
                edit(p, parts[0], parts[1], () -> adminHome(p));
              },
              () -> adminHome(p));
        },
        () -> adminHome(p));
  }

  void tools(Player p) {
    permit(p, "configure");
    Screen m = new Screen("Claims & events", 6);
    Runnable back = () -> tools(p);
    m.button(
        10,
        Material.GOLDEN_HOE,
        "Mark region",
        () -> w.social.controls.corners(p),
        "&7Aim at a block and set a corner.");
    m.button(
        11,
        Material.WHITE_BANNER,
        "Create system faction",
        () -> ask(p, "Faction name", "f", "systemcreate ", back));
    m.button(
        12,
        Material.MAP,
        "Claim for faction",
        () ->
            prompt(
                p,
                "Faction to claim the marked region for",
                name -> {
                  permit(p, "f.admin");
                  w.teams.finishClaim(p, w.teams.resolve(name), false);
                  tools(p);
                },
                back));
    m.button(
        13,
        Material.BEACON,
        "Toggle safe zone",
        () -> ask(p, "System faction", "f", "safezone ", back));
    m.button(14, Material.CLOCK, "SOTW", () -> ask(p, "Duration, e.g. 2h", "sotw", "start ", back));
    m.button(
        15,
        Material.REDSTONE_BLOCK,
        "EOTW",
        () -> ask(p, "Duration, e.g. 10m", "eotw", "start ", back));
    m.button(
        16, Material.CHEST, "Edit event loot", () -> ask(p, "Reward name", "loot", "edit ", back));
    String[] tasks = {
      "koth create",
      "koth area",
      "koth start",
      "koth stop",
      "dtc set",
      "dtc start",
      "dtc stop",
      "conquest setcapzone",
      "conquest start",
      "conquest stop",
      "schedule create",
      "killtheking start",
      "enderdragon setspawn",
      "enderdragon start",
      "sotw stop",
      "eotw stop",
      "mapkit edit",
      "admin kits create",
      "admin kits edit",
      "mountain create",
      "mountain respawn"
    };
    for (int i = 0; i < tasks.length; i++) {
      String task = tasks[i];
      String[] parts = task.split(" ", 2);
      boolean input =
          task.startsWith("koth")
              || task.startsWith("mountain")
              || task.startsWith("admin")
              || task.contains("setcapzone")
              || task.startsWith("schedule")
              || task.startsWith("killtheking");
      m.button(
          18 + i,
          Material.PAPER,
          pretty(task),
          () -> {
            if (input)
              ask(
                  p,
                  task.equals("schedule create")
                      ? "Event day time • Hill daily 17:00"
                      : task.equals("admin kits create")
                          ? "Kit name and delay in seconds"
                          : "Enter name",
                  parts[0],
                  parts[1] + " ",
                  back);
            else command(p, parts[0], parts[1]);
          });
    }

    m.navigate(p, "tools", () -> tools(p));
  }

  void ask(Player p, String label, String cmd, String prefix, Runnable back) {
    prompt(p, label, s -> command(p, cmd, prefix + s), back);
  }

  void browse(Player p, String file, String root, int page, Runnable back) {
    permit(p, "configure");
    var c = w.file(file);
    var section = root.isEmpty() ? c : c.getConfigurationSection(root);
    check(section != null, "Section changed. Reopen this menu.");
    List<String> all = new ArrayList<>(section.getKeys(false));
    int start = page * 45;
    Runnable here = () -> browse(p, file, root, page, back);
    Screen m =
        new Screen(
            pretty(file)
                + "  ·  "
                + (root.isEmpty() ? "Settings" : pretty(root.substring(root.lastIndexOf('.') + 1))),
            6);
    for (int i = start; i < Math.min(start + 45, all.size()); i++) {
      String n = all.get(i), key = root.isEmpty() ? n : root + "." + n;
      Object value = c.get(key);
      if (value instanceof ConfigurationSection child)
        m.button(
            i - start,
            Material.CHEST,
            pretty(n),
            () -> browse(p, file, key, 0, here),
            "&7" + child.getKeys(false).size() + " settings");
      else
        m.action(
            i - start,
            named(
                value instanceof Boolean b
                    ? (b ? Material.LIME_DYE : Material.GRAY_DYE)
                    : value instanceof List ? Material.WRITABLE_BOOK : Material.PAPER,
                "&f" + pretty(n),
                "&7" + shortText(value),
                "&eClick to edit  &8•  &7Right-click for default"),
            click -> {
              if (click.isRightClick()) reset(p, file, key, here);
              else edit(p, file, key, here);
            });
    }

    if (page > 0)
      m.button(48, Material.ARROW, "Previous", () -> browse(p, file, root, page - 1, back));
    m.inv.setItem(
        49,
        named(
            Material.BOOK, "&7Page " + (page + 1) + " of " + Math.max(1, (all.size() + 44) / 45)));
    if (start + 45 < all.size())
      m.button(50, Material.ARROW, "Next", () -> browse(p, file, root, page + 1, back));
    m.navigate(p, "browse:" + file + ":" + root, () -> here.run());
  }

  void reset(Player p, String file, String key, Runnable back) {
    try (var stream = w.getResource(file + ".yml")) {
      Object value =
          YamlConfiguration.loadConfiguration(
                  new InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8))
              .get(key);
      check(value != null, "No built-in default.");
      confirm(
          p,
          "Restore default?",
          () -> {
            permit(p, "configure");
            write(file, key, value);
            back.run();
          },
          back);
    } catch (IOException ex) {
      throw new Denied("Could not read defaults.");
    }
  }

  void edit(Player p, String file, String key, Runnable back) {
    permit(p, "configure");
    Object old = w.file(file).get(key);
    Consumer<Object> update =
        next -> {
          permit(p, "configure");
          check(
              Objects.equals(old, w.file(file).get(key)),
              "Changed by another administrator. Reopen the menu.");
          write(file, key, next);
          back.run();
        };
    if (old instanceof Boolean b) {
      update.accept(!b);
      return;
    }
    if (old instanceof List<?> list) {
      listEdit(p, key, list.stream().map(Object::toString).toList(), 0, update, back);
      return;
    }
    List<String> options =
        switch (key) {
          case "UPDATES.MODE" -> Updates.MODES;
          case "STORE.MODE" -> List.of("FREE", "TEBEX");
          case "LEGACY.KNOCKBACK_PROFILE" -> List.of("COMBO", "CLASSIC");
          case "COMBAT_STYLE" -> List.of("MODERN", "LEGACY");
          case "SERVER_MODE" -> List.of("HCF", "UHCF");
          case "KILL_EFFECTS.EFFECT" -> Store.EFFECTS;
          case "DATASTORE" -> List.of("JSON", "YAML", "MONGO");
          default ->
              key.startsWith("CRATES.TYPES.") && key.endsWith(".STYLE")
                  ? CrateStyle.choices
                  : List.of();
        };
    if (!options.isEmpty()) {
      choose(
          p,
          pretty(key),
          options,
          Material.LEVER,
          0,
          choice -> confirm(p, "Use " + choice + "?", () -> update.accept(choice), back),
          back);
      return;
    }
    prompt(p, key + " &7• " + shortText(old), s -> update.accept(parse(old, s)), back);
  }

  void listEdit(
      Player p, String key, List<String> list, int page, Consumer<Object> update, Runnable back) {
    Screen m = new Screen("Edit list", 6);
    int start = page * 45;
    for (int i = start; i < Math.min(start + 45, list.size()); i++) {
      int index = i;
      m.action(
          i - start,
          named(
              Material.PAPER,
              "&f" + shortText(list.get(i)),
              "&7Click to change • Right-click to remove"),
          click -> {
            List<String> copy = new ArrayList<>(list);
            if (click.isRightClick())
              confirm(
                  p,
                  "Remove entry?",
                  () -> {
                    copy.remove(index);
                    update.accept(copy);
                  },
                  back);
            else
              prompt(
                  p,
                  list.get(index),
                  s -> {
                    copy.set(index, s);
                    update.accept(copy);
                  },
                  back);
          });
    }
    if (page > 0)
      m.button(
          48, Material.ARROW, "Previous", () -> listEdit(p, key, list, page - 1, update, back));
    if (start + 45 < list.size())
      m.button(50, Material.ARROW, "Next", () -> listEdit(p, key, list, page + 1, update, back));
    m.button(
        49,
        Material.LIME_DYE,
        "Add entry",
        () ->
            prompt(
                p,
                "New entry for " + key,
                s -> {
                  List<String> copy = new ArrayList<>(list);
                  copy.add(s);
                  update.accept(copy);
                },
                back));

    m.navigate(p, "list:" + key, () -> listEdit(p, key, list, page, update, back));
  }

  static Object parse(Object old, String input) {
    if (old instanceof Integer) return num(input, -100000000, 100000000);
    if (old instanceof Number) {
      double v = Double.parseDouble(input);
      check(Double.isFinite(v) && Math.abs(v) <= 100000000, "Invalid number.");
      return v;
    }
    check(!input.isBlank(), "Enter a value.");
    return input.equals("<empty>") ? "" : input;
  }

  static void validate(String key, Object value) {
    if (key.equals("SYSTEM_COLOR"))
      check(value.toString().matches("[0-9a-f]"), "Use a Minecraft color code.");
    if (key.equals("FRONTIER.GLASS"))
      check(mat(value.toString()).name().endsWith("GLASS"), "Use a glass block.");
    if (key.equals("FRONTIER.ORE_WEIGHTS")) Mines.palette((List<?>) value);
    if ((key.startsWith("LEGACY.COMBO.") || key.startsWith("PVP_KNOCKBACK."))
        && value instanceof Number number)
      check(number.doubleValue() >= 0 && number.doubleValue() <= 1, "Use a value between 0 and 1.");
    if (key.equals("FRONTIER.RUSH_EFFICIENCY")) num(value.toString(), 1, 30);
    if (key.equals("CLAIM_PREVIEW.SHOW_SECONDS")) num(value.toString(), 1, 600);
    if (key.equals("TIMEZONE")) ZoneId.of(value.toString());
    if (key.endsWith("INVENTORY_SIZE")) {
      int n = (int) value;
      check(n > 0 && n <= 54 && n % 9 == 0, "Use 9, 18, 27, 36, 45 or 54.");
    }
    if (key.endsWith(".MATERIAL") || key.endsWith(".material")) mat(value.toString());
    if (key.endsWith(".SLOT")) num(value.toString(), 1, key.startsWith("STAFF") ? 9 : 54);
    if (key.endsWith(".ROWS")) num(value.toString(), 3, 6);
    if (key.equals("BORDER_SIZE.OVERWORLD")) num(value.toString(), 1, 29999984);
    if (key.equals("COMBAT_STYLE"))
      check(Set.of("LEGACY", "MODERN").contains(value.toString()), "Select a combat style.");

    if (key.equals("MINES.PALETTE")) Mines.palette((List<?>) value);
    if (key.endsWith(".REWARDS")) Rewards.validatePool((List<?>) value);
    if (key.startsWith("CRATES.TYPES.") && key.endsWith(".BLOCK"))
      check(
          Rewards.crateBlock(mat(value.toString())),
          "Choose a chest, barrel, shulker box or beacon.");
    if (value instanceof Number n
        && (key.contains("INTERVAL")
            || key.endsWith("SECONDS")
            || key.endsWith("DURATION")
            || key.endsWith("COUNTDOWN")
            || key.endsWith("COOLDOWN")
            || key.endsWith("DISTANCE")
            || key.endsWith("STEP")
            || key.endsWith("PRICE"))) check(n.doubleValue() >= 0, "Must be non-negative.");
  }

  void write(String file, String key, Object value) {
    var c = w.file(file);
    Object before = c.get(key);
    Path target = w.getDataFolder().toPath().resolve(file + ".yml"),
        tmp = target.resolveSibling(file + ".tmp");
    try {
      validate(key, value);
      c.set(key, value);
      if (file.equals("config"))
        for (String category :
            List.of("PLAYER_SETTINGS.SETTINGS", "STATS_COMMAND.INVENTORY_ITEMS")) {
          int max = c.getInt(category.split("[.]")[0] + ".INVENTORY_SIZE");
          for (String name : keys(c, category))
            num(c.getString(category + "." + name + ".SLOT"), 1, max);
        }
      if (file.equals("kits") || file.equals("uhcf-kits")) w.items.load();
      c.save(tmp.toFile());
      Files.copy(
          target, target.resolveSibling(file + ".yml.bak"), StandardCopyOption.REPLACE_EXISTING);
      Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      if (file.equals("config")) w.reloadConfig();
      Base.accent = w.getConfig().getString("SYSTEM_COLOR", "c");
      Base.prefix = w.file("language").getString("PREFIX");
      w.motd.refresh(w);
      if (key.startsWith("CRATES.TYPES.") && key.endsWith(".BLOCK")) w.realm.crates();
      if (key.equals("BORDER_SIZE.OVERWORLD")) w.realm.border();
      if (key.equals("COMBAT_STYLE") || key.startsWith("LEGACY.")) w.fighting.sync();
    } catch (Exception e) {
      c.set(key, before);
      if (file.equals("kits") || file.equals("uhcf-kits")) w.items.load();
      throw new Denied("Setting unchanged. " + e.getMessage());
    }
  }

  @Override
  boolean command(CommandSender s, String c, String[] a) {
    return false;
  }
}
