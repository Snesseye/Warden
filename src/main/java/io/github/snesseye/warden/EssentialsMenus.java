package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;

import io.github.snesseye.warden.Panel.Screen;
import java.util.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Extend the existing plugin commands. Keep Essentials in charge of all native transactions. */
final class EssentialsMenus {
  final Warden w;
  JavaPlugin ess;
  Hook warps, kits;

  EssentialsMenus(Warden w) {
    this.w = w;
  }

  void bind() {
    if (!(Bukkit.getPluginManager().getPlugin("Essentials") instanceof JavaPlugin plugin)
        || !plugin.isEnabled()) return;
    ess = plugin;
    warps = hook("warp");
    kits = hook("kit");
    w.getLogger()
        .info("EssentialsX menus • warps " + (warps != null) + " • kits " + (kits != null));
  }

  Hook hook(String name) {
    var cmd = ess.getCommand(name);
    if (cmd == null || cmd.getPlugin() != ess) return null;
    var hook = new Hook(cmd, name.equals("warp"));
    cmd.setExecutor(hook);
    cmd.setTabCompleter(hook);
    return hook;
  }

  void close() {
    if (warps != null) warps.restore();
    if (kits != null) kits.restore();
  }

  Object query(Object o, String method) throws ReflectiveOperationException {
    return o.getClass().getMethod(method).invoke(o);
  }

  boolean permission(Player p, String node) throws ReflectiveOperationException {
    Object user = ess.getClass().getMethod("getUser", Player.class).invoke(ess, p);
    return (boolean) user.getClass().getMethod("isAuthorized", String.class).invoke(user, node);
  }

  final class Hook implements TabExecutor {
    final PluginCommand cmd;
    final CommandExecutor original;
    final TabCompleter completer;
    final boolean warp;

    Hook(PluginCommand command, boolean warp) {
      this.warp = warp;
      cmd = command;
      original = command.getExecutor();
      completer = command.getTabCompleter();
    }

    void restore() {
      if (cmd.getExecutor() == this) cmd.setExecutor(original);
      if (cmd.getTabCompleter() == this) cmd.setTabCompleter(completer);
    }

    List<String> visible(Player p) {
      try {
        String name = cmd.getName();
        Object settings = query(ess, "getSettings");
        check(
            ess.isEnabled()
                && !(boolean)
                    settings
                        .getClass()
                        .getMethod("isCommandDisabled", String.class)
                        .invoke(settings, name),
            "Command disabled.");
        check(permission(p, "essentials." + name), w.items.lang("NO_PERMISSION"));
        if (warp) check(permission(p, "essentials.warp.list"), w.items.lang("NO_PERMISSION"));
        boolean filter = !warp || (boolean) query(settings, "getPerWarpPermission");
        var list =
            (Collection<?>)
                query(query(ess, warp ? "getWarps" : "getKits"), warp ? "getList" : "getKitKeys");
        List<String> result = new ArrayList<>();
        for (Object value : list) {
          String key = value.toString();
          if (!filter || permission(p, "essentials." + name + "s." + low(key))) result.add(key);
        }
        result.sort(String.CASE_INSENSITIVE_ORDER);
        return result;
      } catch (ReflectiveOperationException ex) {
        throw new Denied("Essential settings unavailable. Try again after a restart.");
      }
    }

    void open(Player p, int requested) {
      check(w.market.available(p), "Unavailable right now.");
      List<String> names = visible(p);
      int page = Math.max(0, Math.min(requested, (names.size() - 1) / 28));
      List<String> part = names.subList(page * 28, Math.min(page * 28 + 28, names.size()));
      int rows = Math.max(3, 2 + Math.ceilDiv(part.size(), 7)), bottom = (rows - 1) * 9;
      var m = new Screen(warp ? "Warps" : "Essentials kits", rows);
      if (part.isEmpty())
        m.button(
            13,
            Material.PAPER,
            warp ? "No available warps" : "No available kits",
            () -> open(p, 0));
      int index = 0;
      for (String key : part) {
        m.button(
            Panel.centered(index++, part.size()),
            warp ? Material.ENDER_PEARL : Material.CHEST,
            "&c" + key,
            () -> {
              check(
                  w.market.available(p) && visible(p).contains(key),
                  "Unavailable. Reopen this menu.");
              p.closeInventory();
              if (!warp) original.onCommand(p, cmd, cmd.getName(), new String[] {key});
              else cmd.execute(p, cmd.getName(), new String[] {key});
            },
            warp ? "&7Click to travel" : "&7Click to claim");
      }
      if (page > 0) m.button(bottom + 2, Material.ARROW, "Previous", () -> open(p, page - 1));
      if (page * 28 + 28 < names.size())
        m.button(bottom + 6, Material.ARROW, "Next", () -> open(p, page + 1));
      if (!warp)
        m.button(bottom + 4, Material.DIAMOND_CHESTPLATE, "Class kits", () -> w.panel.kits(p));
      m.navigate(p, warp ? "warps" : "essentials-kits", () -> open(p, page));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
      if (sender instanceof Player p) {
        try {
          if (args.length == 0) {
            if (warp) open(p, 0);
            else {
              check(w.market.available(p), "Unavailable right now.");
              visible(p);
              w.panel.kits(p);
            }
            return true;
          }
          if (!warp && args.length == 1 && w.items.kits().containsKey(low(args[0]))) {
            String key = low(args[0]);
            if (visible(p).stream().noneMatch(key::equalsIgnoreCase)) {
              check(w.market.available(p), "Unavailable right now.");
              w.items.equip(p, key, false);
              return true;
            }
          }
        } catch (Denied failure) {
          say(p, warp ? "Warps" : "Kits", failure.getMessage());
          return true;
        }
      }
      return original.onCommand(sender, command, label, args);
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String alias, String[] a) {
      var tab = completer != null ? completer : original instanceof TabCompleter t ? t : null;
      var result = tab == null ? null : tab.onTabComplete(s, c, alias, a);
      if (warp || a.length != 1 || !(s instanceof Player p)) return result;
      Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
      if (result != null) names.addAll(result);
      try {
        visible(p);
        for (String n : w.items.kits().keySet())
          if (n.startsWith(low(a[0])) && w.items.canEquip(p, n)) names.add(n);
      } catch (Denied ignored) {
      }
      return new ArrayList<>(names);
    }
  }
}
