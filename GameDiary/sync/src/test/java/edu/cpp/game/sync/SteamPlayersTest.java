package edu.cpp.game.sync;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import org.junit.jupiter.api.Test;
import org.springframework.http.*;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class SteamPlayersTest {
  final RestClient.Builder builder = RestClient.builder();
  final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

  SteamPlayers lookup(String key) {
    return new SteamPlayers(builder.build(), key, "https://public.test", "https://api.test");
  }

  static final String ID = "76561198000000000";

  @Test
  void pastedSteamSearchLinkIsRecognizedWithoutNetworkCall() {
    var r=lookup("").find("https://steamcommunity.com/search/users/#text=castroirocz");
    assertEquals("SEARCH",r.status());assertEquals("https://steamcommunity.com/search/users/#text=castroirocz",r.searchUrl());assertNull(r.profile());server.verify();
  }

  @Test
  void customLinkShowsPublicProfileWithoutAnApiKey() {
    server
        .expect(requestTo("https://public.test/id/player-one/?xml=1"))
        .andRespond(
            withSuccess(
                "<profile><steamID64>"
                    + ID
                    + "</steamID64><steamID><![CDATA[Player"
                    + " One]]></steamID><privacyState>public</privacyState><avatarFull>https://avatars.steamstatic.com/one.jpg</avatarFull></profile>",
                MediaType.TEXT_XML));
    var r = lookup("").find("https://steamcommunity.com/id/player-one/?l=english");
    assertEquals("FOUND", r.status());
    assertEquals("Player One", r.profile().displayName());
    assertEquals("Public", r.profile().visibility());
    assertTrue(r.profile().url().endsWith(ID + "/"));
    server.verify();
  }

  @Test
  void restrictedProfileExposesOnlyItsPublicIdentity() {
    server
        .expect(requestTo("https://public.test/profiles/" + ID + "/?xml=1"))
        .andRespond(
            withSuccess(
                "<profile><steamID64>"
                    + ID
                    + "</steamID64><steamID>Player</steamID><privacyState>private</privacyState></profile>",
                MediaType.TEXT_XML));
    assertEquals("Limited visibility", lookup("").find(ID).profile().visibility());
    server.verify();
  }

  @Test
  void ambiguousNamesOpenSteamSearchWithoutLookingUpAnAccount() {
    var r = lookup("").find("Player One & Two");
    assertEquals("SEARCH", r.status());
    assertTrue(r.searchUrl().endsWith("Player%20One%20%26%20Two"));
    assertNull(r.profile());
    server.verify();
  }

  @Test
  void nonSteamProfileUrlsAreRejectedLocally() {
    assertThrows(
        IllegalArgumentException.class, () -> lookup("").find("https://example.org/id/player/"));
    server.verify();
  }

  @Test
  void unavailablePublicPreviewKeepsWorkingProfileAndSearchLinks() {
    server
        .expect(requestTo("https://public.test/id/player/?xml=1"))
        .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
    var r = lookup("").find("player");
    assertEquals("UNAVAILABLE", r.status());
    assertTrue(r.profileUrl().endsWith("/id/player/"));
    server.verify();
  }

  @Test
  void configuredLookupResolvesVanityThenReadsPlayerSummary() {
    server
        .expect(
            requestTo("https://api.test/ISteamUser/ResolveVanityURL/v1/?key=test&vanityurl=player"))
        .andRespond(
            withSuccess(
                "{\"response\":{\"success\":1,\"steamid\":\"" + ID + "\"}}",
                MediaType.APPLICATION_JSON));
    server
        .expect(
            requestTo("https://api.test/ISteamUser/GetPlayerSummaries/v2/?key=test&steamids=" + ID))
        .andRespond(
            withSuccess(
                "{\"response\":{\"players\":[{\"steamid\":\""
                    + ID
                    + "\",\"personaname\":\"From Steam\",\"communityvisibilitystate\":3}]}}",
                MediaType.APPLICATION_JSON));
    assertEquals("From Steam", lookup("test").find("player").profile().displayName());
    server.verify();
  }
}
