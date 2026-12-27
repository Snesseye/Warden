package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;

import io.github.snesseye.warden.Panel.Screen;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

final class Store extends Base {
  Store(Warden w) {
    super(w);
  }

  String rank(Player p) {
    String rank = d.getString(user(p) + "rank", "");
    if (d.getBoolean(user(p) + "assigned")) return rank;
    for (String n : List.of("champion", "scout"))
      if (p.isPermissionSet("warden.rank." + n)
          && p.hasPermission("warden.rank." + n)
          && (!rank.equals("champion"))) return n;
    return rank;
  }

  String perk(Player p, String key) {
    return "RANKS." + rank(p) + "." + key;
  }

  int rows(Player p) {
    return rank(p).isBlank() ? cfg("STORAGE.ROWS") : cfg(perk(p, "ROWS"));
  }

  String badge(Player p) {
    return d.getBoolean(user(p) + "off.badge") ? "" : rawBadge(p);
  }

  String rawBadge(Player p) {
    return (d.getBoolean(user(p) + "patron") ? w.getConfig().getString("STORE.PATRON_PREFIX") : "")
        + (rank(p).isEmpty() ? "" : w.getConfig().getString(perk(p, "PREFIX"), ""));
  }

  String effect(Player p) {
    if (entitled(p) && d.contains(user(p) + "rankEffect"))
      return d.getString(user(p) + "rankEffect");
    return d.getString(
        user(p) + "effect",
        rank(p).isBlank()
            ? w.getConfig().getString("KILL_EFFECTS.EFFECT")
            : w.getConfig().getString(perk(p, "EFFECT"), "LIGHTNING"));
  }

  boolean free() {
    return "FREE".equalsIgnoreCase(w.getConfig().getString("STORE.MODE"));
  }

  void daily(Player p) {
    check(w.market.available(p) && !rank(p).isEmpty(), "Choose a rank first in /buy.");
    String k = user(p) + "daily";
    ready(k);
    List<ItemStack> items = new ArrayList<>();
    for (String line : w.getConfig().getStringList(perk(p, w.uhcf() ? "UHCF_KIT" : "KIT"))) {
      String[] a = line.split(" +");
      if (a[0].equals("@kit")) {
        var kit = w.items.kits().get(arg(a, 1));
        check(kit != null, "Missing daily kit.");
        for (var item : kit.contents())
          if (item != null && !item.getType().isAir()) items.add(item.clone());
        continue;
      }
      Material m = mat(a[0]);
      items.add(new ItemStack(m, num(arg(a, 1), 1, m.getMaxStackSize())));
    }
    if (w.uhcf()) {
      var cleaned = Items.appleKit(items.toArray(ItemStack[]::new));
      items.clear();
      for (ItemStack item : cleaned) if (item != null) items.add(item);
    }
    items.add(
        w.rewards.key(
            w.getConfig().getString(perk(p, "KEY")), Math.clamp(cfg(perk(p, "COUNT")), 1, 64)));
    // Stage armor in free equipment slots, then fit all remaining items and keys before charging
    // the timer.
    var inv = p.getInventory();
    var stage = org.bukkit.Bukkit.createInventory(null, 36);
    stage.setContents(
        Arrays.stream(inv.getStorageContents())
            .map(i -> i == null ? null : i.clone())
            .toArray(ItemStack[]::new));
    var armor = inv.getArmorContents();
    for (var item : items) {
      String type = item.getType().name();
      int slot =
          type.endsWith("_BOOTS")
              ? 0
              : type.endsWith("_LEGGINGS")
                  ? 1
                  : type.endsWith("_CHESTPLATE") ? 2 : type.endsWith("_HELMET") ? 3 : -1;
      if (slot >= 0 && armor[slot] == null) armor[slot] = item;
      else
        check(stage.addItem(item.clone()).isEmpty(), "Make room for your daily kit and key first.");
    }
    timer(k, Math.max(1, cfg("STORE.DAILY_SECONDS")));
    inv.setArmorContents(armor);
    inv.setStorageContents(stage.getContents());
    prize(
        p,
        "&6&lDaily rewards",
        Panel.pretty(rank(p))
            + " kit + "
            + cfg(perk(p, "COUNT"))
            + " × "
            + w.getConfig().getString(perk(p, "KEY"))
            + " key");
    w.save();
  }

