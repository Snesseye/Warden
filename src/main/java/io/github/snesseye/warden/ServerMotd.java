package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;

import org.bukkit.ChatColor;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.server.ServerListPingEvent;

/** Prepare both lines on the server thread. A ping may arrive on a network thread. */
final class ServerMotd implements Listener {
  static final int WIDTH = 256;

  record Display(boolean enabled, String top, String bottom, String message) {}

  private volatile Display display = new Display(false, "", "", "");

  Display current() {
    return display;
  }

  void refresh(Warden w) {
    var cfg = w.file("config");
    var board = w.file("scoreboard");
    String mode = w.uhcf() ? "UHCF" : "HCF";
    String map = board.getString("MAP", "");
    String ip = ChatColor.stripColor(color(board.getString("SCOREBOARD_FOOTER.PLACEHOLDER", "")));
    String first = render(cfg.getString("MOTD.TITLE", ""), mode, map, ip);
    String second = render(cfg.getString("MOTD.SUBTITLE", ""), mode, map, ip);
    display =
        new Display(
            cfg.getBoolean("MOTD.ENABLED"), first, second, center(first) + "\n§r" + center(second));
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void ping(ServerListPingEvent event) {
    Display view = display;
    if (view.enabled) event.setMotd(view.message);
  }

  static String render(String template, String mode, String map, String ip) {
    String text =
        color(
            template
                .replace("<mode>", mode)
                .replace("<map>", map)
                .replace("<ip>", ip)
                .replace('\n', ' ')
                .replace('\r', ' ')
                .strip());
    // Clip only at complete code points and keep formatting codes together.
    StringBuilder line = new StringBuilder();
    for (int i = 0; i < text.length() && line.length() < 256; ) {
      int c = text.codePointAt(i);
      i += Character.charCount(c);
      if (c == '§') {
        if (i < text.length()) line.append('§').append(text.charAt(i++));
        continue;
      }
      int last = line.length();
      line.appendCodePoint(c);
      if (Social.pixels(line.toString()) > WIDTH - 4) {
        line.setLength(last);
        break;
      }
    }
    return line.toString().stripTrailing();
  }

  static String center(String line) {
    // Each leading space advances four pixels. Round to the closest half-gap.
    int width = Social.pixels(line);
    if (width == 0) return "";
    return " ".repeat(Math.max(0, (WIDTH - width + 4) / 8)) + line;
  }
}
