package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.inventory.ItemStack;

final class Events extends Base {
  Events(Warden w) {
    super(w);
  }

  Factions.Box box(String path) {
    String v = d.getString(path);
    check(v != null, "Select an area with /wand first.");
    return Factions.Box.parse(v);
  }

  boolean inside(String path, Location l) {
    return d.isString(path) && box(path).inside(l, true);
  }

  void reward(String n, Player p) {
    if (p == null) return;
    List<ItemStack> pool =
        new ArrayList<>(
            Arrays.stream(w.items.read("loot." + n + ".items", 54))
                .filter(Objects::nonNull)
                .toList());
    if (on("LOOT.RANDOMIZE_REWARDS")) Collections.shuffle(pool);
    pool.stream()
        .limit(d.getInt("loot." + n + ".amount", cfg("LOOT.DEFAULT_REWARD_AMOUNT")))
        .forEach(i -> give(p, i));
  }

  void kingDeath(Player p, Player killer) {
    if (!id(p).equals(d.getString("king.id"))) return;
    d.set("king", null);
    all("Event", "The king has fallen!");
    if (killer != null) {
      reward("king", killer);
      if (on("KILL_THE_KING.AUTO_REWARD_ENABLED"))
        run(w.getConfig().getStringList("KILL_THE_KING.REWARD"), killer);
    }
  }

  void penalty(String t) {
    if (d.getBoolean("conquest.running")) {
      String k = "conquest.scores." + t;
      d.set(k, Math.max(0, d.getInt(k) - cfg("CONQUEST.DEATH_PENALTY")));
    }
  }

  @EventHandler
  void drop(PlayerDropItemEvent e) {
    if (id(e.getPlayer()).equals(d.getString("king.id")) && on("KILL_THE_KING.DENY_ITEM_DROP"))
      e.setCancelled(true);
  }

  @EventHandler
  void death(EntityDeathEvent e) {
    if (e.getEntity().getUniqueId().toString().equals(d.getString("dragon.id"))) {
      d.set("dragon.id", null);
      reward("enderdragon", e.getEntity().getKiller());
      all("Event", "The dragon was defeated.");
    }
  }

  boolean core(BlockBreakEvent e) {
    Location l = e.getBlock().getLocation();
    if (!d.contains("dtc.core") || !same(l, d.getLocation("dtc.core"))) return false;
    Player p = e.getPlayer();
    if (!d.getBoolean("dtc.running")) return false;
    e.setCancelled(true);
    if (!eligible(p)) return true;
    add("dtc.left", -1);
    int left = d.getInt("dtc.left");
    if (left <= 0) {
      d.set("dtc.running", false);
      all("Event", p.getName() + " destroyed the core!");
      reward("dtc", p);
    } else if (left % Math.max(1, cfg("DTC.BREAK_MESSAGE_INTERVAL")) == 0)
      all("Event", "DTC • " + left + " breaks remain.");
    return true;
  }

  boolean eligible(Player p) {
    return !p.isDead()
        && !protectedPvp(p)
        && !d.getBoolean(user(p) + "frozen")
        && !d.getBoolean(user(p) + "vanish")
        && !w.social.modding(p)
        && p.getGameMode() == GameMode.SURVIVAL;
  }

  void start(String n) {
    String k = "koths." + n + ".";
    box(k + "area");
    check(!d.getBoolean(k + "running"), "Already running.");
    d.set(k + "running", true);
    d.set(k + "cap", null);
    all("Event", "KoTH &b" + n + " &7has started.");
  }

  void win(String n, Player p, boolean conquest) {
    String k = conquest ? "conquest." : "koths." + n + ".";
    d.set(k + "running", false);
    d.set(k + "cap", null);
    if (p == null) return;
    String t = party(p);
    if (!t.isEmpty())
      add(f(t) + "points", cfg("FACTION_TOP." + (conquest ? "CONQUEST" : "KOTH") + "_CAP"));
    all("Event", p.getName() + " captured " + n + "!");
    reward(n, p);
    String opt = (conquest ? "CONQUEST" : "KOTH") + "_CAPPED_SIGN";
    if (on(opt + ".ENABLED"))
      give(
          p,
          named(
              Material.OAK_SIGN,
              w.getConfig().getString(opt + ".NAME"),
              "&b" + n,
              "&7" + p.getName(),
              w.teams.display(t),
              LocalDate.now().toString()));
  }

