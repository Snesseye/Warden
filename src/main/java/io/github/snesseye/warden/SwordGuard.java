package io.github.snesseye.warden;

import java.lang.reflect.Method;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.util.Vector;

/**
 * Use Paper's native BLOCK animation when available. Pre-component clients get a brief display
 * pose.
 */
final class SwordGuard implements Listener {
  private final Warden w;
  private final NativeUse nativeUse;
  private final Map<UUID, Pose> poses = new HashMap<>();
  private boolean warned;

  private record Pose(int until, int slot, ItemDisplay blade) {}

  private record NativeUse(
      Object key, Object value, Method read, Method set, Method reset, Method active, Method hand) {
    static NativeUse discover() throws ReflectiveOperationException {
      String pkg = "io.papermc.paper.datacomponent.";
      Class<?> types = Class.forName(pkg + "DataComponentTypes");
      Class<?> valued = Class.forName(pkg + "DataComponentType$Valued");
      Class<?> animation = Class.forName(pkg + "item.consumable.ItemUseAnimation");
      Class<?> component = Class.forName(pkg + "item.Consumable");
      Class<?> builder = Class.forName(pkg + "item.Consumable$Builder");
      Object b = component.getMethod("consumable").invoke(null);
      builder.getMethod("consumeSeconds", float.class).invoke(b, 72000f);
      builder.getMethod("animation", animation).invoke(b, animation.getField("BLOCK").get(null));
      builder.getMethod("hasConsumeParticles", boolean.class).invoke(b, false);
      Object value = Class.forName(pkg + "DataComponentBuilder").getMethod("build").invoke(b);
      return new NativeUse(
          types.getField("CONSUMABLE").get(null),
          value,
          ItemStack.class.getMethod("getData", valued),
          ItemStack.class.getMethod("setData", valued, Object.class),
          ItemStack.class.getMethod("resetData", Class.forName(pkg + "DataComponentType")),
          LivingEntity.class.getMethod("hasActiveItem"),
          LivingEntity.class.getMethod("getActiveItemHand"));
    }
  }

  SwordGuard(Warden w) {
    this.w = w;
    NativeUse support = null;
    try {
      support = NativeUse.discover();
    } catch (ReflectiveOperationException | LinkageError ignored) {
    }
    nativeUse = support;
    w.getLogger()
        .info("Sword guard • " + (support == null ? "display pose" : "native BLOCK animation"));
    Bukkit.getPluginManager().registerEvents(this, w);
    Bukkit.getScheduler().runTaskTimer(w, this::tick, 1, 1);
  }

  static boolean sword(ItemStack item) {
    return item != null && item.getType().name().endsWith("_SWORD");
  }

  private boolean enabled() {
    return w.getConfig().getBoolean("LEGACY.SWORD_GUARD", true);
  }

  private void failure(Exception e) {
    if (!warned) w.getLogger().warning("Sword animation fallback • " + e);
    warned = true;
  }

  private void prepare(Player p, boolean enabled) {
    if (nativeUse == null || warned) return;
    var inv = p.getInventory();
    var item = inv.getItemInMainHand();
    if (!sword(item)) return;
    try {
      Object existing = nativeUse.read.invoke(item, nativeUse.key);
      if (enabled && existing == null) nativeUse.set.invoke(item, nativeUse.key, nativeUse.value);
      else if (!enabled && nativeUse.value.equals(existing))
        nativeUse.reset.invoke(item, nativeUse.key);
      else return;
      inv.setItemInMainHand(item);
    } catch (ReflectiveOperationException | RuntimeException ex) {
      failure(ex);
    }
  }

  boolean guarding(Player p) {
    if (!enabled() || !sword(p.getInventory().getItemInMainHand()) || w.social.locked(p))
      return false;
    if (nativeUse != null && !warned) {
      try {
        return (boolean) nativeUse.active.invoke(p)
            && nativeUse.hand.invoke(p) == EquipmentSlot.HAND
            && nativeUse.value.equals(
                nativeUse.read.invoke(p.getInventory().getItemInMainHand(), nativeUse.key));
      } catch (ReflectiveOperationException | RuntimeException ex) {
        failure(ex);
      }
    }
    Pose pose = poses.get(p.getUniqueId());
    return pose != null
        && pose.until >= p.getTicksLived()
        && pose.slot == p.getInventory().getHeldItemSlot();
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  void consume(PlayerItemConsumeEvent e) {
    if (!sword(e.getItem()) || nativeUse == null) return;
    try {
      if (nativeUse.value.equals(nativeUse.read.invoke(e.getItem(), nativeUse.key)))
        e.setCancelled(true);
    } catch (ReflectiveOperationException | RuntimeException ex) {
      failure(ex);
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  void click(PlayerInteractEvent e) {
    Player p = e.getPlayer();
    if (!enabled()
        || e.getHand() != EquipmentSlot.HAND
        || !sword(e.getItem())
        || !e.getAction().name().startsWith("RIGHT")
        || w.social.locked(p)
        || e.getClickedBlock() != null && e.getClickedBlock().getType().isInteractable()) return;
    if (nativeUse != null && !warned) {
      prepare(p, true);
      return;
    }
    Pose old = poses.get(p.getUniqueId());
    ItemDisplay display = old == null ? null : old.blade;
    if (display == null || !display.isValid()) {
      display =
          p.getWorld()
              .spawn(
                  pose(p),
                  ItemDisplay.class,
                  blade -> {
                    blade.setPersistent(false);
                    blade.setInvulnerable(true);
                    blade.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                    blade.setTeleportDuration(1);
                    var transform = blade.getTransformation();
                    transform.getLeftRotation().rotateZ((float) Math.toRadians(100));
                    transform.getScale().set(.84f);
                    blade.setTransformation(transform);
                  });
    }
    display.setItemStack(e.getItem().clone());
    poses.put(
        p.getUniqueId(),
        new Pose(p.getTicksLived() + 6, p.getInventory().getHeldItemSlot(), display));
  }

  static Location pose(Player p) {
    var eye = p.getEyeLocation();
    var ahead = eye.getDirection();
    var right =
        new Vector(
            -Math.cos(Math.toRadians(eye.getYaw())), 0, -Math.sin(Math.toRadians(eye.getYaw())));
    Vector down = right.clone().crossProduct(ahead).multiply(-.16);
    return eye.add(ahead.multiply(.75)).add(right.multiply(.09)).add(down);
  }

  void tick() {
    boolean on = enabled();
    for (Player p : Bukkit.getOnlinePlayers()) {
      prepare(p, on);
      Pose pose = poses.get(p.getUniqueId());
      if (pose == null) continue;
      if (p.isDead() || !guarding(p) || p.getWorld() != pose.blade.getWorld()) clear(p);
      else pose.blade.teleport(pose(p));
    }
  }

  void clear(Player p) {
    Pose pose = poses.remove(p.getUniqueId());
    if (pose != null) pose.blade.remove();
  }

  @EventHandler
  void quit(PlayerQuitEvent e) {
    clear(e.getPlayer());
  }

  @EventHandler
  void switchItem(PlayerItemHeldEvent e) {
    clear(e.getPlayer());
  }

  void close() {
    for (var pose : poses.values()) pose.blade.remove();
    poses.clear();
    for (Player p : Bukkit.getOnlinePlayers()) prepare(p, false);
  }
}