  void menu(Player p) {
    Screen m = new Screen("Ranks & keys  ·  " + (free() ? "Free" : "Tebex"), 5);
    String u = user(p);
    for (String n : List.of("scout", "champion")) {
      String k = "RANKS." + n + ".";
      m.button(
          n.equals("scout") ? 11 : 12,
          n.equals("scout") ? Material.IRON_CHESTPLATE : Material.DIAMOND_CHESTPLATE,
          w.getConfig().getString(k + "PREFIX") + " &7• Free",
          () -> {
            check(w.market.available(p), "Unavailable.");
            check(
                on("STORE.FREE_RANK_SELECTION") && !d.getBoolean(u + "assigned"),
                "Staff manage this rank.");
            d.set(u + "rank", n);
            say(p, "Store", "Rank selected • " + Panel.pretty(n));
            menu(p);
          },
          "&7" + cfg(k + "ROWS") + " rows • " + Panel.pretty(w.getConfig().getString(k + "EFFECT")),
          "&7Daily kit and "
              + cfg(k + "COUNT")
              + " × "
              + w.getConfig().getString(k + "KEY")
              + " key");
    }
    int keySlot = 29;
    for (String n : w.rewards.types().stream().limit(5).toList())
      if (w.rewards.types().contains(n))
        m.button(
            keySlot++,
            w.rewards.blockType(n),
            w.rewards.title(n) + " &7• Free",
            () -> {
              check(
                  w.market.available(p) && p.getInventory().firstEmpty() >= 0,
                  "Free a slot outside combat.");
              ready(u + "key." + n);
              timer(u + "key." + n, Math.max(1, cfg("STORE.DAILY_SECONDS")));
              w.rewards.distribute(p, n, 1);
              menu(p);
            },
            "&7Next claim • " + fmt(left(u + "key." + n)));
    m.button(
        20,
        Material.NETHER_STAR,
        "Patron rank",
        () -> product(p, "patron"),
        "&7Gold chat badge",
        free() ? "&aFree" : "&eView on Tebex");
    m.button(
        21,
        Material.AMETHYST_SHARD,
        "Style crate key",
        () -> product(p, "style_key"),
        "&7Choose one kill effect",
        free() ? "&aFree" : "&eView on Tebex");
    m.button(
        23,
        Material.FIREWORK_STAR,
        "Effects • " + d.getInt(u + "style") + " keys",
        () ->
            w.panel.choose(
                p,
                "Choose an effect",
                EFFECTS,
                Material.FIREWORK_STAR,
                0,
                n -> {
                  check(w.market.available(p), "Unavailable.");
                  if (!d.getBoolean(u + "unlocked." + n)) {
                    check(d.getInt(u + "style") > 0, "Claim a Style key first.");
                    add(u + "style", -1);
                    d.set(u + "unlocked." + n, true);
                  }
                  d.set(u + "effect", n);
                  d.set(u + "rankEffect", null);
                  menu(p);
                },
                () -> menu(p)),
        "&7One key unlocks one effect forever.");
    m.button(
        24,
        Material.CHEST,
        "Daily kit",
        () -> {
          daily(p);
          p.closeInventory();
        },
        "&7Next claim • " + fmt(left(u + "daily")));

    m.navigate(p, "store", () -> menu(p));
  }

