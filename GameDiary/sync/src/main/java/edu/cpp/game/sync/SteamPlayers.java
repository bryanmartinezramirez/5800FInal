package edu.cpp.game.sync;

import com.fasterxml.jackson.databind.JsonNode;
import edu.cpp.game.contracts.Models;
import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.*;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.*;
import org.springframework.web.util.*;
import org.w3c.dom.Element;

/** Looks up one public-facing Steam identity. Only Valve endpoints receive requests. */
@Service
public class SteamPlayers {
  record Target(String kind, String value) {}

  public record Profile(
      String steamId, String displayName, String avatar, String visibility, String url) {}

  public record Result(
      Profile profile, String status, String message, String profileUrl, String searchUrl) {}

  private static final String COMMUNITY = "https://steamcommunity.com";
  private static final Pattern VANITY = Pattern.compile("[A-Za-z0-9_-]{2,64}");
  private static final Pattern ID = Pattern.compile("[0-9]{17}");
  private static final Pattern PATH = Pattern.compile("^/(id|profiles)/([^/]+)/?$");
  private final RestClient http;
  private final String key, community, api;

  public SteamPlayers(
      RestClient http,
      @Value("${STEAM_API_KEY:}") String key,
      @Value("${steam.community-url:https://steamcommunity.com}") String community,
      @Value("${steam.web-url:https://api.steampowered.com}") String api) {
    this.http = http;
    this.key = key;
    this.community = community;
    this.api = api;
  }

