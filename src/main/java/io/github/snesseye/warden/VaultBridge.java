package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;

import java.util.List;
import java.util.Locale;
import net.milkbowl.vault.economy.AbstractEconomy;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import net.milkbowl.vault.economy.EconomyResponse.ResponseType;
import org.bukkit.Bukkit;
import org.bukkit.plugin.ServicePriority;

/** Exposes whole-dollar balances for players known to this server. */
final class VaultBridge extends AbstractEconomy {
  private final Warden plugin;

  private VaultBridge(Warden w) {
    plugin = w;
  }

  static Wallet connect(Warden w) {
    Economy provider = Bukkit.getServicesManager().load(Economy.class);
    if (provider == null) {
      Bukkit.getServicesManager()
          .register(Economy.class, new VaultBridge(w), w, ServicePriority.Lowest);
      return new Wallet(w);
    }
    w.getLogger().info("Using Vault economy " + provider.getName());
    return new Wallet(w) {
      @Override
      double money(org.bukkit.entity.Player p) {
        return provider.getBalance(p);
      }

      @Override
      void adjust(org.bukkit.entity.Player p, int delta) {
        check(
            provider.isEnabled()
                && money(p) + delta >= 0
                && (delta <= 0 || money(p) + delta <= cfg("MAX_BALANCE")),
            "Check your balance or account limit.");
        EconomyResponse result =
            delta < 0
                ? provider.withdrawPlayer(p, -(double) delta)
                : provider.depositPlayer(p, delta);
        check(result.transactionSuccess(), "Transaction refused by " + provider.getName());
      }
    };
  }

  public boolean isEnabled() {
    return plugin.isEnabled();
  }

  public String getName() {
    return "Warden";
  }

  public boolean hasBankSupport() {
    return false;
  }

  public int fractionalDigits() {
    return 0;
  }

  public String format(double amount) {
    return "$" + String.format(Locale.ROOT, "%.0f", amount);
  }

  public String currencyNamePlural() {
    return "dollars";
  }

  public String currencyNameSingular() {
    return "dollar";
  }

  private String key(String name) {
    if (name == null || !name.matches("[a-zA-Z0-9_-]{1,32}")) return null;
    var id = plugin.data.getString("names." + low(name));
    return id == null ? null : "players." + id + ".balance";
  }

  public boolean hasAccount(String n) {
    return key(n) != null;
  }

  public boolean hasAccount(String n, String world) {
    return hasAccount(n);
  }

  public double getBalance(String n) {
    String path = key(n);
    return path == null ? 0 : plugin.data.getInt(path);
  }

  public double getBalance(String n, String world) {
    return getBalance(n);
  }

  public boolean has(String n, double amount) {
    return amount >= 0 && hasAccount(n) && getBalance(n) >= amount;
  }

  public boolean has(String n, String world, double amount) {
    return has(n, amount);
  }

  private EconomyResponse mutate(String n, double amount, boolean deposit) {
    if (!Bukkit.isPrimaryThread())
      return new EconomyResponse(0, 0, ResponseType.FAILURE, "Use the server thread.");
    double balance = getBalance(n), next = balance + (deposit ? amount : -amount);
    if (!hasAccount(n)
        || !Double.isFinite(amount)
        || amount < 0
        || amount != Math.floor(amount)
        || next < 0
        || next > plugin.getConfig().getInt("MAX_BALANCE"))
      return new EconomyResponse(
          0, balance, ResponseType.FAILURE, "Invalid account, amount, or balance.");
    plugin.data.set(key(n), (int) next);
    return new EconomyResponse(amount, next, ResponseType.SUCCESS, null);
  }

  public EconomyResponse withdrawPlayer(String n, double v) {
    return mutate(n, v, false);
  }

  public EconomyResponse withdrawPlayer(String n, String world, double v) {
    return withdrawPlayer(n, v);
  }

  public EconomyResponse depositPlayer(String n, double v) {
    return mutate(n, v, true);
  }

  public EconomyResponse depositPlayer(String n, String world, double v) {
    return depositPlayer(n, v);
  }

  public boolean createPlayerAccount(String n) {
    return false;
  }

  public boolean createPlayerAccount(String n, String world) {
    return false;
  }

  private EconomyResponse unsupported() {
    return new EconomyResponse(
        0, 0, ResponseType.NOT_IMPLEMENTED, "Faction banks are managed via /f.");
  }

  public EconomyResponse createBank(String n, String p) {
    return unsupported();
  }

  public EconomyResponse deleteBank(String n) {
    return unsupported();
  }

  public EconomyResponse bankBalance(String n) {
    return unsupported();
  }

  public EconomyResponse bankHas(String n, double a) {
    return unsupported();
  }

  public EconomyResponse bankWithdraw(String n, double a) {
    return unsupported();
  }

  public EconomyResponse bankDeposit(String n, double a) {
    return unsupported();
  }

  public EconomyResponse isBankOwner(String n, String p) {
    return unsupported();
  }

  public EconomyResponse isBankMember(String n, String p) {
    return unsupported();
  }

  public List<String> getBanks() {
    return List.of();
  }
}
