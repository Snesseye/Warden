package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;

import io.github.snesseye.warden.Factions.Box;
import io.github.snesseye.warden.Panel.Screen;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

final class Mines extends Base {
  record Ore(Material type, int weight) {}

  record Job(String name, Box box, List<Ore> ores, int volume, int total) {}

  final Map<String, Box> areas = new LinkedHashMap<>();
  final Deque<Job> queue = new ArrayDeque<>();
  int cursor;

  Mines(Warden w) {
    super(w);
    for (String n : keys("mines")) areas.put(n, Box.parse(d.getString("mines." + n + ".box")));
  }

  static List<Ore> palette(List<?> lines) {
    check(!lines.isEmpty() && lines.size() <= 128, "Use 1–128 weighted blocks.");
    List<Ore> ores = new ArrayList<>();
    for (Object o : lines) {
      String[] a = o.toString().trim().split(" +");
      Material m = mat(a[0]);
      check(
          m.isBlock()
              && m.isSolid()
              && !m.hasGravity()
              && m.isOccluding()
              && !Set.of(Material.BEDROCK, Material.BARRIER, Material.SPAWNER).contains(m)
              && !m.name().contains("COMMAND_BLOCK")
              && !m.name().contains("SHULKER")
              && !m.name().contains("BARREL")
              && !m.name().contains("FURNACE"),
          "Choose solid mine blocks.");
      check(a.length == 2, "Use BLOCK weight.");
      ores.add(new Ore(m, num(a[1], 1, 100000)));
    }
    return ores;
  }

  static int volume(Box b) {
    long v = b.area() * (b.Y() - b.y() + 1L);
    check(v > 0 && v <= 262144, "Selection too large.");
    return (int) v;
  }

  static Material pick(List<Ore> values, int ticket) {
    for (Ore o : values) if ((ticket -= o.weight) < 0) return o.type;
    throw new IllegalArgumentException("Invalid ticket");
  }

  String area(Location l) {
    for (var entry : areas.entrySet()) if (entry.getValue().inside(l, true)) return entry.getKey();
    return null;
  }

  boolean busy(String n) {
    return queue.stream().anyMatch(j -> j.name.equals(n));
  }

  String path(String n) {
    return "mines." + n + ".";
  }

  void reset(String n) {
    Box box = areas.get(n);
    check(box != null && !busy(n), "Mine missing or resetting.");
    List<Ore> ores = palette(d.getStringList(path(n) + "blocks"));
    queue.add(new Job(n, box, ores, volume(box), ores.stream().mapToInt(Ore::weight).sum()));
    d.set(path(n) + "pending", true);
  }

  void fill() {
    Job j = queue.peek();
    if (j == null) return;
    Box b = j.box;
    World world = Bukkit.getWorld(b.world());
    if (world == null) {
      queue.remove();
      cursor = 0;
      timer(path(j.name) + "next", 60);
      return;
    }
    int stop = Math.min(j.volume, cursor + Math.clamp(cfg("MINES.BLOCKS_PER_TICK"), 1, 2000));
    for (; cursor < stop; cursor++) {
      int x = b.x() + cursor % b.width(),
          y = b.y() + cursor / (int) b.area(),
          z = b.z() + cursor / b.width() % b.depth();
      Block block = world.getBlockAt(x, y, z);
      if (!block.getType().isAir()) continue;
      boolean occupied = false;
      for (Player p : world.getPlayers())
        if (p.getBoundingBox()
            .overlaps(new org.bukkit.util.BoundingBox(x, y, z, x + 1, y + 1, z + 1))) {
          occupied = true;
          break;
        }
      if (!occupied)
        block.setType(pick(j.ores, ThreadLocalRandom.current().nextInt(j.total)), false);
    }
    if (cursor == j.volume) {
      queue.remove();
      cursor = 0;
      String k = path(j.name);
      d.set(k + "pending", null);
      timer(k + "next", Math.max(10, d.getInt(k + "seconds")));
      all("Mine", "&b" + j.name + " &7mine has reset.");
    }
  }

  @Override
  void tick() {
    for (String n : areas.keySet())
      if (!busy(n) && left(path(n) + "next") == 0 && Bukkit.getWorld(areas.get(n).world()) != null)
        reset(n);
  }

  void create(Player p, String n) {
    permit(p, "mine.admin");
    Box b = w.teams.selection(p);
    int size = volume(b);
    check(size <= cfg("MINES.MAX_BLOCKS"), "Maximum " + cfg("MINES.MAX_BLOCKS") + " blocks.");
    check(!areas.containsKey(n), "Name taken.");
    palette(w.getConfig().getStringList("MINES.PALETTE"));
    for (Box other : areas.values())
      check(!other.overlaps(b, 0) || other.Y() < b.y() || other.y() > b.Y(), "Mines overlap.");
    for (var claim : w.teams.claims.entrySet())
      check(
          !b.overlaps(claim.getKey(), 0) || w.teams.system(claim.getValue()),
          "Overlaps a player claim.");
    w.panel.confirm(
        p,
        "Public mine • " + size + " blocks?",
        () -> {
          permit(p, "mine.admin");
          check(!areas.containsKey(n) && b.equals(w.teams.selection(p)), "Selection changed.");
          String k = path(n);
          d.set(k + "box", b.encode());
          d.set(k + "blocks", w.getConfig().getStringList("MINES.PALETTE"));
          d.set(k + "seconds", Math.max(10, cfg("MINES.RESET_SECONDS")));
          areas.put(n, b);
          reset(n);
          w.preview.discard(p);
          say(p, "Mine", "Mine " + n + " created. Only empty spaces are refilled.");
        },
        () -> menu(p));
  }

