package io.github.snesseye.warden;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Optional EssentialsX adapter. Keep decimal balances intact and never fall back mid-transaction.
 */
final class EssentialsWallet extends Wallet {
  private final Plugin essentials;
  private final Method userOf, balance, update;

  EssentialsWallet(Warden w, Plugin plugin) {
    super(w);
    essentials = plugin;
    try {
      userOf = plugin.getClass().getMethod("getUser", Player.class);
      var user = userOf.getReturnType();
      balance = user.getMethod("getMoney");
      update = user.getMethod("setMoney", BigDecimal.class);
    } catch (ReflectiveOperationException ex) {
      throw new IllegalStateException("Unsupported EssentialsX economy API", ex);
    }
    w.getLogger()
        .info("Using EssentialsX player balances directly. Faction banks remain in Warden.");
  }

  private Object account(Player p) throws ReflectiveOperationException {
    check(essentials.isEnabled(), "EssentialsX is unavailable.");
    Object u = userOf.invoke(essentials, p);
    check(u != null, "Player account unavailable.");
    return u;
  }

  @Override
  double money(Player p) {
    try {
      return ((BigDecimal) balance.invoke(account(p))).doubleValue();
    } catch (ReflectiveOperationException ex) {
      throw new Denied("Could not read the EssentialsX balance.");
    }
  }

  @Override
  void adjust(Player p, int delta) {
    try {
      Object u = account(p);
      BigDecimal next = ((BigDecimal) balance.invoke(u)).add(BigDecimal.valueOf(delta));
      check(
          next.signum() >= 0
              && (delta <= 0 || next.compareTo(BigDecimal.valueOf(cfg("MAX_BALANCE"))) <= 0),
          "Check your balance or account limit.");
      update.invoke(u, next);
      check(
          next.compareTo((BigDecimal) balance.invoke(u)) == 0,
          "EssentialsX declined this balance change.");
    } catch (ReflectiveOperationException ex) {
      throw new Denied("EssentialsX declined this transaction.");
    }
  }
}
