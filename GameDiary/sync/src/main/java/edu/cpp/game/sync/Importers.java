package edu.cpp.game.sync;

import com.fasterxml.jackson.databind.JsonNode;
import edu.cpp.game.contracts.Models.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

public final class Importers {
  private Importers() {}

  public interface Strategy {
    List<Owned> load(String account);
  }

  public abstract static class Creator {
    public abstract String mode();

    protected abstract Strategy create();

    public boolean available() {
      return true;
    }

    public List<Owned> run(String account) {
      return create().load(account);
    }
  }

  @Component
  public static class DemoCreator extends Creator {
    public String mode() {
      return "DEMO";
    }

    protected Strategy create() {
      return account ->
          List.of(
              new Owned(new Game("steam-620", "Portal 2", "Puzzle", "", "Demo import"), 180),
              new Owned(
                  new Game("steam-1085660", "Destiny 2", "Action RPG", "", "Demo import"), 420));
    }
  }

  @Component
  public static class SteamCreator extends Creator {
    private final RestClient http;
    private final String url, key;

    public SteamCreator(
        RestClient http,
        @Value("${steam.owned-url:https://api.steampowered.com/IPlayerService/GetOwnedGames/v1/}")
            String url,
        @Value("${STEAM_API_KEY:}") String key) {
      this.http = http;
      this.url = url;
      this.key = key;
    }

    @Override
    public boolean available() {
      return !key.isBlank();
    }

    public String mode() {
      return "STEAM";
    }

    protected Strategy create() {
      return new SteamImport(http, url, key);
    }
  }

  static class SteamImport implements Strategy {
    private final RestClient http;
    private final String url, key;

    SteamImport(RestClient http, String url, String key) {
      this.http = http;
      this.url = url;
      this.key = key;
    }

    public List<Owned> load(String account) {
      if (key.isBlank())
        throw new IllegalArgumentException("Set STEAM_API_KEY on the sync service.");
      if (account == null || !account.matches("[0-9]{17}"))
        throw new IllegalArgumentException("Link your Steam account first.");
      var uri =
          UriComponentsBuilder.fromUriString(url)
              .queryParam("key", key)
              .queryParam("steamid", account)
              .queryParam("include_appinfo", 1)
              .queryParam("include_played_free_games", 1)
              .build()
              .toUri();
      JsonNode reply = http.get().uri(uri).retrieve().body(JsonNode.class);
      return convert(reply);
    }
  }

  public static List<Owned> convert(JsonNode payload) {
    if (payload == null || !payload.path("response").has("game_count"))
      throw new IllegalArgumentException("Steam game details are private or unavailable.");
    var response = payload.path("response");
    int total = response.path("game_count").asInt(-1);
    if (total < 0 || (total > 0 && !response.path("games").isArray()))
      throw new IllegalArgumentException("Steam returned an incomplete library.");
    var games = new LinkedHashMap<Long, Owned>();
    for (var game : response.path("games")) {
      long id = game.path("appid").asLong();
      if (id <= 0) continue;
      String title = game.path("name").asText("Steam app " + id);
      games.put(
          id,
          new Owned(
              new Game("steam-" + id, title, "Unspecified", "", "Steam account"),
              Math.max(0, game.path("playtime_forever").asInt())));
    }
    return List.copyOf(games.values());
  }
}
