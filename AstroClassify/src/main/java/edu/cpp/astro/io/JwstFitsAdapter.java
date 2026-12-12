package edu.cpp.astro.io;

import edu.cpp.astro.science.Spectra.Bin;
import java.io.*;
import java.lang.reflect.Array;
import java.util.*;
import nom.tam.fits.*;

public final class JwstFitsAdapter implements SpectrumImport.Loader {
  private static int column(BinaryTableHDU t, String... names) {
    for (int i = 0; i < t.getNCols(); i++)
      for (String n : names) if (n.equalsIgnoreCase(t.getColumnName(i))) return i;
    return -1;
  }

  private static double value(Object cell, int i) {
    Object v = cell.getClass().isArray() ? Array.get(cell, i) : cell;
    return v instanceof Boolean b ? (b ? 1.0 : 0.0) : ((Number) v).doubleValue();
  }

  private static int size(Object o) {
    return o.getClass().isArray() ? Array.getLength(o) : 1;
  }

  private static String unit(BinaryTableHDU t, int col) {
    return Objects.toString(t.getHeader().getStringValue("TUNIT" + (col + 1)), "")
        .trim()
        .toLowerCase(Locale.ROOT);
  }

  public record Extension(
      int index, String name, String version, int rows, Double minUm, Double maxUm) {}

  private static boolean compatible(BinaryTableHDU t) {
    return column(t, "wave", "wavelength") >= 0
        && column(t, "flux", "flam") >= 0
        && column(t, "error", "err", "flux_error") >= 0;
  }

  private static double wavelengthScale(String unit) {
    return switch (unit) {
      case "um", "micron", "microns", "µm", "μm", "micrometer" -> 1;
      case "a", "aa", "angstrom", "angstroms", "å" -> .0001;
      case "nm" -> .001;
      case "m" -> 1e6;
      default -> Double.NaN;
    };
  }

  public static List<Extension> inspect(InputStream input) {
    try (Fits fits = new Fits(input)) {
      var result = new ArrayList<Extension>();
      var hdus = fits.read();
      for (int i = 0; i < hdus.length; i++) {
        if (!(hdus[i] instanceof BinaryTableHDU t) || !compatible(t)) continue;
        int w = column(t, "wave", "wavelength");
        double scale = wavelengthScale(unit(t, w));
        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
        double gain = t.getHeader().getDoubleValue("TSCAL" + (w + 1), 1),
            zero = t.getHeader().getDoubleValue("TZERO" + (w + 1), 0);
        if (Double.isFinite(scale)) {
          for (int row = 0; row < t.getNRows(); row++) {
            Object cell = t.getElement(row, w);
            for (int k = 0; k < size(cell); k++) {
              double x = (value(cell, k) * gain + zero) * scale;
              if (Double.isFinite(x) && x > 0) {
                min = Math.min(min, x);
                max = Math.max(max, x);
              }
            }
          }
        }
        String name =
            Objects.toString(t.getHeader().getStringValue("EXTNAME"), "Spectral table").trim();
        String version =
            t.getHeader().containsKey("EXTVER")
                ? Integer.toString(t.getHeader().getIntValue("EXTVER"))
                : "";
        result.add(
            new Extension(
                i,
                name,
                version,
                t.getNRows(),
                Double.isFinite(min) ? min : null,
                Double.isFinite(max) ? max : null));
      }
      if (result.isEmpty())
        throw new IllegalArgumentException(
            "No spectral tables contain wavelength, flux and error columns.");
      return result;
    } catch (IllegalArgumentException e) {
      throw e;
    } catch (Exception e) {
      throw new IllegalArgumentException(
          "Could not read the FITS spectral tables. Check the file format.", e);
    }
  }

  public List<Bin> read(InputStream in, Integer requested) throws Exception {
    try (Fits fits = new Fits(in)) {
      var hdus = fits.read();
      var candidates = new LinkedHashMap<Integer, BinaryTableHDU>();
      for (int i = 0; i < hdus.length; i++)
        if (hdus[i] instanceof BinaryTableHDU t && compatible(t)) candidates.put(i, t);
      if (requested == null && candidates.size() > 1)
        throw new IllegalArgumentException(
            "Select a spectral extension. Compatible FITS HDU indices: " + candidates.keySet());
      BinaryTableHDU table =
          requested == null
              ? candidates.values().stream().findFirst().orElse(null)
              : candidates.get(requested);
      if (table == null)
        throw new IllegalArgumentException(
            "No compatible spectral table at this HDU. Available indices: " + candidates.keySet());
      int w = column(table, "wave", "wavelength"),
          f = column(table, "flux", "flam"),
          e = column(table, "error", "err", "flux_error");
      int dq = column(table, "dq"),
          cm = column(table, "contam"),
          flag = column(table, "contaminated");
      double factor = wavelengthScale(unit(table, w));
      if (!Double.isFinite(factor))
        throw new IllegalArgumentException(
            "Unknown FITS wavelength TUNIT. Supply units or convert to wave_um CSV.");
      String fu = unit(table, f), eu = unit(table, e);
      if (!eu.isEmpty() && !fu.isEmpty() && !eu.equals(fu))
        throw new IllegalArgumentException("Flux and error units must match.");
      if (fu.contains("sr") || fu.contains("hz"))
        throw new IllegalArgumentException("Convert this FITS flux unit to F-lambda or Jy first.");
      boolean perFrequency = fu.endsWith("jy");
      for (int col : new int[] {w, f, e, dq, cm, flag})
        if (col >= 0
            && (table.getHeader().getDoubleValue("TSCAL" + (col + 1), 1) != 1
                || table.getHeader().getDoubleValue("TZERO" + (col + 1), 0) != 0))
          throw new IllegalArgumentException(
              "Scaled FITS columns require conversion to physical values first.");
      var bins = new ArrayList<Bin>();
      for (int row = 0; row < table.getNRows(); row++) {
        Object wave = table.getElement(row, w),
            flux = table.getElement(row, f),
            err = table.getElement(row, e);
        Object mask = dq < 0 ? null : table.getElement(row, dq),
            contamination = cm < 0 ? null : table.getElement(row, cm);
        Object marked = flag < 0 ? null : table.getElement(row, flag);
        int n = size(wave);
        if (size(flux) != n || size(err) != n)
          throw new IllegalArgumentException("FITS vectors have different lengths.");
        for (int k = 0; k < n; k++) {
          double x = value(wave, k) * factor, y = value(flux, k), sigma = value(err, k);
          if (!Double.isFinite(x)
              || !Double.isFinite(y)
              || !Double.isFinite(sigma)
              || x <= 0
              || sigma <= 0) continue;
          boolean bad = mask != null && (((long) value(mask, k)) & 1) != 0;
          if (marked != null) bad |= value(marked, k) != 0;
          if (contamination != null)
            bad |= Math.abs(value(contamination, k)) > .2 * Math.max(Math.abs(y), sigma);
          double scale = perFrequency ? 1 / (x * x) : 1;
          bins.add(new Bin(x, y * scale, sigma * scale, bad));
          if (bins.size() > 100000) throw new IllegalArgumentException("Spectrum is too large.");
        }
      }
      return bins;
    }
  }
}
