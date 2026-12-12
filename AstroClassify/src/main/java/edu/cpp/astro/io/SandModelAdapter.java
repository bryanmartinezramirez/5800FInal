package edu.cpp.astro.io;

import edu.cpp.astro.science.Spectra;
import edu.cpp.astro.science.Spectra.Bin;
import java.io.*;
import java.util.*;
import nom.tam.fits.*;

public final class SandModelAdapter {
  private SandModelAdapter() {}

  // Median per 0.005 µm bin for the classroom comparison grid.
  public static List<Bin> read(InputStream input) throws IOException {
    try (Fits fits = new Fits(input)) {
      for (var hdu : fits.read()) {
        if (!(hdu instanceof BinaryTableHDU t)
            || !"Emergent spectrum".equalsIgnoreCase(t.getHeader().getStringValue("TABLE")))
          continue;
        int wave = t.findColumn("Wavelength"), flux = t.findColumn("Flux density");
        if (wave < 0
            || flux < 0
            || !"AA".equalsIgnoreCase(t.getHeader().getStringValue("TUNIT" + (wave + 1)))
            || !"ERG/S/CM2/AA".equalsIgnoreCase(t.getHeader().getStringValue("TUNIT" + (flux + 1))))
          throw new IOException("Unrecognized SAND columns or physical units.");
        double[] x = (double[]) t.getColumn(wave), y = (double[]) t.getColumn(flux);
        var groups = new TreeMap<Integer, List<Double>>();
        for (int i = 0; i < x.length; i++) {
          double um = x[i] / 10000;
          if (um >= 1.0475 && um < 2.4025 && Double.isFinite(y[i]))
            groups.computeIfAbsent((int) Math.round(um / .005), k -> new ArrayList<>()).add(y[i]);
        }
        var result = new ArrayList<Bin>();
        groups.forEach(
            (k, values) ->
                result.add(
                    new Bin(
                        k * .005,
                        Spectra.median(values.stream().mapToDouble(Double::doubleValue).toArray()),
                        1,
                        false)));
        return result;
      }
      throw new IOException("Missing SAND emergent spectrum.");
    } catch (FitsException e) {
      throw new IOException("Invalid SAND FITS reference.", e);
    }
  }
}
