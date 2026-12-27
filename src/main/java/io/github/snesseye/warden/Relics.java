package io.github.snesseye.warden;

import java.util.*;
import org.bukkit.*;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scheduler.BukkitRunnable;

final class Relics extends Base {
  static final Set<String> TOKENS =
      Set.of("POISON", "TRIPLE_SHOT", "BATTY", "FIRETICKER", "SWITCHER", "GRAPPLER");
  final NamespacedKey flight;

  Relics(Warden w) {
    super(w);
    flight = new NamespacedKey(w, "flight");
  }

  @Override
  boolean command(CommandSender s, String c, String[] a) {
    return false;
  }

  ItemStack make(String token) {
    var item =
        switch (token) {
          case "POISON" ->
              named(
                  Material.ENCHANTED_BOOK,
                  "&2Poison I",
                  "&7Poisons a struck player for 4s.",
                  "&fClick a sword or axe with this book",
                  "&fin your player inventory.");
          case "TRIPLE_SHOT" ->
              named(
                  Material.ENCHANTED_BOOK,
                  "&bTriple Shot I",
                  "&7Loose three arrows in a fan.",
                  "&fClick a bow with this book",
                  "&fin your player inventory.");
          case "BATTY" ->
              named(Material.DIAMOND_AXE, "&6&lBatty", "&7Rare • From the Sunharbor forge");
          case "FIRETICKER" ->
              named(
                  Material.BLAZE_ROD,
                  "&6Fireticker",
                  "&7Ignites a player for 3s.",
                  "&7Cooldown &f5s");
          case "SWITCHER" ->
              named(Material.SNOWBALL, "&bSwitcher", "&7Hit an enemy to exchange positions.");
          case "GRAPPLER" ->
              named(Material.BOW, "&fGrappler", "&7Shoot a block to pull yourself to it.");
          default -> throw new IllegalArgumentException(token);
        };
    if (token.equals("BATTY")) {
      item.addUnsafeEnchantment(Items.ench("sharpness"), 4);
      item.addUnsafeEnchantment(Items.ench("unbreaking"), 3);
    }
    if (token.equals("FIRETICKER")) item.addUnsafeEnchantment(Items.ench("flame"), 1);
    if (token.equals("SWITCHER")) item.setAmount(4);
    return mark(item, token);
  }