  void menu(Player p) {
    permit(p, "mine.admin");
    Screen m = new Screen("Mines", 3);
    m.button(
        10,
        Material.GOLDEN_HOE,
        "Mark region",
        () -> w.social.controls.corners(p),
        "&7Aim at a block and set a corner.");
    m.button(
        12,
        Material.DIAMOND_PICKAXE,
        "Create mine",
        () -> w.panel.prompt(p, "New mine name", n -> create(p, name(n)), () -> menu(p)),
        "&7Fills air in your selected box.",
        "&7Only the mine palette can be mined.");
    m.button(
        14,
        Material.IRON_ORE,
        "Manage mines",
        () ->
            w.panel.choose(
                p,
                "Choose mine",
                new ArrayList<>(areas.keySet()),
                Material.IRON_ORE,
                0,
                n -> edit(p, n),
                () -> menu(p)));
    m.button(
        16,
        Material.COMPARATOR,
        "Defaults",
        () -> w.panel.browse(p, "config", "MINES", 0, () -> menu(p)));

    m.navigate(p, "mines", () -> menu(p));
  }

  void edit(Player p, String n) {
    permit(p, "mine.admin");
    check(areas.containsKey(n), "Mine not found.");
    String k = path(n);
    Screen m = new Screen("Mine  ·  " + n, 3);
    m.button(
        10,
        Material.CLOCK,
        "Reset every " + d.getInt(k + "seconds") + "s",
        () ->
            w.panel.prompt(
                p,
                "Seconds between resets",
                s -> {
                  permit(p, "mine.admin");
                  int seconds = num(s, 10, 31536000);
                  d.set(k + "seconds", seconds);
                  timer(k + "next", seconds);
                  edit(p, n);
                },
                () -> edit(p, n)));
    m.button(
        12,
        Material.DIAMOND_ORE,
        "Block weights",
        () ->
            w.panel.listEdit(
                p,
                "BLOCK weight",
                d.getStringList(k + "blocks"),
                0,
                o -> {
                  permit(p, "mine.admin");
                  palette((List<?>) o);
                  d.set(k + "blocks", o);
                  edit(p, n);
                },
                () -> edit(p, n)),
        "&7Example: DIAMOND_ORE 5");
    m.button(
        14,
        Material.LIME_DYE,
        "Reset now",
        () -> {
          permit(p, "mine.admin");
          reset(n);
          p.closeInventory();
        },
        "&7Next reset in " + fmt(left(k + "next")));
    m.button(
        16,
        Material.BARRIER,
        "Remove mine",
        () ->
            w.panel.confirm(
                p,
                "Stop resetting " + n + "?",
                () -> {
                  permit(p, "mine.admin");
                  check(!busy(n), "Wait until reset finishes.");
                  areas.remove(n);
                  d.set("mines." + n, null);
                  menu(p);
                },
                () -> edit(p, n)),
        "&7Leaves the blocks in place.");

    m.navigate(p, "mine:" + n, () -> edit(p, n));
  }

  boolean publicOre(Block b, String n) {
    if (busy(n)) return false;
    for (String line : d.getStringList(path(n) + "blocks"))
      if (line.toUpperCase(Locale.ROOT).startsWith(b.getType().name() + " ")) return true;
    return false;
  }

  @Override
  boolean command(CommandSender s, String c, String[] a) {
    if (!c.equals("mine")) return false;
    String op = low(arg(a, 0));
    if (op.isBlank()
        && s instanceof Player p
        && (admin(p) || p.hasPermission("warden.mine.admin"))) {
      menu(p);
      return true;
    }
    if (op.isBlank() || op.equals("list")) {
      say(
          s,
          "Mine",
          "Mines • "
              + (w.realm.main == null ? "" : "Spawn quarry")
              + (areas.isEmpty()
                  ? (w.realm.main == null ? "No mines configured." : "")
                  : (w.realm.main == null ? "" : ", ") + String.join(", ", areas.keySet())));
      return true;
    }
    permit(s, "mine.admin");
    String n = name(arg(a, 1));
    switch (op) {
      case "create" -> create(player(s), n);
      case "reset" -> {
        reset(n);
        say(s, "Mine", "Reset queued.");
      }
      case "remove", "edit" -> edit(player(s), n);
      case "tp" -> {
        Box b = areas.get(n);
        check(b != null, "Missing mine.");
        Location l = b.center();
        l.setY(l.getWorld().getHighestBlockYAt(l) + 1);
        player(s).teleport(l);
      }
      default -> throw new Denied("/mine list|create|edit|reset|tp <name>");
    }
    return true;
  }
}
