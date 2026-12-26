package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.block.Block;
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
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

final class Social extends Base {
  final Map<String, Scoreboard> boards = new HashMap<>();
  final Map<String, Set<String>> hidden = new HashMap<>();

  Social(Warden w) {
    super(w);
  }

  void staffMsg(String msg) {
    Bukkit.getConsoleSender().sendMessage(color(msg));
    for (Player p : Bukkit.getOnlinePlayers()) if (staff(p)) say(p, msg);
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
    p.getInventory().setContents(w.items.read(u + "before", 41));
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
    p.closeInventory();
    if (modding(p)) {
      restore(p);
      return;
    }
    String u = user(p);
    w.items.store(u + "before", p.getInventory().getContents());
    d.set(u + "flight", p.getAllowFlight());
    d.set(u + "oldVanish", d.getBoolean(u + "vanish"));
    d.set(u + "vanish", true);
    d.set(u + "mod", true);
    w.save();
    p.setAllowFlight(true);
    p.getInventory().clear();
    var c = w.getConfig();
    for (String n : keys(c, "STAFF_MODE_ITEMS")) {
      String k = "STAFF_MODE_ITEMS." + n + ".";
      var item = named(mat(c.getString(k + "MATERIAL")), c.getString(k + "NAME"));
      p.getInventory().setItem(cfg(k + "SLOT") - 1, mark(item, "mod:" + c.getString(k + "ACTION")));
    }
    visibility();
  }

  void freeze(Player p) {
    boolean yes = flip(user(p) + "frozen");
    say(p, yes ? lang("FROZEN") : "Unfrozen.");
    staffMsg(p.getName() + " frozen • " + yes);
  }

  @EventHandler
  void interact(PlayerInteractEntityEvent e) {
    if (!modding(e.getPlayer()) || e.getHand() != EquipmentSlot.HAND) return;
    e.setCancelled(true);
    if (!(e.getRightClicked() instanceof Player p)) return;
    Player a = e.getPlayer();
    switch (tag(a.getInventory().getItemInMainHand())) {
      case "mod:INVINSPECT" -> a.openInventory(p.getInventory());
      case "mod:FREEZE" -> freeze(p);
    }
  }

