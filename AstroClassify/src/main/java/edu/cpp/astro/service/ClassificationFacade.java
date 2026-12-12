package edu.cpp.astro.service;

import edu.cpp.astro.io.SpectrumImport;
import edu.cpp.astro.review.ReviewState;
import edu.cpp.astro.science.*;
import edu.cpp.astro.science.Spectra.*;
import java.io.*;
import java.util.*;
import org.slf4j.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.*;

@Service
public class ClassificationFacade {
  public record Stage(String analysis, String message) {}

  public record Result(
      String id,
      String filename,
      String algorithm,
      String family,
      String type,
      String source,
      boolean candidate,
      double distance,
      double threshold,
      double snr,
      ReportedRatios ratios,
      int cleanBins,
      List<OverlaySampler.Point> plot,
      List<String> steps,
      Integer hdu) {}

  private final ReferenceLibrary refs;
  private final CandidateStore store;
  private final ApplicationEventPublisher events;
  private final Map<String, Classifier> methods =
      Map.of(
          "RATIO",
          new Classifier.Ratio(),
          "TEMPLATE",
          new Classifier.Template(),
          "FOREST",
          new DemoForest());

  public ClassificationFacade(
      ReferenceLibrary refs, CandidateStore store, ApplicationEventPublisher events) {
    this.refs = refs;
    this.store = store;
    this.events = events;
  }

  private void stage(String id, List<String> trace, String name) {
    trace.add(name);
    events.publishEvent(new Stage(id, name));
  }

  public record PreviewPoint(double wave, double observed, boolean contaminated) {}
  public record Window(double low, double high, long cleanBins, boolean required) {}
  public record Preview(String filename, Integer hdu, int bins, int cleanBins,
      double minUm, double maxUm, double flaggedPercent, Double snr, ReportedRatios ratios,
      List<Window> windows, List<String> warnings, List<PreviewPoint> plot) {}

  // Preview never assigns a class or writes a candidate to the database.
  public Preview preview(String name, InputStream file, String method, Integer hdu) {
    if (!methods.containsKey(method)) throw new IllegalArgumentException("Unknown classifier.");
    var loader = SpectrumImport.forName(name);
    if (!(loader instanceof SpectrumImport.FitsCreator)) hdu = null;
    var raw = loader.load(file, hdu);
    var clean = raw.stream().filter(b -> !b.contaminated()).toList();
    double flagged = 100.0 * (raw.size() - clean.size()) / raw.size();
    var warnings = new ArrayList<String>();
    if (flagged > 20) warnings.add(String.format(Locale.ROOT, "%.1f%% flagged (%d of %d valid bins): above the 20%% automatic classification cutoff. The spectrum is still visible.", flagged, raw.size()-clean.size(), raw.size()));
    var windows = new ArrayList<Window>();
    for (var band : QualityChain.windows(false)) {
      boolean required = !method.equals("TEMPLATE") || band[0] == 1.30;
      long count = clean.stream().filter(b -> b.wave() >= band[0] && b.wave() <= band[1]).count();
      windows.add(new Window(band[0], band[1], count, required));
      if (required && count < 2) warnings.add(String.format(Locale.ROOT,
          "Insufficient clean coverage at %.2f–%.2f µm (need two bins).", band[0], band[1]));
    }
    Double snr = null;
    try { double value = Spectra.snr(clean); if (Double.isFinite(value)) snr = value; } catch (IllegalArgumentException ignored) {}
    if (snr == null) warnings.add("Median SNR at 1.30–1.45 µm is unavailable.");
    else if (snr <= 3) warnings.add("Low signal-to-noise: median SNR must exceed 3.");
    try { Spectra.normalize(clean); } catch (IllegalArgumentException e) { warnings.add(e.getMessage()); }
    double scale = raw.stream().mapToDouble(b -> Math.abs(b.flux())).max().orElse(0);
    if (scale == 0) scale = 1;
    var points = new ArrayList<PreviewPoint>();
    int stride = Math.max(1, (raw.size() + 799) / 800);
    for (int i = 0; i < raw.size(); i += stride) {
      var b = raw.get(i);
      points.add(new PreviewPoint(b.wave(), b.flux()/scale, b.contaminated()));
    }
    return new Preview(name, hdu, raw.size(), clean.size(), raw.get(0).wave(), raw.get(raw.size()-1).wave(),
        flagged, snr, Spectra.reportedRatios(clean), windows, warnings, points);
  }

  public Result run(String name, InputStream file, String method, String family, Integer hdu) {
    var classifier = methods.get(method);
    if (classifier == null) throw new IllegalArgumentException("Unknown classifier.");
    if (method.equals("FOREST") && !family.equals("DEMO"))
      throw new IllegalArgumentException(
          "The teaching forest was trained on synthetic M8/L3/T4 examples. Select DEMO.");
    var library = refs.get(family);
    String id = UUID.randomUUID().toString();
    var trace = new ArrayList<String>();
    var loader = SpectrumImport.forName(name);
    if (!(loader instanceof SpectrumImport.FitsCreator)) hdu = null;
    var raw = loader.load(file, hdu);
    stage(
        id,
        trace,
        "Imported " + raw.size() + " bins" + (hdu == null ? "" : " from FITS HDU " + hdu));
    var clean = QualityChain.forTemplate(method.equals("TEMPLATE")).handle(raw);
    var normalized = Spectra.normalize(clean);
    stage(id, trace, "Passed quality checks and normalized");
    var match = classifier.classify(normalized, library);
    stage(id, trace, "Compared with " + family + " references");
    if (match.distance() == Double.MAX_VALUE)
      throw new IllegalArgumentException("Insufficient overlap with reference spectra (at least eight and 60% of observed bins required).");
    var ratios = Spectra.reportedRatios(normalized);
    if (!ratios.complete())
      stage(id, trace, "Partial wavelength coverage: exploratory template match only; no full-band candidate selection");
    var plot = OverlaySampler.sample(normalized, match.reference().bins());
    var result =
        new Result(
            id,
            name,
            method,
            family,
            match.type(),
            match.source(),
            match.candidate() && ratios.complete(),
            match.distance(),
            match.limit(),
            Spectra.snr(clean),
            ratios,
            clean.size(),
            plot,
            trace,
            hdu);
    store.save(result, ReviewState.PENDING);
    return result;
  }
}

@Component
class ProgressObserver {
  private static final Logger LOG = LoggerFactory.getLogger(ProgressObserver.class);

  @EventListener
  public void record(ClassificationFacade.Stage stage) {
    LOG.info("Analysis {}: {}", stage.analysis(), stage.message());
  }
}
