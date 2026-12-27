package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** Use a server economy when one is registered. Never silently mix accounts during a transfer. */
class Wallet extends Base {
  Wallet(Warden w) {
    super(w);
  }

  static Wallet open(Warden w) {
    var essentials = Bukkit.getPluginManager().getPlugin("Essentials");
    if (essentials != null && essentials.isEnabled()) return new EssentialsWallet(w, essentials);
    if (Bukkit.getPluginManager().isPluginEnabled("Vault")) return VaultBridge.connect(w);
    return new Wallet(w);
  }

  double money(Player p) {
    return d.getInt(user(p) + "balance");
  }

  String display(Player p) {
    return java.math.BigDecimal.valueOf(money(p)).stripTrailingZeros().toPlainString();
  }

  void adjust(Player p, int delta) {
    long next = (long) d.getInt(user(p) + "balance") + delta;
    check(next >= 0 && next <= cfg("MAX_BALANCE"), "Check your balance or account limit.");
    d.set(user(p) + "balance", (int) next);
  }

  void faction(Player p, String path, boolean deposit, String amount) {
    String key = path + "balance";
    int treasury = d.getInt(key);
    int n = amount.equalsIgnoreCase("all") ? (deposit ? (int) money(p) : treasury) : amount(amount);
    check(
        n > 0 && (!deposit ? treasury >= n : (long) treasury + n <= cfg("MAX_BALANCE")),
        "Invalid amount or insufficient funds.");
    adjust(p, deposit ? -n : n);
    d.set(key, treasury + (deposit ? n : -n));
  }

  @Override
  boolean command(CommandSender s, String c, String[] a) {
    return false;
  }
}
