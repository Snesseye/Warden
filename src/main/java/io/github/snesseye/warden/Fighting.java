package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/** Gameplay changes are scoped to this plugin's modifier and event handlers. */
final class Fighting extends Base {
  final NamespacedKey speedKey;
  final Map<UUID, Long> heal = new HashMap<>();
  final Map<UUID, Long> refundable = new HashMap<>();

  record Impulse(int tick, Vector motion) {}

  final Map<UUID, Impulse> impulses = new HashMap<>();
  final Set<UUID> sprintUsed = new HashSet<>();
  final Map<UUID, Long> pearlWarnings = new HashMap<>();

  void warnPearl(Player p, String msg) {
    long now = System.nanoTime();
    Long last = pearlWarnings.get(p.getUniqueId());
    if (last == null || now - last >= 2_000_000_000L) {
      direct(p, msg);
      pearlWarnings.put(p.getUniqueId(), now);
    }
  }

  final Map<UUID, Integer> guardUntil = new HashMap<>();
  final Set<UUID> announced = new HashSet<>();

  Fighting(Warden w) {
    super(w);
    speedKey = new NamespacedKey(w, "rapid_attacks");
  }

  static Attribute attribute(String key) {
    Attribute a = Registry.ATTRIBUTE.get(NamespacedKey.minecraft(key));
    return a != null ? a : Registry.ATTRIBUTE.get(NamespacedKey.minecraft("generic." + key));
  }

  void apply(Player p, boolean legacy) {
    AttributeInstance speed = p.getAttribute(attribute("attack_speed"));
    if (speed == null) return;
    for (AttributeModifier m : speed.getModifiers())
      if (speedKey.equals(m.getKey())) speed.removeModifier(m);
    if (legacy)
      speed.addModifier(
          new AttributeModifier(
              speedKey, 100, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.ANY));
    heal.remove(p.getUniqueId());
    impulses.remove(p.getUniqueId());
    sprintUsed.remove(p.getUniqueId());
    guardUntil.remove(p.getUniqueId());
  }

  void sync() {
    for (Player p : Bukkit.getOnlinePlayers()) apply(p, w.legacy());
  }

  @EventHandler
  void join(PlayerJoinEvent e) {
    apply(e.getPlayer(), w.legacy());
  }

  @EventHandler
  void respawn(PlayerRespawnEvent e) {
    Player p = e.getPlayer();
    Bukkit.getScheduler()
        .runTask(
            w,
            () -> {
              if (p.isOnline()) apply(p, w.legacy());
            });
  }

  @EventHandler
  void leave(PlayerQuitEvent e) {
    Player p = e.getPlayer();
    apply(p, false);
    announced.remove(p.getUniqueId());
    refundable.remove(p.getUniqueId());
    pearlWarnings.remove(p.getUniqueId());
  }

