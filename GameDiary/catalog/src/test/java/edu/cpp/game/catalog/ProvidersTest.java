package edu.cpp.game.catalog;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.cpp.game.contracts.Models.Game;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class ProvidersTest {
  @Test
  void igdbAuthenticatesAndMapsSteamAlias() {
    var builder = RestClient.builder();
    var server = MockRestServiceServer.bindTo(builder).build();
    server
        .expect(requestTo("https://provider.test/token"))
        .andExpect(method(HttpMethod.POST))
        .andRespond(
            withSuccess(
                "{\"access_token\":\"test-token\",\"expires_in\":3600}",
                MediaType.APPLICATION_JSON));
    server
        .expect(requestTo("https://provider.test/games"))
        .andExpect(header("Authorization", "Bearer test-token"))
        .andExpect(header("Client-ID", "client"))
        .andRespond(
            withSuccess(
                "[{\"id\":7,\"name\":\"Portal"
                    + " 2\",\"genres\":[{\"name\":\"Puzzle\"}],\"external_games\":[{\"external_game_source\":{\"name\":\"Steam\"},\"uid\":\"620\"}]}]",
                MediaType.APPLICATION_JSON));
    var igdb =
        new IgdbAdapter(
            builder.build(),
            "client",
            "secret",
            "https://provider.test/token",
            "https://provider.test/games");
    assertEquals("steam-620", igdb.search("Portal").get(0).id());
    server.verify();
  }

  @Test
  void steamStoreResponseBecomesInternalGame() {
    var builder = RestClient.builder();
    var server = MockRestServiceServer.bindTo(builder).build();
    server
        .expect(requestTo("https://provider.test/search?term=Portal&l=english&cc=US"))
        .andRespond(
            withSuccess(
                "{\"items\":[{\"type\":\"app\",\"id\":620,\"name\":\"Portal 2\"}]}",
                MediaType.APPLICATION_JSON));
    var provider = new SteamCatalogAdapter(builder.build(), "https://provider.test/search");
    assertEquals("Portal 2", provider.search("Portal").get(0).title());
    server.verify();
  }

  @Test
  void proxyCachesNormalizedQueries() {
    var provider = mock(GameProvider.class);
    when(provider.name()).thenReturn("test");
    when(provider.search("Portal"))
        .thenReturn(List.of(new Game("steam-620", "Portal 2", "Puzzle", "", "Test")));
    var db =
        new JdbcTemplate(
            new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", ""));
    var proxy = new CachedCatalogProxy(List.of(provider), db, new ObjectMapper());
    assertEquals(proxy.search("test", "Portal"), proxy.search("test", "portal"));
    assertEquals("Portal 2", proxy.find("steam-620").title());
    verify(provider, times(1)).search("Portal");
  }

  @Test
  void missingIgdbCredentialsExplainWhichProviderStillWorks() {
    var igdb =
        new IgdbAdapter(
            RestClient.create(),
            "",
            "",
            "https://provider.test/token",
            "https://provider.test/games");
    assertFalse(igdb.available());
    var failure = assertThrows(IllegalStateException.class, () -> igdb.search("Portal"));
    assertTrue(failure.getMessage().contains("IGDB_CLIENT_ID"));
    assertTrue(failure.getMessage().contains("Steam Store"));
  }
}
