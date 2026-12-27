package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;

import com.google.gson.JsonParser;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.jar.JarFile;
import java.util.regex.Pattern;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;

/** GitHub release checks run off-thread. Only the server loader replaces a plugin at boot. */
final class Updates {
  static final String REPO = "https://github.com/Snesseye/Warden";
  static final String API = "https://api.github.com/repos/Snesseye/Warden/releases?per_page=100";
  static final int LIMIT = 32 * 1024 * 1024;
  static final List<String> MODES = List.of("OFF", "NOTIFY", "AUTO");
  static final Pattern TAG =
      Pattern.compile("v?(\\d{1,6})\\.(\\d{1,6})\\.(\\d{1,6})(?:-beta\\.(\\d{1,6}))?");

  record Version(int major, int minor, int patch, int beta) implements Comparable<Version> {
    static Version parse(String text) {
      var m = TAG.matcher(text);
      if (!m.matches()) return null;
      return new Version(
          Integer.parseInt(m.group(1)),
          Integer.parseInt(m.group(2)),
          Integer.parseInt(m.group(3)),
          m.group(4) == null ? Integer.MAX_VALUE : Integer.parseInt(m.group(4)));
    }

    public int compareTo(Version v) {
      int d = Integer.compare(major, v.major);
      if (d == 0) d = Integer.compare(minor, v.minor);
      if (d == 0) d = Integer.compare(patch, v.patch);
      return d == 0 ? Integer.compare(beta, v.beta) : d;
    }
  }

  record Release(String tag, Version version, int size, String hash) {
    String url() {
      return REPO + "/releases/download/" + tag + "/Warden.jar";
    }
  }

  static Release latest(String json, String installed, boolean betas) {
    var current = Objects.requireNonNull(Version.parse(installed));
    Release best = null;
    for (var element : JsonParser.parseString(json).getAsJsonArray()) {
      var r = element.getAsJsonObject();
      String tag = r.get("tag_name").getAsString();
      Version v = Version.parse(tag);
      if (v == null
          || r.get("draft").getAsBoolean()
          || v.compareTo(current) <= 0
          || !betas && (r.get("prerelease").getAsBoolean() || v.beta != Integer.MAX_VALUE)
          || best != null && v.compareTo(best.version) <= 0) continue;
      for (var entry : r.getAsJsonArray("assets")) {
        var a = entry.getAsJsonObject();
        if (!"Warden.jar".equals(a.get("name").getAsString())
            || !"uploaded".equals(a.get("state").getAsString())) continue;
        long size = a.get("size").getAsLong();
        if (size < 1 || size > LIMIT || !a.has("digest") || a.get("digest").isJsonNull()) continue;
        String digest = a.get("digest").getAsString();
        if (digest.matches("sha256:[a-f0-9]{64}"))
          best = new Release(tag, v, (int) size, digest.substring(7));
      }
    }
    return best;
  }

  static byte[] read(String address, int limit) throws IOException {
    URI uri = URI.create(address);
    for (int redirects = 0; redirects < 4; redirects++) {
      if (!"https".equals(uri.getScheme())
          || uri.getPort() != -1
          || uri.getUserInfo() != null
          || !Set.of(
                  "api.github.com",
                  "github.com",
                  "release-assets.githubusercontent.com",
                  "objects.githubusercontent.com")
              .contains(uri.getHost())) throw new IOException("Unexpected release host");
      var conn = (HttpURLConnection) uri.toURL().openConnection();
      conn.setInstanceFollowRedirects(false);
      conn.setConnectTimeout(8000);
      conn.setReadTimeout(15000);
      conn.setRequestProperty("User-Agent", "Warden-Update-Checker");
      try {
        int code = conn.getResponseCode();
        if (Set.of(301, 302, 303, 307, 308).contains(code)) {
          uri = uri.resolve(conn.getHeaderField("Location"));
          continue;
        }
        if (code != 200) throw new IOException("GitHub HTTP " + code);
        try (var in = conn.getInputStream()) {
          var bytes = in.readNBytes(limit + 1);
          if (bytes.length > limit) throw new IOException("Oversized response");
          return bytes;
        }
      } finally {
        conn.disconnect();
      }
    }
    throw new IOException("Too many redirects");
  }

