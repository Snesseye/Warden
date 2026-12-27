package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;

import io.github.snesseye.warden.Panel.Screen;
import java.util.*;
import org.bukkit.*;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Fixed prices per stack. Only the server thread moves escrow, never a menu inventory. */
final class Auctions extends Base {
  static final String ROOT = "auctions.", LOTS = ROOT + "listings.", CFG = "AUCTION_HOUSE.";

  record Lot(String key, String owner, String seller, int price, ItemStack stack) {}

  Auctions(Warden w) {
    super(w);
  }

  static int price(String text, int min, int max) {
    check(text.matches("[0-9]{1,10}"), "Use a whole-dollar price for the entire stack.");
    return num(text, Math.max(1, min), max);
  }

  static int payout(long pending, int limit, double balance) {
    return (int)
        Math.max(0, Math.min(pending, Math.min(Integer.MAX_VALUE, Math.floor(limit - balance))));
  }

  void access(Player p) {
    check(p.hasPermission("auctionhouse.use") || admin(p), lang("NO_PERMISSION"));
    check(w.market.available(p), "Unavailable in combat, duels or staff mode.");
  }

  String credit(Player p) {
    return ROOT + "credit." + id(p);
  }

  List<Lot> lots(Player p, boolean mine) {
    List<Lot> all = new ArrayList<>();
    for (String k : keys("auctions.listings")) {
      String path = LOTS + k + ".", owner = d.getString(path + "owner");
      if (owner == null || mine && !owner.equals(id(p))) continue;
      var stack = d.getItemStack(path + "item");
      int cost = d.getInt(path + "price");
      if (stack == null || cost <= 0) continue;
      all.add(
          new Lot(LOTS + k, owner, d.getString(path + "seller", "Unknown"), cost, stack.clone()));
    }
    Collections.reverse(all);
    return all;
  }

  ItemStack held(Player p) {
    ItemStack stack = p.getInventory().getItemInMainHand();
    check(!stack.getType().isAir() && stack.getAmount() > 0, "Hold the stack you want to sell.");
    check(
        !w.teams.isClaimTool(stack) && !tag(stack).equals("select"),
        "You cannot list a selection tool.");
    return stack.clone();
  }

  void maySell(Player p) {
    access(p);
    check(on(CFG + "ENABLED"), "New listings are paused.");
    check(p.hasPermission("auctionhouse.sell") || admin(p), lang("NO_PERMISSION"));
    check(lots(p, true).size() < cfg(CFG + "MAX_LISTINGS"), "Listing limit reached. See /ah mine.");
  }

  void sell(Player p, ItemStack item, String text) {
    maySell(p);
    int cost =
        price(text, cfg(CFG + "MIN_PRICE"), Math.min(cfg(CFG + "MAX_PRICE"), cfg("MAX_BALANCE")));
    check(item.equals(held(p)), "Held stack changed. Try again.");
    String path = LOTS + UUID.randomUUID() + ".";
    d.set(path + "owner", id(p));
    d.set(path + "seller", p.getName());
    d.set(path + "price", cost);
    d.set(path + "item", item.clone());
    p.getInventory().setItemInMainHand(null);
    w.save();
    say(
        p,
        "Auction",
        "Listed &f"
            + item.getAmount()
            + " × "
            + Panel.pretty(item.getType().name())
            + " &7for &a$"
            + cost
            + "&7. Cancel with /ah mine.");
  }

  void collect(Player p) {
    access(p);
    String path = credit(p);
    long pending = d.getLong(path);
    check(pending > 0, "No unclaimed sales.");
    int amount = payout(pending, cfg("MAX_BALANCE"), w.wallet.money(p));
    check(amount > 0, "No room in your balance. Proceeds are still saved.");
    w.wallet.adjust(p, amount);
    d.set(path, pending == amount ? null : Long.valueOf(pending - amount));
    w.save();
    say(p, "Auction", "Collected &a$" + amount + "&7.");
  }

  void settle(Player p, Lot lot) {
    access(p);
    String path = lot.key + ".";
    check(
        lot.stack.equals(d.getItemStack(path + "item"))
            && lot.price == d.getInt(path + "price")
            && lot.owner.equals(d.getString(path + "owner")),
        "This listing is no longer available.");
    int slot = p.getInventory().firstEmpty();
    check(slot >= 0, "Free one inventory slot first.");
    boolean own = lot.owner.equals(id(p));
    if (!own) {
      check(on(CFG + "ENABLED"), "Purchases are paused.");
      check(w.wallet.money(p) >= lot.price, "Insufficient funds.");
      String proceeds = ROOT + "credit." + lot.owner;
      long updated = Math.addExact(d.getLong(proceeds), lot.price);
      w.wallet.adjust(p, -lot.price);
      d.set(proceeds, updated);
    }
    d.set(lot.key, null);
    p.getInventory().setItem(slot, lot.stack.clone());
    w.save();
    say(
        p,
        "Auction",
        own
            ? "Listing cancelled. Stack returned."
            : "Bought the stack for &a$" + lot.price + "&7.");
    if (!own) {
      var seller = Bukkit.getPlayer(UUID.fromString(lot.owner));
      if (seller != null)
        say(
            seller,
            "Auction",
            "Sold to &f" + p.getName() + " &7for &a$" + lot.price + "&7. Use &f/ah collect&7.");
    }
  }

