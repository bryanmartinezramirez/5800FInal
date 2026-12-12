package edu.cpp.astro.science;

import edu.cpp.astro.science.Spectra.*;
import java.util.*;

public interface Classifier {
  Match classify(List<Bin> normalized, List<Reference> references);

  static Match nearest(
      List<Reference> refs, java.util.function.ToDoubleFunction<Reference> distance, double limit) {
    return refs.stream()
        .map(r -> new Match(r.type(), r.source(), distance.applyAsDouble(r), limit, r))
        .min(Comparator.comparingDouble(Match::distance))
        .orElseThrow();
  }

  final class Ratio implements Classifier {
    public Match classify(List<Bin> data, List<Reference> refs) {
      Features actual = Spectra.features(data);
      return nearest(refs, r -> actual.distance(Spectra.features(r.bins())), .13);
    }
  }

  final class Template implements Classifier {
    public Match classify(List<Bin> data, List<Reference> refs) {
      return nearest(refs, r -> weightedRms(data, r.bins()), .24);
    }

    private double weightedRms(List<Bin> data, List<Bin> standard) {
      double sum = 0, weights = 0;
      int used = 0;
      for (Bin b : data) {
        var standardFlux = Spectra.interpolate(standard, b.wave());
        if (standardFlux.isEmpty()) continue;
        double weight = 1 / (b.error() * b.error());
        sum += weight * Math.pow(b.flux() - standardFlux.getAsDouble(), 2);
        weights += weight;
        used++;
      }
      return used >= Math.max(8, data.size() * .6) ? Math.sqrt(sum / weights) : Double.MAX_VALUE;
    }
  }
}
