package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerLoginEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

final class Combat extends Base {
  record Pending(Location start, Location end, long until, String type) {}

  final Map<String, Pending> waiting = new HashMap<>();
  final Map<String, Long> confirm = new HashMap<>();
  final Set<String> loggedOut = new HashSet<>();
  final Map<String, Zombie> loggers = new HashMap<>();

  Combat(Warden w) {
    super(w);
  }

  void toSpawn(Player p) {
    check(w.market.available(p), lang("COMBAT"));
    waiting.remove(id(p));
    check(p.teleport(spawn()), "Teleport cancelled.");
    say(p, "Teleport", "Arrived at spawn.");
  }

  static double height(double age) {
    return .12 + .86 * (1 - Math.cos(age * Math.PI / 20));
  }

  void spiral() {
    if (waiting.isEmpty()) return;
    for (Player p : Bukkit.getOnlinePlayers()) {
      Pending t = waiting.get(id(p));
      if (t == null || !t.type.equals("home")) continue;
      if (!w.market.available(p)
          || !same(t.start, p.getLocation())
          || p.getLocation().distanceSquared(t.start) > .04) {
        cancel(p);
        continue;
      }

      for (int i = 0; i < 4; i++) {
        double age = p.getTicksLived() + i * .25, angle = age * .46;
        Location point =
            p.getLocation().add(.64 * Math.cos(angle), height(age), .64 * Math.sin(angle));
        p.getWorld()
            .spawnParticle(
                org.bukkit.Particle.DUST,
                point,
                1,
                0,
                0,
                0,
                0,
                new org.bukkit.Particle.DustOptions(org.bukkit.Color.fromRGB(71, 255, 170), .9f));
        if (i == 0 && p.getTicksLived() % 3 == 0)
          p.getWorld().spawnParticle(org.bukkit.Particle.HAPPY_VILLAGER, point, 1, 0, 0, 0, .005);
      }
    }
  }

  void wait(Player p, Location to, int delay, String type) {
    if (type.equals("home")) check(w.market.available(p), lang("COMBAT"));
    check(!tagged(p) && !d.getBoolean(user(p) + "frozen"), lang("COMBAT"));
    boolean home = type.equals("home");
    String faction = party(p);
    if (home)
      check(
          !faction.isBlank() && faction.equals(w.teams.at(to)), "Set a home in your claim first.");
    if (home && faction.equals(w.teams.at(p.getLocation()))) {
      waiting.remove(id(p));
      check(p.teleport(to), "Teleport cancelled.");
      say(p, "Teleport", "Arrived at faction home.");
      return;
    }
    waiting.put(
        id(p), new Pending(p.getLocation(), to, System.currentTimeMillis() + delay * 1000L, type));
    say(
        p,
        "Teleport",
        lang(type.equals("logout") ? "LOGOUT" : "TELEPORT").replace("<time>", fmt(delay)));
  }

  void cancel(Player p) {
    if (waiting.remove(id(p)) != null) say(p, "Teleport", lang("CANCELLED"));
  }

