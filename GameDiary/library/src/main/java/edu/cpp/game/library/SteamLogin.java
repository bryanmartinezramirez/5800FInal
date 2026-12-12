package edu.cpp.game.library;

import jakarta.servlet.http.*;
import java.net.URI;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

@RestController
@RequestMapping("/api/accounts/steam")
public class SteamLogin {
  private static final String ENDPOINT = "https://steamcommunity.com/openid/login",
      NS = "http://specs.openid.net/auth/2.0",
      IDENTIFIER = NS + "/identifier_select";
  private final String base;
  private final OtherServices services;
  private final RestClient http;
  private final Profiles profiles;

  public SteamLogin(
      @Value("${PUBLIC_BASE_URL:http://localhost:8080}") String base,
      OtherServices services,
      RestClient http,
      Profiles profiles) {
    this.base = base.replaceAll("/+$", "");
    this.services = services;
    this.http = http;
    this.profiles = profiles;
  }

  private String callback(String state) {
    return base + "/api/accounts/steam/return?state=" + state;
  }

  @GetMapping("/connect")
  public ResponseEntity<Void> connect(HttpServletRequest req, HttpServletResponse res) {
    String state = UUID.randomUUID().toString();
    var session = req.getSession();
    session.setAttribute("steamState", state);
    session.setAttribute("steamPlayer", profiles.resolve(req, res));
    URI target =
        UriComponentsBuilder.fromUriString(ENDPOINT)
            .queryParam("openid.ns", NS)
            .queryParam("openid.mode", "checkid_setup")
            .queryParam("openid.return_to", callback(state))
            .queryParam("openid.realm", base + "/")
            .queryParam("openid.identity", IDENTIFIER)
            .queryParam("openid.claimed_id", IDENTIFIER)
            .build()
            .encode()
            .toUri();
    return ResponseEntity.status(302).location(target).build();
  }

  @GetMapping("/return")
  public ResponseEntity<Void> finish(
      @RequestParam Map<String, String> fields, HttpServletRequest req, HttpServletResponse res) {
    var session = req.getSession(false);
    String state = fields.get("state");
    if (session == null || state == null || !state.equals(session.getAttribute("steamState")))
      throw new IllegalArgumentException("Steam login expired. Start again.");
    String player = (String) session.getAttribute("steamPlayer");
    session.removeAttribute("steamState");
    session.removeAttribute("steamPlayer");
    if (!profiles.resolve(req, res).equals(player))
      throw new IllegalArgumentException("Profile changed during sign-in.");
    String claim = fields.getOrDefault("openid.claimed_id", "");
    var signed = new HashSet<>(Arrays.asList(fields.getOrDefault("openid.signed", "").split(",")));
    if (!"id_res".equals(fields.get("openid.mode"))
        || !NS.equals(fields.get("openid.ns"))
        || !ENDPOINT.equals(fields.get("openid.op_endpoint"))
        || !callback(state).equals(fields.get("openid.return_to"))
        || !claim.equals(fields.get("openid.identity"))
        || !claim.matches("https://steamcommunity[.]com/openid/id/[0-9]{17}")
        || !signed.containsAll(
            Set.of(
                "op_endpoint",
                "claimed_id",
                "identity",
                "return_to",
                "response_nonce",
                "assoc_handle")))
      throw new IllegalArgumentException("Steam identity could not be verified.");
    String nonce = fields.getOrDefault("openid.response_nonce", "");
    try {
      if (Math.abs(
              Duration.between(Instant.parse(nonce.substring(0, 20)), Instant.now()).toSeconds())
          > 600) throw new IllegalArgumentException();
    } catch (RuntimeException e) {
      throw new IllegalArgumentException("Steam login response expired.");
    }
    var form = new LinkedMultiValueMap<String, String>();
    fields.forEach(
        (k, v) -> {
          if (k.startsWith("openid.")) form.add(k, v);
        });
    form.set("openid.mode", "check_authentication");
    String verification =
        http.post()
            .uri(ENDPOINT)
            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .body(form)
            .retrieve()
            .body(String.class);
    if (verification == null || verification.lines().noneMatch("is_valid:true"::equals))
      throw new IllegalArgumentException("Steam did not verify this identity.");
    services.link(player, claim.substring(claim.lastIndexOf('/') + 1));
    return ResponseEntity.status(303).location(URI.create(base + "/?steam=linked")).build();
  }
}