  static boolean accepts(String book, Material type) {
    return switch (book) {
      case "POISON" -> type.name().endsWith("_SWORD") || type.name().endsWith("_AXE");
      case "TRIPLE_SHOT" -> type == Material.BOW;
      default -> false;
    };
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  void bind(InventoryClickEvent e) {
    if (!(e.getWhoClicked() instanceof Player p)
        || !(e.getClickedInventory() instanceof PlayerInventory)
        || e.getInventory().getType() != InventoryType.CRAFTING
        || !e.isLeftClick()
        || e.isShiftClick()) return;
    String book = tag(e.getCursor());
    var gear = e.getCurrentItem();
    if (gear == null || !accepts(book, gear.getType())) return;
    e.setCancelled(true);
    if (w.social.locked(p) || w.duels.playing(p) || !tag(gear).isEmpty()) {
      say(p, "Enchant", "Choose an ordinary weapon outside a duel.");
      return;
    }
    var result = gear.clone();
    var m = result.getItemMeta();
    var lore = m.hasLore() ? new ArrayList<>(m.getLore()) : new ArrayList<String>();
    String enchant = book.equals("POISON") ? "&2Poison I" : "&bTriple Shot I";
    lore.add(0, color(enchant));
    m.setLore(lore);
    m.setEnchantmentGlintOverride(true);
    result.setItemMeta(m);
    e.setCurrentItem(mark(result, "bound:" + book));
    p.setItemOnCursor(null);
    say(p, "Enchant", "Applied " + enchant + "&7.");
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  void strike(EntityDamageByEntityEvent e) {
    if (e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK
        || !(e.getDamager() instanceof Player a)
        || !(e.getEntity() instanceof Player victim)
        || e.getFinalDamage() <= 0) return;
    switch (tag(a.getInventory().getItemInMainHand())) {
      case "bound:POISON" ->
          victim.addPotionEffect(new PotionEffect(Items.effect("poison"), 80, 0));
      case "FIRETICKER" -> {
        String key = user(a) + "fireticker";
        if (left(key) > 0) return;
        victim.setFireTicks(Math.max(victim.getFireTicks(), 60));
        timer(key, 5);
        a.getWorld().playSound(victim.getLocation(), Sound.ITEM_FIRECHARGE_USE, 1, 1);
      }
    }
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  void shoot(EntityShootBowEvent e) {
    if (!(e.getEntity() instanceof Player p) || !(e.getProjectile() instanceof AbstractArrow arrow))
      return;
    String t = tag(e.getBow());
    if (t.equals("GRAPPLER")) {
      arrow
          .getPersistentDataContainer()
          .set(flight, PersistentDataType.LONG, System.currentTimeMillis());
      arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
    } else if (t.equals("bound:TRIPLE_SHOT")) {
      for (double offset : new double[] {-.16, .16}) {
        var extra =
            p.launchProjectile(Arrow.class, arrow.getVelocity().clone().rotateAroundY(offset));
        extra.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        extra.setDamage(arrow.getDamage());
        extra.setCritical(arrow.isCritical());
        extra.setFireTicks(arrow.getFireTicks());
        extra
            .getPersistentDataContainer()
            .set(new NamespacedKey(w, "weapon"), PersistentDataType.STRING, "Triple Shot I");
      }
    }
  }

  boolean eligible(Player p) {
    return p.isOnline()
        && !p.isDead()
        && !p.isInsideVehicle()
        && !p.isInvulnerable()
        && p.getGameMode() == GameMode.SURVIVAL
        && !w.social.locked(p)
        && !w.duels.playing(p)
        && !d.getBoolean(user(p) + "vanish");
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  void impact(ProjectileHitEvent e) {
    var projectile = e.getEntity();
    if (!(projectile.getShooter() instanceof Player p)) return;
    if (projectile instanceof Snowball snow
        && tag(snow.getItem()).equals("SWITCHER")
        && e.getHitEntity() instanceof Player q) {
      if (p == q
          || !eligible(p)
          || !eligible(q)
          || q.getWorld() != p.getWorld()
          || team(p, q)
          || protectedPvp(p)
          || protectedPvp(q)
          || safe(p.getLocation())
          || safe(q.getLocation())
          || w.teams.border(q.getLocation())
          || w.teams.border(p.getLocation())
          || !on("FACTION_PLAYER.ALLY_FRIENDLY_FIRE") && w.teams.allied(party(p), party(q))) return;
      var a = p.getLocation();
      var b = q.getLocation();
      if (!clear(a) || !clear(b)) return;
      if (!p.teleport(b.clone().setDirection(a.getDirection()))) return;
      if (!q.teleport(a.clone().setDirection(b.getDirection()))) {
        p.teleport(a);
        return;
      }
      for (var u : List.of(p, q)) {
        timer(user(u) + "combat", cfg("COMBAT_TAG.DURATION"));
        w.combat.cancel(u);
        u.getWorld().playSound(u.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1, 1.3f);
      }
    }
    if (!(projectile instanceof AbstractArrow)) return;
    var stamp = projectile.getPersistentDataContainer().get(flight, PersistentDataType.LONG);
    if (stamp == null) return;
    var anchor = projectile.getLocation();
    projectile.remove();
    if (e.getHitBlock() == null
        || !eligible(p)
        || anchor.getWorld() != p.getWorld()
        || System.currentTimeMillis() - stamp > 10000
        || anchor.distanceSquared(p.getLocation()) > 96 * 96
        || w.teams.border(anchor)
        || safe(anchor) && tagged(p)) return;
    var v = anchor.toVector().subtract(p.getLocation().toVector());
    if (v.lengthSquared() < 1) return;
    var pull = v.multiply(Math.min(.27, 3.15 / v.length()));
    pull.setY(Math.clamp(pull.getY() + .5, -1, 2.4));
    p.setVelocity(pull);
    p.getWorld().playSound(p.getLocation(), Sound.ENTITY_FISHING_BOBBER_RETRIEVE, 1.6f, .68f);
    new BukkitRunnable() {
      int ticks;
      Location last = p.getLocation();

      public void run() {
        if (++ticks > 24
            || !eligible(p)
            || p.getWorld() != anchor.getWorld()
            || p.getLocation().distanceSquared(last) > 36
            || ticks > 4 && p.isOnGround()) {
          cancel();
          return;
        }
        var next = p.getLocation();
        var step = next.clone().subtract(last).toVector().multiply(.25);
        for (int i = 0; i < 4; i++) {
          last.add(step);
          p.getWorld()
              .spawnParticle(Particle.END_ROD, last.clone().add(0, .35, 0), 2, .05, .05, .05, .003);
        }
        last = next;
      }
    }.runTaskTimer(w, 1, 1);
  }

  static boolean clear(Location at) {
    return at.getBlock().isPassable() && at.clone().add(0, 1, 0).getBlock().isPassable();
  }
}
