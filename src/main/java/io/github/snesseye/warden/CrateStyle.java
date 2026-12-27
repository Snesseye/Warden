package io.github.snesseye.warden;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;

/** Four rows of seven inside a glass frame. The bottom row is reserved for controls. */
enum CrateStyle {
  TIDE(
      "basic",
      Particle.SPLASH,
      0x37e8dc,
      "block.conduit.activate",
      "..###..",
      ".#####.",
      "#######",
      "..###.."),
  RIFT(
      "rare",
      Particle.ELECTRIC_SPARK,
      0x68bbff,
      "block.respawn_anchor.charge",
      ".#####.",
      "##...##",
      "##...##",
      ".#####."),
  ANVIL(
      "forge",
      Particle.SMALL_FLAME,
      0xff682f,
      "block.anvil.use",
      "#######",
      "..###..",
      "..###..",
      ".#####."),
  VORTEX(
      "mystic",
      Particle.REVERSE_PORTAL,
      0xd78aff,
      "block.amethyst_block.chime",
      "###.###",
      "#.....#",
      "##.#.##",
      ".#####."),
  CROWN(
      "royal",
      Particle.END_ROD,
      0xffcc37,
      "block.beacon.activate",
      "#..#..#",
      "##.#.##",
      ".#####.",
      ".#####.");

  static final List<String> choices = Arrays.stream(values()).map(Enum::name).toList();
  final String type, sound;
  final Particle particle;
  final int rgb;
  final List<Integer> pattern;

  CrateStyle(String type, Particle particle, int rgb, String sound, String... rows) {
    this.type = type;
    this.particle = particle;
    this.rgb = rgb;
    this.sound = sound;
    List<Integer> mask = new ArrayList<>();
    for (int r = 0; r < 4; r++)
      for (int col = 0; col < 7; col++) if (rows[r].charAt(col) == '#') mask.add(10 + 9 * r + col);
    if (mask.size() != 18) throw new IllegalStateException(type);
    pattern = List.copyOf(mask);
  }

  static CrateStyle of(String type, String setting) {
    if (setting != null)
      for (var style : values()) if (style.name().equalsIgnoreCase(setting)) return style;
    for (var style : values()) if (style.type.equals(type)) return style;
    return values()[Math.floorMod(type.hashCode(), values().length)];
  }

  int rows(int count) {
    return count >= 15 && count <= 28 ? 6 : Rewards.previewRows(count);
  }

  List<Integer> slots(int count) {
    if (count < 15 || count > 28)
      return java.util.stream.IntStream.range(0, count)
          .map(i -> Rewards.previewSlot(i, count))
          .boxed()
          .toList();
    List<Integer> result = new ArrayList<>(pattern);
    if (count < 18) {
      // Remove symmetric pairs before single centerline slots.
      if (count <= 16)
        for (int slot : pattern)
          if (slot % 9 < 4 && result.contains(slot + 8 - 2 * (slot % 9))) {
            result.remove(Integer.valueOf(slot));
            result.remove(Integer.valueOf(slot + 8 - 2 * (slot % 9)));
            break;
          }
      if (result.size() > count) {
        int mid =
            result.stream()
                .filter(s -> s % 9 == 4)
                .findFirst()
                .orElse(result.get(result.size() - 1));
        result.remove(Integer.valueOf(mid));
      }
    }
    for (int col : new int[] {4, 3, 5, 2, 6, 1, 7})
      for (int row : new int[] {2, 3, 1, 4}) {
        int slot = 9 * row + col;
        if (result.size() < count && !result.contains(slot)) result.add(slot);
      }
    Collections.sort(result);
    return result;
  }

  record Point(double x, double y, double z) {}

  Point point(double time, int i) {
    double phase = time * .24, angle = phase + i * Math.PI / 2;
    double radius = .81, height = .20;
    switch (this) {
      case TIDE -> {
        radius = .78 + .10 * Math.sin(phase * 2 + i);
        height += .14 * Math.sin(3 * angle - phase);
      }
      case RIFT -> {
        angle = -phase * 1.5 + i * Math.PI / 2;
        height += .24 * Math.cos(angle);
      }
      case ANVIL -> {
        double rise = ((time + 3 * i) % 12) / 12;
        radius = .77 + .13 * rise;
        height = -.19 + .89 * rise;
        angle = Math.PI * (.25 + i * .5) + .1 * Math.sin(phase);
      }
      case VORTEX -> {
        angle = phase * 1.6 + i * Math.PI;
        double rise = ((time + 6 * (i / 2)) % 12) / 12;
        height = -.21 + .87 * rise;
        radius = .92 - .24 * rise;
      }
      case CROWN -> {
        angle = phase * .5 + i * Math.PI / 2;
        height = .21 + .38 * Math.pow(Math.max(0, Math.cos(5 * angle)), 2);
      }
    }
    return new Point(radius * Math.cos(angle), height, radius * Math.sin(angle));
  }

  void ambient(Location center, int frame) {
    for (int i = 0; i < 4; i++) {
      Point pt = point(frame, i);
      Location at = center.clone().add(pt.x, pt.y, pt.z);
      if (i % 2 == 0) center.getWorld().spawnParticle(particle, at, 1, 0, 0, 0, .006);
      else
        center
            .getWorld()
            .spawnParticle(
                Particle.DUST,
                at,
                1,
                0,
                0,
                0,
                0,
                new Particle.DustOptions(Color.fromRGB(rgb), .83f));
    }
  }

  void award(Warden plugin, Player p, Location source, boolean particles, boolean sounds) {
    if (sounds) p.playSound(p.getLocation(), sound, .55f, this == ANVIL ? 1.55f : 1.15f);
    if (!particles) return;
    for (int frame = 0; frame < 6; frame++) {
      int f = frame;
      Bukkit.getScheduler()
          .runTaskLater(
              plugin,
              () -> {
                if (!p.isOnline()
                    || p.getWorld() != source.getWorld()
                    || p.getLocation().distanceSquared(source) > 256) return;
                for (int i = 0; i < 10; i++) {
                  double a = i * Math.PI / 5 + f * .14;
                  double radius = .45 + f * .16;
                  double y =
                      switch (this) {
                        case TIDE -> .15 + .13 * Math.sin(2 * a + f);
                        case RIFT -> .22 + .46 * Math.cos(a);
                        case ANVIL -> f * .24 - .025 * f * f;
                        case VORTEX -> .08 * f + .26 * Math.sin(3 * a);
                        case CROWN -> .15 + .06 * f + .44 * (i % 2);
                      };
                  var at = source.clone().add(radius * Math.cos(a), y, radius * Math.sin(a));
                  p.spawnParticle(particle, at, 1, 0, 0, 0, .025);
                  if (i % 2 == 0)
                    p.spawnParticle(
                        Particle.DUST,
                        at,
                        1,
                        0,
                        0,
                        0,
                        0,
                        new Particle.DustOptions(Color.fromRGB(rgb), 1.1f));
                }
              },
              1 + 2L * frame);
    }
  }
}