  void product(Player p, String item) {
    check(w.market.available(p), "Unavailable.");
    String u = user(p);
    if (free()) {
      if (item.equals("patron"))
        check(
            on("STORE.FREE_RANK_SELECTION") && !d.getBoolean(u + "assigned"),
            "Staff manage this rank.");
      if (item.equals("style_key")) {
        ready(u + "styleDelay");
        timer(u + "styleDelay", Math.max(1, cfg("STORE.DAILY_SECONDS")));
      }
      grant(u, item);
      say(p, "Store", "&aClaimed " + Panel.pretty(item));
      menu(p);
      return;
    }
    String url = w.getConfig().getString("STORE." + upper(item) + "_URL", "");
    java.net.URI uri = java.net.URI.create(url);
    check(
        "https".equalsIgnoreCase(uri.getScheme())
            && uri.getHost() != null
            && uri.getUserInfo() == null,
        "Checkout unavailable. Contact staff.");
    p.closeInventory();
    say(p, "Store", "Open the verified store link for " + Panel.pretty(item) + ".");
    var link = new net.md_5.bungee.api.chat.TextComponent(color("&a&n" + url));
    link.setClickEvent(
        new net.md_5.bungee.api.chat.ClickEvent(
            net.md_5.bungee.api.chat.ClickEvent.Action.OPEN_URL, url));
    p.spigot().sendMessage(link);
  }

  void grant(String u, String item) {
    if (item.equals("patron")) d.set(u + "patron", true);
    else if (item.equals("style_key")) add(u + "style", 1);
    else throw new Denied("Choose patron or style_key.");
  }

  void fulfill(CommandSender s, String[] args) {
    check(s instanceof ConsoleCommandSender, "Console only.");
    String u = find(arg(args, 1)), item = low(arg(args, 2)), txn = arg(args, 3);
    check(txn.matches("[a-zA-Z0-9_-]{1,128}"), "Supply a unique transaction reference.");
    String path = "orders." + txn + "." + item;
    check(!d.contains(path), "Already delivered.");
    grant(u, item);
    d.set(path, uid(u));
    w.save();
    say(s, "Store", "Delivered " + item + " to " + args[1]);
  }

  static final List<String> EFFECTS =
      List.of("LIGHTNING", "SOUL", "HEARTS", "FROST", "PHOENIX", "VOID", "BLOSSOM");

  boolean entitled(Player p) {
    return !rank(p).isBlank() || d.getBoolean(user(p) + "patron");
  }

  void perks(Player p) {
    check(entitled(p), "A rank is required. See /buy.");
    String u = user(p);
    Screen m = new Screen("Rank perks", 3);
    int slot = 10;
    for (String name : EFFECTS) {
      Material icon =
          switch (name) {
            case "LIGHTNING" -> Material.LIGHTNING_ROD;
            case "SOUL" -> Material.SOUL_LANTERN;
            case "HEARTS" -> Material.POPPY;
            case "FROST" -> Material.BLUE_ICE;
            case "PHOENIX" -> Material.BLAZE_POWDER;
            case "VOID" -> Material.ENDER_EYE;
            default -> Material.CHERRY_SAPLING;
          };
      m.button(
          slot++,
          icon,
          Panel.pretty(name),
          () -> {
            check(entitled(p), "Rank required.");
            d.set(u + "rankEffect", name);
            d.set(u + "off.lightning", false);
            perks(p);
          },
          effect(p).equals(name) && !d.getBoolean(u + "off.lightning")
              ? "&aSelected"
              : "&7Click to equip");
    }
    for (String toggle : List.of("lightning", "badge", "aura")) {
      boolean active = !d.getBoolean(u + "off." + toggle, toggle.equals("aura"));
      m.button(
          toggle.equals("lightning") ? 20 : toggle.equals("badge") ? 22 : 24,
          active ? Material.LIME_DYE : Material.GRAY_DYE,
          (toggle.equals("lightning")
                  ? "Kill effects"
                  : toggle.equals("badge") ? "Chat prefix" : "Spawn aura")
              + (active ? " &aOn" : " &7Off"),
          () -> {
            check(entitled(p), "Rank required.");
            d.set(u + "off." + toggle, active);
            perks(p);
          });
    }

    m.navigate(p, "perks", () -> perks(p));
  }

