package edu.cpp.game.library;

import com.fasterxml.jackson.databind.JsonNode;
import edu.cpp.game.contracts.Models.*;
import jakarta.servlet.http.*;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class LibraryController {
  private final LibraryService library;
  private final Profiles profiles;
  private final OtherServices other;

  public LibraryController(LibraryService library, Profiles profiles, OtherServices other) {
    this.library = library;
    this.profiles = profiles;
    this.other = other;
  }

  @ModelAttribute("player")
  String player(HttpServletRequest req, HttpServletResponse res) {
    return profiles.resolve(req, res);
  }

  @GetMapping("/profile")
  public Map<String, String> profile(@ModelAttribute("player") String p) {
    return profiles.get(p);
  }

  @PatchMapping("/profile")
  public void rename(@ModelAttribute("player") String p, @RequestBody Map<String, String> data) {
    profiles.rename(p, data.get("name"));
  }

  @GetMapping("/games/search")
  public Game[] search(
      @RequestParam String q, @RequestParam(defaultValue = "steam") String provider) {
    return other.search(q, provider);
  }

  @GetMapping("/games/providers")
  public JsonNode providers() {
    return other.providers();
  }

  @GetMapping("/players/steam")
  public JsonNode findPlayer(@RequestParam String q) {
    return other.playerSearch(q);
  }

  @GetMapping("/games/{id}")
  public Game game(@PathVariable String id) {
    return other.game(id);
  }

  @GetMapping("/library")
  public List<LibraryService.Shelf> shelf(@ModelAttribute("player") String p) {
    return library.shelf(p);
  }

  @PostMapping("/library")
  @ResponseStatus(HttpStatus.CREATED)
  public void add(@ModelAttribute("player") String p, @RequestBody Map<String, String> data) {
    library.add(
        p, other.game(edu.cpp.game.contracts.Models.required(data.get("id"), 100, "Game ID")), 0);
  }

  public record StateEdit(PlayState status, int version) {}

  @PatchMapping("/library/{id}/status")
  public void change(
      @ModelAttribute("player") String p, @PathVariable String id, @RequestBody StateEdit edit) {
    if (edit.status() == null) throw new IllegalArgumentException("Select a state.");
    library.change(p, id, edit.status(), edit.version());
  }

  public record ReviewEdit(String id, Double rating, String text) {}

  @PostMapping("/reviews")
  public void review(@ModelAttribute("player") String p, @RequestBody ReviewEdit data) {
    library.review(p, data.id(), data.rating(), data.text());
  }

  public record SessionEdit(String id, LocalDate day, int minutes) {}

  @PostMapping("/diary")
  @ResponseStatus(HttpStatus.CREATED)
  public Session log(@ModelAttribute("player") String p, @RequestBody SessionEdit data) {
    return library.log(p, data.id(), data.day(), data.minutes());
  }

  @GetMapping("/diary")
  public List<Session> diary(@ModelAttribute("player") String p) {
    return library.sessions(p);
  }

  @GetMapping("/feed")
  public List<LibraryService.Review> feed() {
    return library.feed();
  }

  @GetMapping("/statistics")
  public JsonNode stats(
      @ModelAttribute("player") String p, @RequestParam(required = false) Integer year) {
    return other.stats(p, year == null ? Year.now().getValue() : year);
  }

  @GetMapping("/accounts/steam")
  public JsonNode account(@ModelAttribute("player") String p) {
    return other.account(p);
  }

  @PostMapping("/accounts/steam/sync")
  @ResponseStatus(HttpStatus.ACCEPTED)
  public JsonNode sync(@ModelAttribute("player") String p, @RequestBody Map<String, String> data) {
    return other.start(p, edu.cpp.game.contracts.Models.required(data.get("mode"), 8, "Mode"));
  }

  @GetMapping("/jobs/{id}")
  public JsonNode job(@ModelAttribute("player") String p, @PathVariable String id) {
    return other.job(p, id);
  }
}
