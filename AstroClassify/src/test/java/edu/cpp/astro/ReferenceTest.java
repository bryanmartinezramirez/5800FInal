package edu.cpp.astro;

import static org.junit.jupiter.api.Assertions.*;

import edu.cpp.astro.science.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ReferenceTest {
  @TempDir Path directory;

  @Test
  void packagedModelsHaveTheirPhysicalMetadataAndValidSpectra() throws Exception {
    var library = new ReferenceLibrary("");
    assertEquals(Set.of("DEMO", "SPLAT", "SAND"), library.families());
    var models = library.get("SAND");
    assertEquals(2, models.size());
    for (var model : models) {
      assertTrue(model.type().contains("1200 K"));
      assertTrue(model.bins().size() > 250);
      assertTrue(Double.isFinite(Spectra.features(model.bins()).j()));
    }
  }

  @Test
  void modelExportsRetainPhysicalLabelsAndCredit() throws Exception {
    List<String> rows =
        ReferenceLibrary.curve(1, 0, 0).stream().map(b -> b.wave() + " " + b.flux()).toList();
    Files.write(directory.resolve("model.txt"), rows);
    Files.writeString(
        directory.resolve("index.tsv"),
        "SAND\t1200 K test fixture\tmodel.txt\tSynthetic adapter test\n");
    var refs = new ReferenceLibrary(directory.toString()).get("SAND");
    assertEquals("1200 K test fixture", refs.get(0).type());
    assertTrue(refs.get(0).source().contains("Synthetic adapter test"));
  }
}
