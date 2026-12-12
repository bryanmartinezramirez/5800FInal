package edu.cpp.game.analytics;

public class RecapBuilder {
  public record Recap(
      int year,
      long diaryMinutes,
      long sessions,
      String topGame,
      long topMinutes,
      int shelfGames,
      int completed,
      double completionPercent) {}

  private final int year;
  private long minutes, sessions, topMinutes;
  private String top;
  private int games, completed;

  public RecapBuilder(int year) {
    if (year < 1900 || year > 3000)
      throw new IllegalArgumentException("Use a four-digit year from 1900 to 3000.");
    this.year = year;
  }

  public RecapBuilder sessions(long count, long minutes) {
    this.sessions = count;
    this.minutes = minutes;
    return this;
  }

  public RecapBuilder mostPlayed(String title, long minutes) {
    this.top = title;
    this.topMinutes = minutes;
    return this;
  }

  public RecapBuilder shelf(int total, int completed) {
    this.games = total;
    this.completed = completed;
    return this;
  }

  public Recap build() {
    return new Recap(
        year,
        minutes,
        sessions,
        top,
        topMinutes,
        games,
        completed,
        games == 0 ? 0 : Math.round(1000.0 * completed / games) / 10.0);
  }
}
