# Refactoring evidence

The repository keeps two earlier stages in Git tags. `initial-prototype` contains a small executable numerical slice and the Maven skeleton. `generated-app` contains the first working web application. The final stage is tagged `refactored-app`.

## Extract overlay preparation from the facade

Before, ClassificationFacade.run() computed the sampling stride, looped over normalized bins and interpolated each reference point itself. That loop lived alongside import, validation, classification and database orchestration.

After, [OverlaySampler.sample()](../src/main/java/edu/cpp/astro/science/OverlaySampler.java) owns those display calculations. The facade calls it with the normalized observation and matched reference. The returned JSON still contains wave, observed and reference values.

This extraction gives overlay behavior a focused test and lets the facade read as the request's major pipeline steps. OverlayTest checks that a reference gap produces a null display value while observed points stay available.

The original generated facade is included as [before/ClassificationFacade.java.txt](before/ClassificationFacade.java.txt).

## Reference loading

Before, ReferenceLibrary read only local text files inside the path-specific loadLocal method. After, a small Fileset abstraction supplies input streams from either the configured directory or packaged JAR resources. The shared manifest parser builds the same normalized Reference records. SandModelAdapter owns the SAND FITS layout conversion.

This change permits the deployed JAR to carry the small reference set, while retaining a local override. Scientific conversion stays in an adapter. Reference tests cover provenance, custom text exports and bundled models.

## Readability

The generated Java source and browser code were formatted into conventional multiline methods and control flow. The code uses named records for scientific inputs and results. Formatting changes are visible separately from the extracted calculations using Git's whitespace-ignore option.

## Compare and run

```bash
git show generated-app:src/main/java/edu/cpp/astro/service/ClassificationFacade.java
git diff -w generated-app refactored-app -- src/main/java/edu/cpp/astro/service/ClassificationFacade.java src/main/java/edu/cpp/astro/science/OverlaySampler.java
java prototype/QuickSpectrum.java
mvn test
```

The prototype prints its normalization scale and median SNR. It documents the initial slice. The full final request flow is described in DESIGN.md and exercised by WebAcceptanceTest.

## FITS extension selection

The first version stopped when it found a second compatible table. The adapter now shares one compatibility rule between discovery and analysis. The web interface lists the observations before the researcher selects one. Their choice remains visible in saved analyses and CSV exports.
