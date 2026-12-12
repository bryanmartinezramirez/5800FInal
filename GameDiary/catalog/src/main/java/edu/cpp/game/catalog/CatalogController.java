package edu.cpp.game.catalog;

import edu.cpp.game.contracts.Models.Game;
import java.util.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/games")
public class CatalogController {
  private final CachedCatalogProxy catalog;

  public CatalogController(CachedCatalogProxy catalog) {
    this.catalog = catalog;
  }

  @GetMapping("/search")
  public List<Game> search(
      @RequestParam String q, @RequestParam(defaultValue = "steam") String provider) {
    return catalog.search(provider, q);
  }

  @GetMapping("/providers")
  public Map<String, Boolean> providers() {
    return catalog.availability();
  }

  @GetMapping("/{id}")
  public Game game(@PathVariable String id) {
    return catalog.find(id);
  }
}
