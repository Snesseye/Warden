package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;

import io.github.snesseye.warden.Panel.Screen;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** All moderation screens check authority again when an action is executed. */
final class Staff extends Base {
  Staff(Warden w) {
    super(w);
  }

  @Override
  boolean command(org.bukkit.command.CommandSender sender, String command, String[] args) {
    if (!command.equals("staffmode")) return false;
    home(player(sender));
    return true;
  }

  void verify(Player p) {
    check(staff(p) && !d.getBoolean(user(p) + "frozen"), lang("NO_PERMISSION"));
  }

  void action(
      Screen m, Player p, int slot, Material icon, String title, Runnable run, String... lore) {
    m.button(
        slot,
        icon,
        title,
        () -> {
          verify(p);
          run.run();
        },
        lore);
  }

  String state(boolean yes) {
    return yes ? " &aON" : " &7OFF";
  }

  void toggle(Screen m, Player p, int slot, Material icon, String title, String flag) {
    action(
        m,
        p,
        slot,
        icon,
        title + state(d.getBoolean(flag)),
        () -> {
          flip(flag);
          w.social.visibility();
          home(p);
        });
  }

  void home(Player p) {
    check(staff(p) || Panel.trusted(p), lang("NO_PERMISSION"));
    if (!staff(p)) {
      w.panel.adminHome(p);
      return;
    }
    verify(p);
    var m = new Screen("Warden  ·  Staff", 4);
    String u = user(p);
    action(
        m,
        p,
        10,
        Material.ENDER_EYE,
        "Observe" + state(w.social.modding(p)),
        () -> {
          w.social.mod(p);
          home(p);
        },
        "&7Flight, vanish and interaction lock",
        "&7Your inventory stays in place.");
    action(
        m,
        p,
        11,
        Material.PLAYER_HEAD,
        "Players",
        () -> players(p, 0),
        "&7Inspect • Freeze • Teleport • Notes");
    action(
        m,
        p,
        12,
        Material.ENDER_PEARL,
        "Random player",
        () -> {
          var targets = targets(p);
          check(!targets.isEmpty(), "No other players online.");
          visit(p, targets.get(ThreadLocalRandom.current().nextInt(targets.size())));
        });
    action(
        m,
        p,
        13,
        Material.COMPASS,
        "Go to crosshair",
        () -> {
          var b = p.getTargetBlockExact(80);
          check(
              b != null
                  && b.getType().isSolid()
                  && b.getRelative(0, 1, 0).isPassable()
                  && b.getRelative(0, 2, 0).isPassable(),
              "Aim at a clear landing.");
          travel(p, b.getLocation().add(.5, 1, .5));
        },
        "&7Enable Observe and aim at a block.");
    toggle(m, p, 14, Material.GLASS, "Vanish", u + "vanish");
    toggle(m, p, 15, Material.OAK_SIGN, "Staff chat", u + "staffchat");
    toggle(m, p, 16, Material.MAP, "Staff sidebar", u + "staffscoreboard");
    action(m, p, 20, Material.ENCHANTED_BOOK, "Special items", () -> w.rewards.catalog(p, 0));
    action(m, p, 19, Material.WRITABLE_BOOK, "Chat controls", () -> chat(p));
    if (Panel.trusted(p)) {
      m.button(21, Material.REDSTONE, "Server settings", () -> w.panel.adminHome(p));
      m.button(22, Material.FILLED_MAP, "Claims & events", () -> w.panel.tools(p));
      m.button(
          23,
          Material.EMERALD,
          "Shop prices",
          () -> w.panel.browse(p, "config", "FACTION_SHOP", 0, () -> home(p)));
    }
    if (admin(p) || p.hasPermission("warden.mine.admin"))
      m.button(24, Material.DIAMOND_PICKAXE, "Mines", () -> w.mines.menu(p));
    if (admin(p) || p.hasPermission("warden.rank.admin"))
      m.button(25, Material.NAME_TAG, "Player ranks", () -> w.store.ranks(p));
    m.navigate(p, "staff", () -> home(p));
  }

  void chat(Player p) {
    verify(p);
    var m = new Screen("Chat controls", 3);
    action(
        m,
        p,
        10,
        Material.REDSTONE,
        "Mute" + state(d.getBoolean("muted")),
        () -> {
          all("Staff", "Chat muted " + flip("muted"));
          chat(p);
        });
    action(
        m,
        p,
        12,
        Material.CLOCK,
        "Delay • " + d.getInt("slow") + "s",
        () ->
            w.panel.prompt(
                p,
                "Seconds between messages (0–300)",
                v -> {
                  verify(p);
                  d.set("slow", num(v, 0, 300));
                  chat(p);
                },
                () -> chat(p)));
    action(
        m,
        p,
        14,
        Material.DIAMOND_ORE,
        "Ore alerts" + state(!d.getBoolean("noOre")),
        () -> {
          flip("noOre");
          chat(p);
        });
    action(
        m,
        p,
        16,
        Material.BUCKET,
        "Clear chat",
        () ->
            w.panel.confirm(
                p,
                "Clear public chat?",
                () -> {
                  verify(p);
                  Bukkit.broadcastMessage("\n".repeat(120));
                  chat(p);
                },
                () -> chat(p)));
    m.navigate(p, "staff-chat", () -> chat(p));
  }

  List<Player> targets(Player p) {
    var players = new ArrayList<Player>(Bukkit.getOnlinePlayers());
    players.remove(p);
    players.sort(Comparator.comparing(Player::getName));
    return players;
  }

