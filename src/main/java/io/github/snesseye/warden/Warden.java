package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;

import java.io.File;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

public final class Warden extends JavaPlugin {
  final YamlConfiguration data = new YamlConfiguration();
  final Map<String, YamlConfiguration> files = new HashMap<>();
  Factions teams;
  Combat combat;
  Events events;
  Items items;
  Social social;
  Utilities util;
  Rules rules;
  Panel panel;
  Fighting fighting;
  Preview preview;
  Mines mines;
  Relics relics;
  Rewards rewards;
  Market market;
  EssentialsMenus menus;
  Auctions auctions;
  Updates updates;
  final ServerMotd motd = new ServerMotd();
  Wallet wallet;
  Realm realm;
  EndBuilds endBuilds;
  Duels duels;
  Store store;

  boolean legacy() {
    return getConfig().getString("COMBAT_STYLE", "MODERN").equalsIgnoreCase("LEGACY");
  }

  boolean uhcf() {
    return getConfig().getString("SERVER_MODE", "HCF").equalsIgnoreCase("UHCF");
  }

  List<Base> modules = List.of();
  private Storage storage;
  private boolean loaded;
  private final java.util.concurrent.ExecutorService writer =
      java.util.concurrent.Executors.newSingleThreadExecutor();

  YamlConfiguration file(String name) {
    return files.get(name);
  }

  // Compare entire stock kits, not individual slots. Filling holes in a custom kit can corrupt it.
  static boolean upgrade(
      String n,
      YamlConfiguration y,
      YamlConfiguration defaults,
      org.bukkit.configuration.ConfigurationSection old) {
    if (old == null) return false;
    boolean changed = false;
    if (n.endsWith("kits")) {
      for (String kit : old.getKeys(false)) {
        var section = y.getConfigurationSection(kit);
        if (section != null && leaves(section).equals(leaves(old.getConfigurationSection(kit)))) {
          y.set(kit, null);
          for (var e : leaves(defaults.getConfigurationSection(kit)).entrySet())
            y.set(kit + "." + e.getKey(), e.getValue());
          changed = true;
        }
      }
    } else {
      for (var e : leaves(old).entrySet()) {
        String key = e.getKey();
        if (java.util.Objects.equals(y.get(key), e.getValue())
            && !java.util.Objects.equals(defaults.get(key), e.getValue())) {
          y.set(key, defaults.get(key));
          changed = true;
        }
      }
    }
    return changed;
  }

  static Map<String, Object> leaves(org.bukkit.configuration.ConfigurationSection section) {
    Map<String, Object> result = new java.util.TreeMap<>();
    for (String key : section.getKeys(true))
      if (!section.isConfigurationSection(key)) result.put(key, section.get(key));
    return result;
  }

