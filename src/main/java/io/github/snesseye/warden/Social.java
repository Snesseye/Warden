package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

final class Social extends Base {
  final Map<String, Scoreboard> boards = new HashMap<>();
  final Map<String, Set<String>> hidden = new HashMap<>();

  final Staff controls;

  Social(Warden w) {
    super(w);
    controls = new Staff(w);
  }

  void staffMsg(String msg) {
    Bukkit.getConsoleSender().sendMessage(color(msg));
    for (Player p : Bukkit.getOnlinePlayers()) if (staff(p)) say(p, "Chat", msg);
  }

  boolean modding(Player p) {
    return d.getBoolean(user(p) + "mod");
  }

  void join(Player p) {
    if (modding(p)) restore(p);
    if (!staff(p)) {
      for (String k : List.of("vanish", "staffchat", "chatspy", "socialspy"))
        d.set(user(p) + k, null);
    }
    if (staff(p)) staffMsg("&a+ " + p.getName());
    visibility();
  }

  void quit(Player p) {
    if (modding(p)) restore(p);
    if (staff(p)) staffMsg("&c- " + p.getName());
    boards.remove(id(p));
    hidden.remove(id(p));
    for (var set : hidden.values()) set.remove(id(p));
  }

  void close() {
    for (Player p : Bukkit.getOnlinePlayers()) {
      if (modding(p)) restore(p);
      if (boards.containsKey(id(p)))
        p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
      p.setPlayerListHeaderFooter("", "");
      for (Player q : Bukkit.getOnlinePlayers()) p.showPlayer(w, q);
    }
  }

  void visibility() {
    for (Player p : Bukkit.getOnlinePlayers()) {
      Set<String> before = hidden.computeIfAbsent(id(p), k -> new HashSet<>());
      String u = user(p);
      for (Player q : Bukkit.getOnlinePlayers()) {
        if (q == p) continue;
        boolean hide =
            !staff(p) && d.getBoolean(user(q) + "vanish")
                || staff(q) && d.getBoolean(u + "hidestaff")
                || left("sotw") > 0
                    && on("SOTW_TIMER.HIDE_PLAYERS")
                    && safe(p.getLocation())
                    && d.getBoolean(u + "hideSotw")
                    && !team(p, q);
        if (hide && before.add(id(q))) p.hidePlayer(w, q);
        else if (!hide && before.remove(id(q))) p.showPlayer(w, q);
      }
    }
  }

  void restore(Player p) {
    String u = user(p);
    // Recover snapshots left by an interrupted pre-Haven moderation session.
    if (!d.getBoolean(u + "observe")) p.getInventory().setContents(w.items.read(u + "before", 41));
    d.set(u + "observe", null);
    p.setAllowFlight(d.getBoolean(u + "flight"));
    d.set(u + "vanish", d.getBoolean(u + "oldVanish"));
    d.set(u + "mod", null);
    d.set(u + "before", null);
    visibility();
  }

  void mod(Player p) {
    check(
        !tagged(p) && p.getItemOnCursor().getType().isAir(),
        "Leave combat and clear your cursor first.");
    check(!w.duels.playing(p), "Exit your duel first.");
    if (modding(p)) {
      restore(p);
      return;
    }
    String u = user(p);
    w.preview.discard(p);
    d.set(u + "observe", true);
    d.set(u + "flight", p.getAllowFlight());
    d.set(u + "oldVanish", d.getBoolean(u + "vanish"));
    d.set(u + "vanish", true);
    d.set(u + "mod", true);
    w.save();
    p.setAllowFlight(true);
    visibility();
  }

  void freeze(Player p) {
    boolean yes = flip(user(p) + "frozen");
    say(p, "Chat", yes ? lang("FROZEN") : "Unfrozen.");
    staffMsg(p.getName() + " frozen • " + yes);
  }

  @EventHandler(priority = EventPriority.LOWEST)
  void interact(PlayerInteractEntityEvent e) {
    if (locked(e.getPlayer())) e.setCancelled(true);
  }

  @EventHandler
  void pickup(org.bukkit.event.entity.EntityPickupItemEvent e) {
    if (e.getEntity() instanceof Player p && locked(p)) e.setCancelled(true);
  }

