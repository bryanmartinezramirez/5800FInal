package edu.cpp.astro.science;

import edu.cpp.astro.science.Spectra.Bin;
import java.util.*;

public final class QualityChain {
  public abstract static class Check {
    private final Check next;

    protected Check(Check next) {
      this.next = next;
    }

    protected abstract List<Bin> apply(List<Bin> bins);

    public final List<Bin> handle(List<Bin> bins) {
      var checked = apply(bins);
      return next == null ? checked : next.handle(checked);
    }
  }

  public static class ContaminationCheck extends Check {
    public ContaminationCheck(Check next) {
      super(next);
    }

    protected List<Bin> apply(List<Bin> bins) {
      var clean = bins.stream().filter(b -> !b.contaminated()).toList();
      if (bins.size() - clean.size() > .20 * bins.size())
        throw new IllegalArgumentException("More than 20% of bins are contaminated.");
      return clean;
    }
  }

  public static double[][] windows(boolean template) {
    double[][] windows = {
        {1.30, 1.45},
        {1.14, 1.18},
        {1.25, 1.29},
        {1.48, 1.52},
        {1.58, 1.62},
        {2.20, 2.24},
        {2.08, 2.12}
      };
    return template ? new double[][] {{1.30, 1.45}} : windows;
  }

  public static class CoverageCheck extends Check {
    private final boolean full;

    public CoverageCheck(Check next) { this(next, true); }

    public CoverageCheck(Check next, boolean full) {
      super(next);
      this.full = full;
    }

    protected List<Bin> apply(List<Bin> bins) {
      for (var band : windows(!full))
        if (bins.stream().filter(b -> b.wave() >= band[0] && b.wave() <= band[1]).count() < 2)
          throw new IllegalArgumentException(
              "Insufficient coverage at "
                  + band[0]
                  + "–"
                  + band[1]
                  + " µm (two clean bins required).");
      return bins;
    }
  }

  public static class SnrCheck extends Check {
    public SnrCheck(Check next) {
      super(next);
    }

    protected List<Bin> apply(List<Bin> bins) {
      if (Spectra.snr(bins) <= 3)
        throw new IllegalArgumentException("Low signal-to-noise. Median SNR must exceed 3.");
      return bins;
    }
  }

  public static Check standard() {
    return forTemplate(false);
  }

  public static Check forTemplate(boolean template) {
    return new ContaminationCheck(new CoverageCheck(new SnrCheck(null), !template));
  }
}
