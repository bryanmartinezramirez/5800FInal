package edu.cpp.game.library;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class RulesTest {
  @Test
  void acceptsOnlyHalfStars() {
    assertEquals(4.5, LibraryService.rating(4.5));
    for (var n : new double[] {0, 5.5, 3.7, Double.NaN})
      assertThrows(IllegalArgumentException.class, () -> LibraryService.rating(n));
  }

  @Test
  void statesTrackPlayingAndReplay() {
    PlayState.BACKLOG.require(PlayState.PLAYING);
    PlayState.PLAYING.require(PlayState.COMPLETED);
    PlayState.COMPLETED.require(PlayState.PLAYING);
    assertThrows(IllegalStateException.class, () -> PlayState.BACKLOG.require(PlayState.COMPLETED));
  }

  @Test
  void sessionDatesAndDuration() {
    LibraryService.validateSession(LocalDate.now(), 1440);
    assertThrows(
        IllegalArgumentException.class,
        () -> LibraryService.validateSession(LocalDate.now().plusDays(1), 1));
    assertThrows(
        IllegalArgumentException.class, () -> LibraryService.validateSession(LocalDate.now(), 0));
  }
}