  @Override
  void tick() {
    for (Player p : org.bukkit.Bukkit.getOnlinePlayers())
      if (!d.getBoolean(user(p) + "off.aura", true)
          && entitled(p)
          && w.realm.inside(p.getLocation())
          && !p.isInvisible()
          && !d.getBoolean(user(p) + "vanish"))
        p.getWorld()
            .spawnParticle(
                org.bukkit.Particle.END_ROD, p.getLocation().add(0, 1, 0), 6, .55, .72, .55, .005);
  }

  void ranks(Player p) {
    permit(p, "rank.admin");
    w.panel.choose(
        p,
        "Player ranks",
        keys("names").stream().sorted().toList(),
        Material.PLAYER_HEAD,
        0,
        n -> assignMenu(p, n),
        () -> {
          if (Panel.trusted(p)) w.panel.adminHome(p);
          else p.closeInventory();
        });
  }

  void assignMenu(Player p, String name) {
    permit(p, "rank.admin");
    String u = find(name);
    Screen m = new Screen("Rank · " + d.getString(u + "name"), 3);
    int slot = 11;
    for (String n : List.of("scout", "champion", "patron", "remove", "reset")) {
      m.button(
          slot++,
          switch (n) {
            case "remove" -> Material.BARRIER;
            case "reset" -> Material.COMPARATOR;
            case "patron" -> Material.GOLD_INGOT;
            case "champion" -> Material.DIAMOND_CHESTPLATE;
            default -> Material.IRON_CHESTPLATE;
          },
          Panel.pretty(n),
          () ->
              w.panel.confirm(
                  p,
                  "Confirm " + n + "?",
                  () -> {
                    assign(p, name, n);
                    assignMenu(p, name);
                  },
                  () -> assignMenu(p, name)),
          "&7Current • "
              + d.getString(u + "rank", "None")
              + (d.getBoolean(u + "patron") ? " + Patron" : ""),
          n.equals("reset")
              ? "&7Return control to permissions and /buy"
              : n.equals("patron")
                  ? "&7Toggle Patron badge"
                  : n.equals("remove")
                      ? "&7Remove ranks and lock selection"
                      : "&7Assign this rank");
    }

    m.navigate(p, "rank:" + name, () -> assignMenu(p, name));
  }

  void assign(CommandSender by, String name, String action) {
    permit(by, "rank.admin");
    String u = find(name);
    check(
        List.of("scout", "champion", "patron", "remove", "reset").contains(action),
        "/rank <player> scout|champion|patron|remove|reset");
    if (action.equals("patron")) flip(u + "patron");
    else {
      d.set(u + "assigned", !action.equals("reset"));
      d.set(u + "rank", action.equals("remove") || action.equals("reset") ? null : action);
      if (action.equals("remove")) d.set(u + "patron", null);
    }
    d.set(u + "off.badge", false);
    Player target = org.bukkit.Bukkit.getPlayerExact(d.getString(u + "name"));
    if (target != null) {
      target.closeInventory();
      say(
          target,
          "Store",
          "Your rank was updated. "
              + (entitled(target) ? rawBadge(target) + " &7• /perks" : "&7Member"));
    }
    w.save();
    say(by, "Store", "Rank updated for " + name + " • " + action);
  }

  @Override
  boolean command(CommandSender s, String c, String[] a) {
    switch (c) {
      case "perks" -> perks(player(s));
      case "rank" -> {
        permit(s, "rank.admin");
        if (a.length == 0) ranks(player(s));
        else if (a.length == 1) assignMenu(player(s), a[0]);
        else assign(s, a[0], low(a[1]));
      }
      case "daily" -> daily(player(s));
      case "buy" -> menu(player(s));
      default -> {
        return false;
      }
    }
    return true;
  }
}
