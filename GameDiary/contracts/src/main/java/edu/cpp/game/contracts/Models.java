package edu.cpp.game.contracts;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;

public final class Models {
  private Models() {}

  public record Game(String id, String title, String genre, String cover, String source) {
    public Game {
      cover = GameArt.cover(id, cover);
    }
  }

  public record Owned(Game game, int minutes) {}

  public record ImportRequest(String job, String player, String mode) {}

  public record Imported(String job, List<Owned> games) {}

  public record Envelope(String id, String type, String player, JsonNode body) {}

  public record GameStatus(String gameId, String title, String status, int version) {}

  public record Session(String id, String gameId, String title, String day, int minutes) {}

  public static String required(String value, int max, String name) {
    if (value == null || value.isBlank() || value.strip().length() > max)
      throw new IllegalArgumentException(name + " is required (up to " + max + " characters).");
    return value.strip();
  }
}