  boolean locked(Player p) {
    return modding(p) || d.getBoolean(user(p) + "frozen");
  }

  @EventHandler
  void click(InventoryClickEvent e) {
    if (e.getWhoClicked() instanceof Player p && locked(p)) e.setCancelled(true);
  }

  @EventHandler
  void drag(InventoryDragEvent e) {
    if (e.getWhoClicked() instanceof Player p && locked(p)) e.setCancelled(true);
  }

  @EventHandler
  void drop(PlayerDropItemEvent e) {
    if (locked(e.getPlayer())
        || on("KITMAP_MODE.ENABLED")
            && on("KITMAP_MODE.DISABLE_ITEM_DROP_IN_SAFEZONE")
            && safe(e.getPlayer().getLocation())) e.setCancelled(true);
  }

  @EventHandler
  void swaps(PlayerSwapHandItemsEvent e) {
    if (locked(e.getPlayer())) e.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  void chat(AsyncPlayerChatEvent e) {
    e.setCancelled(true);
    Player p = e.getPlayer();
    String text = e.getMessage();
    Set<Player> recipients = new HashSet<>(e.getRecipients());
    Bukkit.getScheduler()
        .runTask(
            w,
            () -> {
              if (!p.isOnline()) return;
              String u = user(p), mode = d.getString(u + "chat", ""), t = party(p);
              if (staff(p) && d.getBoolean(u + "staffchat")) {
                staffMsg("&b[Staff] " + p.getName() + " &f" + text);
                return;
              }
              if (!mode.isEmpty() && !t.isEmpty()) {
                for (Player q : recipients)
                  if (team(q, p)
                      || mode.equals("ally") && w.teams.allied(t, party(q))
                      || staff(q) && d.getBoolean(user(q) + "chatspy"))
                    say(q, "Chat", "&a[" + mode + "] " + p.getName() + " &f" + text);
                return;
              }
              if (!staff(p) && (d.getBoolean("muted") || left(u + "delay") > 0)) {
                say(p, "Chat", "Chat is muted or on cooldown.");
                return;
              }
              timer(u + "delay", d.getInt("slow"));
              String fmt =
                  on("CHAT_FORMAT.ENABLED")
                      ? w.getConfig()
                          .getString(
                              "CHAT_FORMAT." + (t.isEmpty() ? "FORMAT" : "FORMAT_WITH_FACTION"))
                      : "<displayName> &7› ";
              String msg =
                  color(
                          fmt.replace("<displayName>", w.store.badge(p) + "&f" + p.getName())
                              .replace("<faction>", w.teams.display(t)))
                      + text;
              for (Player q : recipients)
                if (!d.getBoolean(user(q) + "off.chat")
                    && !d.getStringList(user(q) + "ignore").contains(id(p))) q.sendMessage(msg);
              Bukkit.getConsoleSender().sendMessage(msg);
            });
  }

  static boolean fullInfo(CommandSender s) {
    return admin(s) || s.hasPermission("warden.about");
  }

  static boolean discovery(String command) {
    String key = low(command.trim()).split("\\s+", 2)[0].replaceFirst("^/+", "");
    return Set.of("pl", "plugins", "about", "version", "ver", "icanhasbukkit")
        .contains(key.substring(key.lastIndexOf(':') + 1));
  }

  void about(CommandSender s) {
    direct(s, "&c&l" + w.getName() + " &f" + w.getDescription().getVersion());
    if (fullInfo(s)) {
      direct(s, "&7Author &f" + String.join(", ", w.getDescription().getAuthors()));
      direct(s, "&b&n" + Updates.REPO);
    }
  }

  @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
  void infoCommand(PlayerCommandPreprocessEvent e) {
    if (!discovery(e.getMessage())) return;
    boolean full = fullInfo(e.getPlayer());
    String[] words = low(e.getMessage().trim()).split("\\s+", 3);
    String root = words[0].substring(words[0].lastIndexOf(':') + 1).replace("/", "");
    if (full
        && !(root.equals("about") && words.length == 1
            || Set.of("about", "version", "ver").contains(root)
                && words.length > 1
                && words[1].equals("warden"))) return;
    e.setCancelled(true);
    about(e.getPlayer());
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  void infoComplete(org.bukkit.event.server.TabCompleteEvent e) {
    if (!fullInfo(e.getSender()) && discovery(e.getBuffer())) e.setCompletions(List.of());
  }

  @EventHandler
  void suggestions(org.bukkit.event.player.PlayerCommandSendEvent e) {
    if (!fullInfo(e.getPlayer())) e.getCommands().removeIf(n -> n.contains(":"));
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  void preprocess(PlayerCommandPreprocessEvent e) {
    Player p = e.getPlayer();
    String cmd = low(e.getMessage().trim()).split(" ")[0];
    if (p.hasPermission("warden.bypass") || fullInfo(p) && discovery(e.getMessage())) return;
    String bare = cmd.substring(cmd.lastIndexOf(':') + 1).replace("/", "");
    boolean blocked =
        on("BLOCKED_COMMANDS.DISABLE_COLON") && cmd.contains(":")
            || w.getConfig().getStringList("BLOCKED_COMMANDS.COMMANDS").contains(cmd)
            || tagged(p)
                && w.getConfig().getStringList("COMBAT_TAG.DISABLED_COMMANDS").contains(cmd)
            || d.getBoolean(user(p) + "frozen")
                && !Set.of("request", "helpop", "msg", "message", "r", "reply", "tell", "report")
                    .contains(bare);
    if (blocked) {
      e.setCancelled(true);
      say(p, "Chat", "Command unavailable.");
    }
  }

  static String countdown(long ms) {
    long tenth = Math.max(0, (ms + 99) / 100);
    if (tenth >= 6000) return fmt((ms + 999) / 1000);
    return (tenth / 10) + "." + (tenth % 10) + "s";
  }

  void timerLine(List<String> rows, String key, long ms) {
    if (ms <= 0) return;
    String label = w.file("scoreboard").getString("LABELS." + key, "&b&l" + key);
    rows.add(
        "  "
            + label
            + "&r"
            + label.substring(0, label.startsWith("&") && label.length() > 1 ? 2 : 0)
            + ": &f"
            + countdown(ms));
  }

  List<String> lines(Player p, org.bukkit.configuration.file.YamlConfiguration cfg) {
    String u = user(p), t = party(p);
    List<String> body = new ArrayList<>(), timers = new ArrayList<>(), events = new ArrayList<>();
    if (w.duels.playing(p)) {
      body.add("&c&lDuel &8» &f" + w.duels.other(p).getName());
      body.add("&7HP &f" + Math.ceil(w.duels.other(p).getHealth()));
    } else if (modding(p) || staff(p) && d.getBoolean(u + "staffscoreboard")) {
      body.add("&7» &c&lStaff");
      body.add("  &cVisibility: &f" + (d.getBoolean(u + "vanish") ? "Hidden" : "Visible"));
      body.add("  &cOnline: &f" + Bukkit.getOnlinePlayers().size());
    }
    for (String name : List.of("combat", "pearl", "pvp", "archer", "apple", "gapple", "warm")) {
      if (name.equals("apple") && !on("GOLDEN_APPLE.NORMAL.ON_SCOREBOARD")
          || name.equals("gapple") && !on("GOLDEN_APPLE.ENCHANTED.ON_SCOREBOARD")) continue;
      timerLine(timers, name, millis(u + (name.equals("apple") ? w.combat.appleTimer() : name)));
    }
    Combat.Pending wait = w.combat.waiting.get(id(p));
    if (wait != null) timerLine(timers, wait.type(), wait.until() - System.currentTimeMillis());
    for (String field : List.of("sotw", "eotw", "reboot", "sale", "keysale"))
      timerLine(timers, field, millis(field));
    timerLine(events, "envoy", millis("airdrop.until"));
    if (d.getBoolean("endgame")) events.add("  &4&lEOTW");
    if (d.contains("king.id")) events.add("  &dKing: &f" + d.getString("king.name"));
    if (d.getBoolean("dtc.running")) events.add("  &bDTC: &f" + d.getInt("dtc.left"));
    if (d.getBoolean("conquest.running"))
      events.add("  &bConquest: &f" + d.getInt("conquest.scores." + t));
    for (String n : keys("koths"))
      if (d.getBoolean("koths." + n + ".running")) {
        long ms = millis("koths." + n + ".cap.until");
        events.add("  &b&l" + n + "&b: &a" + (ms > 0 ? countdown(ms) : "Open"));
      }
    group(body, cfg.getString("HEADERS.EVENTS"), events);
    group(body, cfg.getString("HEADERS.TIMERS"), timers);
    String role = w.items.role(p);
    if (!role.isEmpty()) {
      List<String> buffs = new ArrayList<>();
      if (role.equals("BARD")) buffs.add("  &bEnergy: &f" + w.items.energy.getOrDefault(id(p), 0));
      if (role.equals("MINER")) buffs.add("  &bDiamonds: &f" + d.getInt(u + "diamonds"));
      timerLine(buffs, "ability", millis(u + "ability"));
      if (buffs.isEmpty()) buffs.add("  &aReady");
      group(
          body,
          cfg.getString("HEADERS.CLASS")
              .replace("<class>", role.charAt(0) + low(role.substring(1))),
          buffs);
    }
    if (body.isEmpty()) {
      body.add("&cFaction: &a" + w.teams.display(t));
      body.add("");
      body.add("&cBalance: &f$" + w.wallet.display(p));
      body.add("&cKills: &f" + d.getInt(u + "kills"));
      body.add("&cDeaths: &f" + d.getInt(u + "deaths"));
    }
    List<String> result = new ArrayList<>();
    result.add(cfg.getString("RULE"));
    result.addAll(body.subList(0, Math.min(12, body.size())));
    result.add(cfg.getString("RULE"));
    if (cfg.getBoolean("SCOREBOARD_FOOTER.ENABLED"))
      result.add(cfg.getString("SCOREBOARD_FOOTER.PLACEHOLDER"));
    return result;
  }

  static void group(List<String> body, String header, List<String> rows) {
    if (rows.isEmpty()) return;
    if (!body.isEmpty()) body.add("");
    body.add(header);
    body.addAll(rows);
  }

  String render(Player p, String text) {
    String u = user(p), t = party(p);
    return color(
        text.replace(
                "<ip>",
                ChatColor.stripColor(
                    color(w.file("scoreboard").getString("SCOREBOARD_FOOTER.PLACEHOLDER", ""))))
            .replace("<online>", "" + Bukkit.getOnlinePlayers().size())
            .replace("<faction>", w.teams.display(t))
            .replace("<dtr>", String.format(Locale.ROOT, "%.2f", d.getDouble(f(t) + "dtr")))
            .replace("<kills>", "" + d.getInt(u + "kills"))
            .replace("<deaths>", "" + d.getInt(u + "deaths"))
            .replace("<lives>", "" + d.getInt(u + "lives"))
            .replace("<location>", xyz(p.getLocation()))
            .replace("<territory>", w.teams.territory(p.getLocation())));
  }

  // Small capitals use the default client font. Preserve formatting sequences verbatim.
  static String caps(String raw) {
    String abc = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";
    StringBuilder out = new StringBuilder();
    for (int i = 0; i < raw.length(); i++) {
      char ch = raw.charAt(i);
      if (ch == '§' && i + 1 < raw.length()) {
        out.append(ch).append(raw.charAt(++i));
        continue;
      }
      int n = Character.toLowerCase(ch) - 'a';
      out.append(n >= 0 && n < 26 ? abc.charAt(n) : ch);
    }
    return out.toString();
  }

  // Default client glyph advances at GUI scale 1, including the inter-glyph gap.
  static int pixels(String raw) {
    int width = 0;
    boolean bold = false;
    for (int i = 0; i < raw.length(); ) {
      int c = raw.codePointAt(i);
      i += Character.charCount(c);
      if (c == '§' && i < raw.length()) {
        char code = Character.toLowerCase(raw.charAt(i++));
        if (code == 'l') bold = true;
        else if ("0123456789abcdefr".indexOf(code) >= 0) bold = false;
        continue;
      }
      width +=
          switch (c) {
            case '!', '\'', ',', '.', ':', ';', 'i', '|' -> 2;
            case '`', 'l', '•' -> 3;
            case ' ', '"', '(', ')', '*', 'I', '[', ']', 't', '{', '}', 'ɪ' -> 4;
            case '<', '>', 'f', 'k' -> 5;
            case '@', '~', '«', '»', '▶', '◀' -> 7;
            case '→', '★', '☆', '⚔' -> 8;
            case '─', '⛏' -> 9;
            default -> 6;
          };
      if (bold) width++;
    }
    return Math.max(0, width - 1);
  }

  static String center(String line, int width) {
    return " "
            .repeat(Math.clamp((width - pixels(line) + 4) / 8, 0, Math.max(0, 64 - line.length())))
        + line;
  }

  void board(Player p, boolean full) {
    String u = user(p);
    var cfg = w.file("scoreboard");
    var tab = w.file("tab");
    if (full && tab.getBoolean("TAB_ENABLED")) {
      String display =
          color(
              caps(color(w.store.badge(p)))
                  + "&f"
                  + p.getName()
                  + " &8(&c"
                  + d.getInt(u + "kills")
                  + "&8)");
      if (!display.equals(p.getPlayerListName())) p.setPlayerListName(display);
      p.setPlayerListHeaderFooter(
          caps(render(p, String.join("\n", tab.getStringList("HEADER")))),
          caps(render(p, String.join("\n", tab.getStringList("FOOTER")))));
    }
    if (d.getBoolean(u + "off.scoreboard")) {
      if (boards.remove(id(p)) != null)
        p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
      return;
    }
    Scoreboard b =
        boards.computeIfAbsent(
            id(p),
            k -> {
              Scoreboard board = Bukkit.getScoreboardManager().getNewScoreboard();
              Objective o =
                  board.registerNewObjective(
                      "warden", Criteria.DUMMY, color(cfg.getString("SCOREBOARD_TITLE")));
              o.setDisplaySlot(DisplaySlot.SIDEBAR);
              p.setScoreboard(board);
              return board;
            });
    Objective o = b.getObjective("warden");
    String title =
        color(
            cfg.getString("SCOREBOARD_TITLE")
                .replace("<mode>", w.uhcf() ? "UHCF" : "HCF")
                .replace("<map>", cfg.getString("MAP")));
    title = caps(title);
    if (!o.getDisplayName().equals(title)) o.setDisplayName(title);
    List<String> l = lines(p, cfg);
    int width = pixels(title);
    for (int k = 0; k < l.size(); k++) {
      String line = caps(color(l.get(k)));
      l.set(k, line);
      width = Math.max(width, pixels(line) + 8 + pixels(String.valueOf(l.size() - 1 - k)));
    }
    if (cfg.getBoolean("SCOREBOARD_FOOTER.ENABLED"))
      l.set(l.size() - 1, center(l.getLast(), width - 13));
    for (int i = 0; i < 15; i++) {
      String entry = ChatColor.values()[i].toString();
      if (i >= l.size()) {
        if (o.getScore(entry).isScoreSet()) b.resetScores(entry);
        continue;
      }
      Team team = b.getTeam("l" + i);
      if (team == null) {
        team = b.registerNewTeam("l" + i);
        team.addEntry(entry);
      }
      String line = l.get(i);
      if (!team.getPrefix().equals(line))
        team.setPrefix(line.substring(0, Math.min(64, line.length())));
      int score = l.size() - 1 - i;
      if (!o.getScore(entry).isScoreSet() || o.getScore(entry).getScore() != score)
        o.getScore(entry).setScore(score);
    }
    if (!full) return;
    for (Player q : Bukkit.getOnlinePlayers()) {
      String key =
          d.getBoolean(user(q) + "vanish")
              ? "STAFF_MODE"
              : id(q).equals(d.getString(u + "focus"))
                  ? "FOCUSED"
                  : left(user(q) + "archer") > 0
                      ? "ARCHER_TAGGED"
                      : team(p, q)
                          ? "TEAMMATE"
                          : w.teams.allied(party(p), party(q)) ? "ALLY" : "ENEMY";
      Team team = b.getTeam(key);
      if (team == null) {
        team = b.registerNewTeam(key);
        String prefix = color(w.getConfig().getString("RELATION_COLORS." + key + "_COLOR", "&f"));
        team.setPrefix(prefix);
        if (prefix.length() >= 2 && ChatColor.getByChar(prefix.charAt(1)) != null)
          team.setColor(ChatColor.getByChar(prefix.charAt(1)));
      }
      if (!team.hasEntry(q.getName())) team.addEntry(q.getName());
    }
  }

  @Override
  void tick() {
    if (now() % 3 == 0) visibility();
    for (Player p : Bukkit.getOnlinePlayers()) {
      if (modding(p) && !staff(p)) restore(p);
      board(p, true);
      if (d.getBoolean(user(p) + "frozen")
          && now() % Math.max(1, cfg("FREEZE.MESSAGE_INTERVAL")) == 0)
        say(p, "Chat", lang("FROZEN"));
    }
  }

  @Override
  boolean command(CommandSender s, String c, String[] a) {
    String x = arg(a, 0), y = arg(a, 1), u = s instanceof Player p ? user(p) : "";
    if (c.startsWith("toggle")) {
      player(s);
      say(s, "Chat", c.substring(6) + (flip(u + "off." + c.substring(6)) ? " off" : " on"));
      return true;
    }
    if (Set.of("staffchat", "staffscoreboard", "freeze", "notes", "chat").contains(c))
      check(staff(s), lang("NO_PERMISSION"));
    switch (c) {
      case "staffchat" -> {
        if (a.length > 0) staffMsg("&b[Staff] " + s.getName() + " &f" + join(a, 0));
        else say(s, "Chat", "Staff chat " + flip(user(player(s)) + c));
      }
      case "hidestaff", "staffscoreboard" -> {
        say(
            s,
            "Chat",
            (c.equals("hidestaff") ? "Hide staff" : "Staff scoreboard")
                + (flip(user(player(s)) + c) ? " &aon" : " &coff"));
        visibility();
      }
      case "freeze" -> freeze(online(x));

      case "notes" -> {
        String k = find(y) + "notes";
        var notes = d.getStringList(k);
        if (x.equals("add")) notes.add(s.getName() + " • " + join(a, 2));
        if (x.equals("remove")) notes.remove(num(arg(a, 2), 1, notes.size()) - 1);
        d.set(k, notes);
        say(s, "Chat", notes.toString());
      }
      case "chat" -> {
        switch (low(x)) {
          case "mute" -> all("Chat", "Chat muted " + flip("muted"));
          case "clear" -> Bukkit.broadcastMessage("\n".repeat(120));
          case "delay" -> d.set("slow", num(y, 0, 300));
          case "toggle" -> say(s, "Chat", "Found ore disabled " + flip("noOre"));
          default -> throw new Denied("Use mute, clear, delay or toggle foundore.");
        }
      }
      case "report", "lff" -> {
        player(s);
        ready(u + c);
        String path = upper(c) + "_COMMAND.";
        if (c.equals("lff")) {
          Player author = player(s);
          check(!d.getBoolean("muted") || staff(author), "Chat is muted.");
          String skills = String.join(" ", a).replace('§', ' ').replace('&', ' ').strip();
          check(skills.length() <= 100, "Keep skills under 100 characters.");
          String rule = "&8&m" + " ".repeat(56) + "&r";
          String message =
              rule
                  + "\n"
                  + w.store.badge(author)
                  + "&f"
                  + author.getName()
                  + " &7is looking for a &fFaction!"
                  + (skills.isBlank() ? "" : "\n&c&lSkills &7» &f&o" + skills)
                  + "\n"
                  + rule;
          for (Player viewer : Bukkit.getOnlinePlayers())
            if (!d.getBoolean(user(viewer) + "off.chat")
                && !d.getStringList(user(viewer) + "ignore").contains(id(author)))
              direct(viewer, message);
        } else {
          check(on(path + "ENABLED"), "Disabled.");
          staffMsg("&b[" + c + "] " + s.getName() + " • " + join(a, 0));
          say(s, "Chat", "Sent to staff.");
        }
        timer(u + c, cfg(path + "COOLDOWN"));
      }
      case "focus", "unfocus" -> {
        player(s);
        d.set(u + "focus", c.equals("focus") ? id(online(x)) : null);
        say(s, "Chat", "Focus updated.");
      }
      default -> {
        return false;
      }
    }
    return true;
  }
}
