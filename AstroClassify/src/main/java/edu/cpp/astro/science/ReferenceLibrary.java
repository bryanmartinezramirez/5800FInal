package edu.cpp.astro.science;

import edu.cpp.astro.science.Spectra.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class ReferenceLibrary {
  private final Map<String, List<Reference>> groups = new LinkedHashMap<>();
  public static final List<String> TYPES = List.of("M8", "L3", "T4");

  public ReferenceLibrary(@Value("${astro.reference-dir:}") String directory) throws IOException {
    List<Reference> demo = new ArrayList<>();
    for (int i = 0; i < TYPES.size(); i++)
      demo.add(
          new Reference(
              TYPES.get(i), "Illustrative synthetic reference", Spectra.normalize(curve(i, 0, 0))));
    groups.put("DEMO", List.copyOf(demo));
    Path dir = directory.isBlank() ? null : Path.of(directory).toAbsolutePath().normalize();
    if (dir != null && Files.isRegularFile(dir.resolve("index.tsv"))) {
      load(
          name -> {
            Path file = dir.resolve(name).normalize();
            if (!file.startsWith(dir))
              throw new IOException("Reference path is outside its directory.");
            return Files.newInputStream(file);
          });
    } else {
      load(
          name -> {
            InputStream in = ReferenceLibrary.class.getResourceAsStream("/reference-data/" + name);
            if (in == null) throw new FileNotFoundException(name);
            return in;
          });
    }
  }

  private interface Fileset {
    InputStream open(String name) throws IOException;
  }

  private static List<String> lines(InputStream input) throws IOException {
    try (var reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
      return reader.lines().toList();
    }
  }

  private void load(Fileset files) throws IOException {
    for (String line : lines(files.open("index.tsv"))) {
      if (line.isBlank() || line.startsWith("#")) continue;
      String[] c = line.split("\t", -1);
      if (c.length != 4
          || !Set.of("SPLAT", "SAND").contains(c[0])
          || c[1].isBlank()
          || c[3].isBlank()) throw new IOException("Invalid reference manifest.");
      List<Bin> bins;
      if (c[0].equals("SAND") && c[2].toLowerCase(Locale.ROOT).endsWith(".fits")) {
        try (var in = files.open(c[2])) {
          bins = edu.cpp.astro.io.SandModelAdapter.read(in);
        }
      } else {
        bins = new ArrayList<>();
        for (String row : lines(files.open(c[2]))) {
          if (row.isBlank() || row.stripLeading().startsWith("#")) continue;
          String[] data = row.trim().split("[,\\s]+");
          double wave = Double.parseDouble(data[0]), flux = Double.parseDouble(data[1]);
          if (Double.isFinite(wave) && Double.isFinite(flux))
            bins.add(new Bin(wave, flux, 1, false));
        }
      }
      var ref = new Reference(c[1], c[0] + " · " + c[3], Spectra.normalize(Spectra.ordered(bins)));
      Spectra.features(ref.bins());
      groups.computeIfAbsent(c[0], k -> new ArrayList<>()).add(ref);
    }
  }

  public Set<String> families() {
    return groups.keySet();
  }

  public List<Reference> get(String family) {
    var result = groups.get(family);
    if (result == null) throw new IllegalArgumentException("Reference family is unavailable.");
    return result;
  }

  private static double peak(double wave, double center, double width) {
    return Math.exp(-.5 * Math.pow((wave - center) / width, 2));
  }

  // Analytic classroom fixtures. No measured spectra or model-grid outputs are embedded here.
  public static List<Bin> curve(int type, long seed, double noise) {
    var rng = new Random(seed);
    var bins = new ArrayList<Bin>();
    for (int i = 0; i <= 270; i++) {
      double x = (1050 + 5 * i) / 1000.0;
      double y =
          0.72
              + .52 * peak(x, 1.27, .085)
              + (.35 + .10 * type) * peak(x, 1.61, .12)
              + (.36 - .06 * type) * peak(x, 2.10, .12)
              - (.09 + .20 * type) * peak(x, 1.155, .038)
              - (.12 + .17 * type) * peak(x, 1.5, .048)
              - (.08 + .24 * type) * peak(x, 2.23, .052)
              - (.22 + .13 * type) * peak(x, 1.39, .052)
              - (.21 + .12 * type) * peak(x, 1.88, .085);
      bins.add(new Bin(x, y + noise * rng.nextGaussian(), .035, false));
    }
    return bins;
  }
}
