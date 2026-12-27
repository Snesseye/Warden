package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;

final class Utilities extends Base {
  Utilities(Warden w) {
    super(w);
  }

  String dimension(String s) {
    return switch (low(s)) {
      case "nether", "world_nether" -> "NETHER";
      case "end", "world_the_end" -> "END";
      case "world", "overworld" -> "OVERWORLD";
      default -> throw new Denied("Choose world, nether or end.");
    };
  }

  void salvage(Player p, ItemStack held) {
    check(
        tag(held).isEmpty()
            && held.getItemMeta() instanceof org.bukkit.inventory.meta.Damageable
            && held.getType().getMaxDurability() > 0,
        "Hold equipment.");
    String[] a = held.getType().name().split("_");
    check(a.length == 2, "Unsupported equipment.");
    Material material =
        switch (a[0]) {
          case "IRON" -> Material.IRON_INGOT;
          case "GOLDEN" -> Material.GOLD_INGOT;
          case "DIAMOND" -> Material.DIAMOND;
          case "LEATHER" -> Material.LEATHER;
          case "STONE" -> Material.COBBLESTONE;
          case "WOODEN" -> Material.OAK_PLANKS;
          default -> throw new Denied("Unsupported material.");
        };
    int n =
        switch (a[1]) {
          case "HELMET" -> 5;
          case "CHESTPLATE" -> 8;
          case "LEGGINGS" -> 7;
          case "BOOTS" -> 4;
          case "AXE", "PICKAXE" -> 3;
          case "SWORD", "HOE" -> 2;
          case "SHOVEL" -> 1;
          default -> throw new Denied("Unsupported item.");
        };
    int count =
        (int)
            (n
                * (1
                    - ((org.bukkit.inventory.meta.Damageable) held.getItemMeta()).getDamage()
                        / (double) held.getType().getMaxDurability()));
    check(count > 0, "Too damaged.");
    held.setAmount(held.getAmount() - 1);
    give(p, new ItemStack(material, count));
    say(p, "Tools", "Recovered " + count + " " + material);
  }

  @Override
  boolean command(CommandSender s, String c, String[] a) {
    String x = arg(a, 0), y = arg(a, 1), z = arg(a, 2);
    Player p = s instanceof Player who ? who : null;
    ItemStack held = p == null ? null : p.getInventory().getItemInMainHand();
    switch (c) {
      case "sounds" ->
          say(s, "Tools", "Sounds " + (flip(user(player(s)) + "off.sounds") ? "&coff" : "&aon"));
      case "telllocation" -> {
        player(s);
        for (Player q : Bukkit.getOnlinePlayers())
          if (q == p || team(p, q))
            say(
                q,
                "Tools",
                p.getName() + " • " + p.getWorld().getName() + " " + xyz(p.getLocation()));
      }
      case "exit" ->
          w.combat.wait(
              player(s),
              loc(d.getLocation("exits." + (x.isEmpty() ? dim(p.getWorld()) : dimension(x)))),
              5,
              "spawn");
      case "salvage" -> {
        player(s);
        salvage(p, held);
      }
      case "fillbottle" -> {
        player(s);
        check(held.getType() == Material.GLASS_BOTTLE, "Hold empty bottles.");
        Block b = p.getTargetBlockExact(5);
        check(
            b != null
                && b.getState() instanceof Chest
                && w.teams.may(p, b.getLocation(), true)
                && w.rules.allowed(p, b),
            "Look at your chest.");
        Inventory inv = ((Chest) b.getState()).getInventory();
        ItemStack water = new ItemStack(Material.POTION);
        PotionMeta m = (PotionMeta) water.getItemMeta();
        m.setBasePotionType(PotionType.WATER);
        water.setItemMeta(m);
        int n = 0;
        while (inv.firstEmpty() >= 0 && n < held.getAmount()) {
          inv.setItem(inv.firstEmpty(), water.clone());
          n++;
        }
        held.setAmount(held.getAmount() - n);
        say(s, "Tools", "Filled " + n + " bottles.");
      }
      default -> {
        permit(s, c);
        switch (c) {
          case "setexit" -> {
            player(s);
            d.set("exits." + (x.isEmpty() ? dim(p.getWorld()) : dimension(x)), p.getLocation());
          }
          case "setslots" -> Bukkit.getServer().setMaxPlayers(num(x, 1, 10000));
          case "viewdistance" -> {
            int v = num(x, 2, 32);
            for (World world : Bukkit.getWorlds())
              try {
                world.getClass().getMethod("setViewDistance", int.class).invoke(world, v);
              } catch (ReflectiveOperationException ex) {
                throw new Denied("Requires Paper world view-distance support.");
              }
          }
          case "crowbar" ->
              give(
                  x.equals("give") ? online(y) : player(s),
                  w.rules.crowbar(cfg("CROWBAR.SPAWNER_USES"), cfg("CROWBAR.PORTAL_USES")));
          default -> {
            return false;
          }
        }
        say(s, "Tools", "Completed /" + c + ".");
      }
    }
    return true;
  }
}
