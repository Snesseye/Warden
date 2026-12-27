package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;
import static org.bukkit.Material.*;

import java.util.*;
import org.bukkit.Material;
import org.bukkit.block.ShulkerBox;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;

/** The preview and the physical prize are built from the same recipe. */
enum HarborLoot {
  COASTLINE(
      "Coastline", IRON_PICKAXE, "A quick start in the crystal mine.", "efficiency:3 unbreaking:2"),
  NETCASTER(
      "Netcaster",
      FISHING_ROD,
      "Catch dinner off the pier.",
      "luck_of_the_sea:3 lure:3 unbreaking:3"),
  TIDEWALKERS(
      "Tidewalkers",
      IRON_BOOTS,
      "Run through the shallows.",
      "depth_strider:3 feather_falling:3 unbreaking:2"),
  SURFBREAK(
      "Surfbreak",
      DIAMOND_SWORD,
      "Clear space on a crowded bridge.",
      "sharpness:3 knockback:1 unbreaking:3"),
  COVE_MASK(
      "Cove Mask",
      DIAMOND_HELMET,
      "Work below the waterline.",
      "protection:2 aqua_affinity:1 respiration:3 unbreaking:3"),
  GULLWING(
      "Gullwing",
      DIAMOND_BOOTS,
      "Leap off the watchtower.",
      "protection:2 feather_falling:4 unbreaking:3"),
  SHOAL("Shoal Hunter", BOW, "Keep intruders off the jetty.", "power:3 punch:1 unbreaking:3"),
  REEF_DRILL(
      "Reef Drill",
      DIAMOND_PICKAXE,
      "Bring more gems back to shore.",
      "fortune:3 efficiency:5 unbreaking:3"),
  SILK_CURRENT(
      "Silk Current",
      DIAMOND_PICKAXE,
      "Recover glass and ore intact.",
      "silk_touch:1 efficiency:5 unbreaking:3"),
  SHIPWRIGHT(
      "Shipwright",
      DIAMOND_AXE,
      "Harvest timber for your next base.",
      "efficiency:5 unbreaking:3 fortune:2"),
  DUNE_DIGGER(
      "Dune Digger",
      DIAMOND_SHOVEL,
      "Lift grass blocks and clear sand.",
      "efficiency:5 unbreaking:3 silk_touch:1"),
  SIREN_SONG(
      "Siren Song", TRIDENT, "Throw it and call it back.", "loyalty:3 impaling:3 unbreaking:3"),
  STAR_CHART(
      "Star Chart", BOW, "Carry one arrow for endless shots.", "infinity:1 power:3 unbreaking:3"),
  SEA_GLASS(
      "Sea Glass",
      DIAMOND_HOE,
      "Collect leaves for hidden entrances.",
      "silk_touch:1 efficiency:5 unbreaking:3"),
  SUNSABER(
      "Sunsaber",
      DIAMOND_SWORD,
      "Set your opponent ablaze.",
      "sharpness:3 unbreaking:3 fire_aspect:1 looting:3"),
  TIDECROWN(
      "Tide Crown",
      DIAMOND_HELMET,
      "A crown for the sunken city.",
      "protection:3 aqua_affinity:1 respiration:3 unbreaking:3"),
  BREAKWATER(
      "Breakwater",
      DIAMOND_CHESTPLATE,
      "A cut of every hit goes back.",
      "protection:3 thorns:2 unbreaking:3"),
  MARINER(
      "Mariner",
      DIAMOND_BOOTS,
      "Made for cliffs and currents.",
      "protection:3 feather_falling:4 depth_strider:3 unbreaking:3"),
  HIGH_TIDE(
      "High Tide", BOW, "Flaming arrows with extra force.", "power:4 flame:1 punch:1 unbreaking:3"),
  BEACH_HUT(
      "Beach Hut",
      ORANGE_SHULKER_BOX,
      "SMOOTH_SANDSTONE:64 JUNGLE_LOG:32 ACACIA_STAIRS:48 GLASS:32 LANTERN:8"),
  FARM_BAG(
      "Island Nursery",
      LIME_SHULKER_BOX,
      "SUGAR_CANE:32 BAMBOO:32 CARROT:32 BONE_MEAL:32 OAK_SAPLING:16"),
  BOARDING_KIT(
      "Boarding Party",
      BLUE_SHULKER_BOX,
      "COBWEB:8 ENDER_PEARL:8 WATER_BUCKET:1 COOKED_BEEF:32 ARROW:32"),
  PISTON_BOX(
      "Trap Engineer",
      RED_SHULKER_BOX,
      "STICKY_PISTON:16 REPEATER:24 REDSTONE:64 LEVER:16 OBSERVER:8"),
  LIGHTBOX(
      "Lantern Festival",
      YELLOW_SHULKER_BOX,
      "SEA_LANTERN:32 OCHRE_FROGLIGHT:24 LANTERN:24 GLOWSTONE:32"),
  BARD_CACHE(
      "Bard's Encore",
      PINK_SHULKER_BOX,
      "SUGAR:16 IRON_INGOT:16 BLAZE_POWDER:16 GHAST_TEAR:8 MAGMA_CREAM:16 FEATHER:16"
          + " SPIDER_EYE:16"),
  BREWER(
      "Reef Apothecary",
      PURPLE_SHULKER_BOX,
      "BREWING_STAND:2 NETHER_WART:32 GLASS_BOTTLE:32 BLAZE_POWDER:16 GUNPOWDER:16"),
  CROWN_JEWELS(
      "Crown Jewels",
      LIGHT_BLUE_SHULKER_BOX,
      "DIAMOND_BLOCK:4 GOLD_BLOCK:8 EMERALD_BLOCK:5 AMETHYST_BLOCK:32"),
  CAPTAIN(
      "Captain's Hold",
      CYAN_SHULKER_BOX,
      "OBSIDIAN:64 ENDER_CHEST:4 EXPERIENCE_BOTTLE:64 ENDER_PEARL:16 SPECTRAL_ARROW:32"),
  LIGHTHOUSE(
      "Pocket Lighthouse",
      WHITE_SHULKER_BOX,
      "BEACON:1 IRON_BLOCK:9 SEA_LANTERN:24 CYAN_STAINED_GLASS:16");

  static final Map<String, HarborLoot> catalog = new LinkedHashMap<>();

  static {
    for (var entry : values()) catalog.put(entry.name(), entry);
  }

  final String title, hint, recipe;
  final Material type;

  HarborLoot(String title, Material type, String recipe) {
    this(title, type, "", recipe);
  }

  HarborLoot(String title, Material type, String hint, String recipe) {
    this.title = title;
    this.type = type;
    this.hint = hint;
    this.recipe = recipe;
  }

  ItemStack make() {
    if (!hint.isEmpty()) {
      var item = named(type, "&b&l" + title, "&7" + hint);
      for (String pair : recipe.split(" ")) {
        String[] kv = pair.split(":");
        item.addUnsafeEnchantment(Items.ench(kv[0]), Integer.parseInt(kv[1]));
      }
      return item;
    }
    var item = named(type, "&6&l" + title, "&7Place and open to unpack.");
    BlockStateMeta meta = (BlockStateMeta) item.getItemMeta();
    ShulkerBox box = (ShulkerBox) meta.getBlockState();
    for (String pair : recipe.split(" ")) {
      String[] kv = pair.split(":");
      var stack = new ItemStack(Material.valueOf(kv[0]), Integer.parseInt(kv[1]));
      check(box.getInventory().addItem(stack).isEmpty(), "Bundle does not fit.");
    }
    meta.setBlockState(box);
    item.setItemMeta(meta);
    return item;
  }
}
