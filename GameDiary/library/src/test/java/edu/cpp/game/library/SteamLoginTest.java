package edu.cpp.game.library;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.http.*;
import org.springframework.mock.web.*;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class SteamLoginTest {
  @Test
  void finalizesOnlyProviderConfirmedIdentityAndConsumesChallenge() {
    var builder = RestClient.builder();
    var server = MockRestServiceServer.bindTo(builder).build();
    String endpoint = "https://steamcommunity.com/openid/login";
    server
        .expect(requestTo(endpoint))
        .andExpect(method(HttpMethod.POST))
        .andRespond(
            withSuccess(
                "ns:http://specs.openid.net/auth/2.0\nis_valid:true\n", MediaType.TEXT_PLAIN));
    var profiles = mock(Profiles.class);
    var services = mock(OtherServices.class);
    var req = new MockHttpServletRequest();
    var res = new MockHttpServletResponse();
    when(profiles.resolve(req, res)).thenReturn("p");
    var login = new SteamLogin("http://localhost:8080", services, builder.build(), profiles);
    assertEquals(302, login.connect(req, res).getStatusCode().value());
    String state = (String) req.getSession().getAttribute("steamState");
    String id = "76561198000000000", claim = "https://steamcommunity.com/openid/id/" + id;
    var fields = new HashMap<String, String>();
    fields.put("state", state);
    fields.put("openid.mode", "id_res");
    fields.put("openid.ns", "http://specs.openid.net/auth/2.0");
    fields.put("openid.op_endpoint", endpoint);
    fields.put("openid.claimed_id", claim);
    fields.put("openid.identity", claim);
    fields.put(
        "openid.return_to", "http://localhost:8080/api/accounts/steam/return?state=" + state);
    fields.put(
        "openid.signed", "op_endpoint,claimed_id,identity,return_to,response_nonce,assoc_handle");
    fields.put("openid.response_nonce", Instant.now().truncatedTo(ChronoUnit.SECONDS) + "abc");
    fields.put("openid.assoc_handle", "test");
    fields.put("openid.sig", "test");
    assertEquals(303, login.finish(fields, req, res).getStatusCode().value());
    verify(services).link("p", id);
    server.verify();
    assertThrows(IllegalArgumentException.class, () -> login.finish(fields, req, res));
  }

  @Test
  void ignoresCallbackWithoutActiveChallenge() {
    var services = mock(OtherServices.class);
    var login =
        new SteamLogin(
            "http://localhost:8080", services, RestClient.create(), mock(Profiles.class));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            login.finish(
                Map.of("state", "none"),
                new MockHttpServletRequest(),
                new MockHttpServletResponse()));
    verifyNoInteractions(services);
  }
}