  @EventHandler(priority = EventPriority.HIGH)
  void shield(PlayerInteractEvent e) {
    if (w.legacy()
        && on("LEGACY.DISABLE_SHIELDS")
        && e.getMaterial() == Material.SHIELD
        && e.getAction().name().startsWith("RIGHT")) e.setUseItemInHand(Event.Result.DENY);
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  void food(EntityRegainHealthEvent e) {
    if (!w.legacy()
        || !on("LEGACY.CLASSIC_FOOD_HEALING")
        || !(e.getEntity() instanceof Player p)
        || e.getRegainReason() != EntityRegainHealthEvent.RegainReason.SATIATED) return;
    long tick = p.getTicksLived();
    if (tick < heal.computeIfAbsent(p.getUniqueId(), k -> tick + 70)) {
      e.setCancelled(true);
      return;
    }
    e.setAmount(1);
    heal.put(p.getUniqueId(), tick + 80);
  }

  @EventHandler(priority = EventPriority.HIGH)
  void guard(PlayerInteractEvent e) {
    if (!w.legacy()
        || !on("LEGACY.SWORD_GUARD")
        || e.getHand() != EquipmentSlot.HAND
        || !e.getAction().name().startsWith("RIGHT")
        || !e.getMaterial().name().endsWith("_SWORD")) return;
    if (e.getClickedBlock() != null && e.getClickedBlock().getType().isInteractable()) return;
    Player p = e.getPlayer();
    guardUntil.put(p.getUniqueId(), p.getTicksLived() + 6);
  }

  // Only a fresh sprint (W-tap, S-tap or a new sprint) earns another sprint bonus.
  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  void sprint(org.bukkit.event.player.PlayerToggleSprintEvent e) {
    sprintUsed.remove(e.getPlayer().getUniqueId());
  }

  record Combo(
      double horizontal,
      double vertical,
      double sprintHorizontal,
      double sprintVertical,
      double enchantHorizontal,
      double limit,
      double airLimit,
      double momentum) {
    double horizontalPush(boolean sprint, int level) {
      return (sprint ? sprintHorizontal : 0) + Math.clamp(level, 0, 3) * enchantHorizontal;
    }

    Vector motion(
        Vector current,
        Vector separation,
        double yaw,
        boolean sprint,
        int level,
        boolean grounded,
        double height) {
      double angle = Math.toRadians(yaw);
      Vector forward = new Vector(-Math.sin(angle), 0, Math.cos(angle));
      Vector dir = separation.clone().setY(0);
      if (dir.lengthSquared() < 1e-6) dir = forward.clone();
      else dir.normalize();
      Vector v =
          current
              .clone()
              .multiply(momentum)
              .setY(0)
              .add(dir.multiply(horizontal))
              .add(forward.multiply(horizontalPush(sprint, level)));
      // Do not preserve an unrelated high-speed horizontal launch.
      double max = horizontal + horizontalPush(sprint, level) + .15;
      if (v.lengthSquared() > max * max) v.normalize().multiply(max);
      double lift = vertical + (sprint ? sprintVertical : 0);
      if (!grounded) {
        // Lower the second lift near the apex, while still catching a falling opponent.
        lift += Math.clamp(current.getY(), -.35, .4) * momentum;
        lift = Math.min(airLimit, lift);
        if (height > 1.5) lift = Math.min(lift, .12);
      }
      return v.setY(Math.clamp(lift, 0, limit));
    }
  }

  boolean arenaProfile() {
    return on("PVP_KNOCKBACK." + (w.legacy() ? "LEGACY" : "MODERN"));
  }

  private double tune(String key) {
    return Math.clamp(val((arenaProfile() ? "PVP_KNOCKBACK." : "LEGACY.COMBO.") + key), 0, 1);
  }

  Combo combo() {
    return new Combo(
        tune("HORIZONTAL"),
        tune("VERTICAL"),
        tune("SPRINT_HORIZONTAL"),
        tune("SPRINT_VERTICAL"),
        tune("ENCHANT_HORIZONTAL"),
        tune("VERTICAL_LIMIT"),
        tune("AIR_LIMIT"),
        tune("MOMENTUM"));
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  void impulse(EntityDamageByEntityEvent e) {
    if (e.getEntity() instanceof Player target
        && e.getDamager() instanceof Player caster
        && caster.equals(rodCasters.get(target.getUniqueId()))
        && e.getFinalDamage() > 0) {
      Vector away =
          target.getLocation().toVector().subtract(caster.getLocation().toVector()).setY(0);
      if (away.lengthSquared() > .0001)
        queueImpact(target, away.normalize().multiply(.38).setY(.29), true);
      return;
    }
    if (!arenaProfile() && (!w.legacy() || !on("LEGACY.CLASSIC_KNOCKBACK"))
        || !(e.getEntity() instanceof Player p)
        || !(e.getDamager() instanceof Player attacker)
        || e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK
        || e.getFinalDamage() <= 0) return;
    Vector diff = p.getLocation().toVector().subtract(attacker.getLocation().toVector()).setY(0);
    if (arenaProfile()
        || "COMBO".equalsIgnoreCase(w.getConfig().getString("LEGACY.KNOCKBACK_PROFILE", "COMBO"))) {
      boolean sprint =
          attacker.isSprinting()
              && (!on(arenaProfile() ? "PVP_KNOCKBACK.RESET_SPRINT" : "LEGACY.COMBO.RESET_SPRINT")
                  || sprintUsed.add(attacker.getUniqueId()));
      int level =
          attacker.getInventory().getItemInMainHand().getEnchantmentLevel(Items.ench("knockback"));
      Vector motion =
          combo()
              .motion(
                  p.getVelocity(),
                  diff,
                  attacker.getLocation().getYaw(),
                  sprint,
                  level,
                  p.isOnGround(),
                  p.getLocation().getY() - attacker.getLocation().getY());
      if (arenaProfile()) {
        // Preserve strafing, but do not let an incoming sprint cancel the hit.
        Vector out = diff.lengthSquared() > 1e-6 ? diff.normalize() : new Vector(0, 0, 0);
        double floor = tune("HORIZONTAL") * .96 + (sprint ? tune("SPRINT_HORIZONTAL") * .75 : 0);
        double push = motion.dot(out);
        if (push < floor) motion.add(out.multiply(floor - push));
      }
      queueImpact(p, motion, arenaProfile());
      return;
    }
    if (diff.lengthSquared() < 1e-6) return;
    int boost =
        attacker.getInventory().getItemInMainHand().getEnchantmentLevel(Items.ench("knockback"))
            + (attacker.isSprinting() ? 1 : 0);
    Vector v =
        p.getVelocity()
            .clone()
            .multiply(.5)
            .add(diff.normalize().multiply(Math.clamp(val("LEGACY.HORIZONTAL"), 0, 1.5)));
    v.setY(Math.min(.4, v.getY() + Math.clamp(val("LEGACY.VERTICAL"), 0, 1)));
    if (boost > 0) {
      double yaw = Math.toRadians(attacker.getLocation().getYaw());
      v.add(new Vector(-Math.sin(yaw) * .5 * boost, .1, Math.cos(yaw) * .5 * boost));
    }
    impulses.put(p.getUniqueId(), new Impulse(p.getTicksLived(), v));
  }

  private void queueImpact(Player p, Vector motion, boolean fallback) {
    var impact = new Impulse(p.getTicksLived(), motion);
    impulses.put(p.getUniqueId(), impact);
    if (fallback) {
      var world = p.getWorld();
      Bukkit.getScheduler()
          .runTask(
              w,
              () -> {
                if (impulses.remove(p.getUniqueId(), impact)
                    && p.isOnline()
                    && !p.isDead()
                    && p.getWorld() == world
                    && !safe(p.getLocation())) p.setVelocity(motion);
              });
    }
  }

  private final Map<UUID, Player> rodCasters = new HashMap<>();

  @EventHandler(priority = EventPriority.HIGHEST)
  void velocity(PlayerVelocityEvent e) {
    Player p = e.getPlayer();
    Impulse hit = impulses.remove(p.getUniqueId());
    if (hit != null
        && !e.isCancelled()
        && (arenaProfile() || w.legacy())
        && p.getTicksLived() == hit.tick) e.setVelocity(hit.motion);
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  void rod(org.bukkit.event.entity.ProjectileHitEvent e) {
    if (!w.legacy()
        || !(e.getEntity() instanceof org.bukkit.entity.FishHook hook)
        || !(hook.getShooter() instanceof Player shooter)
        || !(e.getHitEntity() instanceof Player target)
        || target == shooter) return;
    e.setCancelled(true);
    try {
      // Route the hit through the regular player damage pipeline, including faction and PvP checks.
      rodCasters.put(target.getUniqueId(), shooter);
      target.damage(Math.clamp(val("LEGACY.ROD_DAMAGE"), 0, 10), shooter);
    } finally {
      rodCasters.remove(target.getUniqueId());
      hook.remove();
    }
  }

  static double weapon(String material) {
    String[] s = material.split("_");
    if (s.length != 2) return 1;
    int tier =
        switch (s[0]) {
          case "WOODEN", "GOLDEN" -> 0;
          case "STONE" -> 1;
          case "IRON", "COPPER" -> 2;
          case "DIAMOND" -> 3;
          case "NETHERITE" -> 4;
          default -> -1;
        };
    if (tier < 0) return 1;
    return switch (s[1]) {
      case "SWORD" -> 5 + tier;
      case "AXE" -> 4 + tier;
      case "PICKAXE" -> 3 + tier;
      case "SHOVEL" -> 2 + tier;
      default -> 1;
    };
  }

  @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
  void classic(EntityDamageByEntityEvent e) {
    if (!w.legacy() || !(e.getDamager() instanceof Player p)) return;
    if (e.getCause() == EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK) {
      e.setCancelled(true);
      return;
    }
    if (!(e.getEntity() instanceof Player)
        || e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK
        || !on("LEGACY.CLASSIC_WEAPONS")) return;
    if (p.equals(rodCasters.get(e.getEntity().getUniqueId()))) return;
    guardUntil.remove(p.getUniqueId());
    var item = p.getInventory().getItemInMainHand();
    double base = weapon(item.getType().name());
    PotionEffect strength = p.getPotionEffect(Items.effect("INCREASE_DAMAGE"));
    if (strength != null) {
      int level = strength.getAmplifier() + 1;
      double bonus = on("LEGACY.CLASSIC_STRENGTH") ? base * 1.3 : 3;
      if (on("STRENGTH_NERF.ENABLED"))
        bonus *=
            1
                - Math.clamp(
                    val("STRENGTH_NERF.STRENGTH_" + Math.min(2, level) + "_NERF_PERCENTAGE") / 100,
                    0,
                    1);
      base += bonus * level;
    }
    PotionEffect weak = p.getPotionEffect(Items.effect("WEAKNESS"));
    if (weak != null) base -= .5 * (weak.getAmplifier() + 1);
    boolean crit =
        p.getFallDistance() > 0
            && !p.isOnGround()
            && !p.isInWater()
            && !p.isInsideVehicle()
            && !p.isClimbing()
            && !p.isGliding()
            && !p.isFlying()
            && !p.hasPotionEffect(Items.effect("BLINDNESS"));
    e.setDamage(
        Math.max(0, base) * (crit ? 1.5 : 1)
            + 1.25 * item.getEnchantmentLevel(Items.ench("sharpness")));
  }

  void armor(Player p, EntityDamageByEntityEvent hit) {
    if (!w.legacy()
        || hit.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK
            && !(hit.getDamager() instanceof AbstractArrow)) return;
    if (guardUntil.getOrDefault(p.getUniqueId(), -1) >= p.getTicksLived()
        && p.getInventory().getItemInMainHand().getType().name().endsWith("_SWORD"))
      hit.setDamage((hit.getDamage() + 1) * .5);
    if (!on("LEGACY.FLAT_ARMOR")) return;
    var armor = p.getAttribute(attribute("armor"));
    var mod = EntityDamageEvent.DamageModifier.ARMOR;
    if (armor != null && hit.isApplicable(mod))
      hit.setDamage(mod, -hit.getDamage() * Math.clamp(armor.getValue(), 0, 20) * .04);
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  void arrow(EntityDamageByEntityEvent e) {
    if (!on("KILL_EFFECTS.ARROW_HP")
        || !(e.getEntity() instanceof Player target)
        || !(e.getDamager() instanceof AbstractArrow projectile)
        || !(projectile.getShooter() instanceof Player a)
        || a == target) return;
    boolean hidden = target.hasPotionEffect(Items.effect("INVISIBILITY")) || target.isInvisible();
    String label = hidden ? "&kUnknown&r" : target.getName();
    double hp = Math.max(0, target.getHealth() - e.getFinalDamage());
    direct(
        a,
        lang("ARROW")
            .replace("<target>", label)
            .replace("<hp>", String.format(Locale.ROOT, "%.1f", hp)));
  }

  void kill(Player victim, Player killer) {
    if (killer == null
        || killer == victim
        || !on("KILL_EFFECTS.ENABLED")
        || !w.store.entitled(killer)
            && !d.contains(user(killer) + "effect")
            && !killer.hasPermission(w.getConfig().getString("KILL_EFFECTS.PERMISSION"))
        || d.getBoolean(user(killer) + "off.lightning")) return;
    Location l = victim.getLocation();
    switch (upper(w.store.effect(killer))) {
      case "LIGHTNING" -> {
        if (on("LIGHTNING_EFFECT_ON_DEATH")) l.getWorld().strikeLightningEffect(l);
      }
      case "FROST", "PHOENIX", "VOID", "BLOSSOM" -> {
        Particle kind =
            switch (upper(w.store.effect(killer))) {
              case "FROST" -> Particle.SNOWFLAKE;
              case "PHOENIX" -> Particle.FLAME;
              case "BLOSSOM" -> Particle.CHERRY_LEAVES;
              default -> Particle.REVERSE_PORTAL;
            };
        for (int frame = 0; frame < 10; frame++) {
          int step = frame;
          Bukkit.getScheduler()
              .runTaskLater(
                  w,
                  () -> {
                    if (!l.getWorld().isChunkLoaded(l.getBlockX() >> 4, l.getBlockZ() >> 4)) return;
                    for (int i = 0; i < 12; i++) {
                      double a = Math.PI * i / 6 + step * .37, r = .3 + Math.sin(step * .31) * .72;
                      l.getWorld()
                          .spawnParticle(
                              kind,
                              l.clone().add(r * Math.cos(a), .2 + step * .22, r * Math.sin(a)),
                              1,
                              .03,
                              .04,
                              .03,
                              .01);
                    }
                  },
                  step * 2L);
        }
      }
      case "HEARTS" ->
          l.getWorld().spawnParticle(Particle.HEART, l.clone().add(0, 1, 0), 18, .55, .75, .55, 0);
      case "SOUL" ->
          l.getWorld().spawnParticle(Particle.SOUL, l.clone().add(0, 1, 0), 35, .5, .75, .5, .04);
    }
  }

  boolean clear(Location at) {
    World world = at.getWorld();
    if (at.getY() < world.getMinHeight()
        || at.getY() + 1.8 >= world.getMaxHeight()
        || !world.getWorldBorder().isInside(at)
        || w.teams.border(at)) return false;
    BoundingBox shape =
        new BoundingBox(
            at.getX() - .299,
            at.getY() + .001,
            at.getZ() - .299,
            at.getX() + .299,
            at.getY() + 1.799,
            at.getZ() + .299);
    for (int x = shape.getMin().getBlockX(); x <= shape.getMax().getBlockX(); x++)
      for (int z = shape.getMin().getBlockZ(); z <= shape.getMax().getBlockZ(); z++) {
        if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
        for (int y = shape.getMin().getBlockY() - 1; y <= shape.getMax().getBlockY(); y++) {
          Block b = world.getBlockAt(x, y, z);
          if (y >= at.getBlockY()
              && (b.getType() == Material.LAVA
                  || b.getType() == Material.FIRE
                  || b.getType() == Material.POWDER_SNOW)) return false;
          for (BoundingBox part : b.getCollisionShape().getBoundingBoxes())
            if (part.clone().shift(x, y, z).overlaps(shape)) return false;
        }
      }
    return true;
  }

  boolean landing(PlayerTeleportEvent e) {
    Player p = e.getPlayer();
    Location to = e.getTo();
    if (!on("ENDERPEARL_GLITCH_FIX_ENABLED") || clear(to)) return true;
    if (on("ENDER_PEARL.ADJUST_LANDING") && to.getWorld() == p.getWorld()) {
      Vector away = p.getLocation().toVector().subtract(to.toVector()).setY(0);
      if (away.lengthSquared() > .01) {
        away.normalize();
        for (double step : new double[] {.1, .2, .31, .4}) {
          Location near = to.clone().add(away.clone().multiply(step));
          if (w.teams.at(to).equals(w.teams.at(near)) && clear(near)) {
            e.setTo(near);
            return true;
          }
        }
      }
    }
    e.setCancelled(true);
    warnPearl(p, lang("PEARL_FAIL"));
    Long until = refundable.remove(p.getUniqueId());
    if (on("ENDER_PEARL.RETURN_BLOCKED")
        && until != null
        && until >= now()
        && p.getGameMode() == GameMode.SURVIVAL) {
      give(p, new ItemStack(Material.ENDER_PEARL));
      timer(user(p) + "pearl", 0);
      p.setCooldown(Material.ENDER_PEARL, 0);
    }
    return false;
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  void launched(ProjectileLaunchEvent e) {
    if (e.getEntity() instanceof EnderPearl pearl && pearl.getShooter() instanceof Player p) {
      if (p.getGameMode() == GameMode.SURVIVAL) refundable.put(p.getUniqueId(), now() + 30);
      if (on("ENDER_PEARL.COOLDOWN_ENABLED")) {
        int seconds = Math.clamp(cfg("ENDER_PEARL.COOLDOWN_TIME"), 0, 3600);
        timer(user(p) + "pearl", seconds);
        p.setCooldown(Material.ENDER_PEARL, seconds * 20);
      }
    }
  }

  @Override
  void tick() {
    for (Player p : Bukkit.getOnlinePlayers()) {
      if (tagged(p)) {
        if (announced.add(p.getUniqueId())) direct(p, lang("COMBAT_START"));
      } else if (announced.remove(p.getUniqueId())) direct(p, lang("COMBAT_END"));
    }
  }

  @Override
  boolean command(CommandSender s, String c, String[] a) {
    if (!c.equals("combatstyle") && !c.equals("servermode")) return false;
    String key = c.equals("combatstyle") ? "COMBAT_STYLE" : "SERVER_MODE";
    if (a.length == 0) {
      say(s, Panel.pretty(key) + " &f" + w.getConfig().getString(key));
      return true;
    }
    permit(s, "configure");
    String v = upper(a[0]);
    if (c.equals("combatstyle"))
      v =
          switch (v) {
            case "1.7", "LEGACY" -> "LEGACY";
            case "1.9", "1.9+", "MODERN" -> "MODERN";
            default -> throw new Denied("/combatstyle legacy|modern");
          };
    else check(Set.of("HCF", "UHCF").contains(v), "/servermode hcf|uhcf");
    w.panel.write("config", key, v);
    all(key.replace('_', ' ') + " &f" + v);
    return true;
  }
}
