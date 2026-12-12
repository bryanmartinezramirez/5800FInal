package edu.cpp.astro.io;

import edu.cpp.astro.science.Spectra;
import edu.cpp.astro.science.Spectra.Bin;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class SpectrumImport {
  private SpectrumImport() {}

  public interface Loader {
    List<Bin> read(InputStream stream, Integer hdu) throws Exception;
  }

  public abstract static class LoaderCreator {
    protected abstract Loader create();

    public List<Bin> load(InputStream input, Integer hdu) {
      try {
        return Spectra.ordered(create().read(input, hdu));
      } catch (IllegalArgumentException e) {
        throw e;
      } catch (Exception e) {
        throw new IllegalArgumentException(
            "Cannot read this spectrum. Check the file format, column names and units.", e);
      }
    }
  }

  public static final class CsvCreator extends LoaderCreator {
    protected Loader create() {
      return new CsvAdapter();
    }
  }

  public static final class FitsCreator extends LoaderCreator {
    protected Loader create() {
      return new JwstFitsAdapter();
    }
  }

  public static LoaderCreator forName(String filename) {
    String name = Objects.toString(filename, "").toLowerCase(Locale.ROOT);
    if (name.endsWith(".csv")) return new CsvCreator();
    if (name.endsWith(".fits") || name.endsWith(".fit") || name.endsWith(".fts"))
      return new FitsCreator();
    throw new IllegalArgumentException("Choose a .csv, .fits or .fit spectrum.");
  }

  public static final class CsvAdapter implements Loader {
    public List<Bin> read(InputStream stream, Integer hdu) throws IOException {
      var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
      String header = reader.readLine();
      if (header == null) throw new IllegalArgumentException("Empty CSV.");
      var cols =
          Arrays.stream(header.replace("\uFEFF", "").toLowerCase(Locale.ROOT).split(","))
              .map(String::trim)
              .toList();
      int wave = cols.indexOf("wave_um"),
          flux = cols.indexOf("flux"),
          error = cols.indexOf("error"),
          flag = cols.indexOf("contaminated");
      boolean angstrom = wave < 0;
      if (angstrom) wave = cols.indexOf("wave_angstrom");
      if (wave < 0 || flux < 0 || error < 0)
        throw new IllegalArgumentException("This CSV is not an individual spectrum: expected wave_um (or wave_angstrom), flux and error. Use the catalog preview for classification results, or upload the original FITS.");
      var bins = new ArrayList<Bin>();
      String line;
      for (int row = 2; (line = reader.readLine()) != null; row++) {
        if (line.isBlank()) continue;
        String[] a = line.trim().split(",", -1);
        try {
          boolean marked = false;
          if (flag >= 0)
            marked =
                switch (a[flag].trim().toLowerCase(Locale.ROOT)) {
                  case "1", "true" -> true;
                  case "0", "false" -> false;
                  default -> throw new IllegalArgumentException();
                };
          bins.add(
              new Bin(
                  Double.parseDouble(a[wave]) / (angstrom ? 10000 : 1),
                  Double.parseDouble(a[flux]),
                  Double.parseDouble(a[error]),
                  marked));
        } catch (RuntimeException e) {
          throw new IllegalArgumentException(
              "Invalid numeric value or flag at CSV row " + row + ".");
        }
        if (bins.size() > 100000) throw new IllegalArgumentException("Spectrum is too large.");
      }
      return bins;
    }
  }
}
