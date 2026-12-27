package io.github.snesseye.warden;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

abstract class Base implements Listener {
  final Warden w;
  final YamlConfiguration d;

  Base(Warden w) {
    this.w = w;
    d = w.data;
  }

  static class Denied extends RuntimeException {
    Denied(String m) {
      super(m);
    }
  }

  static void check(boolean ok, String msg) {
    if (!ok) throw new Denied(msg);
  }

  static volatile String accent = "c";

  static String color(String s) {
    return ChatColor.translateAlternateColorCodes(
        '&',
        accent.equals("c")
            ? s
            : s.replace("&c", "&" + accent)
                .replace("&4", "&" + accent)
                .replace("&3", "&" + accent));
  }

  static String prefix;

  static void prize(Player p, String heading, String detail) {
    p.sendTitle(color(heading), color("&f" + detail), 5, 45, 10);
    direct(p, heading + " &8» &f" + detail);
  }

  static void direct(CommandSender p, String msg) {
    p.sendMessage(color(msg));
  }

  static String heading(String subject) {
    String template = prefix != null && prefix.contains("<subject>") ? prefix : "&c&l<subject>: &7";
    return template.replace("<subject>", subject);
  }

  static void say(CommandSender p, String subject, String s) {
    direct(p, heading(subject) + s);
  }

  static void all(String subject, String s) {
    Bukkit.broadcastMessage(color(heading(subject) + s));
  }

  String lang(String k) {
    return w.file("language").getString(k, k);
  }

  static String low(String s) {
    return s.toLowerCase(Locale.ROOT);
  }

  static String upper(String s) {
    return s.toUpperCase(Locale.ROOT);
  }

  static String name(String s) {
    check(s.matches("[A-Za-z0-9_-]{1,32}"), "Use 1–32 letters, numbers, - or _.");
    return low(s);
  }

  static String arg(String[] a, int i) {
    return i < a.length ? a[i] : "";
  }

  static String join(String[] a, int i) {
    check(a.length > i, "Missing message.");
    return String.join(" ", Arrays.copyOfRange(a, i, a.length));
  }

  static int num(String s, int min, int max) {
    try {
      int n = Integer.parseInt(s);
      if (n >= min && n <= max) return n;
    } catch (NumberFormatException ignored) {
    }
    throw new Denied("Enter a number from " + min + " to " + max + ".");
  }

  static int amount(String s) {
    return num(s, 1, 100000000);
  }

  static int time(String s) {
    var m = java.util.regex.Pattern.compile("(\\d{1,8})([smhd]?)").matcher(low(s));
    check(m.matches(), "Use a duration like 30s, 15m or 2h.");
    int f =
        switch (m.group(2)) {
          case "m" -> 60;
          case "h" -> 3600;
          case "d" -> 86400;
          default -> 1;
        };
    return num(m.group(1), 1, 31536000 / f) * f;
  }

  static String fmt(long s) {
    s = Math.max(0, s);
    return s >= 3600
        ? s / 3600 + "h " + s % 3600 / 60 + "m"
        : s >= 60 ? s / 60 + "m " + s % 60 + "s" : s + "s";
  }

  static long now() {
    return System.currentTimeMillis() / 1000;
  }

  long left(String path) {
    return (millis(path) + 999) / 1000;
  }

  long millis(String path) {
    long until = d.getLong(path);
    if (until < 100000000000L) until *= 1000;
    return Math.max(0, until - System.currentTimeMillis());
  }

  void timer(String path, long seconds) {
    d.set(path, seconds <= 0 ? null : System.currentTimeMillis() + seconds * 1000L);
  }

  void ready(String path) {
    check(left(path) == 0, "Wait " + fmt(left(path)) + ".");
  }

  static String id(Player p) {
    return p.getUniqueId().toString();
  }

  static String user(Player p) {
    return "players." + id(p) + ".";
  }

  static Player player(CommandSender s) {
    check(s instanceof Player, "Players only.");
    return (Player) s;
  }

  static Player online(String a) {
    Player p = Bukkit.getPlayerExact(a);
    check(p != null, "Player is offline.");
    return p;
  }

  String find(String a) {
    String id = d.getString("names." + name(a));
    check(id != null, "Unknown player.");
    return "players." + id + ".";
  }

  static String uid(String u) {
    return u.split("\\.")[1];
  }

  static boolean admin(CommandSender s) {
    return s.hasPermission("warden.admin");
  }

  static boolean staff(CommandSender s) {
    return admin(s) || s.hasPermission("warden.staff");
  }

