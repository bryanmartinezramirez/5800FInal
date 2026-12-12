package edu.cpp.astro.web;

import edu.cpp.astro.review.ReviewState;
import edu.cpp.astro.science.ReferenceLibrary;
import edu.cpp.astro.service.*;
import java.io.*;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api")
public class AstroController {
  private final ClassificationFacade pipeline;
  private final CandidateStore store;
  private final ReferenceLibrary refs;

  public AstroController(
      ClassificationFacade pipeline, CandidateStore store, ReferenceLibrary refs) {
    this.pipeline = pipeline;
    this.store = store;
    this.refs = refs;
  }

  @GetMapping("/families")
  public Set<String> families() {
    return refs.families();
  }

  @PostMapping("/fits/hdus")
  public List<edu.cpp.astro.io.JwstFitsAdapter.Extension> hdus(@RequestParam MultipartFile file)
      throws IOException {
    try (var in = file.getInputStream()) {
      return edu.cpp.astro.io.JwstFitsAdapter.inspect(in);
    }
  }

  @GetMapping("/spectra")
  public List<CandidateStore.Item> list() {
    return store.list();
  }

  @PostMapping("/spectra/preview")
  public ClassificationFacade.Preview preview(@RequestParam MultipartFile file,
      @RequestParam(defaultValue = "TEMPLATE") String method,
      @RequestParam(required = false) Integer hdu) throws IOException {
    String name = Objects.toString(file.getOriginalFilename(), "spectrum").replaceAll("[\\p{Cntrl}]", "_");
    try (var in = file.getInputStream()) { return pipeline.preview(name, in, method, hdu); }
  }

  @PostMapping("/spectra")
  @ResponseStatus(HttpStatus.CREATED)
  public CandidateStore.Detail classify(
      @RequestParam MultipartFile file,
      @RequestParam(defaultValue = "TEMPLATE") String method,
      @RequestParam(defaultValue = "DEMO") String family,
      @RequestParam(required = false) Integer hdu)
      throws IOException {
    String name =
        Objects.toString(file.getOriginalFilename(), "spectrum").replaceAll("[\\p{Cntrl}]", "_");
    try (InputStream in = file.getInputStream()) {
      return store.detail(pipeline.run(name, in, method, family, hdu).id());
    }
  }

  @GetMapping("/spectra/{id}")
  public CandidateStore.Detail detail(@PathVariable String id) {
    return store.detail(id);
  }

  public record Decision(ReviewState status, int version) {}

  @PatchMapping("/spectra/{id}/review")
  public CandidateStore.Detail review(@PathVariable String id, @RequestBody Decision d) {
    if (d.status() == null) throw new IllegalArgumentException("Select a review status.");
    return store.review(id, d.status(), d.version());
  }

  @GetMapping(value = "/catalog.csv", produces = "text/csv")
  public ResponseEntity<String> export(@RequestParam(defaultValue = "true") boolean acceptedOnly) {
    return ResponseEntity.ok()
        .header("Content-Disposition", "attachment; filename=astroclassify-catalog.csv")
        .body(store.export(acceptedOnly));
  }

  @ExceptionHandler(IllegalArgumentException.class)
  @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
  public Map<String, String> invalid(RuntimeException e) {
    return Map.of("message", e.getMessage());
  }

  @ExceptionHandler(IllegalStateException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  public Map<String, String> conflict(RuntimeException e) {
    return Map.of("message", e.getMessage());
  }

  @ExceptionHandler(NoSuchElementException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  public Map<String, String> missing(RuntimeException e) {
    return Map.of("message", e.getMessage());
  }
  @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
  @ResponseStatus(HttpStatus.PAYLOAD_TOO_LARGE)
  public Map<String, String> tooLarge() {
    return Map.of("message", "Upload exceeds 100 MB. Choose a smaller spectrum file.");
  }
}
