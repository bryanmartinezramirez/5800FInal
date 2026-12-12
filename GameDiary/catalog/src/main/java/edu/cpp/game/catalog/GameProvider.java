package edu.cpp.game.catalog;

import edu.cpp.game.contracts.Models.Game;
import java.util.List;

public interface GameProvider {
  String name();

  default boolean available() {
    return true;
  }

  List<Game> search(String query);
}
