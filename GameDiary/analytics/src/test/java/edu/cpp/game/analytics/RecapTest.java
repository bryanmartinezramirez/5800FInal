package edu.cpp.game.analytics;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class RecapTest {
  @Test
  void emptyShelfHasZeroPercent() {
    assertEquals(0, new RecapBuilder(2026).build().completionPercent());
  }

  @Test
  void separatesCurrentShelfFromAnnualSessions() {
    var r = new RecapBuilder(2025).sessions(2, 90).mostPlayed("Portal 2", 70).shelf(3, 2).build();
    assertEquals(66.7, r.completionPercent());
    assertEquals(90, r.diaryMinutes());
    assertEquals("Portal 2", r.topGame());
    assertEquals(2025, r.year());
  }
}
