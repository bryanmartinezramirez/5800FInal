package edu.cpp.game.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import edu.cpp.game.contracts.Models.Game;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class SteamCatalogAdapter implements GameProvider {
  private final RestClient http;
  private final String url;

  public SteamCatalogAdapter(
      RestClient http,
      @Value("${steam.search-url:https://store.steampowered.com/api/storesearch/}") String url) {
    this.http = http;
    this.url = url;
  }

  public String name() {
    return "steam";
  }

  public List<Game> search(String query) {
    var uri =
        UriComponentsBuilder.fromUriString(url)
            .queryParam("term", "{term}")
            .queryParam("l", "english")
            .queryParam("cc", "US")
            .encode()
            .buildAndExpand(query)
            .toUri();
    var result = http.get().uri(uri).retrieve().body(JsonNode.class);
    if (result == null || !result.path("items").isArray())
      throw new IllegalStateException("Steam returned an unexpected catalog response.");
    var games = new ArrayList<Game>();
    for (var n : result.path("items"))
      if (n.path("type").asText().equals("app"))
        games.add(
            new Game(
                "steam-" + n.path("id").asLong(),
                n.path("name").asText(),
                "Unspecified",
                n.path("tiny_image").asText(),
                "Steam Store"));
    return games;
  }
}