  void revive(String u) {
    check(left(u + "ban") > 0 && !d.getBoolean("endgame"), "No revivable ban.");
    d.set(u + "ban", null);
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  void login(PlayerLoginEvent e) {
    Player p = e.getPlayer();
    String u = user(p);

    if (left(u + "ban") <= 0 || p.hasPermission("warden.deathban.bypass")) return;
    String msg = lang("DEATHBAN").replace("<time>", fmt(left(u + "ban")));
    if (d.getInt(u + "lives") > 0 && !d.getBoolean("endgame")) {
      if (confirm.getOrDefault(id(p), 0L) > now()) {
        add(u + "lives", -1);
        confirm.remove(id(p));
        revive(u);
        return;
      }
      confirm.put(id(p), now() + 30);
      msg += "\n" + lang("JOIN_LIFE");
    }
    e.disallow(PlayerLoginEvent.Result.KICK_OTHER, color(msg));
  }

  @EventHandler
  void worldChange(PlayerChangedWorldEvent e) {
    if (dim(e.getPlayer().getWorld()).equals("END")
        && on("STRENGTH_NERF.REMOVE_STRENGTH_ON_END_ENTER"))
      e.getPlayer().removePotionEffect(Items.effect("INCREASE_DAMAGE"));
  }

  @EventHandler
  void start(PlayerJoinEvent e) {
    join(e.getPlayer());
  }

  void join(Player p) {
    String u = user(p);
    boolean first = !d.contains(u + "name");
    String old = d.getString(u + "name");
    if (old != null && id(p).equals(d.getString("names." + low(old))))
      d.set("names." + low(old), null);
    d.set(u + "name", p.getName());
    d.set("names." + low(p.getName()), id(p));
    d.set(u + "seen", now());
    if (w.realm.main != null
        && (first
            || (d.getBoolean("haven.retiled")
                && w.realm.inside(p.getLocation())
                && !tagged(p)
                && (!p.getLocation().getBlock().isPassable()
                    || !p.getEyeLocation().getBlock().isPassable()))
            || (p.getWorld() == w.realm.crown && w.teams.safe(p.getLocation()) && !tagged(p))
            || d.getBoolean(u + "inArena")
            || w.duels.arena(p.getLocation())))
      Bukkit.getScheduler()
          .runTask(
              w,
              () -> {
                if (p.isOnline() && p.teleport(spawn())) d.set(u + "inArena", null);
              });
    if (first) {
      if (w.wallet.getClass() == Wallet.class) d.set(u + "balance", cfg("DEFAULT_BALANCE.PLAYER"));
      d.set(u + "lives", cfg("DEFAULT_LIVES"));
      if (!on("KITMAP_MODE.ENABLED")) timer(u + "pvp", cfg("PVP_PROTECTION.DURATION"));
      if (on("KITS.FIRST_JOIN_KIT_ENABLED"))
        w.items.equip(p, low(w.getConfig().getString("KITS.FIRST_JOIN_KIT")), true);
      if (w.realm.main != null
          && !p.getInventory().contains(Material.IRON_PICKAXE)
          && !p.getInventory().contains(Material.DIAMOND_PICKAXE))
        give(p, new ItemStack(Material.IRON_PICKAXE));
    }
    Zombie z = loggers.remove(id(p));
    if (z != null) {
      if (z.isValid()) p.setHealth(Math.min(p.getHealth(), z.getHealth()));
      z.remove();
    }
    if (d.getBoolean(u + "loggerDeath")) {
      p.getInventory().clear();
      p.setLevel(0);
      p.setExp(0);
      d.set(u + "loggerDeath", null);
      p.teleport(spawn());
    }
    d.set(u + "logout", null);
    if (!party(p).isEmpty() && on("SHOW_FACTION_INFO_ON_JOIN")) w.teams.show(p, party(p));
    w.social.join(p);
    w.teams.clearTools(p);
  }

  Location spawn() {
    return d.getLocation("spawns.OVERWORLD", Bukkit.getWorlds().getFirst().getSpawnLocation());
  }

  @EventHandler
  void quit(PlayerQuitEvent e) {
    Player p = e.getPlayer();
    String u = user(p);
    waiting.remove(id(p));
    w.social.quit(p);
    w.items.clearClass(p);
    if (d.getBoolean(u + "frozen")) w.social.staffMsg(p.getName() + " disconnected while frozen.");
    d.set(u + "seen", now());
    if (loggedOut.remove(id(p))
        || p.isDead()
        || !tagged(p)
        || safe(p.getLocation())
        || p.hasPermission("warden.logout.bypass")) return;
    Zombie z =
        p.getWorld()
            .spawn(
                p.getLocation(),
                Zombie.class,
                a -> {
                  a.setAI(false);
                  a.setSilent(true);
                  a.setAdult();
                  a.getPersistentDataContainer()
                      .set(
                          new org.bukkit.NamespacedKey(w, "logger"),
                          org.bukkit.persistence.PersistentDataType.BYTE,
                          (byte) 1);
                  a.setRemoveWhenFarAway(false);
                  a.setCanPickupItems(false);
                  a.setCustomName(
                      color(
                          w.getConfig()
                              .getString("COMBAT_LOGGER.NAME_FORMAT")
                              .replace("<player>", p.getName())));
                  a.setCustomNameVisible(true);
                  a.setHealth(Math.min(20, p.getHealth()));
                  a.setPersistent(false);
                });
    z.getEquipment().clear();
    z.getEquipment().setArmorContents(p.getInventory().getArmorContents());
    loggers.put(id(p), z);
    Bukkit.getScheduler()
        .runTaskLater(
            w,
            () -> {
              if (loggers.remove(id(p), z)) {
                z.remove();
                d.set(u + "combat", null);
                d.set(u + "logout", null);
              }
            },
            20L * cfg("COMBAT_LOGGER.TIME"));
  }

  @EventHandler
  void logger(EntityDeathEvent e) {
    for (var row : new ArrayList<>(loggers.entrySet()))
      if (row.getValue().equals(e.getEntity())) {
        String id = row.getKey(), u = "players." + id + ".";
        loggers.remove(id);
        e.getDrops().clear();
        e.setDroppedExp(0);
        for (String slot : keys(u + "logout")) {
          ItemStack i = d.getItemStack(u + "logout." + slot);
          if (i != null) e.getDrops().add(i);
        }
        d.set(u + "logout", null);
        d.set(u + "loggerDeath", true);
        loss(
            u,
            e.getEntity().getLocation(),
            e.getEntity().getKiller(),
            cfg("DEATHBAN.DEFAULT_BAN_TIME"));
        w.save();
        break;
      }
  }

  void close() {
    loggers.values().forEach(Entity::remove);
    for (String i : loggers.keySet()) d.set("players." + i + ".logout", null);
    loggers.clear();
  }

  @EventHandler(priority = EventPriority.MONITOR)
  void snapshot(PlayerQuitEvent e) {
    Player p = e.getPlayer();
    if (loggers.containsKey(id(p)))
      w.items.store(user(p) + "logout", p.getInventory().getContents());
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  void move(PlayerMoveEvent e) {
    Player p = e.getPlayer();
    Location l = e.getTo();
    if (l == null || same(e.getFrom(), l)) return;
    String u = user(p);
    String t = w.teams.at(l);
    if (d.getBoolean(u + "frozen")
        || w.teams.border(l) && (l.getWorld() == w.realm.main || !p.hasPermission("warden.bypass"))
        || tagged(p) && safe(l) && !safe(e.getFrom())
        || protectedPvp(p)
            && !t.isEmpty()
            && !w.teams.system(t)
            && !t.equals(party(p))
            && !p.hasPermission("warden.bypass")) {
      e.setCancelled(true);
      return;
    }
    cancel(p);
    String dest = w.teams.territory(l);
    if (!dest.equals(w.teams.territory(e.getFrom())))
      direct(
          p,
          lang("LAND")
              .replace("<from>", w.teams.land(p, e.getFrom()))
              .replace("<to>", w.teams.land(p, l)));
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  void teleport(PlayerTeleportEvent e) {
    if (e.getTo() == null) return;
    Player p = e.getPlayer();
    Location l = e.getTo();
    if (e.getCause() == PlayerTeleportEvent.TeleportCause.ENDER_PEARL && !w.fighting.landing(e))
      return;
    if (!w.duels.arena(l)
        && dim(l.getWorld()).equals("END")
        && (tagged(p) && on("COMBAT_TAG.DISABLE_END_ENTRY")
            || protectedPvp(p) && on("PVP_PROTECTION.DISABLE_END_ENTRY"))) {
      e.setCancelled(true);
      return;
    }
    move(e);
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  void damage(EntityDamageEvent e) {
    if (!(e.getEntity() instanceof Player p)) return;
    if (w.duels.playing(p)) {
      w.duels.damage(e, p);
      return;
    }
    if (p.isInvulnerable()
        || d.getBoolean(user(p) + "frozen")
        || w.social.modding(p)
        || safe(p.getLocation())
        || left("sotw") > 0 && protectedPvp(p)) {
      if (e.getCause() == EntityDamageEvent.DamageCause.VOID) p.teleport(spawn());
      e.setCancelled(true);
      return;
    }
    if (e instanceof EntityDamageByEntityEvent hit) {
      Entity source = hit.getDamager();
      Player attacker =
          source instanceof Player a
              ? a
              : source instanceof Projectile proj && proj.getShooter() instanceof Player owner
                  ? owner
                  : source instanceof TNTPrimed t && t.getSource() instanceof Player a ? a : null;
      if (attacker != null && attacker != p) {
        if (w.duels.playing(attacker)
            || safe(attacker.getLocation())
            || team(p, attacker)
            || !on("FACTION_PLAYER.ALLY_FRIENDLY_FIRE") && w.teams.allied(party(p), party(attacker))
            || protectedPvp(p)
            || protectedPvp(attacker)
            || d.getBoolean(user(attacker) + "frozen")
            || w.social.modding(attacker)
            || d.getBoolean(user(attacker) + "vanish")) {
          if (team(p, attacker) || w.teams.allied(party(p), party(attacker)))
            direct(attacker, lang("FRIENDLY").replace("<player>", p.getName()));
          e.setCancelled(true);
          return;
        }
        for (Player a : List.of(p, attacker)) {
          timer(user(a) + "combat", cfg("COMBAT_TAG.DURATION"));
          cancel(a);
        }
        w.items.hit(p, attacker, hit);
        w.fighting.armor(p, hit);
      }
    }
    cancel(p);
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  void pearl(ProjectileLaunchEvent e) {
    if (e.getEntity() instanceof EnderPearl pearl && pearl.getShooter() instanceof Player p) {
      String k = user(p) + "pearl";
      if (w.social.locked(p)
          || on("ENDER_PEARL.BLOCK_PEARLS_IN_SPAWN") && safe(p.getLocation())
          || on("ENDER_PEARL.COOLDOWN_ENABLED") && left(k) > 0) {
        e.setCancelled(true);
        say(
            p,
            "Pearl",
            left(k) > 0 ? "Pearl cooldown " + fmt(left(k)) : "Pearls are disabled here.");
        return;
      }
      pearl.setVelocity(
          pearl.getVelocity().multiply(Math.clamp(val("ENDER_PEARL.VELOCITY"), 0.5, 2)));
    }
  }

  @EventHandler(ignoreCancelled = true)
  void eat(PlayerItemConsumeEvent e) {
    var m = e.getItem().getType();
    if (m != Material.GOLDEN_APPLE && m != Material.ENCHANTED_GOLDEN_APPLE) return;
    boolean normal = m == Material.GOLDEN_APPLE;
    String k = user(e.getPlayer()) + (normal ? appleTimer() : "gapple");
    if (left(k) > 0) {
      say(e.getPlayer(), "Combat", "Wait " + fmt(left(k)));
      e.setCancelled(true);
    } else
      timer(
          k,
          normal && w.uhcf()
              ? cfg("UHCF.GOLDEN_APPLE_COOLDOWN")
              : cfg("GOLDEN_APPLE." + (normal ? "NORMAL" : "ENCHANTED") + ".COOLDOWN"));
  }

  String appleTimer() {
    return w.uhcf() ? "uhcfApple" : "apple";
  }

  void loss(String u, Location l, Player killer, int minutes) {
    String t = d.getString(u + "team", ""), zone = w.teams.at(l);
    add(u + "deaths", 1);
    d.set(u + "streak", 0);
    d.set(u + "combat", null);
    List<String> deaths = d.getStringList(u + "deathsLog");
    deaths.addFirst(
        Instant.now()
            + " • "
            + xyz(l)
            + " • "
            + (killer == null ? "Environment" : killer.getName()));
    d.set(u + "deathsLog", deaths.subList(0, Math.min(10, deaths.size())));
    boolean lethal = zone.isEmpty() || d.getBoolean(f(zone) + "deathban", true);
    if (!t.isEmpty() && lethal && !on("KITMAP_MODE.ENABLED")) {
      String k = f(t);
      d.set(
          k + "dtr",
          Math.max(
              val("FACTION_DTR.MIN_DTR"),
              Math.round(
                      (d.getDouble(k + "dtr")
                              - val("FACTION_DTR.DTR_DEATH_LOSS." + dim(l.getWorld())))
                          * 1000)
                  / 1000d));
      timer(k + "freeze", cfg("FACTION_DTR.FREEZE_DURATION") * 60L);
      add(k + "points", cfg("FACTION_TOP.DEATH"));
      w.events.penalty(t);
      for (Player q : Bukkit.getOnlinePlayers())
        if (party(q).equals(t))
          direct(
              q,
              "&cMember death: &f&n"
                  + d.getString(u + "name")
                  + "&r &cnew DTR &7("
                  + String.format(
                      Locale.ROOT, "&e%+.2f&7/&a%.2f", d.getDouble(k + "dtr"), w.teams.max(t))
                  + "&7)");
    }
    if (killer != null && !user(killer).equals(u)) {
      String q = user(killer);
      add(q + "kills", 1);
      add(q + "streak", 1);
      if (!party(killer).isEmpty()) add(f(party(killer)) + "points", cfg("FACTION_TOP.KILL"));
      if (on("KITMAP_MODE.ENABLED")) {
        if (on("KITMAP_KILL_REWARD.ENABLED"))
          run(w.getConfig().getStringList("KITMAP_KILL_REWARD.COMMANDS"), killer);
        if (on("KITMAP_KILLSTREAK.ENABLED"))
          run(
              w.getConfig().getStringList("KITMAP_KILLSTREAK.KILLS." + d.getInt(q + "streak")),
              killer);
      }
    }
    if (d.getBoolean("endgame")) {
      d.set(u + "endBanned", true);
      timer(u + "ban", 315360000L);
    } else if (lethal
        && on("DEATHBAN.ENABLED")
        && !(on("KITMAP_MODE.ENABLED") && on("KITMAP_MODE.DISABLE_DEATHBAN")))
      timer(u + "ban", minutes * 60L);
  }

  String weapon(ItemStack item) {
    if (item == null || item.getType().isAir()) return "";
    if (item.hasItemMeta() && item.getItemMeta().hasDisplayName())
      return item.getItemMeta().getDisplayName();
    return Panel.pretty(item.getType().name());
  }

  @EventHandler(ignoreCancelled = true)
  void shot(org.bukkit.event.entity.EntityShootBowEvent event) {
    if (event.getEntity() instanceof Player)
      event
          .getProjectile()
          .getPersistentDataContainer()
          .set(
              new org.bukkit.NamespacedKey(w, "weapon"),
              org.bukkit.persistence.PersistentDataType.STRING,
              weapon(event.getBow()));
  }

  String fighter(Player viewer, Player who) {
    boolean friend = team(viewer, who);
    return (friend ? "&a&n" : "&c")
        + who.getName()
        + "&r&7[&f"
        + d.getInt(user(who) + "kills")
        + "&7]";
  }

  void announce(Player victim, Player killer) {
    String tool = "";
    if (victim.getLastDamageCause() instanceof EntityDamageByEntityEvent e) {
      if (e.getDamager() == killer) tool = weapon(killer.getInventory().getItemInMainHand());
      else if (e.getDamager() instanceof Projectile shot)
        tool =
            shot.getPersistentDataContainer()
                .getOrDefault(
                    new org.bukkit.NamespacedKey(w, "weapon"),
                    org.bukkit.persistence.PersistentDataType.STRING,
                    Panel.pretty(shot.getType().name()));
    }
    String hp = String.format(Locale.ROOT, "%.1f", killer.getHealth());
    direct(
        victim,
        "&6&lDeath &8» &eYour opponent &c" + killer.getName() + " &ehad &c" + hp + " ❤ &eleft!");
    for (Player q : Bukkit.getOnlinePlayers())
      if (!d.getBoolean(user(q) + "off.deathmessages"))
        direct(
            q,
            fighter(q, killer)
                + " &7has rekt "
                + fighter(q, victim)
                + (tool.isEmpty() ? "" : " &7with &b" + tool)
                + " &8• &c"
                + hp
                + " ❤");
  }

  @EventHandler
  void death(PlayerDeathEvent e) {
    Player p = e.getEntity(), killer = p.getKiller();
    String u = user(p);
    if (w.duels.death(e)) return;
    int minutes = cfg("DEATHBAN.DEFAULT_BAN_TIME");
    for (String k : keys(w.getConfig(), "DEATHBAN.BAN_TIMES"))
      if (p.hasPermission(w.getConfig().getString("DEATHBAN.BAN_TIMES." + k)))
        minutes = Math.min(minutes, Integer.parseInt(k));
    if (on("DEATHBAN.INVENTORY_RESTORE") && !e.getKeepInventory()) {
      w.items.store(u + "rollback", p.getInventory().getContents());
      timer(u + "restoreUntil", cfg("DEATHBAN.INVENTORY_RESTORE_FILE_CACHE") * 3600L);
    }
    loss(u, p.getLocation(), killer, minutes);
    w.events.kingDeath(p, killer);
    waiting.remove(id(p));
    if (killer != null && killer != p) {
      announce(p, killer);
      e.setDeathMessage(null);
    } else if (e.getDeathMessage() != null) {
      for (Player q : Bukkit.getOnlinePlayers())
        if (!d.getBoolean(user(q) + "off.deathmessages")) q.sendMessage(e.getDeathMessage());
      e.setDeathMessage(null);
    }
    if (on("HEAD_DROP.ENABLED")) {
      var head =
          named(
              Material.PLAYER_HEAD,
              w.getConfig()
                  .getString("HEAD_DROP.SKULL_NAME_FORMAT")
                  .replace("<player>", p.getName()));
      var meta = (SkullMeta) head.getItemMeta();
      meta.setOwningPlayer(p);
      head.setItemMeta(meta);
      if (e.getKeepInventory()) p.getWorld().dropItemNaturally(p.getLocation(), head);
      else e.getDrops().add(head);
    }
    if (on("BOTTLE.DROP_ON_DEATH") && p.getLevel() > 0 && !e.getKeepLevel()) {
      e.getDrops().add(w.items.bottle(p.getLevel()));
      e.setDroppedExp(0);
    }
    if (killer != null) w.items.trophy(p, killer, e.getDrops());
    w.fighting.kill(p, killer);
    if (left(u + "ban") > 0 && !p.hasPermission("warden.deathban.bypass"))
      Bukkit.getScheduler()
          .runTask(
              w,
              () -> {
                if (p.isOnline() && left(u + "ban") > 0)
                  p.kickPlayer(color(lang("DEATHBAN").replace("<time>", fmt(left(u + "ban")))));
              });
  }

  @EventHandler
  void respawn(PlayerRespawnEvent e) {
    e.setRespawnLocation(spawn());
    if (d.getBoolean(user(e.getPlayer()) + "inArena")) {
      d.set(user(e.getPlayer()) + "inArena", null);
      return;
    }
    if (!on("KITMAP_MODE.ENABLED") && !d.getBoolean("endgame"))
      timer(user(e.getPlayer()) + "pvp", cfg("PVP_PROTECTION.DURATION"));
  }

  @Override
  void tick() {
    for (Player p : Bukkit.getOnlinePlayers()) {
      String u = user(p);
      add(u + "playtime", 1);
      if (d.contains(u + "rollback") && left(u + "restoreUntil") == 0) {
        d.set(u + "rollback", null);
        d.set(u + "restoreUntil", null);
      }
      Pending t = waiting.get(id(p));
      if (t == null || t.until > System.currentTimeMillis()) continue;
      waiting.remove(id(p));
      if (tagged(p)
          || !same(t.start, p.getLocation())
          || t.end != null
              && (!w.market.available(p) || p.getLocation().distanceSquared(t.start) > .04))
        continue;
      if (t.end == null) {
        loggedOut.add(id(p));
        p.kickPlayer("Logged out safely.");
      } else if (!t.type.equals("home")
          || !party(p).isEmpty() && party(p).equals(w.teams.at(t.end))) p.teleport(t.end);
    }
  }

  @Override
  boolean command(CommandSender s, String c, String[] a) {
    String x = arg(a, 0),
        op = low(x),
        y = arg(a, 1),
        z = arg(a, 2),
        u = s instanceof Player p ? user(p) : "";
    switch (c) {
      case "spawn" -> toSpawn(player(s));
      case "logout" -> wait(player(s), null, cfg("LOGOUT_DELAY"), "logout");
      case "pvp" -> {
        player(s);
        if (op.equals("enable")) d.set(u + "pvp", null);
        say(s, "Combat", "PvP protection " + fmt(left(u + "pvp")));
      }
      case "deathban", "revive" -> {
        permit(s, "deathban");
        String q = find(c.equals("revive") ? x : y);
        if (c.equals("revive") || op.equals("revive")) revive(q);
        else if (op.equals("rollback")) {
          Player p = online(y);
          check(
              left(q + "restoreUntil") > 0 && p.getInventory().isEmpty(),
              "Need an empty inventory and unexpired snapshot.");
          p.getInventory().setContents(w.items.read(q + "rollback", 41));
          d.set(q + "restoreUntil", null);
          d.set(q + "rollback", null);
        } else check(op.equals("check"), "/deathban check|revive|rollback <player>");
        say(s, "Combat", "Deathban " + fmt(left(q + "ban")));
      }
      case "lives" -> {
        switch (op) {
          case "add", "set", "remove" -> {
            permit(s, "lives.admin");
            String q = find(y) + "lives";
            int n = num(z, 0, 1000000);
            int v = op.equals("set") ? n : d.getInt(q) + (op.equals("remove") ? -n : n);
            check(v >= 0 && v <= 1000000, "Invalid lives.");
            d.set(q, v);
          }
          case "revive" -> {
            player(s);
            check(d.getInt(u + "lives") > 0, "No lives left.");
            revive(find(y));
            add(u + "lives", -1);
          }
          case "send" -> {
            player(s);
            change(d, u + "lives", find(y) + "lives", amount(z), 1000000);
          }
          case "", "check" -> {}
          default -> throw new Denied("/lives check|send|revive <player>");
        }
        say(s, "Combat", "Lives " + d.getInt((y.isEmpty() ? user(player(s)) : find(y)) + "lives"));
      }
      case "timer" -> {
        permit(s, "timer");
        String n = low(y);
        check(
            Set.of("pvp", "combat", "apple", "gapple", "pearl", "rankrevive").contains(n),
            "Unknown timer.");
        timer(find(x) + (n.equals("apple") ? appleTimer() : n), z.equals("0") ? 0 : time(z));
        if (n.equals("pearl") && Bukkit.getPlayerExact(x) != null)
          online(x)
              .setCooldown(Material.ENDER_PEARL, (int) Math.min(72000, left(find(x) + n) * 20));
        say(s, "Combat", "Timer updated.");
      }
      case "setreclaim" -> {
        permit(s, c);
        check(Set.of("true", "false").contains(y), "Use true or false.");
        d.set(find(x) + "reclaimed", Boolean.parseBoolean(y));
        say(s, "Combat", "Updated.");
      }
      case "rankrevive", "reclaim" -> {
        Player p = player(s);
        String section = upper(c) + "_COMMAND";
        for (String key : keys(w.getConfig(), section)) {
          String k = section + "." + key + ".";
          if (!p.hasPermission(w.getConfig().getString(k + "PERMISSION"))) continue;
          if (c.equals("reclaim")) {
            check(!d.getBoolean(u + "reclaimed"), "Already reclaimed.");
            d.set(u + "reclaimed", true);
            run(w.getConfig().getStringList(k + "COMMANDS"), p);
          } else {
            ready(u + "rankrevive");
            revive(find(x));
            timer(u + "rankrevive", cfg(k + "COOLDOWN") * 60L);
          }
          say(s, "Combat", "Success.");
          return true;
        }
        throw new Denied(lang("NO_PERMISSION"));
      }
      default -> {
        return false;
      }
    }
    return true;
  }
}
