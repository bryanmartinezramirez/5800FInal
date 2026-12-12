package edu.cpp.game.library;

import com.fasterxml.jackson.databind.JsonNode;
import edu.cpp.game.contracts.Models.Game;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class OtherServices {
  private final RestClient http;
  private final String catalog, sync, analytics;

  public OtherServices(
      RestClient http,
      @Value("${CATALOG_URL:http://localhost:8081}") String catalog,
      @Value("${SYNC_URL:http://localhost:8082}") String sync,
      @Value("${ANALYTICS_URL:http://localhost:8083}") String analytics) {
    // Only responses from the three internal services carry our application error contract.
    this.http =
        http.mutate()
            .defaultStatusHandler(
                org.springframework.http.HttpStatusCode::isError,
                (request, response) -> {
                  String message = "A Playmark service is unavailable. Try again.";
                  try {
                    var json =
                        new com.fasterxml.jackson.databind.ObjectMapper()
                            .readTree(response.getBody().readNBytes(8192));
                    if (json != null && json.path("message").isTextual())
                      message = json.get("message").asText();
                  } catch (java.io.IOException ignored) {
                    /* Non-JSON service response. */
                  }
                  throw new edu.cpp.game.contracts.ServiceWeb.InternalError(
                      response.getStatusCode().value(), message);
                })
            .build();
    this.catalog = catalog;
    this.sync = sync;
    this.analytics = analytics;
  }

  public Game[] search(String q, String provider) {
    var url =
        UriComponentsBuilder.fromUriString(catalog + "/games/search")
            .queryParam("q", "{q}")
            .queryParam("provider", "{p}")
            .encode()
            .buildAndExpand(q, provider)
            .toUri();
    return http.get().uri(url).retrieve().body(Game[].class);
  }

  public JsonNode providers() {
    return http.get().uri(catalog + "/games/providers").retrieve().body(JsonNode.class);
  }

  public JsonNode playerSearch(String q) {
    var uri =
        UriComponentsBuilder.fromUriString(sync + "/players/steam")
            .queryParam("q", "{q}")
            .encode()
            .buildAndExpand(q)
            .toUri();
    return http.get().uri(uri).retrieve().body(JsonNode.class);
  }

  public Game game(String id) {
    return http.get().uri(catalog + "/games/{id}", id).retrieve().body(Game.class);
  }

  public JsonNode stats(String p, int year) {
    return http.get()
        .uri(analytics + "/internal/{p}/statistics?year={y}", p, year)
        .retrieve()
        .body(JsonNode.class);
  }

  public JsonNode job(String p, String id) {
    return http.get().uri(sync + "/internal/{p}/jobs/{id}", p, id).retrieve().body(JsonNode.class);
  }

  public JsonNode start(String p, String mode) {
    return http.post()
        .uri(sync + "/internal/{p}/jobs", p)
        .body(Map.of("mode", mode))
        .retrieve()
        .body(JsonNode.class);
  }

  public JsonNode account(String p) {
    return http.get().uri(sync + "/internal/{p}/account", p).retrieve().body(JsonNode.class);
  }

  public void link(String p, String steam) {
    http.put()
        .uri(sync + "/internal/{p}/account", p)
        .body(Map.of("steamId", steam))
        .retrieve()
        .toBodilessEntity();
  }
}