  void permit(CommandSender s, String node) {
    check(admin(s) || s.hasPermission("warden." + node), lang("NO_PERMISSION"));
  }

  static Set<String> keys(ConfigurationSection s, String k) {
    var v = s.getConfigurationSection(k);
    return v == null ? Set.of() : v.getKeys(false);
  }

  Set<String> keys(String k) {
    return keys(d, k);
  }

  boolean flip(String k) {
    boolean v = !d.getBoolean(k);
    d.set(k, v);
    return v;
  }

  void add(String k, int delta) {
    d.set(k, d.getInt(k) + delta);
  }

  static void change(ConfigurationSection d, String from, String to, int n, int limit) {
    check(n > 0 && !from.equals(to), "Invalid transfer.");
    check(d.getInt(from) >= n, "Insufficient funds or lives.");
    check((long) d.getInt(to) + n <= limit, "Recipient would exceed the limit.");
    d.set(from, d.getInt(from) - n);
    d.set(to, d.getInt(to) + n);
  }

  void list(String path, String value, boolean add) {
    List<String> l = d.getStringList(path);
    l.remove(value);
    if (add) l.add(value);
    d.set(path, l);
  }

  static String dim(World a) {
    return switch (a.getEnvironment()) {
      case NETHER -> "NETHER";
      case THE_END -> "END";
      default -> "OVERWORLD";
    };
  }

  static String xyz(Location l) {
    return l == null ? "unset" : l.getBlockX() + ", " + l.getBlockY() + ", " + l.getBlockZ();
  }

  static boolean same(Location a, Location b) {
    return a.getWorld() == b.getWorld()
        && a.getBlockX() == b.getBlockX()
        && a.getBlockY() == b.getBlockY()
        && a.getBlockZ() == b.getBlockZ();
  }

  static Location loc(Location a) {
    check(a != null, "Location not configured.");
    return a;
  }

  static Material mat(String a) {
    Material m = Material.matchMaterial(a);
    check(m != null && m.isItem() && !m.isAir(), "Unknown item.");
    return m;
  }

  static ItemStack named(Material m, String label, String... lore) {
    var i = new ItemStack(m);
    ItemMeta meta = i.getItemMeta();
    meta.setDisplayName(color(label));
    meta.setLore(Arrays.stream(lore).map(Base::color).toList());
    i.setItemMeta(meta);
    return i;
  }

  ItemStack mark(ItemStack item, String label) {
    ItemMeta meta = item.getItemMeta();
    meta.getPersistentDataContainer()
        .set(new NamespacedKey(w, "item"), PersistentDataType.STRING, label);
    item.setItemMeta(meta);
    return item;
  }

  String tag(ItemStack i) {
    return i == null || !i.hasItemMeta()
        ? ""
        : i.getItemMeta()
            .getPersistentDataContainer()
            .getOrDefault(new NamespacedKey(w, "item"), PersistentDataType.STRING, "");
  }

  static void give(Player p, ItemStack i) {
    if (i != null)
      p.getInventory()
          .addItem(i.clone())
          .values()
          .forEach(x -> p.getWorld().dropItemNaturally(p.getLocation(), x));
  }

  int cfg(String s) {
    return w.getConfig().getInt(s);
  }

  boolean on(String s) {
    return w.getConfig().getBoolean(s);
  }

  double val(String s) {
    return w.getConfig().getDouble(s);
  }

  String party(Player p) {
    return d.getString(user(p) + "team", "");
  }

  static String f(String n) {
    return "teams." + n + ".";
  }

  boolean team(Player a, Player b) {
    return !party(a).isEmpty() && party(a).equals(party(b));
  }

  boolean safe(Location l) {
    return w.teams.safe(l);
  }

  boolean tagged(Player p) {
    return left(user(p) + "combat") > 0;
  }

  boolean protectedPvp(Player p) {
    if (d.getBoolean("endgame")) return false;
    return left(user(p) + "pvp") > 0
        || left("sotw") > 0 && d.getLong(user(p) + "optOut") != d.getLong("sotw");
  }

  void run(List<String> commands, Player p) {
    for (String command : commands) {
      if (command.startsWith("kititem ")) {
        give(p, w.items.part(command.substring(8)));
        continue;
      }
      if (command.startsWith("econ give <player> ")) {
        w.wallet.adjust(p, amount(command.substring(19)));
        continue;
      }
      if (command.startsWith("give <player> ")) command = "minecraft:" + command;
      Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command.replace("<player>", p.getName()));
    }
  }

  abstract boolean command(CommandSender s, String cmd, String[] a);

  void tick() {}
}
