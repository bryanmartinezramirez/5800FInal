package edu.cpp.game.contracts;

import java.util.Set;

/** Resolves image references for search results, imported games and previously saved shelves. */
public final class GameArt {
  private static final Set<String> INCLUDED =
      Set.of("620", "1085660", "413150", "1145360", "1174180", "3240220");

  private GameArt() {}

  public static String cover(String id, String source) {
    if (id != null && id.matches("steam-[0-9]+")) {
      String app = id.substring(6);
      if (INCLUDED.contains(app)) return "/artwork/" + app + ".jpg";
      if (source != null && source.startsWith("https://")) return source;
      return "https://shared.fastly.steamstatic.com/store_item_assets/steam/apps/"
          + app
          + "/header.jpg";
    }
    return source != null && source.startsWith("https://") ? source : "";
  }
}
