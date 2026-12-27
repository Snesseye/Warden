package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Bed;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.block.DoubleChest;
import org.bukkit.block.Sign;
import org.bukkit.block.TileState;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BrewingStartEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.inventory.FurnaceStartSmeltEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionType;

final class Rules extends Base {
  final List<NamespacedKey> recipes = new ArrayList<>();
  final NamespacedKey shop, stack, sub;

  Rules(Warden w) {
    super(w);
    shop = new NamespacedKey(w, "shop");
    stack = new NamespacedKey(w, "stack");
    sub = new NamespacedKey(w, "subclaim");
  }

  void recipe(Material result, Material ingredient, String... shape) {
    var key = new NamespacedKey(w, low(result.name()));
    var r =
        new ShapedRecipe(key, new ItemStack(result)).shape(shape).setIngredient('x', ingredient);
    if (Bukkit.addRecipe(r)) recipes.add(key);
  }

  void recipes() {
    var c = w.file("classes");
    if (c.getBoolean("ROGUE_CLASS.CHAIN_ARMOR_RECIPE.ENABLED")) {
      Material m = mat(c.getString("ROGUE_CLASS.CHAIN_ARMOR_RECIPE.MATERIAL"));
      recipe(Material.CHAINMAIL_HELMET, m, "xxx", "x x");
      recipe(Material.CHAINMAIL_CHESTPLATE, m, "x x", "xxx", "xxx");
      recipe(Material.CHAINMAIL_LEGGINGS, m, "xxx", "x x", "x x");
      recipe(Material.CHAINMAIL_BOOTS, m, "x x", "x x");
    }
    if (on("GLISTERING_MELON.EASY_CRAFTING")) {
      var key = new NamespacedKey(w, "melon");
      if (Bukkit.addRecipe(
          new ShapelessRecipe(key, new ItemStack(Material.GLISTERING_MELON_SLICE))
              .addIngredient(Material.MELON_SLICE)
              .addIngredient(Material.GOLD_NUGGET))) recipes.add(key);
    }
  }

  void close() {
    recipes.forEach(Bukkit::removeRecipe);
  }

  @Override
  boolean command(CommandSender s, String c, String[] a) {
    return false;
  }

  boolean blocked(Player p, Block b, boolean place) {
    if (w.endBuilds.field(b))
      return !place
          || w.duels.playing(p)
          || w.social.locked(p)
          || tagged(p) && !on("COMBAT_TAG.PLACE_BLOCKS")
          || w.teams.border(b.getLocation());
    if (w.realm.inside(b.getLocation())) return true;
    if (w.social.locked(p) || w.teams.outsider(p, b.getLocation())) return true;
    if (b.getType() == Material.SPAWNER
        && on("DENY_SPAWNER_" + (place ? "PLACE" : "BREAK") + ".IN_" + dim(b.getWorld()))
        && !p.hasPermission("warden.bypass")) return true;
    for (String n : keys("koths"))
      if (w.events.inside("koths." + n + ".area", b.getLocation()))
        return !p.hasPermission("warden.bypass");
    if (w.events.inside("dtc.area", b.getLocation())
        || w.events.inside("conquest.area", b.getLocation()))
      return !p.hasPermission("warden.bypass");
    return !w.teams.may(p, b.getLocation(), place) || !allowed(p, b);
  }

  String blockId(Block b) {
    return b.getWorld().getUID() + "_" + b.getX() + "_" + b.getY() + "_" + b.getZ();
  }