  static Target target(String term) {
    String lower = term.toLowerCase(Locale.ROOT);
    if (term.contains("://")
        || lower.startsWith("steamcommunity.com/")
        || lower.startsWith("www.steamcommunity.com/")) {
      URI uri;
      try {
        uri = URI.create(term.contains("://") ? term : "https://" + term);
      } catch (IllegalArgumentException bad) {
        throw invalidLink();
      }
      if (!("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
          || !("steamcommunity.com".equalsIgnoreCase(uri.getHost())
              || "www.steamcommunity.com".equalsIgnoreCase(uri.getHost()))
          || uri.getUserInfo() != null
          || uri.getPort() != -1) throw invalidLink();
      var path = PATH.matcher(uri.getRawPath());
      if (!path.matches()) throw invalidLink();
      if (!(path.group(1).equals("id") ? VANITY : ID).matcher(path.group(2)).matches())
        throw invalidLink();
      return new Target(path.group(1), path.group(2));
    }
    if (ID.matcher(term).matches()) return new Target("profiles", term);
    if (VANITY.matcher(term).matches()) return new Target("id", term);
    return null;
  }

  private static IllegalArgumentException invalidLink() {
    return new IllegalArgumentException(
        "Use a Steam Community profile link ending in /id/custom-name or /profiles/17-digit-ID.");
  }

  public Result find(String input) {
    String q = Models.required(input, 240, "Steam name or profile");
    // Steam search links are not profile links. Extract their display-name query only.
    String searchTerm = searchTerm(q);
    if (searchTerm != null) return new Result(null, "SEARCH",
        "Open Steam's matching players, then copy the actual profile URL from the chosen result.", null,
        COMMUNITY + "/search/users/#text=" + UriUtils.encode(searchTerm, StandardCharsets.UTF_8));
    var t = target(q);
    String search =
        COMMUNITY
            + "/search/users/#text="
            + UriUtils.encode(t == null ? q : t.value(), StandardCharsets.UTF_8);
    if (t == null)
      return new Result(
          null,
          "SEARCH",
          "Steam Community lists players with matching display names.",
          null,
          search);
    String link = COMMUNITY + "/" + t.kind() + "/" + t.value() + "/";
    try {
      Profile profile;
      if (key.isBlank()) profile = communityProfile(t);
      else {
        // An unavailable API credential should still allow the public profile preview.
        try {
          profile = webProfile(t);
        } catch (RestClientException unavailable) {
          profile = communityProfile(t);
        }
      }
      if (profile == null)
        return new Result(
            null,
            "NOT_FOUND",
            "No exact Steam profile was found. Try the display-name search on Steam.",
            link,
            search);
      return new Result(profile, "FOUND", "", profile.url(), search);
    } catch (Exception unavailable) {
      return new Result(
          null,
          "UNAVAILABLE",
          "Steam's profile preview is unavailable. Open the public profile or search Steam"
              + " Community.",
          link,
          search);
    }
  }

  static String searchTerm(String q) {
    try {
      URI u=URI.create(q);
      if (!("https".equalsIgnoreCase(u.getScheme()) || "http".equalsIgnoreCase(u.getScheme()))
          || !"steamcommunity.com".equalsIgnoreCase(u.getHost()) || u.getUserInfo()!=null || u.getPort()!=-1
          || !"/search/users/".equals(u.getPath())) return null;
      String f=u.getRawFragment();
      if(f==null || !f.startsWith("text=")) return null;
      return Models.required(UriUtils.decode(f.substring(5),StandardCharsets.UTF_8),160,"Steam display name");
    } catch (IllegalArgumentException invalid) { return null; }
  }

  private Profile webProfile(Target t) {
    String id = t.value();
    if (t.kind().equals("id")) {
      var r =
          http.get()
              .uri(api + "/ISteamUser/ResolveVanityURL/v1/?key={key}&vanityurl={name}", key, id)
              .retrieve()
              .body(JsonNode.class);
      if (r == null) throw new RestClientException("Missing Steam response");
      var reply = r.path("response");
      if (reply.path("success").asInt() == 42) return null;
      id = reply.path("steamid").asText();
      if (!ID.matcher(id).matches()) throw new RestClientException("Incomplete Steam response");
    }
    var r =
        http.get()
            .uri(api + "/ISteamUser/GetPlayerSummaries/v2/?key={key}&steamids={id}", key, id)
            .retrieve()
            .body(JsonNode.class);
    if (r == null || !r.path("response").path("players").isArray())
      throw new RestClientException("Missing Steam players");
    var player = r.path("response").path("players").path(0);
    if (player.isMissingNode()) return null;
    if (!id.equals(player.path("steamid").asText()))
      throw new RestClientException("Unexpected Steam account");
    return profile(
        id,
        player.path("personaname").asText(),
        player.path("avatarfull").asText(),
        player.path("communityvisibilitystate").asInt() == 3);
  }

  private Profile communityProfile(Target t) throws Exception {
    String url = community + "/" + t.kind() + "/" + t.value() + "/?xml=1";
    byte[] bytes =
        http.get()
            .uri(url)
            .exchange(
                (req, res) -> {
                  if (res.getStatusCode().value() == 404) return null;
                  if (!res.getStatusCode().is2xxSuccessful())
                    throw new IOException("Steam unavailable");
                  byte[] xml = res.getBody().readNBytes(512 * 1024 + 1);
                  if (xml.length > 512 * 1024) throw new IOException("Steam response too large");
                  return xml;
                });
    if (bytes == null) return null;
    var f = DocumentBuilderFactory.newInstance();
    f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
    f.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
    f.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
    f.setXIncludeAware(false);
    f.setExpandEntityReferences(false);
    var doc = f.newDocumentBuilder().parse(new ByteArrayInputStream(bytes)).getDocumentElement();
    if (doc.getTagName().equals("response")
        && field(doc, "error").toLowerCase(Locale.ROOT).contains("could not be found")) return null;
    String id = field(doc, "steamID64"), name = field(doc, "steamID");
    if (!"profile".equals(doc.getTagName())
        || !ID.matcher(id).matches()
        || name.isBlank()
        || t.kind().equals("profiles") && !id.equals(t.value()))
      throw new IOException("Steam profile unavailable");
    return profile(
        id, name, field(doc, "avatarFull"), "public".equalsIgnoreCase(field(doc, "privacyState")));
  }

  private static String field(Element root, String name) {
    var list = root.getElementsByTagName(name);
    return list.getLength() == 0 ? "" : list.item(0).getTextContent().strip();
  }

  private static Profile profile(String id, String name, String avatar, boolean visible) {
    return new Profile(
        id,
        name,
        avatar.startsWith("https://") ? avatar : "",
        visible ? "Public" : "Limited visibility",
        COMMUNITY + "/profiles/" + id + "/");
  }
}