  void configure() throws Exception {
    YamlConfiguration stock;
    try (var stream = getResource("stock-v4.yml")) {
      stock =
          YamlConfiguration.loadConfiguration(
              new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8));
    }
    YamlConfiguration previous;
    try (var stream = getResource("stock-v5.yml")) {
      previous =
          YamlConfiguration.loadConfiguration(
              new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8));
    }
    YamlConfiguration haven;
    try (var stream = getResource("stock-v6.yml")) {
      haven =
          YamlConfiguration.loadConfiguration(
              new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8));
    }
    var next = new HashMap<String, YamlConfiguration>();
    for (String n :
        List.of(
            "config",
            "items",
            "kits",
            "uhcf-kits",
            "classes",
            "limiters",
            "scoreboard",
            "tab",
            "language")) {
      File f = new File(getDataFolder(), n + ".yml");
      if (!f.exists()) saveResource(f.getName(), false);
      var y = new YamlConfiguration();
      y.load(f);
      try (var stream = getResource(n + ".yml")) {
        var defaults =
            YamlConfiguration.loadConfiguration(
                new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8));
        boolean migration = upgrade(n, y, defaults, stock.getConfigurationSection(n));
        migration |=
            n.equals("config")
                && (!y.contains("FACTION_SHOP.BUY")
                    || !y.contains("AUCTION_HOUSE.ENABLED")
                    || !y.contains("CLAIM_PREVIEW.SHOW_SECONDS")
                    || !y.contains("UPDATES.MODE")
                    || !y.contains("MOTD.ENABLED"));
        migration |= upgrade(n, y, defaults, previous.getConfigurationSection(n));
        migration |= upgrade(n, y, defaults, haven.getConfigurationSection(n));
        migration |= n.equals("config") && !y.contains("FRONTIER.SUNNY_SPAWN");
        if (n.equals("config") && y.contains("SPAWN_WARMUP")) {
          y.set("SPAWN_WARMUP", null);
          migration = true;
        }
        if (n.equals("config") && y.contains("STAFF_MODE_ITEMS")) {
          migration = true;
          y.set("STAFF_MODE_ITEMS", null);
        }
        if (n.equals("tab")
            && y.getStringList("HEADER")
                .equals(List.of("&3&lWARDEN &8• &f<online> online", "&b<faction> &7| DTR &f<dtr>"))
            && y.getStringList("FOOTER")
                .equals(
                    List.of(
                        "&7Kills &f<kills> &8• &7Deaths &f<deaths> &8• &7Lives &f<lives>",
                        "&7<location> &8• &b<territory>"))) {
          y.set("HEADER", defaults.getStringList("HEADER"));
          y.set("FOOTER", defaults.getStringList("FOOTER"));
          y.save(f);
        }
        if (n.equals("scoreboard") && !y.contains("HEADERS")) {
          java.nio.file.Files.copy(
              f.toPath(),
              f.toPath().resolveSibling("scoreboard.previous.yml"),
              java.nio.file.StandardCopyOption.REPLACE_EXISTING);
          y = defaults;
          y.save(f);
        } else {
          var existing = Set.copyOf(y.getKeys(false));
          for (String path : defaults.getKeys(true))
            if (!defaults.isConfigurationSection(path)
                && !y.contains(path)
                && (!n.endsWith("kits") || !existing.contains(path.split("[.]")[0])))
              y.set(path, defaults.get(path));
          if (migration) {
            var backup = f.toPath().resolveSibling(n + ".before-v11.yml");
            if (!java.nio.file.Files.exists(backup)) java.nio.file.Files.copy(f.toPath(), backup);
            var temp = f.toPath().resolveSibling(n + ".v11.tmp");
            y.save(temp.toFile());
            java.nio.file.Files.move(
                temp,
                f.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                java.nio.file.StandardCopyOption.ATOMIC_MOVE);
          }
        }
      }
      if (n.equals("config")) {
        y.set("CHAT_FORMAT.TIMESTAMPS", null);
      }
      next.put(n, y);
    }
    ZoneId.of(next.get("config").getString("TIMEZONE", "UTC"));
    reloadConfig();
    files.putAll(next);
    Base.prefix = file("language").getString("PREFIX", "");
    Base.accent = getConfig().getString("SYSTEM_COLOR", "6");
    motd.refresh(this);
  }

  @Override
  public void onEnable() {

    try {
      configure();
      storage = new Storage(getDataFolder().toPath(), getConfig());
      realm = new Realm(this);
      realm.worlds();
      storage.load(data);
      teams = new Factions(this);
      combat = new Combat(this);
      events = new Events(this);
      items = new Items(this);
      social = new Social(this);
      util = new Utilities(this);
      rules = new Rules(this);
      endBuilds = new EndBuilds(this);
      Bukkit.getPluginManager().registerEvents(endBuilds, this);
      panel = new Panel(this);
      preview = new Preview(this);
      fighting = new Fighting(this);
      mines = new Mines(this);
      relics = new Relics(this);
      rewards = new Rewards(this);
      store = new Store(this);
      duels = new Duels(this);
      market = new Market(this);
      wallet = Wallet.open(this);
      auctions = new Auctions(this);
      updates = new Updates(this);
      menus = new EssentialsMenus(this);
      modules =
          List.of(
              panel,
              realm,
              duels,
              store,
              preview,
              fighting,
              mines,
              rewards,
              relics,
              market,
              auctions,
              teams,
              combat,
              events,
              items,
              social.controls,
              social,
              rules,
              util);
      for (var module : modules) Bukkit.getPluginManager().registerEvents(module, this);
      items.load();
      realm.start();
      menus.bind();
      Bukkit.getPluginManager().registerEvents(motd, this);
      Bukkit.getScheduler().runTaskTimer(this, rewards::animate, 1, 4);
      if (realm.main != null) new CoveRepair(this).start();
      Bukkit.getScheduler().runTaskTimer(this, combat::spiral, 1, 1);
      rules.recipes();
      fighting.sync();
      Bukkit.getScheduler()
          .runTaskTimer(
              this,
              () -> {
                for (var p : Bukkit.getOnlinePlayers()) social.board(p, false);
              },
              2,
              2);
      Bukkit.getScheduler().runTaskTimer(this, mines::fill, 1, 1);
      loaded = true;
      updates.start();
      Bukkit.getOnlinePlayers().forEach(combat::join);
      Bukkit.getScheduler()
          .runTaskTimer(
              this,
              () -> {
                for (Base m : modules)
                  try {
                    m.tick();
                  } catch (Exception e) {
                    getLogger()
                        .log(
                            java.util.logging.Level.SEVERE,
                            "Tick failed in " + m.getClass().getSimpleName(),
                            e);
                  }
              },
              20,
              20);
      long period = Math.max(10, getConfig().getInt("FACTIONS_AUTO_SAVE", 30)) * 20L;
      Bukkit.getScheduler().runTaskTimer(this, this::save, period, period);
      getLogger()
          .info(
              "Ready on "
                  + Bukkit.getBukkitVersion()
                  + " with "
                  + getDescription().getCommands().size()
                  + " commands.");
    } catch (Exception e) {
      getLogger().log(java.util.logging.Level.SEVERE, "Could not load Warden", e);
      Bukkit.getPluginManager().disablePlugin(this);
    }
  }

  void save() {
    String snapshot = data.saveToString();
    writer.submit(
        () -> {
          try {
            storage.write(snapshot);
            if (realm.main != null) {
              var marker = getDataFolder().toPath().resolve("haven.built");
              if (!java.nio.file.Files.exists(marker)) java.nio.file.Files.createFile(marker);
            }
          } catch (Exception e) {
            getLogger().log(java.util.logging.Level.SEVERE, "Could not save state", e);
          }
        });
  }

  @Override
  public void onDisable() {
    if (loaded) {
      Bukkit.getServicesManager().unregisterAll(this);
      for (var p : Bukkit.getOnlinePlayers())
        if (p.getOpenInventory().getTopInventory().getHolder() instanceof Items.Menu)
          p.closeInventory();
      duels.close();
      fighting.guard.close();
      endBuilds.close();
      realm.close();
      rewards.labels.values().forEach(org.bukkit.entity.Entity::remove);
      updates.closed = true;
      menus.close();
      market.shutdown();
      panel.shutdown();
      for (var p : Bukkit.getOnlinePlayers()) {
        preview.discard(p);
        fighting.apply(p, false);
      }
      social.close();
      combat.close();
      rules.close();
      save();
    }
    writer.shutdown();
    try {
      writer.awaitTermination(30, java.util.concurrent.TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    } finally {
      if (storage != null) storage.close();
    }
  }

  @Override
  public boolean onCommand(CommandSender s, Command command, String label, String[] a) {
    String c = command.getName();
    String subject =
        switch (c) {
          case "ah" -> "Auction";
          case "spawn", "fhome", "fstuck" -> "Teleport";
          case "f" ->
              switch (low(arg(a, 0))) {
                case "home", "h", "stuck" -> "Teleport";
                case "claim", "unclaim", "unclaimall" -> "Claim";
                default -> "Faction";
              };
          case "warden" -> arg(a, 0).equalsIgnoreCase("spawn") ? "Teleport" : "Menu";
          default -> Panel.pretty(c);
        };
    try {
      boolean console = !(s instanceof org.bukkit.entity.Player);
      boolean management = c.equals("admin");
      if (management || c.equals("warden")) {
        String op = low(arg(a, 0));
        if (op.equals("about")) {
          social.about(s);
          return true;
        }
        if (management) {
          if (op.equals("update")) {
            items.permit(s, "admin");
            updates.checkNow(s);
            return true;
          }
          check(
              admin(s) || staff(s) || s.hasPermission("warden.configure"),
              items.lang("NO_PERMISSION"));
          if (op.isEmpty()) {
            var p = player(s);
            if (Panel.trusted(p)) panel.adminHome(p);
            else social.controls.home(p);
            return true;
          }
          if (op.equals("items")) {
            rewards.catalog(player(s), 0);
            return true;
          }
          check(admin(s) || s.hasPermission("warden.configure"), items.lang("NO_PERMISSION"));
          check(
              Set.of("kits", "reload", "status").contains(op),
              "Use /admin [items|kits|reload|status].");
        } else if (!console) {
          check(
              op.isBlank() || op.equals("spawn") || op.equals("kits"),
              "Use /warden, /warden kits, /warden about or /warden spawn.");
          if (op.equals("kits"))
            check(
                !Set.of("create", "edit", "delay", "setdelay", "give", "remove")
                    .contains(low(arg(a, 1))),
                "Choose a player kit.");
        }
        if (arg(a, 0).equalsIgnoreCase("fulfill")) {
          store.fulfill(s, a);
          return true;
        }
        if (a.length == 0 && s instanceof org.bukkit.entity.Player p) {
          panel.home(p);
          return true;
        }
        if (arg(a, 0).equalsIgnoreCase("spawn")) {
          combat.toSpawn(player(s));
          return true;
        }
        if (arg(a, 0).equalsIgnoreCase("kits")) {
          if (a.length == 1 && s instanceof org.bukkit.entity.Player p) panel.kits(p);
          else items.command(s, "loadout", Arrays.copyOfRange(a, 1, a.length));
          return true;
        }
        if (arg(a, 0).equalsIgnoreCase("reload")) {
          items.permit(s, "admin");
          configure();
          items.load();
          realm.crates();
          realm.border();
          fighting.sync();
          say(s, subject, "Configuration reloaded.");
        } else
          say(
              s,
              subject,
              "Warden "
                  + getDescription().getVersion()
                  + " • "
                  + Bukkit.getBukkitVersion()
                  + " • "
                  + items.keys("teams").size()
                  + " factions • "
                  + items.keys("players").size()
                  + " players\n&b/f help &7• &b/settings &7• &b/warden kits &7• &b/pvp time");
        return true;
      }
      for (Base module : modules) if (module.command(s, c, a)) return true;
      say(s, subject, "Use /warden for help.");
    } catch (Denied e) {
      say(s, subject, "&c" + e.getMessage());
    } catch (IllegalArgumentException | IndexOutOfBoundsException e) {
      say(s, subject, "&cInvalid arguments for /" + label + ".");
    } catch (Exception e) {
      getLogger().log(java.util.logging.Level.SEVERE, "Failed /" + c, e);
      say(s, subject, "&cOperation failed. Check the console.");
    }
    return true;
  }

  @Override
  public List<String> onTabComplete(CommandSender s, Command command, String alias, String[] a) {
    if (command.getName().equals("rank") && a.length == 2)
      return java.util.stream.Stream.of("scout", "champion", "patron", "remove", "reset")
          .filter(n -> n.startsWith(low(a[1])))
          .toList();
    if (a.length == 2) {
      String k = low(a[0]);
      Collection<String> options =
          switch (command.getName()) {
            case "warden" -> k.equals("kits") ? items.kits().keySet() : List.of();
            case "mine" -> mines.areas.keySet();
            case "crate" -> k.equals("key") ? null : rewards.types();
            case "koth" -> items.keys("koths");
            case "f" ->
                k.equals("claim")
                    ? List.of("chunk", "confirm", "cancel")
                    : Set.of("join", "show", "ally", "unally", "claimfor").contains(k)
                        ? items.keys("teams")
                        : null;
            case "shopkeeper" -> items.keys("shops");
            default -> null;
          };
      if (options != null) return options.stream().filter(x -> x.startsWith(low(a[1]))).toList();
    }
    if (a.length == 1) {
      Collection<String> choices =
          switch (command.getName()) {
            case "ah" -> List.of("sell", "mine", "collect");
            case "f" ->
                Arrays.asList(
                    ("help "
                            + Factions.HELP
                            + ((admin(s) || s.hasPermission("warden.f.admin"))
                                ? " " + Factions.ADMIN
                                : ""))
                        .split(" "));
            case "pvp" -> List.of("enable", "time");
            case "lives" -> List.of("check", "send", "revive");
            case "schedule" -> List.of("next", "create", "delete");
            case "filter" -> List.of("toggle", "add", "remove", "clear");
            case "notes" -> List.of("list", "add", "remove");
            case "deathban" -> List.of("check", "revive", "rollback");
            case "sotw" -> List.of("enable", "hideplayers", "start", "stop");
            case "eotw" -> List.of("start", "stop");
            case "loot" -> List.of("view", "edit", "setamount");
            case "servermode" -> List.of("hcf", "uhcf");
            case "combatstyle" -> List.of("legacy", "modern");
            case "mine" -> List.of("list", "create", "reset", "remove", "tp", "edit");
            case "envoy" -> List.of("info", "add", "remove", "start", "stop", "flare");
            case "crate" -> List.of("open", "key", "bind", "unbind", "preview");
            case "shopkeeper" -> List.of("create", "admin", "list", "remove", "edit");
            case "duel" -> List.of("accept", "leave", "deny");
            case "trade" -> List.of("accept", "deny", "cancel");
            case "warden" -> List.of("kits", "spawn", "about");
            case "admin" ->
                admin(s) || s.hasPermission("warden.configure")
                    ? (admin(s)
                        ? List.of("items", "kits", "status", "reload", "update")
                        : List.of("items", "kits", "status", "reload"))
                    : staff(s) ? List.of("items") : List.of();
            case "koth" ->
                List.of(
                    "list", "create", "area", "start", "stop", "end", "tp", "loot", "settime",
                    "remove");
            default -> null;
          };
      if (choices != null) {
        var ret = new java.util.ArrayList<>(choices);
        if (command.getName().equals("trade") || command.getName().equals("duel"))
          for (var p : Bukkit.getOnlinePlayers())
            if (p != s && (!(s instanceof org.bukkit.entity.Player v) || v.canSee(p)))
              ret.add(p.getName());
        return ret.stream().filter(x -> low(x).startsWith(low(a[0]))).toList();
      }
    }
    return null;
  }
}
