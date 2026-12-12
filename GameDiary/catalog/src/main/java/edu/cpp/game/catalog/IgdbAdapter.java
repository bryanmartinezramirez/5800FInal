package edu.cpp.game.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import edu.cpp.game.contracts.Models.Game;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

@Component
public class IgdbAdapter implements GameProvider {
  private final RestClient http;
  private final String clientId, secret, authUrl, gamesUrl;
  private String token;
  private long expires;

  public IgdbAdapter(
      RestClient http,
      @Value("${IGDB_CLIENT_ID:}") String id,
      @Value("${IGDB_CLIENT_SECRET:}") String secret,
      @Value("${igdb.auth-url:https://id.twitch.tv/oauth2/token}") String authUrl,
      @Value("${igdb.games-url:https://api.igdb.com/v4/games}") String gamesUrl) {
    this.http = http;
    this.clientId = id;
    this.secret = secret;
    this.authUrl = authUrl;
    this.gamesUrl = gamesUrl;
  }

  public String name() {
    return "igdb";
  }

  @Override
  public boolean available() {
    return !clientId.isBlank() && !secret.isBlank();
  }

  private synchronized String token() {
    if (!available())
      throw new IllegalStateException(
          "IGDB needs IGDB_CLIENT_ID and IGDB_CLIENT_SECRET. Add them in GameDiary/.env and"
              + " restart, or select Steam Store.");
    long now = Instant.now().getEpochSecond();
    if (token != null && now < expires) return token;
    var form = new LinkedMultiValueMap<String, String>();
    form.add("client_id", clientId);
    form.add("client_secret", secret);
    form.add("grant_type", "client_credentials");
    JsonNode reply =
        http.post()
            .uri(authUrl)
            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .body(form)
            .retrieve()
            .body(JsonNode.class);
    if (reply == null || !reply.hasNonNull("access_token"))
      throw new IllegalStateException("Twitch token request failed.");
    token = reply.get("access_token").asText();
    expires = now + reply.path("expires_in").asLong(60) - 30;
    return token;
  }

  public List<Game> search(String query) {
    if (!available())
      throw new IllegalStateException(
          "IGDB needs IGDB_CLIENT_ID and IGDB_CLIENT_SECRET. Set both and restart, or select Steam"
              + " Store.");
    try {
      return fetchGames(query);
    } catch (org.springframework.web.client.RestClientResponseException ex) {
      int status = ex.getStatusCode().value();
      String message =
          switch (status) {
            case 400, 401, 403 ->
                "IGDB rejected the request. Check the Twitch client ID and secret, then try Steam"
                    + " Store if the problem continues.";
            case 429 -> "IGDB's request limit was reached. Wait a moment or search Steam Store.";
            default -> "IGDB is unavailable. Try again or search Steam Store.";
          };
      throw new IllegalStateException(message);
    } catch (org.springframework.web.client.RestClientException ex) {
      throw new IllegalStateException(
          "Could not reach IGDB. Check the connection or use the demo catalog.");
    }
  }

  private List<Game> fetchGames(String query) {
    String escaped = query.replace("\\", "\\\\").replace("\"", "\\\"");
    String request =
        "search \""
            + escaped
            + "\"; fields"
            + " name,genres.name,cover.image_id,external_games.uid,external_games.external_game_source.name;"
            + " limit 16;";
    var data =
        http.post()
            .uri(gamesUrl)
            .header("Client-ID", clientId)
            .headers(h -> h.setBearerAuth(token()))
            .contentType(MediaType.TEXT_PLAIN)
            .body(request)
            .retrieve()
            .body(JsonNode.class);
    if (data == null || !data.isArray())
      throw new IllegalStateException("IGDB catalog search failed.");
    var games = new ArrayList<Game>();
    for (var node : data) {
      String cover = node.path("cover").path("image_id").asText();
      String id = "igdb-" + node.path("id").asLong();
      for (var external : node.path("external_games"))
        if ("Steam".equalsIgnoreCase(external.path("external_game_source").path("name").asText())
            && external.path("uid").asText().matches("[0-9]+")) {
          id = "steam-" + external.path("uid").asText();
          break;
        }
      games.add(
          new Game(
              id,
              node.path("name").asText(),
              node.path("genres").path(0).path("name").asText("Unspecified"),
              cover.isBlank()
                  ? ""
                  : "https://images.igdb.com/igdb/image/upload/t_cover_big/" + cover + ".jpg",
              "IGDB"));
    }
    return games;
  }
}