  @EventHandler
  void use(PlayerInteractEvent e) {
    Player p = e.getPlayer();
    if (!modding(p)
        || e.getHand() != EquipmentSlot.HAND
        || !e.getAction().name().startsWith("RIGHT")) return;
    e.setCancelled(true);
    switch (tag(e.getItem())) {
      case "mod:VANISH" -> {
        flip(user(p) + "vanish");
        visibility();
      }
      case "mod:RANDOMTELEPORT" -> {
        var targets = new ArrayList<>(Bukkit.getOnlinePlayers());
        targets.remove(p);
        Collections.shuffle(targets);
        if (!targets.isEmpty()) p.teleport(targets.getFirst());
      }
      case "mod:" -> {
        if (e.getMaterial() == Material.COMPASS) {
          Block b = p.getTargetBlockExact(80);
          if (b != null) p.teleport(b.getLocation().add(.5, 1, .5));
        }
      }
    }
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
                    say(q, "&a[" + mode + "] " + p.getName() + " &f" + text);
                return;
              }
              if (!staff(p) && (d.getBoolean("muted") || left(u + "delay") > 0)) {
                say(p, "Chat is muted or on cooldown.");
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
                          fmt.replace("<displayName>", p.getDisplayName())
                              .replace("<faction>", w.teams.display(t)))
                      + text;
              for (Player q : recipients)
                if (!d.getBoolean(user(q) + "off.chat")
                    && !d.getStringList(user(q) + "ignore").contains(id(p))) q.sendMessage(msg);
              Bukkit.getConsoleSender().sendMessage(msg);
            });
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  void preprocess(PlayerCommandPreprocessEvent e) {
    Player p = e.getPlayer();
    String cmd = low(e.getMessage().trim()).split(" ")[0];
    if (p.hasPermission("warden.bypass")) return;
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
      say(p, "Command unavailable.");
    }
  }

  void line(List<String> l, String key, Object value) {
    l.add(w.file("scoreboard").getString(key + "_PLACEHOLDER", key + " ") + value);
  }

  String render(Player p, String text) {
    String u = user(p), t = party(p);
    return color(
        text.replace("<online>", "" + Bukkit.getOnlinePlayers().size())
            .replace("<faction>", w.teams.display(t))
            .replace("<dtr>", String.format(Locale.ROOT, "%.2f", d.getDouble(f(t) + "dtr")))
            .replace("<kills>", "" + d.getInt(u + "kills"))
            .replace("<deaths>", "" + d.getInt(u + "deaths"))
            .replace("<lives>", "" + d.getInt(u + "lives"))
            .replace("<location>", xyz(p.getLocation()))
            .replace("<territory>", w.teams.territory(p.getLocation())));
  }

  void board(Player p) {
    String u = user(p);
    var cfg = w.file("scoreboard");
    var tab = w.file("tab");
    if (tab.getBoolean("TAB_ENABLED"))
      p.setPlayerListHeaderFooter(
          render(p, String.join("\n", tab.getStringList("HEADER"))),
          render(p, String.join("\n", tab.getStringList("FOOTER"))));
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
    List<String> l = new ArrayList<>();
    if (modding(p) || d.getBoolean(u + "staffscoreboard") && staff(p)) {
      line(l, "STAFFMODE", "");
      line(l, "VISIBILITY", d.getBoolean(u + "vanish") ? "Hidden" : "Visible");
      line(l, "CHATMODE", d.getBoolean(u + "staffchat") ? "Staff" : "Public");
      line(l, "ONLINE", Bukkit.getOnlinePlayers().size());
    }
    l.add("&7Land &f" + w.teams.territory(p.getLocation()));
    if (!party(p).isBlank()) l.add(render(p, "&b<faction> &7• &f<dtr> DTR"));
    if (on("KITMAP_MODE.ENABLED"))
      for (String field : List.of("kills", "deaths", "balance", "streak"))
        line(
            l,
            "KITMAP_" + (field.equals("streak") ? "KILLSTREAK" : upper(field)),
            d.getInt(u + field));
    String role = w.items.role(p);
    if (!role.isEmpty()) line(l, "PVPCLASS_ACTIVE", role);
    if (role.equals("BARD")) line(l, "BARD_ENERGY", w.items.energy.getOrDefault(id(p), 0));
    if (role.equals("MINER")) line(l, "MINER_DIAMOND_COUNT", d.getInt(u + "diamonds"));
    for (String pair :
        List.of(
            "combat COMBAT_TAG",
            "pvp PVP_PROTECTION",
            "pearl ENDERPEARL",
            "archer ARCHER_TAG",
            "ability COOLDOWN",
            "apple NORMAL_GOLDEN_APPLE",
            "gapple ENCHANTED_GOLDEN_APPLE",
            "warm PVPCLASS_WARMUP")) {
      String[] a = pair.split(" ");
      if (a[0].equals("apple") && !on("GOLDEN_APPLE.NORMAL.ON_SCOREBOARD")
          || a[0].equals("gapple") && !on("GOLDEN_APPLE.ENCHANTED.ON_SCOREBOARD")) continue;
      if (left(u + a[0]) > 0) line(l, a[1], fmt(left(u + a[0])));
    }
    Combat.Pending wait = w.combat.waiting.get(id(p));
    if (wait != null)
      line(
          l,
          wait.type().equals("spawn") ? "TELEPORT" : upper(wait.type()),
          fmt(wait.until() - now()));
    for (String field : List.of("sotw", "eotw", "reboot", "sale", "keysale"))
      if (left(field) > 0)
        line(l, field.equals("eotw") ? "EOTW_START" : upper(field), fmt(left(field)));
    if (d.getBoolean("endgame")) l.add("&4&lEOTW");
    if (d.contains("king.id")) l.add("&dKing &f" + d.getString("king.name"));
    if (d.getBoolean("dtc.running")) line(l, "DTC", d.getInt("dtc.left"));
    if (d.getBoolean("conquest.running"))
      line(l, "CONQUEST", " " + d.getInt("conquest.scores." + party(p)));
    for (String n : keys("koths"))
      if (d.getBoolean("koths." + n + ".running"))
        l.add("&b" + n + " &f" + fmt(left("koths." + n + ".cap.until")));
    if (cfg.getBoolean("SCOREBOARD_FOOTER.ENABLED"))
      l.add(cfg.getString("SCOREBOARD_FOOTER.PLACEHOLDER"));
    for (int i = 0; i < 15; i++) {
      String entry = ChatColor.values()[i].toString();
      if (i >= l.size()) {
        if (b.getEntries().contains(entry)) b.resetScores(entry);
        continue;
      }
      Team team = b.getTeam("l" + i);
      if (team == null) {
        team = b.registerNewTeam("l" + i);
        team.addEntry(entry);
      }
      String line = color(l.get(i));
      if (!team.getPrefix().equals(line))
        team.setPrefix(line.substring(0, Math.min(64, line.length())));
      o.getScore(entry).setScore(15 - i);
    }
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
      board(p);
      if (d.getBoolean(user(p) + "frozen")
          && now() % Math.max(1, cfg("FREEZE.MESSAGE_INTERVAL")) == 0) say(p, lang("FROZEN"));
    }
  }

  @Override
  boolean command(CommandSender s, String c, String[] a) {
    String x = arg(a, 0), y = arg(a, 1), u = s instanceof Player p ? user(p) : "";
    if (c.startsWith("toggle")) {
      player(s);
      say(s, c.substring(6) + (flip(u + "off." + c.substring(6)) ? " off" : " on"));
      return true;
    }
    if (Set.of(
            "staffmode",
            "staffchat",
            "vanish",
            "staffscoreboard",
            "socialspy",
            "freeze",
            "invsee",
            "notes",
            "chat")
        .contains(c)) check(staff(s), lang("NO_PERMISSION"));
    switch (c) {
      case "staffmode" -> mod(player(s));
      case "staffchat" -> {
        if (a.length > 0) staffMsg("&b[Staff] " + s.getName() + " &f" + join(a, 0));
        else say(s, "Staff chat " + flip(user(player(s)) + c));
      }
      case "vanish", "hidestaff", "staffscoreboard", "socialspy" -> {
        say(s, c + " " + flip(user(player(s)) + c));
        visibility();
      }
      case "freeze" -> freeze(online(x));
      case "invsee" -> player(s).openInventory(online(x).getInventory());
      case "notes" -> {
        String k = find(y) + "notes";
        var notes = d.getStringList(k);
        if (x.equals("add")) notes.add(s.getName() + " • " + join(a, 2));
        if (x.equals("remove")) notes.remove(num(arg(a, 2), 1, notes.size()) - 1);
        d.set(k, notes);
        say(s, notes.toString());
      }
      case "broadcast" -> {
        permit(s, c);
        all(join(a, 0));
      }
      case "chat" -> {
        switch (low(x)) {
          case "mute" -> all("Chat muted " + flip("muted"));
          case "clear" -> Bukkit.broadcastMessage("\n".repeat(120));
          case "delay" -> d.set("slow", num(y, 0, 300));
          case "toggle" -> say(s, "Found ore disabled " + flip("noOre"));
          default -> throw new Denied("Use mute, clear, delay or toggle foundore.");
        }
      }
      case "report", "request", "lff" -> {
        player(s);
        ready(u + c);
        String path = upper(c) + "_COMMAND.";
        if (c.equals("lff")) all(s.getName() + " is looking for a faction.");
        else {
          check(on(path + "ENABLED"), "Disabled.");
          staffMsg("&b[" + c + "] " + s.getName() + " • " + join(a, 0));
          say(s, "Sent to staff.");
        }
        timer(u + c, cfg(path + "COOLDOWN"));
      }
      case "list" -> {
        Player viewer = s instanceof Player p ? p : null;
        say(
            s,
            "Online • "
                + Bukkit.getOnlinePlayers().stream()
                    .filter(p -> viewer == null || viewer.canSee(p))
                    .map(Player::getName)
                    .collect(Collectors.joining(", ")));
      }
      case "ignore" -> {
        Player p = player(s);
        String target = uid(find(x));
        boolean yes = !d.getStringList(u + "ignore").contains(target);
        list(u + "ignore", target, yes);
        say(p, "Ignoring " + x + " • " + yes);
      }
      case "focus", "unfocus" -> {
        player(s);
        d.set(u + "focus", c.equals("focus") ? id(online(x)) : null);
        say(s, "Focus updated.");
      }
      case "ping" -> {
        Player q = x.isEmpty() ? player(s) : online(x);
        say(s, q.getName() + " • " + q.getPing() + " ms");
      }
      case "playtime", "seen" -> {
        String q = x.isEmpty() ? user(player(s)) : find(x);
        say(
            s,
            c
                + " • "
                + fmt(
                    c.equals("playtime")
                        ? d.getInt(q + "playtime")
                        : Bukkit.getPlayer(UUID.fromString(uid(q))) != null
                            ? 0
                            : now() - d.getLong(q + "seen")));
      }
      case "message", "reply" -> {
        Player p = player(s);
        boolean reply = c.equals("reply");
        Player q = reply ? online(d.getString(u + "reply", "")) : online(x);
        String other = user(q);
        check(
            p.canSee(q)
                && !d.getBoolean(other + "off.messages")
                && !d.getStringList(other + "ignore").contains(id(p)),
            "Unavailable.");
        String msg = "§b" + p.getName() + " → " + q.getName() + " §7" + join(a, reply ? 0 : 1);
        p.sendMessage(msg);
        q.sendMessage(msg);
        if (!d.getBoolean(other + "off.sounds"))
          q.playSound(q.getLocation(), "block.note_block.pling", 1, 1);
        d.set(u + "reply", q.getName());
        d.set(other + "reply", p.getName());
        for (Player v : Bukkit.getOnlinePlayers())
          if (v != p && v != q && staff(v) && d.getBoolean(user(v) + "socialspy"))
            v.sendMessage(msg);
      }
      default -> {
        return false;
      }
    }
    return true;
  }
}
