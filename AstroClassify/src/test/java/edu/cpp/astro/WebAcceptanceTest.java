package edu.cpp.astro;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "spring.datasource.url=jdbc:sqlite::memory:")
@AutoConfigureMockMvc
class WebAcceptanceTest {
  @Autowired MockMvc web;
  @Autowired ObjectMapper json;

  MockMultipartFile sample(String name) throws Exception {
    try (var in = getClass().getResourceAsStream("/static/samples/" + name)) {
      return new MockMultipartFile("file", name, "application/octet-stream", in);
    }
  }

  @Test
  void uploadReviewReopenAndExport() throws Exception {
    String raw =
        web.perform(
                multipart("/api/spectra").file(sample("demo-T4.fits")).param("method", "TEMPLATE"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.result.type").value("T4"))
            .andExpect(jsonPath("$.result.plot[5].reference").isNumber())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String id = json.readTree(raw).at("/result/id").asText();
    String path = "/api/spectra/" + id + "/review";
    web.perform(get("/api/catalog.csv")).andExpect(content().string(not(containsString(id))));
    web.perform(
            patch(path)
                .contentType("application/json")
                .content("{\"status\":\"ACCEPTED\",\"version\":0}"))
        .andExpect(status().isOk());
    web.perform(
            patch(path)
                .contentType("application/json")
                .content("{\"status\":\"REJECTED\",\"version\":0}"))
        .andExpect(status().isConflict());
    web.perform(get("/api/catalog.csv")).andExpect(content().string(containsString(id)));
    web.perform(
            patch(path)
                .contentType("application/json")
                .content("{\"status\":\"PENDING\",\"version\":1}"))
        .andExpect(status().isOk());
    web.perform(get("/api/catalog.csv")).andExpect(content().string(not(containsString(id))));
  }

  @Test
  void rejectsLowQualityAndInvalidFileWithoutCreatingRecord() throws Exception {
    var before = web.perform(get("/api/spectra")).andReturn().getResponse().getContentAsString();
    web.perform(multipart("/api/spectra").file(sample("low-snr.csv")))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.message", containsString("signal")));
    web.perform(
            multipart("/api/spectra")
                .file(
                    new MockMultipartFile(
                        "file", "bad.csv", "text/csv", "wrong,header".getBytes())))
        .andExpect(status().isUnprocessableEntity());
    web.perform(get("/api/spectra")).andExpect(content().json(before));
  }

  @Test
  void listsCompatibleHdusBeforeClassifyingTheChosenObservation() throws Exception {
    web.perform(multipart("/api/fits/hdus").file(sample("multi-T4.fits")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(2)))
        .andExpect(jsonPath("$[0].index").value(1))
        .andExpect(jsonPath("$[0].name").value("LOW_SNR"))
        .andExpect(jsonPath("$[1].index").value(2))
        .andExpect(jsonPath("$[1].name").value("SCIENCE"))
        .andExpect(jsonPath("$[1].minUm").isNumber())
        .andExpect(jsonPath("$[1].rows").value(271));
    web.perform(multipart("/api/spectra").file(sample("multi-T4.fits")))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.message", containsString("[1, 2]")));
    web.perform(multipart("/api/spectra").file(sample("multi-T4.fits")).param("hdu", "1"))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.message", containsString("signal")));
    web.perform(multipart("/api/spectra").file(sample("multi-T4.fits")).param("hdu", "2"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.result.type").value("T4"))
        .andExpect(jsonPath("$.result.steps[0]", containsString("HDU 2")))
        .andExpect(jsonPath("$.result.hdu").value(2));
    web.perform(get("/api/catalog.csv").param("acceptedOnly", "false"))
        .andExpect(content().string(containsString("PENDING,2")));
  }

  @Test
  void singleHduHasItsPhysicalIndexAndInvalidSelectionIsRejected() throws Exception {
    web.perform(multipart("/api/fits/hdus").file(sample("demo-T4.fits")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(1)))
        .andExpect(jsonPath("$[0].index").value(1));
    web.perform(multipart("/api/spectra").file(sample("demo-T4.fits")).param("hdu", "0"))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.message", containsString("[1]")));
  }
  @Test
  void partialF150wTemplateMatchesWithoutInventingMissingRatios() throws Exception {
    String csv;
    try (var in = getClass().getResourceAsStream("/static/samples/demo-T4.csv")) {
      csv = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
    }
    String partial = csv.lines().filter(line -> {
      if (line.startsWith("wave")) return true;
      double w = Double.parseDouble(line.split(",")[0]);
      return w >= 1.282 && w <= 1.719;
    }).collect(java.util.stream.Collectors.joining("\n"));
    var file = new MockMultipartFile("file", "F150W.csv", "text/csv", partial.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    web.perform(multipart("/api/spectra").file(file).param("method", "TEMPLATE"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.result.type").value("T4"))
        .andExpect(jsonPath("$.result.ratios.j").value(nullValue()))
        .andExpect(jsonPath("$.result.ratios.h").isNumber())
        .andExpect(jsonPath("$.result.ratios.k").value(nullValue()))
        .andExpect(jsonPath("$.result.candidate").value(false));
    for (String method : java.util.List.of("RATIO", "FOREST"))
      web.perform(multipart("/api/spectra").file(file).param("method", method))
          .andExpect(status().isUnprocessableEntity());
  }
  @Test
  void previewsRejectedSpectraWithoutCreatingCatalogEntries() throws Exception {
    var before = web.perform(get("/api/spectra")).andReturn().getResponse().getContentAsString();
    web.perform(multipart("/api/spectra/preview").file(sample("low-snr.csv")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.snr", lessThan(3.0)))
        .andExpect(jsonPath("$.warnings", hasItem(containsString("signal-to-noise"))))
        .andExpect(jsonPath("$.plot[0].observed").isNumber());
    var file = new MockMultipartFile("file", "flagged.csv", "text/csv",
        "wave_um,flux,error,contaminated\n1.28,2,1,1\n1.31,2,1,1\n1.32,2,1,0\n".getBytes());
    web.perform(multipart("/api/spectra/preview").file(file).param("method", "FOREST"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.flaggedPercent", greaterThan(20.0)))
        .andExpect(jsonPath("$.plot[0].contaminated").value(true))
        .andExpect(jsonPath("$.warnings", hasItem(containsString("Insufficient clean coverage"))))
        .andExpect(jsonPath("$.ratios.k").value(nullValue()));
    web.perform(multipart("/api/spectra").file(file)).andExpect(status().isUnprocessableEntity());
    web.perform(get("/api/spectra")).andExpect(content().json(before));
  }
  @Test
  void previewsFullyFlaggedF200wWithoutNormalizationAndRejectsCatalogAsSpectrum() throws Exception {
    var file = new MockMultipartFile("file", "F200W.csv", "text/csv",
        "wave_um,flux,error,contaminated\n1.68,-1,1,1\n1.70,2,1,1\n2.29,1,1,1\n".getBytes());
    web.perform(multipart("/api/spectra/preview").file(file).param("method", "FOREST"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.flaggedPercent").value(100.0))
        .andExpect(jsonPath("$.cleanBins").value(0))
        .andExpect(jsonPath("$.snr").value(nullValue()))
        .andExpect(jsonPath("$.minUm").value(1.68))
        .andExpect(jsonPath("$.maxUm").value(2.29))
        .andExpect(jsonPath("$.plot", hasSize(3)))
        .andExpect(jsonPath("$.plot[0].observed").value(-0.5));
    var catalog = new MockMultipartFile("file", "ALL_34237_SPLAT_results.csv", "text/csv",
        "source,type,score\nPar50,T4,0.4\n".getBytes());
    web.perform(multipart("/api/spectra/preview").file(catalog))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.message", containsString("not an individual spectrum")));
  }
}
