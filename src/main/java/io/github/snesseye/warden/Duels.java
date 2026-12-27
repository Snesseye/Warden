package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;
import static io.github.snesseye.warden.Realm.*;
import static org.bukkit.Material.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.MultipleFacing;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

final class Duels extends Base {
  Duels(Warden w) {
    super(w);
  }

  record Invite(Player p, long until) {}

  final Map<Player, Invite> invites = new HashMap<>();
  final List<Entity> controls = new ArrayList<>();
  List<Player> pair = List.of();
  int countdown, epoch;
  boolean live, moving;
  long timeout;

  World world() {
    return w.realm.end;
  }

  boolean playing(Player p) {
    return pair.contains(p);
  }

  Player other(Player p) {
    return pair.get(pair.getFirst() == p ? 1 : 0);
  }

  boolean arena(Location l) {
    return world() != null
        && l.getWorld() == world()
        && Math.abs(l.getBlockX() - A) <= 36
        && Math.abs(l.getBlockZ()) <= 36;
  }

  void build() {
    World world = world();
    Random r = new Random(87);
    for (int i = -24; i <= 24; i++)
      for (int j = -30; j <= 30; j++) {
        int x = A + i, a = Math.abs(i), b = Math.abs(j);
        int distance = Math.max(a, b);
        if (a + b > 38) continue;
        put(
            world,
            x,
            0,
            j,
            distance == 19
                ? POLISHED_ANDESITE
                : distance > 19
                    ? POLISHED_DEEPSLATE
                    : a + b == 7
                        ? CUT_SANDSTONE
                        : r.nextInt(7) == 0 ? SANDSTONE : SMOOTH_SANDSTONE);
        if ((a >= 20 || b >= 20 || a + b >= 35) && !(a <= 5 && b >= 20)) {
          int height = distance == 20 || a + b == 35 ? 8 : 11;
          boolean pillar = (a >= 20 ? b : a) % 5 == 0;
          for (int h = 1; h <= height; h++)
            put(
                world,
                x,
                h,
                j,
                h == height || h == 6
                    ? DEEPSLATE_BRICKS
                    : pillar ? STONE_BRICKS : h < 4 ? TUFF : CALCITE);
          if (pillar) {
            put(world, x, height + 1, j, STONE_BRICKS);
            put(world, x, height + 2, j, OCHRE_FROGLIGHT);
          }
        }
      }
    for (int s : new int[] {-1, 1}) {
      for (int i = -5; i <= 5; i++)
        for (int b = 20; b <= 30; b++) {
          int a = Math.abs(i), x = A + i, z = b * s;
          boolean front = b == 20, wall = a >= 5 || b == 30;
          put(world, x, 0, z, a < 2 ? RED_WOOL : POLISHED_DEEPSLATE);
          for (int h = 1; h <= 9; h++) {
            Material type =
                front && (a >= 2 || h >= 6)
                    ? (a == 2 || h == 6 ? STONE_BRICKS : POLISHED_ANDESITE)
                    : wall || h >= 8 ? (b % 3 == 0 ? DARK_OAK_LOG : SPRUCE_PLANKS) : AIR;
            if (h == 7 && a == 3 && b % 4 == 0) type = OCHRE_FROGLIGHT;
            put(world, x, h, z, type);
          }
        }
      for (int i : new int[] {-3, 3}) {
        put(world, A + i, 1, 22 * s, STONE_BRICKS);
        put(world, A + i, 2, 22 * s, CHEST);
      }
      for (int i : new int[] {-4, 4}) {
        box(world, A + i, 1, 19 * s, A + i, 8, 19 * s, STONE_BRICKS);
        put(world, A + i, 4, 19 * s, OCHRE_FROGLIGHT);
      }
    }
  }

  void gate(int raised) {
    World world = world();
    if (world == null) return;
    for (int sign : new int[] {-1, 1})
      for (int i = -1; i <= 1; i++)
        for (int h = 1; h <= 5; h++) {
          Block b = block(world, A + i, h, 20 * sign);
          if (h <= raised) b.setType(AIR, false);
          else {
            MultipleFacing grille = (MultipleFacing) DARK_OAK_FENCE.createBlockData();
            grille.setFace(BlockFace.WEST, true);
            grille.setFace(BlockFace.EAST, true);
            b.setBlockData(grille, false);
          }
        }
  }

