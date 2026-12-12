# AstroClassify

Java 17 · Spring Boot 3.5.8 · SQLite · nom-tam-fits

AstroClassify imports a spectrum, checks its quality, compares it with a reference library, displays an overlay and saves a review decision. The HTTP interface, scientific pipeline, event observer and persistence run in one Spring Boot process.

## Run with Java and Maven

Use JDK 17 or 21 and Maven 3.9+. On a Mac with Homebrew, the following commands install the tools and select JDK 17.

```bash
brew install openjdk@17 maven
export JAVA_HOME="$(brew --prefix openjdk@17)/libexec/openjdk.jdk/Contents/Home"
export PATH="$JAVA_HOME/bin:$PATH"

mvn clean verify
java -jar target/astroclassify-1.0.0.jar
```

Run these commands from this project's root. The default port is 8088 and the default database is `astroclassify.db` in your current directory. The reference files are also embedded in the JAR. Setting `ASTRO_REFERENCE_DIR` selects a directory with its own `index.tsv`. The built-in reference set is used when the configured directory has no manifest.

## Run with Docker

```bash
docker compose up -d --build --wait
```

Open http://localhost:8088. The build runs the tests. The `astro-data` volume stores the catalog. The `references` directory is mounted read-only and contains the bundled standards/models and manifest.

```bash
docker compose logs --tail=80 astro
docker compose down
```

## Use the application

1. Run the synthetic T4 example to see the complete flow. Its input and reference are explicitly labeled as synthetic.
2. Upload the sample `src/main/resources/static/samples/demo-T4.fits` to exercise the FITS adapter.
3. Try Template matching, J/H/K ratios and the demo Random Forest. For an empirical comparison choose SPLAT. SAND displays physical model labels.
4. Inspect SNR, ratio features, matching distance and the overlay.
5. Accept, reject or flag the candidate. Reopen a completed review before changing its final decision.
6. Export the accepted catalog, or export all analyses from Review history.

The nearest reference label describes the selected small library. The distance cutoff is stored with the result. The demonstration forest is trained on synthetic M8/L3/T4 features. The classroom cutoffs require scientific validation on a larger, labeled data set. The application does not assign an uncertainty such as ±0.5 subtype.

## Input contract

CSV uses a header with `wave_um` or `wave_angstrom`, followed by `flux`, `error`, and optional `contaminated`. The flux and error should both be in proportional F-lambda units. Values are comma-separated numbers. Accepted contamination flags are 0, 1, true and false. Every CSV row needs finite flux, positive error and a unique positive wavelength. Rows are sorted by wavelength.

```csv
wave_um,flux,error,contaminated
1.140,0.71,0.03,0
1.150,0.72,0.03,0
```

The short example shows the file format. A valid full analysis also needs the wavelength windows listed in DESIGN.md.

FITS uses a binary table with `wave` or `wavelength`, `flux` or `flam`, and `error`, `err` or `flux_error`, ignoring case. Scalar rows and equal-length vector rows are supported. Wavelength TUNIT must identify micrometers, Angstroms, nanometers or meters. Jy-family flux is converted to a proportional F-lambda shape before normalization. Missing flux units are interpreted as already proportional to F-lambda. Supported quality data include DQ bit zero, a numeric contamination flag and a contamination-flux estimate. Nonfinite FITS bins and nonpositive errors are dropped. The browser inspects compatible HDUs when the file is selected. A single HDU is selected automatically. For several, choose by extension name, zero-based index and coverage before analyzing. `multi-T4.fits` includes a low-SNR table and a separate science table. The plot, history and CSV retain the selected index.

Limits are 10 MB per upload and 100,000 retained bins. The default J/H/K pipeline requires at least two clean samples in each analysis window. Ratio and Random Forest classifiers require full J/H/K coverage. Template matching can instead use partial coverage (including F150W), provided the normalization window has at least two clean bins, SNR exceeds 3 and reference overlap is sufficient. Unavailable ratios are shown as Not covered. Partial matches are exploratory, not automatically selected as full-band candidates; the teaching references are not a scientific calibration.

## HTTP API

| Method | Path | Behavior |
| --- | --- | --- |
| GET | `/api/families` | Available reference families |
| POST | `/api/fits/hdus` | Inspect compatible spectral extensions without saving a record |
| POST | `/api/spectra` | Multipart upload with file, method, family and optional hdu |
| GET | `/api/spectra` | Review history |
| GET | `/api/spectra/{id}` | Full persisted analysis and allowed review actions |
| PATCH | `/api/spectra/{id}/review` | JSON status and current version |
| GET | `/api/catalog.csv` | Accepted rows |
| GET | `/api/catalog.csv?acceptedOnly=false` | All analyses |

```bash
curl -F file=@src/main/resources/static/samples/demo-T4.fits \
  -F method=TEMPLATE -F family=DEMO \
  http://localhost:8088/api/spectra
```

## Documentation and source

- [Design, use cases and scientific assumptions](docs/DESIGN.md)
- [Seven design patterns with source links](docs/PATTERNS.md)
- [Refactoring and history](docs/REFACTORING.md)
- [AI instructions](docs/PROMPTS.md)
- [Testing](docs/TESTING.md)
- [Reference data and citations](references/README.md)

UML files and SVG renderings are in `docs/uml`. Main Java source is in `src/main/java/edu/cpp/astro`. The UI is in `src/main/resources/static`. Its graph is drawn from the analysis returned by the server.

### Spectrum quality preview
Use **Preview spectrum & quality** for any readable CSV or selected FITS HDU. Failed classification requests also open the preview automatically. The preview displays the observed spectrum scaled by its maximum absolute flux for visualization only, marks sampled flagged bins, reports the selection-window median SNR, flagged fraction among valid imported bins, available ratios and required-window clean-bin counts. It does not classify or store a candidate. Full J/H/K coverage remains mandatory for Ratio and Forest; Template still requires its normalization window and quality checks. The synthetic teaching set is not a calibrated research library.

### Spectrum viewer and CSV preview

Selecting a FITS HDU or a wavelength/flux/error CSV automatically previews the observed spectrum. Flagged measurements are displayed with colored markers, and the diagnostics give the count and percentage of flagged valid bins. The 20% threshold remains a project-specific automatic classification cutoff, not a requirement for visualization. The preview does not create a catalog entry or assign a spectral type. If an uploaded CSV does not have the single-spectrum headers, the browser shows up to 25 sample records locally instead of trying to classify the catalog as a spectrum. To inspect the spectrum behind a results row, upload its original FITS file. Uploads of individual spectra are limited to 100 MB and 100,000 valid bins.