  void capture(String n, String area, String k, boolean conquest) {
    var b = box(area);
    Player p =
        d.contains(k + "player")
            ? Bukkit.getPlayer(UUID.fromString(d.getString(k + "player")))
            : null;
    if (p == null
        || !eligible(p)
        || !b.inside(p.getLocation(), true)
        || conquest && party(p).isEmpty()) {
      d.set(k + "player", null);
      d.set(k + "until", null);
      for (Player q : Bukkit.getOnlinePlayers())
        if (eligible(q) && (!conquest || !party(q).isEmpty()) && b.inside(q.getLocation(), true)) {
          d.set(k + "player", id(q));
          say(q, "Event", "Capturing " + n + ". Hold your position.");
          timer(
              k + "until",
              conquest
                  ? cfg("CONQUEST.CAP_TIME")
                  : d.getInt("koths." + n + ".time", cfg("KOTH.DEFAULT_CAP_TIME")));
          break;
        }
      return;
    }
    if (left(k + "until") > 0) {
      if (!conquest && left(k + "until") % Math.max(1, cfg("KOTH.CAPPING_MESSAGE_INTERVAL")) == 0)
        all("Event", n + " • " + p.getName() + " is capturing • " + fmt(left(k + "until")));
      return;
    }
    if (conquest) {
      String score = "conquest.scores." + party(p);
      add(score, cfg("CONQUEST.POINTS_PER_CAP"));
      timer(k + "until", cfg("CONQUEST.CAP_TIME"));
      if (d.getInt(score) < cfg("CONQUEST.POINTS_TO_WIN")) return;
    }
    win(n, p, conquest);
  }

  void mountain(String n, boolean save) {
    String k = "mountains." + n + ".";
    var b = box(k + "area");
    World world = loc(b.center()).getWorld();
    check(world != null, "Missing world.");
    if (save) {
      check(b.area() * (b.Y() - b.y() + 1L) <= 32768, "Maximum 32768 blocks.");
      List<String> blocks = new ArrayList<>();
      for (int x = b.x(); x <= b.X(); x++)
        for (int y = b.y(); y <= b.Y(); y++)
          for (int z = b.z(); z <= b.Z(); z++) {
            Block a = world.getBlockAt(x, y, z);
            if ((!n.equals("ore") || a.getType().name().endsWith("_ORE"))
                && (!n.equals("glowstone") || a.getType() == Material.GLOWSTONE)
                && !a.getType().isAir()
                && !(a.getState() instanceof TileState))
              blocks.add(x + " " + y + " " + z + " " + a.getBlockData().getAsString());
          }
      d.set(k + "blocks", blocks);
    } else
      for (String entry : d.getStringList(k + "blocks")) {
        var a = entry.split(" ", 4);
        Block block =
            world.getBlockAt(
                Integer.parseInt(a[0]), Integer.parseInt(a[1]), Integer.parseInt(a[2]));
        if (block.getType().isAir()) block.setBlockData(Bukkit.createBlockData(a[3]), false);
      }
    timer(k + "next", cfg("MOUNTAIN_RESPAWN_INTERVAL"));
  }

  static ZonedDateTime next(ZonedDateTime now, String day, String clock) {
    ZonedDateTime target = now.with(LocalTime.parse(clock));
    if (!day.equals("DAILY"))
      target = target.with(java.time.temporal.TemporalAdjusters.nextOrSame(DayOfWeek.valueOf(day)));
    if (!target.isAfter(now)) target = target.plusDays(day.equals("DAILY") ? 1 : 7);
    return target;
  }

  String upcoming() {
    ZonedDateTime now = ZonedDateTime.now(ZoneId.of(w.getConfig().getString("TIMEZONE")));
    List<Map.Entry<Long, String>> rows = new ArrayList<>();
    for (String id : keys("schedule")) {
      var fields = d.getString("schedule." + id).split(" ");
      long delay = Duration.between(now, next(now, fields[1], fields[2])).toSeconds();
      rows.add(Map.entry(delay, id + " • " + fields[0] + " in " + fmt(delay)));
    }
    rows.sort(Map.Entry.comparingByKey());
    return rows.stream().limit(5).map(Map.Entry::getValue).collect(Collectors.joining(", "));
  }

  String lastMinute = "";

