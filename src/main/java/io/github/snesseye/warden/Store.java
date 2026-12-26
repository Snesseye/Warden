package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;

import io.github.snesseye.warden.Panel.Screen;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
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
    return rank(p).isBlank() ? 3 : cfg(perk(p, "ROWS"));
  }

  String badge(Player p) {
    return (d.getBoolean(user(p) + "patron") ? w.getConfig().getString("STORE.PATRON_PREFIX") : "")
        + (rank(p).isEmpty() ? "" : w.getConfig().getString(perk(p, "PREFIX"), ""));
  }

  String effect(Player p) {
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
    check(
        Arrays.stream(p.getInventory().getStorageContents()).filter(Objects::isNull).count()
            >= items.size(),
        "Free " + items.size() + " slots for your kit.");
    timer(k, Math.max(1, cfg("STORE.DAILY_SECONDS")));
    items.forEach(i -> give(p, i));
    say(p, "&aDaily kit and keys claimed.");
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
            d.set(u + "rank", n);
            say(p, "Rank selected • " + Panel.pretty(n));
            menu(p);
          },
          "&7" + cfg(k + "ROWS") + " rows • " + Panel.pretty(w.getConfig().getString(k + "EFFECT")),
          "&7Daily kit and "
              + cfg(k + "COUNT")
              + " × "
              + w.getConfig().getString(k + "KEY")
              + " key");
    }
    for (String n : List.of("basic", "rare"))
      if (w.rewards.types().contains(n))
        m.button(
            n.equals("basic") ? 14 : 15,
            Material.TRIPWIRE_HOOK,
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
                List.of("LIGHTNING", "SOUL", "HEARTS"),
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
    m.back(() -> w.panel.home(p));
    m.show(p);
  }

  void product(Player p, String item) {
    check(w.market.available(p), "Unavailable.");
    String u = user(p);
    if (free()) {
      if (item.equals("style_key")) {
        ready(u + "styleDelay");
        timer(u + "styleDelay", Math.max(1, cfg("STORE.DAILY_SECONDS")));
      }
      grant(u, item);
      say(p, "&aClaimed " + Panel.pretty(item));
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
    say(p, "Open the verified store link for " + Panel.pretty(item) + ".");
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
    say(s, "Delivered " + item + " to " + args[1]);
  }

  @Override
  boolean command(CommandSender s, String c, String[] a) {
    switch (c) {
      case "daily" -> daily(player(s));
      case "buy" -> menu(player(s));
      default -> {
        return false;
      }
    }
    return true;
  }
}