  void controls() {
    for (int sign : new int[] {-1, 1})
      for (int side : new int[] {-1, 1}) {
        Location pos = new Location(world(), A + .5 + side * 2.7, Y + 1.9, sign * 23 + .5);
        controls.add(
            world()
                .spawn(
                    pos,
                    ItemDisplay.class,
                    a -> {
                      a.setItemStack(new ItemStack(side * sign < 0 ? CHEST : BARRIER));
                      a.setBillboard(Display.Billboard.CENTER);
                      a.setPersistent(false);
                    }));
        controls.add(
            world()
                .spawn(
                    pos.clone().add(0, .68, 0),
                    TextDisplay.class,
                    a -> {
                      a.setText(color("&cLeave Duel\n&7Right-click"));
                      a.setBillboard(Display.Billboard.CENTER);
                      a.setPersistent(false);
                    }));
        controls.add(
            world()
                .spawn(
                    pos.clone().subtract(0, .6, 0),
                    Interaction.class,
                    a -> {
                      a.setInteractionHeight(1.7f);
                      a.setInteractionWidth(1.35f);
                      a.setPersistent(false);
                    }));
      }
  }

  void clear() {
    controls.forEach(Entity::remove);
    controls.clear();
  }

  boolean eligible(Player p) {
    return w.market.available(p)
        && w.realm.inside(p.getLocation())
        && p.getGameMode() == GameMode.SURVIVAL
        && !p.isInsideVehicle()
        && !p.isInvulnerable()
        && !p.isFlying()
        && !d.getBoolean(user(p) + "vanish");
  }

  void menu(Player p) {
    check(on("DUELS.ENABLED") && eligible(p), "Visit spawn in Survival, outside combat.");
    List<String> options =
        Bukkit.getOnlinePlayers().stream()
            .filter(q -> q != p && eligible(q) && p.canSee(q))
            .map(Player::getName)
            .toList();
    w.panel.choose(
        p,
        "Duel • use current gear",
        options,
        DIAMOND_SWORD,
        0,
        n -> {
          p.closeInventory();
          challenge(p, online(n));
        },
        () -> w.panel.home(p));
  }

  void challenge(Player p, Player q) {
    check(pair.isEmpty(), "The arena is busy.");
    check(
        on("DUELS.ENABLED") && q != p && eligible(p) && eligible(q) && p.canSee(q) && q.canSee(p),
        "Both players must be in Survival at spawn, outside combat.");
    Invite invite = invites.get(p);
    if (invite != null && invite.p == q && invite.until > now()) {
      invites.remove(p);
      begin(p, q);
      return;
    }
    invites.put(q, new Invite(p, now() + 30));
    say(p, "Duel", "Challenge sent to " + q.getName() + ".");
    say(
        q,
        "Duel",
        "&f"
            + p.getName()
            + " &7challenged you with current gear. Keep inventory on death. &a/duel accept &7or"
            + " &c/duel deny");
  }

  void begin(Player p, Player q) {
    pair = List.of(p, q);
    live = false;
    epoch++;
    gate(0);
    controls();
    for (Player a : pair) {
      a.closeInventory();
      w.combat.cancel(a);
      int s = a == p ? 1 : -1;
      d.set(user(a) + "inArena", true);
      if (!transfer(a, new Location(world(), A + .5, Y + 1, 25 * s + .5, s == 1 ? 180 : 0, 0))) {
        finish(null);
        return;
      }
    }
    countdown = Math.clamp(cfg("DUELS.COUNTDOWN"), 3, 30);
    int round = epoch;
    count(round);
  }

  boolean transfer(Player p, Location l) {
    moving = true;
    try {
      return p.teleport(l);
    } finally {
      moving = false;
    }
  }

  void count(int round) {
    if (round != epoch) return;
    if (countdown > 0) {
      for (Player a : pair) {
        a.sendTitle(color("&6&l" + countdown), color("&eRight-click a chest to leave"), 0, 22, 0);
        if (!d.getBoolean(user(a) + "off.sounds"))
          a.playSound(a.getLocation(), "block.note_block.hat", 1, 1);
      }
      countdown--;
      Bukkit.getScheduler().runTaskLater(w, () -> count(round), 20);
      return;
    }
    clear();
    for (Player a : pair) {
      a.sendTitle(color("&6&l⚔ FIGHT! ⚔"), "", 0, 22, 8);
      if (!d.getBoolean(user(a) + "off.sounds"))
        a.playSound(a.getLocation(), "block.piston.extend", 1, .65f);
    }
    for (int i = 1; i <= 5; i++) {
      int step = i;
      Bukkit.getScheduler()
          .runTaskLater(
              w,
              () -> {
                if (round != epoch) return;
                gate(step);
                if (step == 5) {
                  live = true;
                  timeout = now() + Math.max(30, cfg("DUELS.MAX_SECONDS"));
                }
              },
              3L * (i - 1) + 1);
    }
  }