  @Override
  void tick() {
    if (d.contains("eotw") && left("eotw") == 0) {
      d.set("eotw", null);
      d.set("endgame", true);
      d.set("sotw", null);
      for (String id : keys("players")) {
        d.set("players." + id + ".pvp", null);
        if (on("EOTW_TIMER.CLEAR_DEATHBANS_ON_START")) d.set("players." + id + ".ban", null);
      }
      all("Event", "&cEOTW started. Claims still follow faction DTR.");
      if (d.contains("koths.eotw.area") && !d.getBoolean("koths.eotw.running")) start("eotw");
    }
    if (d.contains("reboot") && left("reboot") == 0) {
      d.set("reboot", null);
      Bukkit.shutdown();
      return;
    }
    for (String n : keys("koths"))
      if (d.getBoolean("koths." + n + ".running"))
        capture(n, "koths." + n + ".area", "koths." + n + ".cap.", false);
    for (String z : keys("conquest.zones"))
      if (d.getBoolean("conquest.running"))
        capture("conquest", "conquest.zones." + z, "conquest.cap." + z + ".", true);
    for (String n : keys("mountains"))
      if (left("mountains." + n + ".next") == 0) mountain(n, false);
    var now = ZonedDateTime.now(ZoneId.of(w.getConfig().getString("TIMEZONE")));
    String minute = now.getDayOfWeek() + " " + now.toLocalTime().withSecond(0).withNano(0);
    if (!minute.equals(lastMinute)) {
      lastMinute = minute;
      for (String id : keys("schedule")) {
        String entry = d.getString("schedule." + id);
        if (!entry.endsWith(" " + minute) && !entry.endsWith(" DAILY " + minute.split(" ")[1]))
          continue;
        String n = entry.split(" ")[0];
        try {
          if (Set.of("dtc", "conquest", "enderdragon").contains(n))
            command(Bukkit.getConsoleSender(), n, new String[] {"start"});
          else start(n);
        } catch (Denied e) {
          w.getLogger().warning("Skipped " + n + " • " + e.getMessage());
        }
      }
    }
  }

  void view(Player p, String n, boolean edit) {
    w.items.open(
        p,
        "loot." + name(n) + ".items",
        w.getConfig().getString("LOOT.INVENTORY_NAME").replace("<event>", n),
        cfg("LOOT.INVENTORY_SIZE"),
        edit);
  }

