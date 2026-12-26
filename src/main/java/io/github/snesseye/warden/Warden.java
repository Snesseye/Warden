package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;

import java.io.File;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
  List<Base> modules = List.of();
  private Storage storage;
  private boolean loaded;
  private final java.util.concurrent.ExecutorService writer =
      java.util.concurrent.Executors.newSingleThreadExecutor();

  YamlConfiguration file(String name) {
    return files.get(name);
  }

  private void configure() throws Exception {
    var next = new HashMap<String, YamlConfiguration>();
    for (String n :
        List.of(
            "config", "items", "kits", "classes", "limiters", "scoreboard", "tab", "language")) {
      File f = new File(getDataFolder(), n + ".yml");
      if (!f.exists()) saveResource(f.getName(), false);
      var y = new YamlConfiguration();
      y.load(f);
      next.put(n, y);
    }
    ZoneId.of(next.get("config").getString("TIMEZONE", "UTC"));
    reloadConfig();
    files.putAll(next);
    Base.prefix = file("language").getString("PREFIX", "&3Warden &7");
  }

  @Override
  public void onEnable() {

    try {
      configure();
      storage = new Storage(getDataFolder().toPath(), getConfig());
      storage.load(data);
      teams = new Factions(this);
      combat = new Combat(this);
      events = new Events(this);
      items = new Items(this);
      social = new Social(this);
      util = new Utilities(this);
      rules = new Rules(this);
      modules = List.of(teams, combat, events, items, social, util, rules);
      for (var module : modules) Bukkit.getPluginManager().registerEvents(module, this);
      items.load();
      rules.recipes();
      if (Bukkit.getPluginManager().isPluginEnabled("Vault")) VaultBridge.register(this);
      loaded = true;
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
    try {
      if (c.equals("warden")) {
        if (arg(a, 0).equalsIgnoreCase("reload")) {
          items.permit(s, "admin");
          configure();
          items.load();
          say(s, "Configuration reloaded.");
        } else
          say(
              s,
              "Warden "
                  + getDescription().getVersion()
                  + " • "
                  + Bukkit.getBukkitVersion()
                  + " • "
                  + items.keys("teams").size()
                  + " factions • "
                  + items.keys("players").size()
                  + " players\n&b/f help &7• &b/settings &7• &b/kit list &7• &b/pvp time");
        return true;
      }
      for (Base module : modules) if (module.command(s, c, a)) return true;
      say(s, "Use /warden for help.");
    } catch (Denied e) {
      say(s, "&c" + e.getMessage());
    } catch (IllegalArgumentException | IndexOutOfBoundsException e) {
      say(s, "&cInvalid arguments for /" + label + ".");
    } catch (Exception e) {
      getLogger().log(java.util.logging.Level.SEVERE, "Failed /" + c, e);
      say(s, "&cOperation failed. Check the console.");
    }
    return true;
  }

  @Override
  public List<String> onTabComplete(CommandSender s, Command command, String alias, String[] a) {
    if (a.length == 1) {
      Collection<String> choices =
          switch (command.getName()) {
            case "f" -> Arrays.asList(Factions.HELP.split(" "));
            case "kit" -> items.kits.keySet();
            case "warden" -> List.of("reload", "status");
            case "koth" ->
                List.of(
                    "list", "create", "area", "start", "stop", "end", "tp", "loot", "settime",
                    "remove");
            default -> null;
          };
      if (choices != null) return choices.stream().filter(x -> x.startsWith(low(a[0]))).toList();
    }
    return null;
  }
}
