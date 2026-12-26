package io.github.snesseye.warden;

import static io.github.snesseye.warden.Base.*;

import com.google.gson.GsonBuilder;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.ReplaceOptions;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Objects;
import java.util.Set;
import org.bson.Document;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/** One server owns each snapshot. Never deserialize Bukkit objects on a worker thread. */
final class Storage implements AutoCloseable {
  private final Path path;
  private final String mode, serverId;
  private MongoClient client;
  private MongoCollection<Document> collection;

  Storage(Path root, ConfigurationSection cfg) {
    mode = upper(cfg.getString("DATASTORE", "YAML"));
    check(Set.of("JSON", "YAML", "MONGO").contains(mode), "Invalid datastore.");
    serverId = name(cfg.getString("MONGO_SERVER_ID", "hcf"));
    path = root.resolve(mode.equals("YAML") ? "state.yml" : "state.json");
    if (mode.equals("MONGO")) {
      String uri = System.getenv("WARDEN_MONGODB_URI");
      check(uri != null && !uri.isBlank(), "Set WARDEN_MONGODB_URI to use MongoDB.");
      client = MongoClients.create(uri);
      collection =
          client.getDatabase(cfg.getString("MONGO_DATABASE", "warden")).getCollection("snapshots");
    }
  }

  static String json(String yaml) {
    LoaderOptions options = new LoaderOptions();
    options.setCodePointLimit(64 * 1024 * 1024);
    Object map = new Yaml(new SafeConstructor(options)).load(yaml);
    if (map == null) return "{}";
    return new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create().toJson(map);
  }

  void load(YamlConfiguration data) throws Exception {
    if (collection != null) {
      Document doc = collection.find(Filters.eq("_id", serverId)).first();
      if (doc != null) {
        data.loadFromString(Objects.requireNonNull(doc.getString("state")));
        return;
      }
    }
    if (Files.exists(path)) {
      data.load(path.toFile());
      return;
    }
    Path other = path.resolveSibling(mode.equals("YAML") ? "state.json" : "state.yml");
    if (Files.exists(other)) data.load(other.toFile());
  }

  void write(String yaml) throws IOException {
    String payload = mode.equals("YAML") ? yaml : json(yaml);
    Path tmp = path.resolveSibling("state.tmp");
    Files.writeString(tmp, payload);
    if (Files.exists(path))
      Files.copy(
          path,
          path.resolveSibling(path.getFileName() + ".bak"),
          StandardCopyOption.REPLACE_EXISTING);
    try {
      Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    } catch (AtomicMoveNotSupportedException ex) {
      Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
    }
    if (collection != null)
      collection.replaceOne(
          Filters.eq("_id", serverId),
          new Document("_id", serverId)
              .append("state", payload)
              .append("saved", new java.util.Date()),
          new ReplaceOptions().upsert(true));
  }

  public void close() {
    if (client != null) client.close();
  }
}