  @EventHandler(ignoreCancelled = true)
  void place(BlockPlaceEvent e) {
    Block b = e.getBlock();
    Player p = e.getPlayer();
    if (e instanceof org.bukkit.event.block.BlockMultiPlaceEvent multi
            && multi.getReplacedBlockStates().stream()
                .anyMatch(state -> blocked(p, state.getBlock(), true))
        || w.mines.area(b.getLocation()) != null
        || blocked(p, b, true)
        || protectedPvp(p)
            && w.getConfig()
                .getStringList("PVP_PROTECTION.DISABLED_ITEMS")
                .contains(b.getType().name())) {
      e.setCancelled(true);
      say(p, "World", lang("PROTECTED"));
      return;
    }
    if (b.getType().name().endsWith("_ORE")) d.set("placed." + blockId(b), true);
    if (b.getState() instanceof CreatureSpawner sp
        && tag(e.getItemInHand()).startsWith("spawner:")) {
      sp.setSpawnedType(EntityType.valueOf(tag(e.getItemInHand()).substring(8)));
      sp.update();
    }
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  void mine(BlockBreakEvent e) {
    Block b = e.getBlock();
    Player p = e.getPlayer();
    if (w.teams.outsider(p, b.getLocation())) {
      e.setCancelled(true);
      say(p, "World", lang("PROTECTED"));
      return;
    }
    if (w.endBuilds.temporary(b) && w.endBuilds.field(b)) {
      if (w.social.locked(p) || w.duels.playing(p) || tagged(p) && !on("COMBAT_TAG.BREAK_BLOCKS"))
        e.setCancelled(true);
      else d.set("placed." + blockId(b), null);
      return;
    }
    if (w.realm.harvest(e)) return;
    if (w.realm.inside(b.getLocation())) {
      e.setCancelled(true);
      return;
    }
    String mine = w.mines.area(b.getLocation());
    if (mine != null) {
      if (w.social.locked(p) || !w.mines.publicOre(b, mine)) e.setCancelled(true);
      return;
    }
    if (w.events.core(e)) return;
    if (blocked(p, b, false)) {
      e.setCancelled(true);
      say(p, "World", lang("PROTECTED"));
      return;
    }
    String n = b.getType().name();
    if (!n.endsWith("_ORE")) return;
    String path = "placed." + blockId(b);
    if (d.contains(path)) {
      d.set(path, null);
      return;
    }
    String key = n.replace("DEEPSLATE_", "").replace("_ORE", "").replace("NETHER_", "");
    String k = low(key) + (Set.of("DIAMOND", "EMERALD").contains(key) ? "s" : "");
    add(user(p) + k, 1);
    if (on("FOUND_ORE.ENABLED") && k.equals("diamonds") && !d.getBoolean("noOre"))
      for (Player q : Bukkit.getOnlinePlayers())
        if (!d.getBoolean(user(q) + "off.foundore"))
          say(q, "World", p.getName() + " found &bdiamonds &7(" + d.getInt(user(p) + k) + ")");
    e.setExpToDrop(e.getExpToDrop() * cfg("EXPERIENCE_AMPLIFIER.FORTUNE"));
  }

  boolean allowed(Player p, Block b) {
    if (w.teams.outsider(p, b.getLocation())) return false;
    if (p.hasPermission("warden.bypass")) return true;
    String t = w.teams.at(b.getLocation());
    if (!t.isEmpty() && !t.equals(party(p)) && !w.teams.raid(t)) return false;
    if (t.isEmpty() || w.teams.raid(t)) return true;
    if (b.getState() instanceof Chest chest
        && chest.getInventory().getHolder() instanceof DoubleChest dbl) {
      for (InventoryHolder half : new InventoryHolder[] {dbl.getLeftSide(), dbl.getRightSide()})
        if (half instanceof Chest c && !access(p, c)) return false;
    }
    return !(b.getState() instanceof TileState state) || access(p, state);
  }

  boolean access(Player p, TileState state) {
    String rules = state.getPersistentDataContainer().get(sub, PersistentDataType.STRING);
    if (rules == null) return true;
    int rank = w.teams.rank(p);
    return rank == 4
        || Arrays.stream(rules.split(" "))
            .anyMatch(
                n ->
                    n.equalsIgnoreCase(p.getName())
                        || n.equals("captains") && rank >= 2
                        || n.equals("coleaders") && rank >= 3);
  }

  @EventHandler(ignoreCancelled = true)
  void sign(SignChangeEvent e) {
    String type = low(e.getLine(0).trim());
    if (!Set.of("[buy]", "[sell]", "[kit]", "[elevator]", "[subclaim]").contains(type)) return;
    Player p = e.getPlayer();
    try {
      Sign sign = (Sign) e.getBlock().getState();
      String value = type;
      if (type.equals("[subclaim]")) {
        check(
            !party(p).isEmpty()
                && party(p).equals(w.teams.at(e.getBlock().getLocation()))
                && w.teams.rank(p) >= 2,
            "Captain in own claim required.");
        check(
            e.getBlock().getBlockData() instanceof org.bukkit.block.data.type.WallSign,
            "Attach sign to a chest.");
        var face =
            ((org.bukkit.block.data.type.WallSign) e.getBlock().getBlockData())
                .getFacing()
                .getOppositeFace();
        Block container = e.getBlock().getRelative(face);
        check(container.getState() instanceof Chest && allowed(p, container), "Chest required.");
        Chest chest = (Chest) container.getState();
        String policy = low(String.join(" ", e.getLines()).substring(10).trim());
        check(!policy.isEmpty(), "Add names or a rank.");
        check(w.teams.rank(p) == 4 || !policy.contains("leader"), "Leader required.");
        chest.getPersistentDataContainer().set(sub, PersistentDataType.STRING, policy);
        chest.update();
        sign.getPersistentDataContainer().set(sub, PersistentDataType.STRING, policy);
      } else {
        if (!type.equals("[elevator]")) permit(p, "sign");
        if (type.equals("[buy]") || type.equals("[sell]")) {
          Material m = mat(e.getLine(1));
          int n = num(e.getLine(2), 1, m.getMaxStackSize());
          int price = amount(e.getLine(3).replace("$", ""));
          value += " " + m.name() + " " + n + " " + price;
        } else value += " " + name(e.getLine(1));
        sign.getPersistentDataContainer().set(shop, PersistentDataType.STRING, value);
      }
      sign.setWaxed(true);
      sign.update();
      e.setLine(0, color("&3" + e.getLine(0)));
    } catch (Denied ex) {
      e.setCancelled(true);
      say(p, "World", ex.getMessage());
    }
  }

  void elevator(Player p, boolean up, String prefix) {
    check(
        on(prefix + ".ENABLED") && (!tagged(p) || !on(prefix + ".DISABLED_IN_COMBAT")),
        "Elevator unavailable.");
    Location l = p.getLocation();
    for (int y = l.getBlockY() + (up ? 2 : -2);
        y > p.getWorld().getMinHeight() && y < p.getWorld().getMaxHeight() - 1;
        y += up ? 1 : -1) {
      l.setY(y);
      if (l.getBlock().isPassable()
          && l.clone().add(0, 1, 0).getBlock().isPassable()
          && l.clone().subtract(0, 1, 0).getBlock().getType().isSolid()) {
        check(
            !on(prefix + ".OWN_CLAIM_ONLY")
                || !party(p).isEmpty() && party(p).equals(w.teams.at(l)),
            "Own claim only.");
        p.teleport(l);
        return;
      }
    }
    throw new Denied("No landing found.");
  }

  @EventHandler(ignoreCancelled = true)
  void cart(PlayerInteractEntityEvent e) {
    if ((e.getRightClicked() instanceof InventoryHolder
            || e.getRightClicked() instanceof org.bukkit.entity.Hanging
            || e.getRightClicked() instanceof org.bukkit.entity.ArmorStand
            || e.getRightClicked() instanceof Minecart)
        && w.teams.outsider(e.getPlayer(), e.getRightClicked().getLocation())) {
      e.setCancelled(true);
      return;
    }
    if (e.getRightClicked() instanceof Minecart
        && e.getHand() == EquipmentSlot.HAND
        && on("MINECART_ELEVATOR.ENABLED")) {
      e.setCancelled(true);
      try {
        elevator(e.getPlayer(), !e.getPlayer().isSneaking(), "MINECART_ELEVATOR");
      } catch (Denied ex) {
        say(e.getPlayer(), "World", ex.getMessage());
      }
    }
  }

  void trade(Player p, String data) {
    String[] a = data.split(" ");
    if (a[0].equals("[kit]")) {
      w.items.equip(p, a[1], false);
      return;
    }
    if (a[0].equals("[elevator]")) {
      elevator(p, a[1].equals("up"), "SIGN_ELEVATOR");
      return;
    }
    int price = amount(a[3]);
    ItemStack item = new ItemStack(mat(a[1]), amount(a[2]));
    if (a[0].equals("[buy]")) {
      check(
          w.wallet.money(p) >= price && p.getInventory().firstEmpty() >= 0,
          "Check balance and inventory space.");
      w.wallet.adjust(p, -price);
      give(p, item);
    } else {
      check(
          w.wallet.money(p) + price <= cfg("MAX_BALANCE")
              && p.getInventory().containsAtLeast(item, item.getAmount()),
          "Check balance or items.");
      w.wallet.adjust(p, price);
      p.getInventory().removeItem(item);
    }
    say(p, "World", "Balance $" + w.wallet.display(p));
  }

  ItemStack crowbar(int sp, int portal) {
    return mark(
        named(
            mat(w.getConfig().getString("CROWBAR.MATERIAL")),
            w.getConfig().getString("CROWBAR.NAME"),
            "&7Spawners &b" + sp,
            "&7Portals &b" + portal),
        "bar:" + sp + ":" + portal);
  }

  @EventHandler(priority = EventPriority.HIGH)
  void interact(PlayerInteractEvent e) {
    Player p = e.getPlayer();
    Block b = e.getClickedBlock();
    if (w.social.locked(p)) {
      e.setCancelled(true);
      return;
    }
    if (b == null) return;
    if (w.realm.inside(b.getLocation()) || w.teams.outsider(p, b.getLocation())) {
      if (e.getAction() == Action.PHYSICAL || e.getAction() == Action.RIGHT_CLICK_BLOCK) {
        e.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
        if (e.getAction() == Action.PHYSICAL
            || b.getType().isInteractable()
            || e.getMaterial()
                .name()
                .matches(
                    ".*_(HOE|AXE|SHOVEL)|BONE_MEAL|SHEARS|FLINT_AND_STEEL|FIRE_CHARGE|HONEYCOMB|GLASS_BOTTLE|END_CRYSTAL|ARMOR_STAND|.*ITEM_FRAME|PAINTING"))
          e.setCancelled(true);
      }
      return;
    }
    if (e.getAction() == Action.RIGHT_CLICK_BLOCK
        && e.getMaterial() == Material.ENCHANTED_BOOK
        && b.getType() == Material.ENCHANTING_TABLE
        && p.isSneaking()
        && allowed(p, b)) {
      e.setCancelled(true);
      e.getItem().setAmount(e.getItem().getAmount() - 1);
      give(p, new ItemStack(Material.BOOK));
      say(p, "World", "Book disenchanted.");
      return;
    }
    if (e.getAction() == Action.RIGHT_CLICK_BLOCK
        && b.getState() instanceof Sign sign
        && sign.getPersistentDataContainer().has(shop, PersistentDataType.STRING)) {
      e.setCancelled(true);
      if (e.getHand() == EquipmentSlot.HAND)
        try {
          trade(p, sign.getPersistentDataContainer().get(shop, PersistentDataType.STRING));
        } catch (Denied ex) {
          say(p, "World", ex.getMessage());
        }
      return;
    }
    if ((b.getType().isInteractable()
            || b.getState() instanceof InventoryHolder
            || e.getAction() == Action.PHYSICAL)
        && !allowed(p, b)) {
      e.setCancelled(true);
      return;
    }
    if ((b.getType() == Material.RESPAWN_ANCHOR
            && p.getWorld().getEnvironment() != World.Environment.NETHER
            && on("DISABLE_BED_BOMBING"))
        || b.getState() instanceof Bed
            && p.getWorld().getEnvironment() != World.Environment.NORMAL
            && on("DISABLE_BED_BOMBING")) {
      e.setCancelled(true);
      return;
    }
    if (!tag(e.getItem()).startsWith("bar:")
        || e.getHand() != EquipmentSlot.HAND
        || e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
    e.setCancelled(true);
    if (blocked(p, b, false) || on("CROWBAR.DISABLE_IN_WARZONE") && w.teams.war(b.getLocation()))
      return;
    String[] counts = tag(e.getItem()).split(":");
    int sp = Integer.parseInt(counts[1]), portal = Integer.parseInt(counts[2]);
    if (b.getState() instanceof CreatureSpawner mob && sp > 0 && mob.getSpawnedType() != null) {
      String type = mob.getSpawnedType().name();
      give(p, mark(named(Material.SPAWNER, "&b" + type + " Spawner"), "spawner:" + type));
      sp--;
    } else if (b.getType() == Material.END_PORTAL_FRAME && portal > 0) {
      give(p, new ItemStack(Material.END_PORTAL_FRAME));
      portal--;
    } else return;
    b.setType(Material.AIR);
    p.getInventory().setItemInMainHand(sp + portal == 0 ? null : crowbar(sp, portal));
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  void unlock(BlockBreakEvent e) {
    Block b = e.getBlock();
    if (!(b.getBlockData() instanceof org.bukkit.block.data.type.WallSign sign)
        || !(b.getState() instanceof Sign s)
        || !s.getPersistentDataContainer().has(sub, PersistentDataType.STRING)) return;
    Block attached = b.getRelative(sign.getFacing().getOppositeFace());
    if (attached.getState() instanceof Chest chest) {
      chest.getPersistentDataContainer().remove(sub);
      chest.update();
    }
  }

  boolean deniedInventory(Player player, Inventory inventory) {
    InventoryHolder holder = inventory.getHolder();
    if (holder instanceof DoubleChest dbl) {
      for (InventoryHolder half : new InventoryHolder[] {dbl.getLeftSide(), dbl.getRightSide()})
        if (half instanceof Chest c && !allowed(player, c.getBlock())) return true;
    }
    return holder instanceof org.bukkit.block.BlockState state
            && w.teams.outsider(player, state.getLocation())
        || holder instanceof Entity entity
            && !(entity instanceof Player)
            && w.teams.outsider(player, entity.getLocation());
  }

  @EventHandler(ignoreCancelled = true)
  void open(org.bukkit.event.inventory.InventoryOpenEvent e) {
    if (e.getPlayer() instanceof Player p && deniedInventory(p, e.getInventory()))
      e.setCancelled(true);
  }

  // An open container can outlive a DTR freeze or a change of ownership.
  @EventHandler(ignoreCancelled = true)
  void transaction(org.bukkit.event.inventory.InventoryClickEvent e) {
    if (e.getWhoClicked() instanceof Player p && deniedInventory(p, e.getView().getTopInventory()))
      e.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true)
  void drag(org.bukkit.event.inventory.InventoryDragEvent e) {
    if (e.getWhoClicked() instanceof Player p && deniedInventory(p, e.getView().getTopInventory()))
      e.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true)
  void ignite(org.bukkit.event.block.BlockIgniteEvent e) {
    Location l = e.getBlock().getLocation();
    if (w.realm.inside(l)
        || (e.getPlayer() != null ? w.teams.outsider(e.getPlayer(), l) : w.teams.protectedAt(l)))
      e.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true)
  void spread(org.bukkit.event.block.BlockSpreadEvent e) {
    if (cross(e.getSource(), e.getBlock()) && w.teams.protectedAt(e.getBlock().getLocation()))
      e.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true)
  void hanging(org.bukkit.event.hanging.HangingBreakByEntityEvent e) {
    Entity source = e.getRemover();
    if (source instanceof org.bukkit.entity.Projectile shot
        && shot.getShooter() instanceof Player owner) source = owner;
    Location l = e.getEntity().getLocation();
    if (source instanceof Player p ? w.teams.outsider(p, l) : w.teams.protectedAt(l))
      e.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true)
  void decoration(org.bukkit.event.entity.EntityDamageByEntityEvent e) {
    if (!(e.getEntity() instanceof org.bukkit.entity.Hanging
        || e.getEntity() instanceof org.bukkit.entity.ArmorStand
        || e.getEntity() instanceof Minecart)) return;
    Entity source = e.getDamager();
    if (source instanceof org.bukkit.entity.Projectile shot
        && shot.getShooter() instanceof Player owner) source = owner;
    Location l = e.getEntity().getLocation();
    if (source instanceof Player p ? w.teams.outsider(p, l) : w.teams.protectedAt(l))
      e.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true)
  void decorate(org.bukkit.event.hanging.HangingPlaceEvent e) {
    if (e.getPlayer() != null && w.teams.outsider(e.getPlayer(), e.getEntity().getLocation()))
      e.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true)
  void hopper(InventoryMoveItemEvent e) {
    for (Inventory inventory : List.of(e.getSource(), e.getDestination())) {
      InventoryHolder holder = inventory.getHolder();
      if (holder instanceof Chest c
          && c.getPersistentDataContainer().has(sub, PersistentDataType.STRING)) {
        e.setCancelled(true);
        return;
      }
      if (holder instanceof DoubleChest dbl)
        for (InventoryHolder half : new InventoryHolder[] {dbl.getLeftSide(), dbl.getRightSide()})
          if (half instanceof Chest c
              && c.getPersistentDataContainer().has(sub, PersistentDataType.STRING)) {
            e.setCancelled(true);
            return;
          }
    }
    Location a = e.getSource().getLocation(), b = e.getDestination().getLocation();
    if (a != null && b != null && cross(a.getBlock(), b.getBlock())) e.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true)
  void burn(BlockBurnEvent e) {
    String t = w.teams.at(e.getBlock().getLocation());
    if (!t.isEmpty() && !w.teams.raid(t)) e.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true)
  void grief(EntityChangeBlockEvent e) {
    String t = w.teams.at(e.getBlock().getLocation());
    if (!t.isEmpty()
        && !w.teams.raid(t)
        && !(e.getEntity() instanceof Player p && w.teams.may(p, e.getBlock().getLocation(), true)))
      e.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true)
  void bucket(PlayerBucketEmptyEvent e) {
    if (blocked(e.getPlayer(), e.getBlock(), true)
        || protectedPvp(e.getPlayer()) && e.getBucket() == Material.LAVA_BUCKET)
      e.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true)
  void fill(PlayerBucketFillEvent e) {
    if (blocked(e.getPlayer(), e.getBlock(), false)) e.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true)
  void flow(BlockFromToEvent e) {
    String t = w.teams.at(e.getToBlock().getLocation());
    if (!t.isEmpty()
        && !t.equals(w.teams.at(e.getBlock().getLocation()))
        && (!w.teams.system(t) && !w.teams.raid(t)
            || !on("FACTION_CLAIM.LIQUID_FLOW_FROM_WILDERNESS_TO_CLAIMS"))) e.setCancelled(true);
  }

  boolean cross(Block a, Block b) {
    return !w.teams.at(a.getLocation()).equals(w.teams.at(b.getLocation()));
  }

  @EventHandler
  void piston(BlockPistonExtendEvent e) {
    if (cross(e.getBlock(), e.getBlock().getRelative(e.getDirection()))) e.setCancelled(true);
    for (Block b : e.getBlocks())
      if (cross(e.getBlock(), b) || cross(b, b.getRelative(e.getDirection()))) e.setCancelled(true);
  }

  @EventHandler
  void pull(BlockPistonRetractEvent e) {
    for (Block b : e.getBlocks()) if (cross(e.getBlock(), b)) e.setCancelled(true);
  }

  @EventHandler
  void boom(EntityExplodeEvent e) {
    if (on("DISABLE_EXPLOSIONS_BLOCK_DAMAGE")) e.blockList().clear();
    else e.blockList().removeIf(b -> w.teams.protectedAt(b.getLocation()));
  }

  @EventHandler
  void boom(BlockExplodeEvent e) {
    if (on("DISABLE_EXPLOSIONS_BLOCK_DAMAGE")) e.blockList().clear();
    else e.blockList().removeIf(b -> w.teams.protectedAt(b.getLocation()));
  }

  @EventHandler
  void target(EntityTargetLivingEntityEvent e) {
    if (e.getEntity() instanceof Creeper
        && e.getTarget() instanceof Player
        && on("DISABLE_CREEPER_PLAYER_TARGETING")) e.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true)
  void pickup(EntityPickupItemEvent e) {
    if (e.getEntity() instanceof Player p) {
      String n = e.getItem().getItemStack().getType().name(), u = user(p);
      if (w.social.locked(p)
          || d.getBoolean(u + "off.cobble") && n.equals("COBBLESTONE")
          || d.getBoolean(u + "filterOn") && d.getStringList(u + "filter").contains(n)
          || protectedPvp(p)
              && w.getConfig().getStringList("PVP_PROTECTION.PICKUP_DENY_ITEMS").contains(n))
        e.setCancelled(true);
    }
  }

  @EventHandler(ignoreCancelled = true)
  void spawn(CreatureSpawnEvent e) {
    String n = e.getEntityType().name();
    boolean spawner =
        e.getSpawnReason() == CreatureSpawnEvent.SpawnReason.SPAWNER
            || e.getSpawnReason().name().equals("TRIAL_SPAWNER");
    boolean merchant =
        e.getEntity().getPersistentDataContainer().has(w.market.shopKey, PersistentDataType.STRING);
    if (merchant
        || e.getEntity()
            .getPersistentDataContainer()
            .has(new NamespacedKey(w, "logger"), PersistentDataType.BYTE)) return;
    if (e.getEntity() instanceof org.bukkit.entity.Mob
        && (w.realm.inside(e.getLocation())
            || "warden_spawn".equals(w.teams.at(e.getLocation())))) {
      e.setCancelled(true);
      return;
    }
    if ((n.equals("VILLAGER") || n.equals("WANDERING_TRADER")) && !on("MOBS.ALLOW_VILLAGERS")) {
      e.setCancelled(true);
      return;
    }
    boolean hostile =
        e.getEntity() instanceof org.bukkit.entity.Enemy
            || e.getEntity() instanceof org.bukkit.entity.Monster;
    if (hostile && (w.realm.inside(e.getLocation()) || !spawner && on("MOBS.SPAWNERS_ONLY"))) {
      e.setCancelled(true);
      return;
    }
    if (e.getSpawnReason() == CreatureSpawnEvent.SpawnReason.CUSTOM) return;
    if (e.getEntity() instanceof org.bukkit.entity.Animals && !hostile) return;
    if (spawner && e.getLocation().getWorld() == w.realm.end)
      e.getEntity()
          .getPersistentDataContainer()
          .set(new NamespacedKey(w, "farm"), PersistentDataType.BYTE, (byte) 1);
    if (!w.file("limiters").getBoolean("ENTITY_LIMITER." + n, true)
        || !spawner
            && (w.teams.war(e.getLocation()) && !on("SPAWN_MOBS_IN_WARZONE")
                || left("sotw") > 0 && on("SOTW_TIMER.SPAWN_MOBS_FROM_SPAWNERS_ONLY"))) {
      e.setCancelled(true);
      return;
    }
    if (on("MOB_STACK.ENABLED") && w.getConfig().getStringList("MOB_STACK.ENTITIES").contains(n)) {
      int r = cfg("MOB_STACK.RADIUS");
      for (Entity nearby : e.getEntity().getNearbyEntities(r, r, r))
        if (nearby.getType() == e.getEntityType()
            && nearby.isValid()
            && (nearby.getCustomName() == null
                || nearby.getPersistentDataContainer().has(stack, PersistentDataType.INTEGER))
            && !w.combat.loggers.containsValue(nearby)) {
          int count =
              nearby
                  .getPersistentDataContainer()
                  .getOrDefault(stack, PersistentDataType.INTEGER, 1);
          if (count < cfg("MOB_STACK.MAX_AMOUNT")) {
            count++;
            nearby.getPersistentDataContainer().set(stack, PersistentDataType.INTEGER, count);
            nearby.setCustomName(color("&c" + count + "× " + n));
            nearby.setCustomNameVisible(true);
            e.setCancelled(true);
            return;
          }
        }
    }
    if (Arrays.stream(e.getLocation().getChunk().getEntities())
            .filter(x -> x instanceof Mob)
            .count()
        >= cfg("MOB_LIMIT_PER_CHUNK")) e.setCancelled(true);
  }

  @EventHandler
  void drops(EntityDeathEvent e) {
    if (e.getEntity() instanceof Player) return;
    if (e.getEntity()
        .getPersistentDataContainer()
        .has(new NamespacedKey(w, "farm"), PersistentDataType.BYTE)) {
      Material drop =
          switch (e.getEntityType()) {
            case BLAZE -> Material.BLAZE_ROD;
            case SKELETON -> Material.BONE;
            default -> null;
          };
      if (drop != null && e.getDrops().stream().noneMatch(i -> i.getType() == drop))
        e.getDrops().add(new ItemStack(drop));
      if (e.getEntityType() == EntityType.WITHER_SKELETON) e.getDrops().add(w.market.dart());
    }
    int n =
        e.getEntity()
            .getPersistentDataContainer()
            .getOrDefault(stack, PersistentDataType.INTEGER, 1);
    if (n > 1)
      for (ItemStack i : new ArrayList<>(e.getDrops())) {
        int extra = i.getAmount() * (n - 1);
        while (extra > 0) {
          var more = i.clone();
          more.setAmount(Math.min(extra, more.getMaxStackSize()));
          e.getDrops().add(more);
          extra -= more.getAmount();
        }
      }
    e.setDroppedExp(e.getDroppedExp() * n * cfg("EXPERIENCE_AMPLIFIER.LOOTING"));
  }

  @EventHandler(ignoreCancelled = true)
  void regen(EntityRegainHealthEvent e) {
    if (w.uhcf()
        && on("UHCF.DISABLE_NATURAL_REGEN")
        && e.getEntity() instanceof Player
        && e.getRegainReason() == EntityRegainHealthEvent.RegainReason.SATIATED)
      e.setCancelled(true);
  }

  @EventHandler
  void cook(FurnaceStartSmeltEvent e) {
    e.setTotalCookTime(
        Math.max(1, e.getTotalCookTime() / Math.max(1, cfg("FURNACE_SPEED_MULTIPLIER"))));
  }

  @EventHandler
  void brew(BrewingStartEvent e) {
    e.setTotalBrewTime(
        Math.max(1, e.getTotalBrewTime() / Math.max(1, cfg("BREWING_SPEED_MULTIPLIER"))));
  }

  int cap(Enchantment enchant) {
    return w.file("limiters").getInt("ENCHANTMENT_LIMITER." + enchant.getKey().getKey(), -1);
  }

  @EventHandler
  void enchant(org.bukkit.event.enchantment.EnchantItemEvent e) {
    e.getEnchantsToAdd().entrySet().removeIf(it -> cap(it.getKey()) == 0);
    e.getEnchantsToAdd().replaceAll((key, n) -> cap(key) > 0 ? Math.min(n, cap(key)) : n);
    if (e.getEnchantsToAdd().isEmpty()) e.setCancelled(true);
  }

  @EventHandler
  void anvil(PrepareAnvilEvent e) {
    ItemStack i = e.getResult();
    if (i == null) return;
    if (!tag(i).isEmpty()
        || i.getItemMeta().hasLore()
            && i.getItemMeta()
                .getLore()
                .contains(color(w.getConfig().getString("UNREPAIRABLE_ITEM_LORE")))) {
      e.setResult(null);
      return;
    }
    for (var en : i.getEnchantments().entrySet()) {
      int max = cap(en.getKey());
      if (max >= 0 && en.getValue() > max) {
        i.removeEnchantment(en.getKey());
        if (max > 0) i.addUnsafeEnchantment(en.getKey(), max);
      }
    }
    e.setResult(i);
  }

  boolean denied(ItemStack i) {
    if (!(i.getItemMeta() instanceof PotionMeta meta)) return false;
    PotionType type = meta.getBasePotionType();
    if (type == null || type.getEffectType() == null) return false;
    String key =
        switch (type.getEffectType().getKey().getKey()) {
          case "strength" -> "INCREASE_DAMAGE";
          case "slowness" -> "SLOW";
          case "instant_damage" -> "HARM";
          case "instant_health" -> "HEAL";
          default -> upper(type.getEffectType().getKey().getKey());
        };
    String k = "POTION_LIMITER." + key + ".";
    int level = w.file("limiters").getInt(k + "LEVEL", -1);
    return level >= 0 && level < (type.name().startsWith("STRONG_") ? 2 : 1)
        || type.name().startsWith("LONG_") && !w.file("limiters").getBoolean(k + "EXTENDED", true);
  }

  @EventHandler(ignoreCancelled = true)
  void potion(PlayerItemConsumeEvent e) {
    if (denied(e.getItem())) e.setCancelled(true);
    else if (e.getItem().getType() == Material.POTION && on("REMOVE_EMPTY_BOTTLE_ON_POTION_USE"))
      Bukkit.getScheduler()
          .runTask(
              w,
              () -> e.getPlayer().getInventory().removeItem(new ItemStack(Material.GLASS_BOTTLE)));
  }

  @EventHandler(ignoreCancelled = true)
  void splash(PotionSplashEvent e) {
    if (denied(e.getPotion().getItem())) {
      e.setCancelled(true);
      return;
    }
    if (e.getPotion().getShooter() instanceof Player a
        && e.getPotion().getEffects().stream()
            .anyMatch(
                x ->
                    Set.of("poison", "weakness", "instant_damage", "slowness", "wither")
                        .contains(x.getType().getKey().getKey())))
      for (LivingEntity q : e.getAffectedEntities())
        if (q instanceof Player p
            && !w.duels.playing(p)
            && (safe(a.getLocation())
                || safe(p.getLocation())
                || protectedPvp(p)
                || protectedPvp(a)
                || team(p, a))) e.setIntensity(p, 0);
  }

  @Override
  void tick() {
    if (on("KITMAP_MODE.ENABLED")
        && on("KITMAP_CLEAR_ITEMS.ENABLED")
        && now() % Math.max(1, cfg("KITMAP_CLEAR_ITEMS.INTERVAL")) == 0)
      for (World world : Bukkit.getWorlds())
        world.getEntitiesByClass(Item.class).forEach(Entity::remove);
  }
}
