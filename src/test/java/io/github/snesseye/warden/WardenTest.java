package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;
import static org.junit.jupiter.api.Assertions.*;

import io.github.snesseye.warden.Factions.Box;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class WardenTest {
  @Test
  void navigationKeepsOnlyAncestors() {
    var root = new Panel.Route("shop", () -> {}, null);
    var parts = root.next("parts", () -> {});
    var supplies = parts.next("supplies", () -> {});
    assertNull(root.parent());
    assertSame(parts, supplies.parent());
    assertSame(root, supplies.next("parts", () -> {}).parent());
    assertSame(root, parts.next("parts", () -> {}).parent());
    assertNull(parts.next("shop", () -> {}).parent());
  }

  @Test
  void eliteDropsFollowPoolUpgrade() throws Exception {
    var config = file("config");
    var old = file("stock-v5").getConfigurationSection("config");
    var user = new YamlConfiguration();
    Warden.leaves(old).forEach(user::set);
    user.set("CRATES.TYPES.rare.REWARDS", List.of("@SWORD 1 4"));
    assertTrue(Warden.upgrade("config", user, config, old));
    assertEquals(List.of("@SWORD 1 4"), user.getStringList("CRATES.TYPES.rare.REWARDS"));
    for (String token : List.of("HELMET", "CHEST", "LEGS", "BOOTS", "BOW")) {
      assertEquals(token, Rewards.basePart("ELITE_" + token));
      assertTrue(
          user.getStringList("CRATES.TYPES.royal.REWARDS").stream()
              .anyMatch(a -> a.startsWith("@ELITE_" + token + " ")));
    }
    assertThrows(Denied.class, () -> Rewards.basePart("ELITE_HEAL"));
  }

  @Test
  void havenHasGentleSlopes() {
    int max = 0;
    for (int x = -768; x < 768; x += 3)
      for (int z = -768; z < 768; z += 3) {
        int y = Vale.height(x, z);
        max = Math.max(max, Math.abs(y - Vale.height(x + 1, z)));
        max = Math.max(max, Math.abs(y - Vale.height(x, z + 1)));
      }
    assertTrue(max <= 1, "Largest rise " + max);
    assertTrue(Vale.height(145, 165) > 88);
    assertTrue(Vale.height(530, 192) < 70);
  }

  @Test
  void countdownSpiral() {
    assertEquals(.12, Combat.height(0), .0001);
    assertEquals(1.84, Combat.height(20), .0001);
    assertEquals(.12, Combat.height(40), .0001);
  }

  @Test
  void lowHills() {
    int low = 100, high = 0;
    for (int z = 0; z <= Realm.ROAD; z++) {
      assertEquals(Realm.Y, Vale.height(-4, z));
      assertEquals(Realm.Y, Vale.height(4, z));
      int y = Vale.height(72, z);
      assertTrue(Math.abs(y - Vale.height(72, z + 1)) <= 1);
      low = Math.min(y, low);
      high = Math.max(y, high);
    }
    assertTrue(high - low > 5 && high - low <= 20);
  }

  @Test
  void landmarksAreLocalAndLeaveTheRoadClear() {
    int flat = 0, all = 0;
    double high = 0, low = 0;
    for (int x = -800; x < 800; x += 4)
      for (int z = -800; z < 800; z += 4) {
        double feature = Vale.landform(x, z);
        if (feature == 0) flat++;
        high = Math.max(high, feature);
        low = Math.min(low, feature);
        all++;
      }
    assertTrue(high > 25 && low < -14);
    assertTrue(flat > .85 * all);
    for (int x = -3; x <= 3; x++)
      for (int z = 73; z <= Realm.ROAD; z++) {
        assertEquals(Realm.Y, Vale.height(x, z));
        for (int y = 1; y <= 3; y++) assertEquals(org.bukkit.Material.AIR, Road.tile(x, z, y));
      }
  }

  @Test
  void themedCratesAndCatalog() throws Exception {
    var config = file("config");
    var blocks = new java.util.HashSet<String>();
    assertEquals(5, keys(config, "CRATES.TYPES").size());
    for (String type : keys(config, "CRATES.TYPES")) {
      String root = "CRATES.TYPES." + type + ".";
      var block = org.bukkit.Material.valueOf(config.getString(root + "BLOCK"));
      assertTrue(Rewards.crateBlock(block));
      assertTrue(blocks.add(block.name()));
      var stock = config.getStringList(root + "REWARDS");
      assertEquals(18, stock.size());
      Rewards.validatePool(
          stock,
          name -> {
            org.bukkit.Material.valueOf(name);
            return 64;
          });
    }
    for (String name : Items.PARTS) assertTrue(config.getInt("FACTION_SHOP.ITEMS." + name) > 0);
    for (char code : "0123456789abcdef".toCharArray())
      assertTrue(Panel.pane("" + code).name().endsWith("_STAINED_GLASS_PANE"));
    assertThrows(Denied.class, () -> Rewards.validatePool(List.of("@SWORD 2 4")));
    assertThrows(Denied.class, () -> Rewards.validatePool(List.of("@UNKNOWN 1 4")));
    assertEquals(3, file("limiters").getInt("ENCHANTMENT_LIMITER.sharpness"));
  }

  @Test
  void migrateStockAndKeepCustom() throws Exception {
    for (String name : List.of("kits", "uhcf-kits", "config", "limiters")) {
      var old = file("stock-v4").getConfigurationSection(name);
      var current = new YamlConfiguration();
      Warden.leaves(old).forEach(current::set);
      current.set("custom.example", 55);
      if (name.endsWith("kits")) current.set("archer.delay", 101);
      if (name.equals("config")) current.set("CRATES.TYPES.rare.REWARDS", List.of("DIAMOND 1 1"));
      assertTrue(Warden.upgrade(name, current, file(name), old));
      if (name.endsWith("kits")) {
        assertEquals(101, current.getInt("archer.delay"));
        assertEquals(
            Warden.leaves(file(name).getConfigurationSection("diamond")),
            Warden.leaves(current.getConfigurationSection("diamond")));
      }
      if (name.equals("config"))
        assertEquals(List.of("DIAMOND 1 1"), current.getStringList("CRATES.TYPES.rare.REWARDS"));
      assertEquals(55, current.getInt("custom.example"));
      assertFalse(Warden.upgrade(name, current, file(name), old));
    }
  }

  @Test
  void typeAndWidth() {
    assertEquals("§cᴀʙᴄ", Social.caps("§cAbc"));
    String ip = Social.caps("§cplay.test.net");
    for (int width : new int[] {105, 145, 185}) {
      String result = Social.center(ip, width);
      assertTrue(result.endsWith(ip));
      assertTrue(Math.abs(width - Social.pixels(ip) - 8 * (result.length() - ip.length())) <= 4);
    }
  }

  @Test
  void pvpSettings() throws Exception {
    var config = file("config");
    assertTrue(config.getBoolean("PVP_KNOCKBACK.LEGACY"));
    assertTrue(config.getBoolean("PVP_KNOCKBACK.MODERN"));
    assertTrue(config.getBoolean("MOBS.SPAWNERS_ONLY"));
    assertFalse(config.getBoolean("MOBS.ALLOW_VILLAGERS"));
    assertTrue(file("tab").getStringList("FOOTER").contains(""));
    assertTrue(
        keys(file("plugin"), "commands").containsAll(List.of("perks", "spawn", "rank", "shop")));
  }

  @Test
  void onlyNegativePlayerClaimsOpen() {
    assertFalse(Factions.raidable(false, 1.1));
    assertFalse(Factions.raidable(false, 0));
    assertFalse(Factions.raidable(false, -0.0));
    assertTrue(Factions.raidable(false, -.001));
    assertFalse(Factions.raidable(true, -.5));
  }

  @Test
  void profiles() throws Exception {
    var ultra = file("uhcf-kits");
    var normal = file("kits");
    assertEquals(normal.getKeys(false), ultra.getKeys(false));
    for (String name : ultra.getKeys(false)) {
      String root = name + ".slots.";
      for (var file : List.of(ultra, normal)) {
        assertEquals(3, file.getInt(root + "0.enchants.sharpness"));
        assertEquals(3, file.getInt(root + "0.enchants.unbreaking"));
        assertEquals(16, file.getInt(root + "6.amount"));
        assertEquals(64, file.getInt(root + "8.amount"));
        for (String part : Items.PARTS) {
          String path = root + Items.slot(part);
          assertTrue(file.contains(path + ".material"));
          if (!part.equals("HEAL"))
            assertEquals(
                Warden.leaves(normal.getConfigurationSection(path)),
                Warden.leaves(ultra.getConfigurationSection(path)));
        }
        assertEquals("FIRE_RESISTANCE", file.getString(root + "12.potion"));
        assertEquals("SWIFTNESS", file.getString(root + "13.potion"));
        assertEquals("INVISIBILITY", file.getString(root + "14.potion"));
      }
      assertEquals("GOLDEN_APPLE", ultra.getString(root + "3.material"));
      assertEquals(32, ultra.getInt(root + "3.amount"));
      assertEquals("STRONG_HEALING", normal.getString(root + "3.potion"));
      assertFalse(ultra.getValues(true).containsValue("SPLASH_POTION"));
      assertFalse(normal.getValues(true).containsValue("GOLDEN_APPLE"));
      for (int i = 36; i <= 39; i++)
        assertEquals(
            normal.getString(root + i + ".material"),
            ultra.getString(root + i + ".material"),
            name);
    }
    assertFalse(file("config").contains("CHAT_FORMAT.TIMESTAMPS"));
  }

  @Test
  void horizontalAndLift() {
    var kb = new Fighting.Combo(.36, .35, .22, .02, .30, .39, .32, .45);
    var still = new org.bukkit.util.Vector();
    var ahead = new org.bukkit.util.Vector(0, 0, 2);
    var plain = kb.motion(still, ahead, 0, false, 0, true, 0);
    assertEquals(.36, plain.getZ(), .00001);
    assertEquals(.35, plain.getY(), .00001);
    var sprint = kb.motion(still, ahead, 0, true, 0, true, 0);
    assertEquals(.58, sprint.getZ(), .00001);
    assertEquals(.37, sprint.getY(), .00001);
    assertEquals(.32, kb.motion(sprint, ahead, 0, false, 0, false, 1).getY(), .00001);
    assertEquals(.12, kb.motion(sprint, ahead, 0, false, 0, false, 2).getY(), .00001);
    assertEquals(.66, kb.motion(still, still, 0, false, 1, true, 0).getZ(), .00001);
    assertEquals(0, still.length());
  }

  @Test
  void transferIsAtomic() {
    var state = new YamlConfiguration();
    state.set("a", 200);
    state.set("b", 900);
    change(state, "a", "b", 100, 1000);
    assertEquals(100, state.getInt("a"));
    assertEquals(1000, state.getInt("b"));
    for (int bad : new int[] {-1, 0, 1, 101, Integer.MAX_VALUE})
      assertThrows(Denied.class, () -> change(state, "a", "b", bad, 1000));
    assertThrows(Denied.class, () -> change(state, "a", "a", 10, 1000));
    assertEquals(100, state.getInt("a"));
    assertEquals(1000, state.getInt("b"));
  }

  @Test
  void rejectsOverflow() {
    var state = new YamlConfiguration();
    state.set("b", Integer.MAX_VALUE);
    state.set("a", 1);
    assertThrows(Denied.class, () -> change(state, "a", "b", 1, Integer.MAX_VALUE));
    assertEquals(Integer.MAX_VALUE, state.getInt("b"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"-1", "1.5", "0", "NaN", "Infinity", "999999999", "1x", "2147483648"})
  void noBadAmount(String s) {
    assertThrows(Denied.class, () -> amount(s));
  }

  @ParameterizedTest
  @CsvSource({"30,30", "1m,60", "3h,10800", "2d,172800", "45s,45"})
  void parsesTimes(String s, int seconds) {
    assertEquals(seconds, time(s));
  }

  @ParameterizedTest
  @ValueSource(strings = {"1..2", "team.path", "/admin", "*", "", "a b"})
  void noNestedPaths(String n) {
    assertThrows(Denied.class, () -> name(n));
  }

  @Test
  void claimBufferUsesNearestBlockEvenAcrossNegativeCoordinates() {
    var road = new Box("haven", -4, 0, 73, 4, 0, 1500);
    assertTrue(Factions.clearOfRoad(new Box("haven", 104, 0, 90, 120, 0, 105), road));
    assertFalse(Factions.clearOfRoad(new Box("haven", 103, 0, 90, 120, 0, 105), road));
    assertFalse(Factions.clearOfRoad(new Box("haven", -130, 0, 73, -103, 0, 88), road));
    assertTrue(Factions.clearOfRoad(new Box("haven", 64, 0, 1580, 82, 0, 1599), road));
    assertFalse(Factions.clearOfRoad(new Box("haven", 64, 0, 1579, 82, 0, 1599), road));
    assertTrue(Factions.clearOfRoad(new Box("end", -2, 0, 73, 2, 0, 90), road));
    assertEquals(-16, Factions.chunkMin(-1));
    assertEquals(-32, Factions.chunkMin(-17));
    assertEquals(-16, Factions.chunkMin(-16));
    assertEquals(16, Factions.chunkMin(31));
  }

  @Test
  void shopCapsAndPrices() throws Exception {
    var config = file("config");
    var categories = keys(config, "FACTION_SHOP.BUY");
    assertEquals(12, categories.size());
    int count = 0;
    for (String category : categories) {
      String root = "FACTION_SHOP.BUY." + category;
      var goods = keys(config, root);
      assertTrue(goods.size() <= 36);
      for (String kind : goods) {
        org.bukkit.Material.valueOf(kind);
        int price = config.getInt(root + "." + kind);
        assertTrue(price > config.getInt("FACTION_SHOP.SELL." + kind), kind);
        assertEquals(price * 64, Market.total(price, 64, 64));
        count++;
      }
    }
    assertEquals(260, count);
    assertThrows(Denied.class, () -> Market.total(1, 2, 1));
    assertThrows(Denied.class, () -> Market.total(5, 0, 64));
    assertThrows(Denied.class, () -> Market.total(-1, 32, 64));
    assertThrows(Denied.class, () -> Market.total(Integer.MAX_VALUE, 64, 64));
  }

  @Test
  void staffEntryAndBardMaterials() throws Exception {
    assertTrue(file("plugin").getStringList("commands.staffmode.aliases").contains("staff"));
    var c = file("classes");
    var config = file("config");
    for (String path : List.of("BARD_CLASS.CLICKABLE_ITEMS", "BARD_CLASS.HOLDABLE_ITEMS")) {
      for (String effect : keys(c, path)) {
        String kind = c.getString(path + "." + effect + ".MATERIAL");
        assertTrue(config.getInt("FACTION_SHOP.SUPPLIES." + kind) > 0, kind);
        assertTrue(config.getInt("FACTION_SHOP.BUY.RESOURCES." + kind) > 0, kind);
      }
    }
  }

  @Test
  void harborCollections() throws Exception {
    var config = file("config");
    var used = new java.util.HashSet<String>();
    for (String name : keys(config, "CRATES.TYPES")) {
      var tokens = new java.util.HashSet<String>();
      for (String entry : config.getStringList("CRATES.TYPES." + name + ".REWARDS")) {
        String token = entry.split(" ")[0];
        assertTrue(tokens.add(token));
        if (token.startsWith("@")) used.add(token.substring(1));
      }
    }
    assertTrue(used.containsAll(HarborLoot.catalog.keySet()));
    assertTrue(used.containsAll(Relics.TOKENS));
    assertEquals(29, HarborLoot.catalog.size());
    var old = file("stock-v6").getConfigurationSection("config");
    var y = new YamlConfiguration();
    Warden.leaves(old).forEach(y::set);
    y.set("CRATES.TYPES.forge.REWARDS", List.of("DIAMOND 1 4"));
    assertTrue(Warden.upgrade("config", y, config, old));
    assertEquals(18, y.getStringList("CRATES.TYPES.royal.REWARDS").size());
    assertEquals(List.of("DIAMOND 1 4"), y.getStringList("CRATES.TYPES.forge.REWARDS"));
    assertFalse(Warden.upgrade("config", y, config, old));
  }

  @Test
  void supplyHints() throws Exception {
    for (String key : keys(file("config"), "FACTION_SHOP.SUPPLIES")) {
      if (List.of(
              "GLASS",
              "REDSTONE_BLOCK",
              "PISTON",
              "LEVER",
              "REPEATER",
              "OAK_LOG",
              "STICKY_PISTON",
              "STRING",
              "STONE",
              "STONE_BRICKS")
          .contains(key)) assertNotEquals("Use for faction construction.", Market.builderHint(key));
    }
    assertEquals("Strength", Market.effectName("INCREASE_DAMAGE"));
    assertEquals("Resistance", Market.effectName("DAMAGE_RESISTANCE"));
  }

  @Test
  void reefDoesNotFloodMine() {
    int wet = 0;
    for (int x = -72; x <= 72; x++)
      for (int z = -72; z <= 72; z++) {
        int depth = Citadel.depth(x, z);
        if (depth > 0) wet++;
        if (x >= -32 && x <= -8 && z >= 10 && z <= 48) assertEquals(0, depth, x + "," + z);
        if (Math.abs(x) == 72 || Math.abs(z) == 72) assertEquals(0, depth);
      }
    assertTrue(wet > 3600);
  }

  @Test
  void claimGeometry() {
    Box b = new Box("world", -5, -64, -5, -1, 90, -1);
    assertEquals(25, b.area());
    assertEquals(b, Box.parse(b.encode()));
    Box beside = new Box("world", 0, -60, -5, 4, -60, -1);
    assertTrue(b.adjacent(beside));
    assertFalse(b.overlaps(beside, 0));
    assertTrue(b.overlaps(beside, 1));
    assertFalse(b.adjacent(new Box("world", 0, -60, 0, 5, -60, 5)));
    assertFalse(b.overlaps(new Box("nether", -5, 1, -5, -1, 5, -1), 10));
    assertFalse(b.overlaps(new Box("world", 2, 1, -5, 5, 5, -1), 2));
    assertTrue(b.overlaps(new Box("world", 1, 1, -5, 5, 5, -1), 2));
  }

  private YamlConfiguration file(String name) throws Exception {
    YamlConfiguration cfg = new YamlConfiguration();
    try (var in =
        new InputStreamReader(
            Objects.requireNonNull(getClass().getResourceAsStream("/" + name + ".yml")),
            StandardCharsets.UTF_8)) {
      cfg.load(in);
    }
    return cfg;
  }

  @Test
  void resourcesLoad() throws Exception {
    for (String f :
        List.of(
            "classes",
            "config",
            "kits",
            "uhcf-kits",
            "language",
            "limiters",
            "plugin",
            "scoreboard",
            "tab")) assertFalse(file(f).getKeys(false).isEmpty());
    assertEquals("Warden", file("plugin").getString("name"));
    assertEquals(78, keys(file("plugin"), "commands").size());
  }

  @ParameterizedTest
  @ValueSource(strings = {"JSON", "YAML"})
  void roundTrip(String mode, @org.junit.jupiter.api.io.TempDir java.nio.file.Path root)
      throws Exception {
    var options = new YamlConfiguration();
    options.set("DATASTORE", mode);
    var data = new YamlConfiguration();
    data.set("players.a.balance", 155);
    data.set("players.a.ban", 2700000000L);
    data.set("players.a.name", "01234");
    data.set("teams.road.dtr", 1.1);
    data.set("teams.road.claims", List.of("1,2,3,4,5,6,world"));
    data.set("names.test", "a");
    try (Storage storage = new Storage(root, options)) {
      storage.write(data.saveToString());
      YamlConfiguration result = new YamlConfiguration();
      storage.load(result);
      assertEquals(data.getInt("players.a.balance"), result.getInt("players.a.balance"));
      assertEquals(2700000000L, result.getLong("players.a.ban"));
      assertEquals("01234", result.getString("players.a.name"));
      assertEquals(
          data.getStringList("teams.road.claims"), result.getStringList("teams.road.claims"));
      assertEquals(1.1, result.getDouble("teams.road.dtr"));
      storage.write(data.saveToString());
      assertTrue(
          java.nio.file.Files.exists(
              root.resolve(mode.equals("JSON") ? "state.json.bak" : "state.yml.bak")));
    }
  }

  @Test
  void nextEvent() {
    var now = java.time.ZonedDateTime.parse("2026-01-03T11:00:00Z");
    assertEquals(now.plusDays(1), Events.next(now, "DAILY", "11:00"));
    assertEquals(now.plusDays(7), Events.next(now, "SATURDAY", "11:00"));
    assertEquals(now.plusMinutes(5), Events.next(now, "SATURDAY", "11:05"));
  }

  @Test
  void kits() throws Exception {
    assertEquals("SPLASH_POTION STRONG_HEALING", file("items").getString("373:16421"));
    assertEquals("ENCHANTED_GOLDEN_APPLE", file("items").getString("gapple"));
    var kits = file("kits");
    assertEquals(
        Set.of("archer", "bard", "builder", "diamond", "king", "rogue", "starter"),
        kits.getKeys(false));
    for (String n : kits.getKeys(false))
      for (String slot : keys(kits, n + ".slots")) {
        assertTrue(Integer.parseInt(slot) < 41);
        assertTrue(kits.getInt(n + ".slots." + slot + ".amount") >= 1);
      }
    assertEquals(64, kits.getInt("starter.slots.8.amount"));
    assertEquals("STRONG_HEALING", kits.getString("archer.slots.3.potion"));
  }

  @Test
  void timerFormat() {
    assertEquals("0.1s", Social.countdown(1));
    assertEquals("14.2s", Social.countdown(14200));
  }

  @Test
  void previewChunkEdges() {
    for (int n : new int[] {-33, -32, -17, -16, -1, 0, 15, 16}) assertTrue(Preview.seam(n));
    for (int n : new int[] {-31, -2, 1, 14, 17}) assertFalse(Preview.seam(n));
  }

  @Test
  void legacyWeaponDamage() {
    assertEquals(8, Fighting.weapon("DIAMOND_SWORD"));
    assertEquals(7, Fighting.weapon("IRON_SWORD"));
    assertEquals(6, Fighting.weapon("STONE_SWORD"));
    assertEquals(5, Fighting.weapon("GOLDEN_SWORD"));
    assertEquals(7, Fighting.weapon("DIAMOND_AXE"));
    assertEquals(1, Fighting.weapon("AIR"));
  }

  @Test
  void rulesAndStore() throws Exception {
    var c = file("config");
    assertEquals("FREE", c.getString("STORE.MODE"));
    assertTrue(c.getBoolean("FRONTIER.ENABLED"));
    assertTrue(c.getBoolean("DUELS.ENABLED"));
    assertTrue(c.getBoolean("UHCF.DISABLE_NATURAL_REGEN"));
    assertEquals("MODERN", c.getString("COMBAT_STYLE"));
    for (String n : keys(c, "RANKS")) {
      String k = "RANKS." + n + ".";
      assertTrue(c.getInt(k + "ROWS") > c.getInt("STORAGE.ROWS"));
      assertTrue(keys(c, "CRATES.TYPES").contains(c.getString(k + "KEY")));
      assertFalse(c.getStringList(k + "KIT").isEmpty());
    }
  }

  @Test
  void mineVolume() {
    assertEquals(200, Mines.volume(new Box("world", -5, 5, 0, 4, 6, 9)));
    assertThrows(Denied.class, () -> Mines.volume(new Box("world", 0, -64, 0, 300, 200, 300)));
  }

  @Test
  void commandSurface() throws Exception {
    var p = file("plugin");
    var names = new java.util.HashSet<String>();
    for (String n : keys(p, "commands")) {
      assertTrue(names.add(n));
      for (String a : p.getStringList("commands." + n + ".aliases")) assertTrue(names.add(a));
    }
    assertTrue(
        java.util.Collections.disjoint(
            names,
            List.of(
                "setspawn",
                "message",
                "msg",
                "ec",
                "enderchest",
                "kit",
                "kits",
                "balance",
                "eco",
                "pay",
                "feed",
                "heal",
                "vanish",
                "tp",
                "teleport",
                "item",
                "give",
                "fly",
                "god",
                "speed",
                "repair",
                "helpop",
                "broadcast",
                "workbench")));
  }

  @Test
  void relicBooksOnlyBindCompatibleWeapons() {
    assertTrue(Relics.accepts("POISON", org.bukkit.Material.IRON_SWORD));
    assertTrue(Relics.accepts("POISON", org.bukkit.Material.DIAMOND_AXE));
    assertFalse(Relics.accepts("POISON", org.bukkit.Material.DIAMOND_PICKAXE));
    assertTrue(Relics.accepts("TRIPLE_SHOT", org.bukkit.Material.BOW));
    assertFalse(Relics.accepts("TRIPLE_SHOT", org.bukkit.Material.CROSSBOW));
  }

  @Test
  void borderedShopPages() {
    for (int count = 1; count <= 28; count++) {
      var slots = new java.util.HashSet<Integer>();
      int rows = (count + 6) / 7 + 2;
      for (int i = 0; i < count; i++) {
        int slot = Panel.centered(i, count);
        assertTrue(slots.add(slot));
        assertTrue(slot % 9 >= 1 && slot % 9 <= 7 && slot / 9 > 0 && slot / 9 < rows - 1);
      }
    }
  }

  @Test
  void islandHasSmoothCombatTerrain() {
    int max = 0;
    for (int x = -88; x <= 88; x++)
      for (int z = -88; z <= 88; z++) {
        int h = Realm.reachHeight(x, z);
        max = Math.max(h, max);
        if (Math.hypot(x, z) < 19 || Math.hypot(Math.abs(x) - 50, Math.abs(z) - 50) < 9)
          assertEquals(0, h);
        assertTrue(Math.abs(Realm.reachHeight(x + 1, z) - h) <= 1);
        assertTrue(Math.abs(Realm.reachHeight(x, z + 1) - h) <= 1);
      }
    assertTrue(max > 4);
  }

  @Test
  void claimFunding() {
    assertFalse(Factions.personalCharge(128, 128, 1000));
    assertTrue(Factions.personalCharge(128, 127, 128));
    assertThrows(Base.Denied.class, () -> Factions.personalCharge(128, 100, 100));
    assertThrows(Base.Denied.class, () -> Factions.personalCharge(128, 0, 127.99));
    assertThrows(Base.Denied.class, () -> Factions.personalCharge(-1, 500, 500));
  }

  @Test
  void protectedLandmarks() {
    assertTrue(EndBuilds.reserve(Realm.E, 0));
    assertTrue(EndBuilds.reserve(Realm.E, 15));
    assertTrue(EndBuilds.reserve(Realm.E - 50, -50));
    assertTrue(EndBuilds.reserve(Realm.E + 50, 50));
    assertFalse(EndBuilds.reserve(Realm.E + 14, 0));
    assertFalse(EndBuilds.reserve(Realm.E - 35, 40));
  }

  @Test
  void coastlines() {
    int huts = 0, bare = 0;
    for (int a = -6; a <= 6; a++)
      for (int b = -6; b <= 6; b++) {
        var site = Cove.site(a * Cove.GRID + 140, b * Cove.GRID + 144);
        if (site == null) continue;
        if (site.style() % 2 == 0) huts++;
        else bare++;
        assertEquals(site, Cove.site(site.x() - 16, site.z() + 16));
        for (int x = -18; x <= 18; x++)
          for (int z = -18; z <= 18; z++) {
            int i = x + site.x(), j = z + site.z();
            if (site.radius(i, j) <= 18) assertEquals(site.level(), Vale.height(i, j));
          }
      }
    assertTrue(huts >= 10 && bare >= 10);
  }

  @Test
  void auctionLimits() {
    assertEquals(125, Auctions.price("125", 1, 1000));
    for (String bad : List.of("0", "-1", "1.5", "1e3", "1001", "9999999999", "+2", "NaN"))
      assertThrows(Denied.class, () -> Auctions.price(bad, 1, 1000));
    assertEquals(5, Auctions.payout(15, 1000, 994.25));
    assertEquals(0, Auctions.payout(15, 1000, 1000));
    assertEquals(15, Auctions.payout(15, 1000, 50));
    assertEquals(1000, Auctions.payout(Long.MAX_VALUE, 1000, 0));
  }

  @Test
  void singleScreenCrates() {
    for (int count = 1; count <= 45; count++) {
      int rows = Rewards.previewRows(count);
      var slots = new java.util.HashSet<Integer>();
      for (int i = 0; i < count; i++) {
        int slot = Rewards.previewSlot(i, count);
        assertTrue(slots.add(slot));
        assertTrue(slot >= 0 && slot < 9 * (rows - 1));
        if (count <= 28) assertTrue(slot >= 10 && slot % 9 != 0 && slot % 9 != 8);
      }
    }
    assertEquals(5, Rewards.previewRows(18));
  }

  @Test
  void splitCabin() {
    var site = Cove.site(176, 1030);
    assertNotNull(site);
    assertEquals(176, site.x());
    assertEquals(1030, site.z());
    assertEquals(0, site.style() % 2);
    for (int x = 174; x <= 180; x++)
      for (int z = 1039; z <= 1046; z++)
        assertEquals(site, Cove.site((x & ~15) + 8, (z & ~15) + 8));
  }

  @Test
  void rushAndOutlineSettings() throws Exception {
    var config = file("config");
    assertEquals(30, config.getInt("CLAIM_PREVIEW.SHOW_SECONDS"));
    assertEquals(90, config.getInt("CLAIM_PREVIEW.SECONDS"));
    assertEquals(145, Realm.efficiencyBonus(config.getInt("FRONTIER.RUSH_EFFICIENCY")));
  }

  @Test
  void crateSignatures() throws Exception {
    var c = file("config");
    var layouts = new java.util.HashSet<List<Integer>>();
    var particles = new java.util.HashSet<String>();
    var sounds = new java.util.HashSet<String>();
    for (var style : CrateStyle.values()) {
      assertEquals(style.name(), c.getString("CRATES.TYPES." + style.type + ".STYLE"));
      assertTrue(layouts.add(style.slots(18)));
      assertTrue(particles.add(style.particle.name()));
      assertTrue(sounds.add(style.sound));
      for (int n = 1; n <= 45; n++) {
        var slots = style.slots(n);
        assertEquals(n, slots.size());
        assertEquals(n, new java.util.HashSet<>(slots).size());
        for (int slot : slots) {
          assertTrue(slot >= 0 && slot < 9 * (style.rows(n) - 1));
          if (n <= 28) assertTrue(slot >= 10 && slot % 9 != 0 && slot % 9 != 8);
        }
      }
      for (int time = 0; time < 240; time++)
        for (int i = 0; i < 4; i++) {
          var point = style.point(time, i);
          assertTrue(Math.hypot(point.x(), point.z()) < 1.01);
          assertTrue(point.y() < .76 && point.y() > -.3);
        }
    }
  }

  @Test
  void aboutAndDiscovery() throws Exception {
    var y = file("plugin");
    assertEquals("OofJoa", y.getString("author"));
    assertEquals(Updates.REPO, y.getString("website"));
    for (String cmd :
        List.of(
            "/pl",
            "/plugins",
            "/about Warden",
            "/BUKKIT:VER Essentials",
            "/paper:plugins",
            "/version",
            "/icanhasbukkit")) assertTrue(Social.discovery(cmd));
    assertFalse(Social.discovery("/f show"));
    assertFalse(Social.discovery("/warp pl"));
  }

  static String release(String tag, boolean beta, boolean draft) {
    return """
    {"tag_name":"%s","draft":%s,"prerelease":%s,"assets":[{"name":"Warden.jar","size":1000,"state":"uploaded","digest":"sha256:%s"}]}
    """
        .formatted(tag, draft, beta, "a".repeat(64));
  }

  @Test
  void releaseOrder() {
    String json =
        "["
            + String.join(
                ",",
                release("v1.2.0-beta.9", true, false),
                release("v1.2.0-beta.10", true, false),
                release("v1.1.9", false, false),
                release("v2.0.0", false, true),
                release("main", false, false))
            + "]";
    assertEquals("v1.2.0-beta.10", Updates.latest(json, "1.2.0-beta.9", true).tag());
    assertNull(Updates.latest(json, "1.2.0-beta.9", false));
    assertNull(Updates.latest(json, "1.2.0", true));
    assertEquals(
        "v1.2.0",
        Updates.latest("[" + release("v1.2.0", false, false) + "]", "1.2.0-beta.10", false).tag());
    assertNull(Updates.latest(json.replace("sha256:", "other:"), "1.0.0", true));
  }

  @Test
  void refuseInvalidJar(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
    byte[] bad = "bad".getBytes();
    var wrong =
        new Updates.Release("v1.2.0", Updates.Version.parse("1.2.0"), bad.length, "0".repeat(64));
    assertThrows(java.io.IOException.class, () -> Updates.stage(wrong, bad, dir));
    var corrupt =
        new Updates.Release(
            "v1.2.0",
            wrong.version(),
            bad.length,
            java.util.HexFormat.of()
                .formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bad)));
    assertThrows(java.io.IOException.class, () -> Updates.stage(corrupt, bad, dir));
    try (var files = java.nio.file.Files.list(dir)) {
      assertEquals(0, files.count());
    }
  }

  @Test
  void motdAlignment() throws Exception {
    var config = file("config");
    assertTrue(config.getBoolean("MOTD.ENABLED"));
    for (String mode : List.of("UHCF", "HCF")) {
      for (String key : List.of("MOTD.TITLE", "MOTD.SUBTITLE")) {
        String rendered =
            ServerMotd.render(config.getString(key), mode, "Map 1", "play.snsy.cloud");
        assertFalse(rendered.contains("<"));
        assertTrue(rendered.contains(key.endsWith(".TITLE") ? mode : "play.snsy.cloud"));
        String row = ServerMotd.center(rendered);
        assertTrue(row.endsWith(rendered));
        int left = (row.length() - rendered.length()) * 4;
        int right = ServerMotd.WIDTH - Social.pixels(row);
        assertTrue(Math.abs(left - right) <= 4);
      }
    }
  }

  @Test
  void motdFontAndBounds() {
    assertEquals(7, Social.pixels("iM"));
    assertEquals(9, Social.pixels("§liM"));
    assertEquals(8, Social.pixels("§li§rM"));
    assertEquals(2, Social.pixels("•"));
    assertEquals("", ServerMotd.center("§r"));
    assertTrue(ServerMotd.center("iiii").length() > ServerMotd.center("MMMM").length());
    var longLine = ServerMotd.render("&l" + "W".repeat(150), "UHCF", "", "");
    assertTrue(Social.pixels(longLine) <= ServerMotd.WIDTH - 4);
    assertEquals("a b", ServerMotd.render("a\nb", "", "", ""));
  }
}
