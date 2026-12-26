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
        List.of("classes", "config", "kits", "language", "limiters", "plugin", "scoreboard", "tab"))
      assertFalse(file(f).getKeys(false).isEmpty());
    assertEquals("Warden", file("plugin").getString("name"));
    assertEquals(117, keys(file("plugin"), "commands").size());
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
    assertEquals(32, kits.getInt("starter.slots.0.amount"));
    assertEquals("STRONG_HEALING", kits.getString("archer.slots.3.potion"));
  }
}
