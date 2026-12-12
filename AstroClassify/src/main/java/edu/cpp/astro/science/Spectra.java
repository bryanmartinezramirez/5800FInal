package edu.cpp.astro.science;

import java.util.*;
import java.util.function.ToDoubleFunction;

public final class Spectra {
  private Spectra() {}

  public record Bin(double wave, double flux, double error, boolean contaminated) {}

  public record Reference(String type, String source, List<Bin> bins) {}

  public record Match(
      String type, String source, double distance, double limit, Reference reference) {
    public boolean candidate() {
      return distance <= limit;
    }
  }

  public record Features(double j, double h, double k) {
    public double[] vector() {
      return new double[] {j, h, k};
    }

    public double distance(Features other) {
      return Math.sqrt(
          (Math.pow(j - other.j, 2) + Math.pow(h - other.h, 2) + Math.pow(k - other.k, 2)) / 3);
    }
  }

  public static List<Bin> ordered(List<Bin> input) {
    if (input.size() < 2 || input.size() > 100000)
      throw new IllegalArgumentException("A spectrum needs 2 to 100000 valid bins.");
    var bins = input.stream().sorted(Comparator.comparingDouble(Bin::wave)).toList();
    double last = 0;
    for (var b : bins) {
      if (!Double.isFinite(b.wave())
          || !Double.isFinite(b.flux())
          || !Double.isFinite(b.error())
          || b.wave() <= last
          || b.error() <= 0)
        throw new IllegalArgumentException(
            "Bins need unique positive wavelengths, finite flux and positive error.");
      last = b.wave();
    }
    return bins;
  }

  public static double median(double[] values) {
    if (values.length == 0)
      throw new IllegalArgumentException("Wavelength window has no valid samples.");
    double[] sorted = values.clone();
    Arrays.sort(sorted);
    int middle = sorted.length / 2;
    return sorted.length % 2 == 1 ? sorted[middle] : (sorted[middle - 1] + sorted[middle]) / 2;
  }

  public static double window(
      List<Bin> bins, double low, double high, ToDoubleFunction<Bin> value) {
    return median(
        bins.stream()
            .filter(b -> b.wave() >= low && b.wave() <= high)
            .mapToDouble(value)
            .toArray());
  }

  public static List<Bin> normalize(List<Bin> bins) {
    double scale = window(bins, 1.30, 1.45, Bin::flux);
    if (scale <= 0)
      throw new IllegalArgumentException(
          "Normalization requires positive median flux at 1.30–1.45 µm.");
    return bins.stream()
        .map(b -> new Bin(b.wave(), b.flux() / scale, b.error() / scale, b.contaminated()))
        .toList();
  }

  public static double snr(List<Bin> bins) {
    return window(bins, 1.30, 1.45, b -> b.flux() / b.error());
  }

  private static double ratio(List<Bin> bins, double a, double b, double c, double d) {
    double denominator = window(bins, c, d, Bin::flux);
    if (denominator <= 0)
      throw new IllegalArgumentException("A ratio denominator has nonpositive flux.");
    return window(bins, a, b, Bin::flux) / denominator;
  }

  public static Features features(List<Bin> bins) {
    return new Features(
        ratio(bins, 1.14, 1.18, 1.25, 1.29),
        ratio(bins, 1.48, 1.52, 1.58, 1.62),
        ratio(bins, 2.20, 2.24, 2.08, 2.12));
  }

  // Display only ratios with sufficient clean samples and a positive denominator.
  public record ReportedRatios(Double j, Double h, Double k) {
    public boolean complete() { return j != null && h != null && k != null; }
  }

  private static Double availableRatio(List<Bin> bins, double a, double b, double c, double d) {
    if (bins.stream().filter(x -> x.wave() >= a && x.wave() <= b).count() < 2
        || bins.stream().filter(x -> x.wave() >= c && x.wave() <= d).count() < 2) return null;
    try { double value = ratio(bins, a, b, c, d); return Double.isFinite(value) ? value : null; }
    catch (IllegalArgumentException e) { return null; }
  }

  public static ReportedRatios reportedRatios(List<Bin> bins) {
    return new ReportedRatios(availableRatio(bins, 1.14, 1.18, 1.25, 1.29),
        availableRatio(bins, 1.48, 1.52, 1.58, 1.62),
        availableRatio(bins, 2.20, 2.24, 2.08, 2.12));
  }

  public static OptionalDouble interpolate(List<Bin> bins, double x) {
    int lo = 0, hi = bins.size() - 1;
    if (x < bins.get(lo).wave() || x > bins.get(hi).wave()) return OptionalDouble.empty();
    while (hi - lo > 1) {
      int mid = (lo + hi) / 2;
      if (bins.get(mid).wave() <= x) lo = mid;
      else hi = mid;
    }
    var a = bins.get(lo);
    var b = bins.get(hi);
    if (x == a.wave()) return OptionalDouble.of(a.flux());
    if (x == b.wave()) return OptionalDouble.of(b.flux());
    if (b.wave() - a.wave() > .05) return OptionalDouble.empty();
    return OptionalDouble.of(
        a.flux() + (b.flux() - a.flux()) * (x - a.wave()) / (b.wave() - a.wave()));
  }
}