  static void stage(Release r, byte[] jar, Path folder) throws Exception {
    if (jar.length != r.size
        || !HexFormat.of()
            .formatHex(MessageDigest.getInstance("SHA-256").digest(jar))
            .equals(r.hash)) throw new IOException("Release hash or size mismatch");
    Files.createDirectories(folder);
    Path file = folder.resolve("Warden.jar");
    if (Files.exists(file, LinkOption.NOFOLLOW_LINKS))
      throw new IOException("An update is already pending");
    Path tmp = Files.createTempFile(folder, ".warden-", ".part");
    try {
      Files.write(tmp, jar);
      try (var check = new JarFile(tmp.toFile())) {
        var descriptor = check.getJarEntry("plugin.yml");
        if (descriptor == null || descriptor.getSize() < 0 || descriptor.getSize() > 262144)
          throw new IOException("Missing plugin description");
        String text =
            new String(check.getInputStream(descriptor).readAllBytes(), StandardCharsets.UTF_8);
        var y = new YamlConfiguration();
        y.loadFromString(text);
        if (!"Warden".equals(y.getString("name"))
            || !Warden.class.getName().equals(y.getString("main"))
            || !r.tag.replaceFirst("^v", "").equals(y.getString("version"))
            || check.getJarEntry(Warden.class.getName().replace('.', '/') + ".class") == null)
          throw new IOException("Incorrect release identity");
      }
      Files.move(tmp, file);
    } finally {
      Files.deleteIfExists(tmp);
    }
  }

  private final Warden w;
  private boolean checking;
  private long next;
  String status = "No check yet.";
  volatile boolean closed;

  Updates(Warden w) {
    this.w = w;
  }

  void start() {
    Bukkit.getScheduler().runTaskTimer(w, () -> checkNow(null), 600, 20L * 60 * 60 * 6);
  }

  void checkNow(CommandSender sender) {
    String mode = w.getConfig().getString("UPDATES.MODE", "NOTIFY");
    if ("OFF".equals(mode)) {
      if (sender != null) say(sender, "Updates", "Checks are disabled in /admin.");
      return;
    }
    if (checking || now() < next) {
      if (sender != null) say(sender, "Updates", checking ? "Checking GitHub…" : status);
      return;
    }
    String installed = w.getDescription().getVersion();
    boolean betas = w.getConfig().getBoolean("UPDATES.INCLUDE_BETAS", true);
    Path folder = Bukkit.getUpdateFolderFile().toPath();
    if (sender != null) say(sender, "Updates", "Checking GitHub…");
    checking = true;
    next = now() + 60;
    Bukkit.getScheduler()
        .runTaskAsynchronously(
            w,
            () -> {
              String result;
              try {
                var release =
                    latest(
                        new String(read(API, 4 * 1024 * 1024), StandardCharsets.UTF_8),
                        installed,
                        betas);
                if (release == null) result = "Up to date • " + installed;
                else if (!"AUTO".equals(mode))
                  result = "Available • " + REPO + "/releases/tag/" + release.tag;
                else if (Files.exists(folder.resolve("Warden.jar")))
                  result = "An update is pending. Restart to apply it.";
                else {
                  byte[] bytes = read(release.url(), release.size);
                  if (closed) return;
                  stage(release, bytes, folder);
                  result = "Staged " + release.tag + ". Restart to apply it.";
                }
              } catch (Exception ex) {
                result =
                    "Update check failed. "
                        + (ex instanceof IOException
                            ? ex.getMessage()
                            : ex.getClass().getSimpleName());
              }
              String message = result;
              if (!closed)
                Bukkit.getScheduler()
                    .runTask(
                        w,
                        () -> {
                          checking = false;
                          status = message;
                          w.getLogger().info(message);
                          if (sender != null) say(sender, "Updates", message);
                          if (message.startsWith("Available") || message.startsWith("Staged"))
                            for (var p : Bukkit.getOnlinePlayers())
                              if (p != sender && admin(p)) say(p, "Updates", message);
                        });
            });
  }
}
