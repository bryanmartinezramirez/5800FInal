package edu.cpp.astro;

import static org.junit.jupiter.api.Assertions.*;

import edu.cpp.astro.io.SpectrumImport;
import edu.cpp.astro.review.ReviewState;
import edu.cpp.astro.science.*;
import edu.cpp.astro.science.Spectra.*;
import java.io.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class ScienceTest {
  private final List<Bin> observation = ReferenceLibrary.curve(2, 17, .009);

  @Test
  void normalizationPreservesSignalToNoise() {
    var normalized = Spectra.normalize(observation);
    assertEquals(1, Spectra.window(normalized, 1.30, 1.45, Bin::flux), 1e-9);
    assertEquals(Spectra.snr(observation), Spectra.snr(normalized), 1e-9);
  }

  @Test
  void ratiosAreWindowFluxOverPeakFlux() {
    var flat =
        observation.stream()
            .map(b -> new Bin(b.wave(), b.wave() >= 2.20 && b.wave() <= 2.24 ? 3 : 2, .1, false))
            .toList();
    assertEquals(new Features(1, 1, 1.5), Spectra.features(flat));
  }

  @Test
  void requiresStrictlyMoreThanThreeSnr() {
    var low = observation.stream().map(b -> new Bin(b.wave(), 3, 1, false)).toList();
    assertTrue(
        assertThrows(IllegalArgumentException.class, () -> QualityChain.standard().handle(low))
            .getMessage()
            .contains("signal"));
  }

  @Test
  void stopsAtContaminationAndCoverage() {
    var bad = observation.stream().map(b -> new Bin(b.wave(), 1, 1, b.wave() < 1.7)).toList();
    assertTrue(
        assertThrows(IllegalArgumentException.class, () -> QualityChain.standard().handle(bad))
            .getMessage()
            .contains("contaminated"));
    assertThrows(
        IllegalArgumentException.class,
        () -> QualityChain.standard().handle(observation.subList(0, 50)));
  }

  @Test
  void handlesEvenMedianAndInterpolationGaps() {
    assertEquals(2.5, Spectra.median(new double[] {1, 2, 3, 7}));
    assertTrue(
        Spectra.interpolate(List.of(new Bin(1, 1, .1, false), new Bin(1.2, 2, .1, false)), 1.1)
            .isEmpty());
  }

  @Test
  void factoriesAdaptAngstromFitsAndCsvEquivalently() throws Exception {
    try (var f = getClass().getResourceAsStream("/static/samples/demo-T4.fits");
        var c = getClass().getResourceAsStream("/static/samples/demo-T4.csv")) {
      var fits = SpectrumImport.forName("obs.fits").load(f, 1);
      var csv = SpectrumImport.forName("obs.csv").load(c, null);
      assertEquals(csv.size(), fits.size());
      assertEquals(csv.get(51).wave(), fits.get(51).wave(), 1e-10);
      assertEquals(csv.get(51).flux(), fits.get(51).flux(), 1e-6);
    }
  }

  @Test
  void strategiesRecognizeSeparateNoisyFixture() throws Exception {
    var refs = new ReferenceLibrary("").get("DEMO");
    for (Classifier classifier :
        List.of(new Classifier.Ratio(), new Classifier.Template(), new DemoForest())) {
      var match = classifier.classify(Spectra.normalize(observation), refs);
      assertEquals("T4", match.type());
      assertTrue(match.candidate());
    }
  }

  @Test
  void reviewRequiresReopeningTerminalDecisions() {
    ReviewState.PENDING.require(ReviewState.FLAGGED);
    ReviewState.FLAGGED.require(ReviewState.ACCEPTED);
    assertThrows(
        IllegalStateException.class, () -> ReviewState.ACCEPTED.require(ReviewState.REJECTED));
    ReviewState.ACCEPTED.require(ReviewState.PENDING);
  }
}
