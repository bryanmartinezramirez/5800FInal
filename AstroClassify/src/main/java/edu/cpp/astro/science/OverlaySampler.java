package edu.cpp.astro.science;

import edu.cpp.astro.science.Spectra.Bin;
import java.util.*;

public final class OverlaySampler {
  public record Point(double wave, double observed, Double reference) {}

  private OverlaySampler() {}

  public static List<Point> sample(List<Bin> observation, List<Bin> standard) {
    int stride = Math.max(1, (observation.size() + 799) / 800);
    var points = new ArrayList<Point>();
    for (int i = 0; i < observation.size(); i += stride) {
      Bin b = observation.get(i);
      var flux = Spectra.interpolate(standard, b.wave());
      points.add(new Point(b.wave(), b.flux(), flux.isPresent() ? flux.getAsDouble() : null));
    }
    return List.copyOf(points);
  }
}
