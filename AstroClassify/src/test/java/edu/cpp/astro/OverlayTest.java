package edu.cpp.astro;

import static org.junit.jupiter.api.Assertions.*;

import edu.cpp.astro.science.*;
import edu.cpp.astro.science.Spectra.Bin;
import java.util.*;
import org.junit.jupiter.api.Test;

class OverlayTest {
  @Test
  void preservesObservedBinsAndMarksUncoveredReference() {
    var observation =
        List.of(new Bin(1, 5, .1, false), new Bin(1.01, 3, .1, false), new Bin(1.02, 4, .1, false));
    var points = OverlaySampler.sample(observation, observation.subList(1, 3));
    assertNull(points.get(0).reference());
    assertEquals(3, points.get(1).reference());
    assertEquals(5, points.get(0).observed());
  }
}
