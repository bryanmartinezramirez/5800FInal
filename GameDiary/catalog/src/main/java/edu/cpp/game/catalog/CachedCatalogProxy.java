package edu.cpp.game.catalog;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.cpp.game.contracts.Models;
import edu.cpp.game.contracts.Models.Game;
import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class CachedCatalogProxy {
  private final Map<String, GameProvider> providers = new HashMap<>();
  private final JdbcTemplate db;
  private final ObjectMapper json;

  public CachedCatalogProxy(List<GameProvider> providers, JdbcTemplate db, ObjectMapper json) {
    for (var p : providers) this.providers.put(p.name(), p);
    this.db = db;
    this.json = json;
    db.execute(
        "create table if not exists searches(cache_key varchar primary key, expires bigint, payload"
            + " clob)");
    db.execute("create table if not exists games(id varchar primary key, payload clob)");
  }

  public List<Game> search(String provider, String term) {
    String query = Models.required(term, 80, "Search term");
    var source = providers.get(provider);
    if (source == null) throw new IllegalArgumentException("Unknown catalog provider.");
    String key = provider + "|" + query.toLowerCase(Locale.ROOT);
    long now = Instant.now().getEpochSecond();
    try {
      var cached =
          db.query(
              "select payload from searches where cache_key=? and expires>?",
              (r, i) -> r.getString(1),
              key,
              now);
      if (!cached.isEmpty())
        return json.readValue(cached.get(0), new TypeReference<List<Game>>() {});
      var results = source.search(query);
      for (var game : results)
        db.update(
            "merge into games(id,payload) key(id) values(?,?)",
            game.id(),
            json.writeValueAsString(game));
      db.update(
          "merge into searches key(cache_key) values(?,?,?)",
          key,
          now + 600,
          json.writeValueAsString(results));
      return results;
    } catch (java.io.IOException e) {
      throw new IllegalStateException("Failed to read catalog cache.", e);
    }
  }

  public Map<String, Boolean> availability() {
    var enabled = new TreeMap<String, Boolean>();
    providers.forEach((name, source) -> enabled.put(name, source.available()));
    return enabled;
  }

  public Game find(String id) {
    var raw = db.query("select payload from games where id=?", (r, i) -> r.getString(1), id);
    if (raw.isEmpty()) throw new NoSuchElementException("Search for the title before adding it.");
    try {
      return json.readValue(raw.get(0), Game.class);
    } catch (java.io.IOException e) {
      throw new IllegalStateException("Invalid cached game.", e);
    }
  }
}