  ItemStack icon(Lot lot, boolean own) {
    var item = lot.stack.clone();
    var meta = item.getItemMeta();
    meta.setHideTooltip(false);
    var lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<String>();
    lore.add(" ");
    lore.add(color("&7Seller &f" + lot.seller));
    lore.add(color("&7Stack price &a$" + lot.price));
    lore.add(color(own ? "&cClick to cancel listing" : "&cClick to review purchase"));
    meta.setLore(lore);
    item.setItemMeta(meta);
    return item;
  }

  void review(Player p, Lot lot) {
    access(p);
    boolean own = id(p).equals(lot.owner);
    var m = new Screen(own ? "Cancel listing?" : "Buy for $" + lot.price + "?", 3);
    m.inv.setItem(13, icon(lot, own));
    m.button(
        11,
        Material.LIME_CONCRETE,
        own ? "Return my stack" : "Pay $" + lot.price,
        () -> {
          p.closeInventory();
          settle(p, lot);
        });
    Runnable back = () -> browse(p, own, 0);
    var origin = Screen.current(p);
    m.button(15, Material.RED_CONCRETE, "Keep browsing", origin == null ? back : origin.render());
    m.navigate(p, "auction-review", () -> review(p, lot));
  }

  void browse(Player p, boolean mine, int requested) {
    access(p);
    var all = lots(p, mine);
    int page = Math.max(0, Math.min(requested, (all.size() - 1) / 28));
    var visible = all.subList(page * 28, Math.min(page * 28 + 28, all.size()));
    int rows = Math.max(3, 2 + Math.ceilDiv(visible.size(), 7)), bottom = (rows - 1) * 9;
    var m =
        new Screen((mine ? "My listings" : "Auction house") + "  ·  $" + w.wallet.display(p), rows);
    Runnable refresh = () -> browse(p, mine, page);
    if (visible.isEmpty())
      m.button(13, Material.PAPER, "No listings", refresh, "&7Hold a stack and select Sell.");
    int i = 0;
    for (var lot : visible)
      m.action(
          Panel.centered(i++, visible.size()),
          icon(lot, lot.owner.equals(id(p))),
          click -> review(p, lot));
    if (page > 0) m.button(bottom + 1, Material.ARROW, "Previous", () -> browse(p, mine, page - 1));
    if ((page + 1) * 28 < all.size())
      m.button(bottom + 7, Material.ARROW, "Next", () -> browse(p, mine, page + 1));
    m.button(
        bottom + 2,
        Material.BARREL,
        mine ? "All listings" : "My listings",
        () -> browse(p, !mine, 0));
    m.button(
        bottom + 3,
        Material.EMERALD,
        "Sell held stack",
        () -> {
          maySell(p);
          ItemStack stack = held(p);
          w.panel.prompt(
              p,
              "Enter a whole-dollar price for "
                  + stack.getAmount()
                  + " × "
                  + Panel.pretty(stack.getType().name())
                  + ".",
              text -> {
                sell(p, stack, text);
                browse(p, true, 0);
              },
              refresh);
        },
        "&7Or use /ah sell <price>");
    m.button(
        bottom + 5,
        Material.GOLD_INGOT,
        "Collect $" + d.getLong(credit(p)),
        () -> {
          collect(p);
          refresh.run();
        },
        "&7Proceeds stay here until collected.");
    m.button(bottom + 6, Material.CLOCK, "Refresh", refresh);
    m.navigate(p, mine ? "auction-mine" : "auction", refresh);
  }

  @Override
  boolean command(CommandSender sender, String cmd, String[] args) {
    if (!cmd.equals("ah")) return false;
    Player p = player(sender);
    access(p);
    switch (low(arg(args, 0))) {
      case "" -> browse(p, false, 0);
      case "mine" -> browse(p, true, 0);
      case "sell" -> {
        check(args.length == 2, "Use /ah sell <price> for the held stack.");
        sell(p, held(p), args[1]);
      }
      case "collect" -> collect(p);
      default -> throw new Denied("Use /ah, /ah sell <price>, /ah mine or /ah collect.");
    }
    return true;
  }
}