  void players(Player p, int page) {
    verify(p);
    var m = new Screen("Online players", 4);
    var list = targets(p);
    int i = 0;
    for (var q : list.stream().skip(page * 27L).limit(27).toList()) {
      action(
          m,
          p,
          i++,
          Material.PLAYER_HEAD,
          q.getName(),
          () -> target(p, q),
          "&7" + q.getWorld().getName() + " • " + q.getPing() + " ms",
          d.getBoolean(user(q) + "frozen") ? "&bFrozen" : "&7Click for details");
    }
    if (list.isEmpty()) m.inv.setItem(13, named(Material.PAPER, "&7No other players online"));
    if (page > 0) action(m, p, 30, Material.PAPER, "Previous", () -> players(p, page - 1));
    if (list.size() > 27 * (page + 1))
      action(m, p, 32, Material.PAPER, "Next", () -> players(p, page + 1));
    m.navigate(p, "staff-players", () -> players(p, page));
  }

  void live(Player p, Player q) {
    verify(p);
    check(q.isOnline() && q != p, "Player left.");
  }

  void travel(Player p, Location loc) {
    verify(p);
    check(w.social.modding(p) && !tagged(p) && !w.duels.playing(p), "Enable Observe first.");
    p.closeInventory();
    check(p.teleport(loc), "Teleport unavailable.");
  }

  void visit(Player p, Player q) {
    live(p, q);
    travel(p, q.getLocation());
  }

  void target(Player p, Player q) {
    live(p, q);
    var m = new Screen(q.getName(), 3);
    action(
        m,
        p,
        10,
        Material.CHEST,
        "Inspect inventory",
        () -> {
          live(p, q);
          var snapshot = new Screen("Inspect  ·  " + q.getName(), 6);
          var items = q.getInventory().getContents();
          for (int i = 0; i < items.length; i++)
            if (items[i] != null) snapshot.inv.setItem(i, items[i].clone());
          snapshot.navigate(p, "staff-view", () -> target(p, q));
        },
        "&7Read-only snapshot");
    action(
        m,
        p,
        12,
        Material.ICE,
        d.getBoolean(user(q) + "frozen") ? "Unfreeze" : "Freeze",
        () -> {
          live(p, q);
          w.social.freeze(q);
          target(p, q);
        });
    action(m, p, 14, Material.COMPASS, "Visit", () -> visit(p, q), "&7Enable Observe first.");
    action(m, p, 16, Material.BOOK, "Notes", () -> notes(p, q, 0));
    m.navigate(p, "staff-profile", () -> target(p, q));
  }

  void notes(Player p, Player q, int page) {
    verify(p);
    var m = new Screen("Notes  ·  " + q.getName(), 4);
    String key = user(q) + "notes";
    var saved = d.getStringList(key);
    for (int i = page * 27; i < Math.min(saved.size(), page * 27 + 27); i++) {
      int index = i;
      action(
          m,
          p,
          i % 27,
          Material.PAPER,
          saved.get(i),
          () ->
              w.panel.confirm(
                  p,
                  "Delete note?",
                  () -> {
                    verify(p);
                    check(saved.equals(d.getStringList(key)), "Reopen notes.");
                    saved.remove(index);
                    d.set(key, saved);
                    notes(p, q, 0);
                  },
                  () -> notes(p, q, page)),
          "&7Click to remove");
    }
    if (page > 0) action(m, p, 29, Material.PAPER, "Previous", () -> notes(p, q, page - 1));
    if (saved.size() > 27 * (page + 1))
      action(m, p, 33, Material.PAPER, "Next", () -> notes(p, q, page + 1));
    action(
        m,
        p,
        31,
        Material.WRITABLE_BOOK,
        "Add note",
        () ->
            w.panel.prompt(
                p,
                "Staff note",
                v -> {
                  verify(p);
                  var current = d.getStringList(key);
                  current.add(p.getName() + " • " + v);
                  d.set(key, current);
                  notes(p, q, (current.size() - 1) / 27);
                },
                () -> notes(p, q, page)));
    m.navigate(p, "staff-notes", () -> notes(p, q, page));
  }

  void corners(Player p) {
    check(
        Panel.trusted(p) || admin(p) || p.hasPermission("warden.mine.admin"),
        lang("NO_PERMISSION"));
    var m = new Screen("Mark a region", 3);
    for (int i = 0; i < 2; i++) {
      int corner = i;
      m.button(
          11 + i * 4,
          Material.TARGET,
          "Set corner " + (i + 1),
          () -> {
            check(
                Panel.trusted(p) || admin(p) || p.hasPermission("warden.mine.admin"),
                lang("NO_PERMISSION"));
            var block = p.getTargetBlockExact(80);
            check(block != null, "Aim at a block first.");
            w.teams.clearTools(p);
            var sel = w.teams.selections.computeIfAbsent(id(p), k -> new Location[2]);
            sel[corner] = block.getLocation();
            p.closeInventory();
            w.preview.show(p, sel);
            say(p, "Staff", "Corner " + (corner + 1) + " • " + xyz(sel[corner]));
          },
          "&7Use the block under your crosshair.");
    }
    m.button(
        13,
        Material.BARRIER,
        "Clear selection",
        () -> {
          w.preview.discard(p);
          corners(p);
        });
    m.navigate(p, "corners", () -> corners(p));
  }
}