  void finish(Player winner) {
    if (pair.isEmpty()) return;
    for (Entity entity : world().getNearbyEntities(new Location(world(), A, Y + 3, 0), 35, 18, 35))
      if (entity instanceof Projectile || entity instanceof AreaEffectCloud) entity.remove();
    List<Player> both = pair;
    pair = List.of();
    epoch++;
    live = false;
    clear();
    gate(0);
    for (Player a : both) {
      d.set(user(a) + "combat", null);
      w.combat.waiting.remove(id(a));
      if (a.isOnline()) {
        say(
            a,
            "Duel",
            winner == null ? "Duel cancelled." : "&6" + winner.getName() + " &7won the duel!");
        if (!a.isDead() && a.getHealth() > 0) {
          a.setFireTicks(0);
          a.setFallDistance(0);
          if (transfer(a, w.combat.spawn())) d.set(user(a) + "inArena", null);
        }
      }
    }
    if (winner != null) add(user(winner) + "duelWins", 1);
  }

  void damage(EntityDamageEvent e, Player p) {
    if (!live || w.social.locked(p)) {
      e.setCancelled(true);
      return;
    }
    if (e instanceof EntityDamageByEntityEvent hit) {
      Player attacker =
          hit.getDamager() instanceof Player a
              ? a
              : hit.getDamager() instanceof Projectile shot && shot.getShooter() instanceof Player a
                  ? a
                  : null;
      if (attacker != other(p)) {
        e.setCancelled(true);
        return;
      }
      w.fighting.armor(p, hit);
    }
  }

  boolean death(PlayerDeathEvent e) {
    Player p = e.getEntity();
    if (!playing(p)) return false;
    e.getDrops().clear();
    e.setKeepInventory(true);
    e.setKeepLevel(true);
    e.setDroppedExp(0);
    e.setDeathMessage(null);
    Player winner = other(p);
    w.fighting.kill(p, winner);
    finish(winner);
    Bukkit.getScheduler()
        .runTaskLater(
            w,
            () -> {
              if (p.isOnline() && p.isDead()) p.spigot().respawn();
            },
            3);
    return true;
  }

  @EventHandler
  void interact(PlayerInteractEntityEvent e) {
    if (controls.contains(e.getRightClicked())) {
      e.setCancelled(true);
      if (!live && playing(e.getPlayer())) finish(null);
    }
  }

  @EventHandler
  void chest(PlayerInteractEvent e) {
    Block b = e.getClickedBlock();
    if (b == null
        || e.getHand() != EquipmentSlot.HAND
        || b.getType() != CHEST
        || e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
    Player p = e.getPlayer();
    if (playing(p) && arena(b.getLocation())) {
      e.setCancelled(true);
      if (!live) finish(null);
    } else if (b.getWorld() == w.realm.main
        && b.getX() == 20
        && b.getY() == Y + 1
        && b.getZ() == 17) {
      e.setCancelled(true);
      w.panel.guard(p, () -> menu(p));
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  void tp(PlayerTeleportEvent e) {
    if (moving || e.getTo() == null) return;
    if (playing(e.getPlayer())) {
      if (!live
          || !arena(e.getTo())
          || e.getCause() != PlayerTeleportEvent.TeleportCause.ENDER_PEARL
          || Math.abs(e.getTo().getX() - A) > 19
          || Math.abs(e.getTo().getZ()) > 19
          || e.getTo().getY() > Y + 7) e.setCancelled(true);
    } else if (arena(e.getTo())) e.setCancelled(true);
  }

  @EventHandler
  void drop(PlayerDropItemEvent e) {
    if (playing(e.getPlayer())) e.setCancelled(true);
  }

  @EventHandler
  void shot(ProjectileLaunchEvent e) {
    if (!live && e.getEntity().getShooter() instanceof Player p && playing(p)) e.setCancelled(true);
  }

  @EventHandler
  void commands(PlayerCommandPreprocessEvent e) {
    if (playing(e.getPlayer()) && !e.getMessage().equalsIgnoreCase("/duel leave")) {
      e.setCancelled(true);
      say(e.getPlayer(), "Duel", "Commands disabled in duels.");
    }
  }

  @EventHandler
  void quit(PlayerQuitEvent e) {
    Player p = e.getPlayer();
    invites.remove(p);
    if (playing(p)) finish(live ? other(p) : null);
  }

  @Override
  void tick() {
    invites.values().removeIf(i -> i.until <= now() || !i.p.isOnline());
    if (live && now() >= timeout) finish(null);
    for (Player p : pair)
      if (!arena(p.getLocation()) || w.social.locked(p)) {
        finish(null);
        break;
      }
  }

  void close() {
    finish(null);
  }

  @Override
  boolean command(CommandSender s, String c, String[] a) {
    if (!c.equals("duel")) return false;
    Player p = player(s);
    switch (low(arg(a, 0))) {
      case "" -> menu(p);
      case "leave" -> {
        check(playing(p) && !live, "You can leave before the gates open.");
        finish(null);
      }
      case "accept" -> {
        Invite i = invites.get(p);
        check(i != null && i.until > now(), "Challenge expired.");
        challenge(p, i.p);
      }
      case "deny" -> {
        invites.remove(p);
        say(p, "Duel", "Challenge declined.");
      }
      default -> challenge(p, online(a[0]));
    }
    return true;
  }
}
