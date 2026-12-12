package edu.cpp.game.catalog;

import edu.cpp.game.contracts.Models.Game;
import java.util.*;
import org.springframework.stereotype.Component;

@Component
public class DemoCatalog implements GameProvider {
  private final List<Game> games =
      List.of(
          new Game("steam-1085660", "Destiny 2", "Action RPG", "", "Demo catalog"),
          new Game("steam-620", "Portal 2", "Puzzle", "", "Demo catalog"),
          new Game("steam-413150", "Stardew Valley", "Simulation", "", "Demo catalog"),
          new Game("steam-1145360", "Hades", "Roguelike", "", "Demo catalog"),
          new Game("steam-1174180", "Red Dead Redemption 2", "Adventure", "", "Demo catalog"));

  public String name() {
    return "demo";
  }

  public List<Game> search(String q) {
    return games.stream()
        .filter(g -> g.title().toLowerCase(Locale.ROOT).contains(q.toLowerCase(Locale.ROOT)))
        .toList();
  }
}