  @Override
  boolean command(CommandSender s, String c, String[] a) {
    String op = low(arg(a, 0)), n = low(arg(a, 1)), v = arg(a, 2);
    if (!Set.of(
            "koth",
            "mountain",
            "dtc",
            "conquest",
            "killtheking",
            "enderdragon",
            "loot",
            "schedule",
            "sotw",
            "eotw",
            "reboot",
            "sale")
        .contains(c)) return false;
    if (c.equals("sotw") && (op.equals("enable") || op.equals("hideplayers"))) {
      String u = user(player(s));
      check(left("sotw") > 0, "SOTW inactive.");
      if (op.equals("enable")) {
        d.set(u + "optOut", d.getLong("sotw"));
        d.set(u + "pvp", null);
        say(s, "Event", "SOTW protection disabled.");
      } else say(s, "Event", "Hide players " + flip(u + "hideSotw"));
      return true;
    }
    if (c.equals("mountain") && op.equals("time")) {
      if (keys("mountains").isEmpty()) say(s, "Event", "No mountains configured.");
      for (String key : keys("mountains"))
        say(s, "Event", key + " • " + fmt(left("mountains." + key + ".next")));
      return true;
    }
    if (op.equals("loot") || c.equals("loot") && op.equals("view")) {
      view(player(s), c.equals("koth") || c.equals("loot") ? n : c, false);
      return true;
    }
    if (op.isEmpty() && !c.equals("reboot") || Set.of("info", "list", "next").contains(op)) {
      String msg =
          switch (c) {
            case "koth" ->
                keys("koths").stream()
                    .map(t -> t + (d.getBoolean("koths." + t + ".running") ? " (active)" : ""))
                    .collect(Collectors.joining(", "));
            case "conquest" ->
                "Zones "
                    + keys("conquest.zones")
                    + " • "
                    + keys("conquest.scores").stream()
                        .map(t -> t + " " + d.getInt("conquest.scores." + t))
                        .toList();
            case "dtc" ->
                xyz(d.getLocation("dtc.core")) + " • " + d.getInt("dtc.left") + " remaining";
            case "killtheking" -> d.getString("king.name", "Inactive");
            case "enderdragon" -> "Spawn " + xyz(d.getLocation("dragon.spawn"));
            case "schedule" ->
                op.equals("next")
                    ? upcoming()
                    : keys("schedule").stream()
                        .map(i -> i + " " + d.getString("schedule." + i))
                        .toList()
                        .toString();
            case "loot" -> keys("loot").toString();
            case "mountain" -> keys("mountains").toString();
            default -> fmt(left(c));
          };
      String label =
          switch (c) {
            case "killtheking" -> "Kill the King";
            case "enderdragon" -> "Ender Dragon";
            case "sotw", "eotw", "dtc" -> upper(c);
            case "koth" -> "KoTH";
            default -> Panel.pretty(c);
          };
      say(
          s,
          "Event",
          "&c&l"
              + label
              + " &8» &f"
              + (msg.isBlank() || msg.equals("[]") ? "No entries yet." : msg));
      return true;
    }
    if (c.equals("reboot")) permit(s, "reboot");
    else if (!s.hasPermission("warden.events")) permit(s, c + ".admin");
    switch (c) {
      case "koth" -> {
        if (op.equals("stopall")) {
          for (String k : keys("koths")) win(k, null, false);
          break;
        }
        String k = "koths." + name(n) + ".";
        if (op.equals("create")) {
          check(!keys("koths").contains(n), "Already exists.");
          d.set(k + "time", cfg("KOTH.DEFAULT_CAP_TIME"));
          break;
        }
        check(keys("koths").contains(n), "Use /koth create <name> first.");
        switch (op) {
          case "area" -> d.set(k + "area", w.teams.selection(player(s)).encode());
          case "start" -> start(n);
          case "stop" -> win(n, null, false);
          case "end" ->
              win(
                  n,
                  d.contains(k + "cap.player")
                      ? Bukkit.getPlayer(UUID.fromString(d.getString(k + "cap.player")))
                      : null,
                  false);
          case "remove" -> d.set("koths." + n, null);
          case "settime" -> d.set(k + "time", time(v));
          case "tp" -> player(s).teleport(box(k + "area").center());
          default -> throw new Denied("Use create, area, start, stop, end, remove, settime or tp.");
        }
      }
      case "conquest", "dtc" -> {
        String k = c + ".";
        boolean cq = c.equals("conquest");
        switch (op) {
          case "area" -> d.set(k + "area", w.teams.selection(player(s)).encode());
          case "setcapzone" -> {
            check(
                cq && Set.of("red", "yellow", "blue", "green").contains(n),
                "Choose red, yellow, blue or green.");
            d.set(k + "zones." + name(n), w.teams.selection(player(s)).encode());
          }
          case "setpoints" -> {
            check(cq, "Conquest only.");
            d.set(k + "scores." + w.teams.resolve(n), num(v, 0, 10000000));
          }
          case "set" -> {
            check(!cq, "DTC only.");
            Block block = player(s).getTargetBlockExact(8);
            check(block != null, "Look at the core.");
            d.set(k + "core", block.getLocation());
          }
          case "tp" ->
              player(s)
                  .teleport(
                      cq
                          ? box(k + "zones." + name(n)).center()
                          : loc(d.getLocation(k + "core")).add(0, 1, 0));
          case "start" -> {
            check(
                cq ? !keys("conquest.zones").isEmpty() : d.contains("dtc.core"),
                "Configure the event first.");
            d.set(k + "running", true);
            d.set(k + "scores", null);
            d.set(k + "cap", null);
            if (!cq) d.set("dtc.left", cfg("DTC.CORE_BREAKS"));
            all("Event", c + " started.");
          }
          case "stop" -> d.set(k + "running", false);
          default -> throw new Denied("Use area, set, setcapzone, setpoints, tp, start or stop.");
        }
      }
      case "killtheking" -> {
        if (op.equals("start")) {
          Player p = online(n);
          check(!d.contains("king.id"), "Already active.");
          w.items.equip(p, "king", true);
          d.set("king.id", id(p));
          d.set("king.name", p.getName());
          d.set("king.start", now());
          all("Event", "Kill the king • " + p.getName());
        } else {
          check(op.equals("stop"), "Use start or stop.");
          d.set("king", null);
        }
      }
      case "mountain" -> {
        String k = "mountains." + name(n) + ".";
        if (op.equals("create")) {
          var b = w.teams.selection(player(s));
          check(
              !keys("mountains").contains(n) && b.area() * (b.Y() - b.y() + 1L) <= 32768,
              "Duplicate name or too many blocks.");
          d.set(k + "area", b.encode());
          mountain(n, true);
        } else
          switch (op) {
            case "remove" -> d.set("mountains." + n, null);
            case "update", "respawn" -> mountain(n, op.equals("update"));
            case "tp" -> player(s).teleport(box(k + "area").center());
            default -> throw new Denied("Use create, update, respawn, remove or tp.");
          }
      }
      case "enderdragon" -> {
        switch (op) {
          case "tp" -> {
            Entity dragon =
                d.contains("dragon.id")
                    ? Bukkit.getEntity(UUID.fromString(d.getString("dragon.id")))
                    : null;
            player(s)
                .teleport(
                    dragon == null ? loc(d.getLocation("dragon.spawn")) : dragon.getLocation());
          }
          case "setspawn" -> d.set("dragon.spawn", player(s).getLocation());
          case "sethealth" -> d.set("dragon.health", num(n, 1, 1024));
          case "start" -> {
            check(!d.contains("dragon.id"), "Already active.");
            Location l = loc(d.getLocation("dragon.spawn"));
            var dragon = l.getWorld().spawn(l, EnderDragon.class);
            dragon.setCustomName(color(w.getConfig().getString("ENDER_DRAGON.NAME")));
            int hp = d.getInt("dragon.health", cfg("ENDER_DRAGON.HEALTH"));
            dragon.setMaxHealth(hp);
            dragon.setHealth(Math.min(hp, dragon.getMaxHealth()));
            d.set("dragon.id", dragon.getUniqueId().toString());
          }
          case "stop" -> {
            if (d.contains("dragon.id")) {
              Entity dragon = Bukkit.getEntity(UUID.fromString(d.getString("dragon.id")));
              if (dragon != null) dragon.remove();
              d.set("dragon.id", null);
            }
          }
          default -> throw new Denied("Use setspawn, sethealth, start or stop.");
        }
      }
      case "loot" -> {
        String k = "loot." + name(n);
        switch (op) {
          case "clear" -> d.set(k, null);
          case "edit" -> view(player(s), n, true);
          case "setamount" -> d.set(k + ".amount", num(v, 1, 54));
          default -> throw new Denied("Use view, edit, setamount or clear.");
        }
      }
      case "schedule" -> {
        switch (op) {
          case "clear" -> d.set("schedule", null);
          case "remove", "delete" -> d.set("schedule." + name(n), null);
          case "create" -> {
            String day = upper(v);
            String clock = arg(a, 3);
            if (clock.matches("[0-9]{1,2}"))
              clock = String.format(Locale.ROOT, "%02d:00", num(clock, 0, 23));
            check(
                (day.equals("DAILY")
                        || Arrays.stream(DayOfWeek.values()).anyMatch(x -> x.name().equals(day)))
                    && clock.matches("([01][0-9]|2[0-3]):[0-5][0-9]"),
                "Use MONDAY 18:30 or DAILY 11.");
            if (n.equals("dragon")) n = "enderdragon";
            check(
                Set.of("dtc", "conquest", "enderdragon").contains(n) || keys("koths").contains(n),
                "Unknown event.");
            add("scheduleId", 1);
            d.set("schedule." + d.getInt("scheduleId"), name(n) + " " + day + " " + clock);
          }
          default -> throw new Denied("Use create, delete, clear or list.");
        }
      }
      case "sotw", "eotw", "sale" -> {
        String key = c;
        if (c.equals("sale")) {
          check(Set.of("sale", "keysale", "key", "normal").contains(n), "Use sale or keysale.");
          key = n.startsWith("key") ? "keysale" : "sale";
          n = v;
        }
        if (op.equals("stop")) {
          d.set(key, null);
          if (c.equals("eotw")) {
            d.set("endgame", false);
            if (d.getBoolean("koths.eotw.running")) win("eotw", null, false);
            for (String id : keys("players"))
              if (d.getBoolean("players." + id + ".endBanned")) {
                d.set("players." + id + ".endBanned", null);
                d.set("players." + id + ".ban", null);
              }
          }
        } else {
          check(op.equals("start"), "Use start or stop.");
          if (c.equals("eotw")) box("koths.eotw.area");
          timer(
              key,
              n.isEmpty() && c.equals("sotw") ? cfg("SOTW_TIMER.DEFAULT_TIME") * 60L : time(n));
        }
        all("Event", key + " • " + fmt(left(key)));
      }
      case "reboot" -> {
        timer("reboot", op.equals("cancel") ? 0 : time(op));
        all("Event", "Shutdown • " + fmt(left("reboot")));
      }
    }
    say(s, "Event", "Event settings updated.");
    return true;
  }
}
