package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;

import java.util.List;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;

final class Utilities extends Base {
  Utilities(Warden w) {
    super(w);
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  void teleported(PlayerTeleportEvent e) {
    if (e.getCause() != PlayerTeleportEvent.TeleportCause.ENDER_PEARL)
      d.set(user(e.getPlayer()) + "back", e.getFrom());
  }

  String dimension(String s) {
    return switch (low(s)) {
      case "nether", "world_nether" -> "NETHER";
      case "end", "world_the_end" -> "END";
      case "world", "overworld" -> "OVERWORLD";
      default -> throw new Denied("Choose world, nether or end.");
    };
  }

  void repair(ItemStack i) {
    if (i != null
        && i.getItemMeta() instanceof org.bukkit.inventory.meta.Damageable m
        && (!m.hasLore()
            || !m.getLore().contains(color(w.getConfig().getString("UNREPAIRABLE_ITEM_LORE"))))) {
      m.setDamage(0);
      i.setItemMeta(m);
    }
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
    say(p, "Recovered " + count + " " + material);
  }

  @Override
  boolean command(CommandSender s, String c, String[] a) {
    String x = arg(a, 0), y = arg(a, 1), z = arg(a, 2);
    Player p = s instanceof Player who ? who : null;
    ItemStack held = p == null ? null : p.getInventory().getItemInMainHand();
    switch (c) {
      case "sounds" -> say(s, "Sounds disabled • " + flip(user(player(s)) + "off.sounds"));
      case "coords" -> {
        player(s);
        say(
            s,
            p.getWorld().getName()
                + " • "
                + xyz(p.getLocation())
                + " • Border "
                + cfg("BORDER_SIZE." + dim(p.getWorld())));
      }
      case "telllocation" -> {
        player(s);
        for (Player q : Bukkit.getOnlinePlayers())
          if (q == p || team(p, q))
            say(q, p.getName() + " • " + p.getWorld().getName() + " " + xyz(p.getLocation()));
      }
      case "warp", "exit" -> {
        player(s);
        if (c.equals("warp") && x.isEmpty()) say(s, "Warps " + keys("warps"));
        else
          w.combat.wait(
              p,
              loc(
                  d.getLocation(
                      c.equals("warp")
                          ? "warps." + name(x)
                          : "exits." + (x.isEmpty() ? dim(p.getWorld()) : dimension(x)))),
              5,
              "spawn");
      }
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
        say(s, "Filled " + n + " bottles.");
      }
      case "lag" -> {
        Runtime rt = Runtime.getRuntime();
        say(
            s,
            "Heap "
                + (rt.totalMemory() - rt.freeMemory()) / 1048576
                + " MiB • "
                + Bukkit.getWorlds().stream().mapToInt(world -> world.getEntities().size()).sum()
                + " entities");
      }
      default -> {
        permit(s, c);
        switch (c) {
          case "setspawn", "setexit" -> {
            player(s);
            d.set(
                (c.equals("setspawn") ? "spawns." : "exits.")
                    + (x.isEmpty() ? dim(p.getWorld()) : dimension(x)),
                p.getLocation());
          }
          case "setwarp", "delwarp" ->
              d.set("warps." + name(x), c.equals("setwarp") ? player(s).getLocation() : null);
          case "back" -> player(s).teleport(loc(d.getLocation(user(p) + "back")));
          case "world" -> {
            World world = Bukkit.getWorld(x);
            check(world != null, "Missing world.");
            player(s).teleport(world.getSpawnLocation());
          }
          case "top" -> {
            Location l = player(s).getLocation();
            l.setY(p.getWorld().getHighestBlockYAt(l) + 1);
            p.teleport(l);
          }
          case "teleport" -> {
            Player target = y.isEmpty() ? player(s) : online(x);
            target.teleport(online(y.isEmpty() ? x : y));
          }
          case "teleporthere" -> online(x).teleport(player(s));
          case "teleportall" -> {
            player(s);
            for (Player q : Bukkit.getOnlinePlayers()) if (q != p) q.teleport(p);
          }
          case "teleportposition" -> {
            Location l = player(s).getLocation();
            l.setX(num(x, -30000000, 30000000));
            l.setY(num(y, -1024, 4096));
            l.setZ(num(z, -30000000, 30000000));
            p.teleport(l);
          }
          case "gamemode", "gmc", "gms", "gmsp", "gma" -> {
            String target = c.equals("gamemode") ? y : x;
            Player q = target.isEmpty() ? player(s) : online(target);
            q.setGameMode(
                switch (c.equals("gamemode") ? low(x) : c) {
                  case "0", "s", "survival", "gms" -> GameMode.SURVIVAL;
                  case "1", "c", "creative", "gmc" -> GameMode.CREATIVE;
                  case "2", "adventure", "gma" -> GameMode.ADVENTURE;
                  case "3", "spectator", "gmsp" -> GameMode.SPECTATOR;
                  default -> throw new Denied("Invalid mode.");
                });
          }
          case "time", "day", "night" ->
              player(s)
                  .getWorld()
                  .setTime(c.equals("day") ? 1000 : c.equals("night") ? 13000 : num(x, 0, 24000));
          case "heal", "feed", "god", "fly", "kill", "clearinventory" -> {
            Player q = x.isEmpty() ? player(s) : online(x);
            switch (c) {
              case "heal" -> {
                q.setHealth(q.getMaxHealth());
                q.setFireTicks(0);
                q.setFoodLevel(20);
              }
              case "feed" -> {
                q.setFoodLevel(20);
                q.setSaturation(20);
              }
              case "god" -> say(q, "God " + flip(user(q) + "god"));
              case "fly" -> q.setAllowFlight(!q.getAllowFlight());
              case "kill" -> q.setHealth(0);
              case "clearinventory" -> q.getInventory().clear();
            }
          }
          case "kickall" -> {
            String reason = join(a, 0);
            for (Player q : List.copyOf(Bukkit.getOnlinePlayers()))
              if (q != s && !staff(q)) q.kickPlayer(reason);
          }
          case "killall" -> {
            check(
                Set.of("items", "mobs", "animals", "all").contains(x),
                "Choose items, mobs, animals or all.");
            for (Entity e : player(s).getWorld().getEntities())
              if (!w.combat.loggers.containsValue(e)
                  && e.getCustomName() == null
                  && (e instanceof Item && (x.equals("items") || x.equals("all"))
                      || e instanceof Monster && (x.equals("mobs") || x.equals("all"))
                      || e instanceof Animals && (x.equals("animals") || x.equals("all"))))
                e.remove();
          }
          case "speed" -> {
            float speed = num(y, 0, 10) / 10f;
            if (x.equals("walk")) player(s).setWalkSpeed(speed);
            else {
              check(x.equals("fly"), "Use walk or fly.");
              player(s).setFlySpeed(speed);
            }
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
          case "give", "item" -> {
            boolean g = c.equals("give");
            String count = g ? z : y;
            give(
                g ? online(x) : player(s),
                w.items.resolveItem(g ? y : x, count.isEmpty() ? 1 : num(count, 1, 64)));
          }
          case "repair" -> {
            player(s);
            if (x.equals("all")) for (ItemStack i : p.getInventory().getContents()) repair(i);
            else repair(held);
          }
          case "rename", "enchant", "more" -> {
            player(s);
            check(!held.getType().isAir() && tag(held).isEmpty(), "Hold an ordinary item.");
            if (c.equals("rename")) {
              var m = held.getItemMeta();
              m.setDisplayName(color(join(a, 0)));
              held.setItemMeta(m);
            } else if (c.equals("more")) held.setAmount(held.getMaxStackSize());
            else held.addUnsafeEnchantment(Items.ench(x), num(y, 1, 255));
          }
          case "spawner" -> {
            Block b = player(s).getTargetBlockExact(6);
            check(b != null && b.getState() instanceof CreatureSpawner, "Look at a spawner.");
            CreatureSpawner sp = (CreatureSpawner) b.getState();
            EntityType type = EntityType.valueOf(upper(x));
            check(type.isAlive() && type.isSpawnable(), "Invalid mob.");
            sp.setSpawnedType(type);
            sp.update();
          }
          case "crowbar" ->
              give(
                  x.equals("give") ? online(y) : player(s),
                  w.rules.crowbar(cfg("CROWBAR.SPAWNER_USES"), cfg("CROWBAR.PORTAL_USES")));
          default -> {
            return false;
          }
        }
        say(s, "Completed /" + c + ".");
      }
    }
    return true;
  }
}
