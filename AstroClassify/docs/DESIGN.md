# AstroClassify design

## Context and scope

Researchers inspecting extracted near-infrared spectra need a repeatable way to import measurements, check quality, compare templates and record decisions. This application packages those steps into one Java deployment. Its scientific domain is connected to Bryan Martinez Ramirez's PASSAGE ultracool-dwarf work.

The runnable project includes a small reference set and a reproducible teaching classifier. Processing the complete PASSAGE survey, estimating distances, deriving subtype uncertainties and recovering the calibrated thesis selection boundaries require additional scientific inputs.

## Requirements and use cases

| ID | Researcher action | Successful outcome | Validation or alternative |
| --- | --- | --- | --- |
| A1 | Upload CSV or FITS | A common ordered list of wavelength/flux/error bins | Reject unsupported extension, units, duplicated wavelengths or insufficient valid data |
| A2 | Run quality checks | Clean spectrum with normalization-band SNR greater than 3 | Return an explicit contamination, coverage or SNR failure |
| A3 | Select algorithm and references | Ratio, template or demo-forest strategy executes | Forest requires the synthetic family it was trained on |
| A4 | View a comparison | Observed points and nearest-reference values share a normalized plot | Uncovered regions have gaps |
| A5 | Flag, accept, reject or reopen | State and version are persisted | Stale version or invalid transition returns conflict |
| A6 | Export a catalog | CSV containing accepted candidates or all records | A new catalog returns the header until records exist |

The application supports one analysis request at a time per uploaded file, with independent results for repeated uploads. The browser can review existing analyses without the original file. Each successful result persists its method, reference family, provenance, thresholds, quality metrics and downsampled plot. Original uploaded files are processed in memory.

## Architecture

![Monolith components](uml/components.svg)

The controller validates transport parameters and calls ClassificationFacade. The facade coordinates loaders, checks, normalization, classification, plotting and storage. Progress events notify a local observer. CandidateStore owns SQL and serialization. Browser code renders the returned values and submits review actions.

All application components execute inside one JVM. SQLite is a local file. Reference spectra are packaged resources or files from a configured local directory. This deployment is convenient for a research workstation because analysis and review data can move together.

## Scientific calculations

The pipeline sorts valid bins by wavelength. It removes bins flagged by the adapter and rejects a spectrum when over 20% of valid bins carry contamination flags. It then requires two clean samples in each of the windows below. Median SNR in the normalization band must be strictly greater than 3.

Flux and error are divided by the positive median flux from 1.30–1.45 micrometers. Dividing both quantities by the same scale preserves flux/error SNR.

| Feature | Numerator window, µm | Denominator window, µm |
| --- | --- | --- |
| J | 1.14–1.18 | 1.25–1.29 |
| H | 1.48–1.52 | 1.58–1.62 |
| K | 2.20–2.24 | 2.08–2.12 |

Each feature is a ratio of median fluxes. A denominator must be positive. These windows implement a classroom comparison feature set. The exact thesis analysis needs its verified ratio definitions, population selection boxes and uncertainty treatment.

The ratio strategy chooses the reference with the smallest root-mean-square distance in the three-dimensional feature vector. Its classroom selection cutoff is 0.13.

The template strategy linearly interpolates reference flux at each observed wavelength. It computes the inverse-variance-weighted RMS flux difference after normalization. It requires reference coverage for at least 60% of input bins and at least eight bins. Interpolation spans of more than 0.05 µm are omitted. The classroom cutoff is 0.24.

The Random Forest contains 31 trees with bootstrap sampling, random two-feature subsets at each split, Gini impurity and a maximum depth of five. It is trained at startup on synthetic perturbed feature vectors centered on the M8/L3/T4 teaching curves. A nearest-class feature distance cutoff of 0.15 flags distant inputs. Its votes select a label, and its output is a teaching classification.

SpeX reference noise is omitted from the template weighting. SAND files are median-binned in 0.005 µm intervals for classroom display. Resolution matching and correlated uncertainties require a research calibration step.

## Reference provenance

The SPLAT family contains two measured SpeX Prism references. One has optical type L0 and an approximate near-infrared type L1. The other has near-infrared type T4. The manifest retains the chosen label and original publication. [SpeX L standards](https://www.cass.ucsd.edu/~ajb/browndwarfs/spexprism/html/ldwarfstd.html) · [SpeX T standards](https://cass.ucsd.edu/~ajb/browndwarfs/spexprism/html/tdwarfstd.html)

The SAND family contains two recommended gold models at 1200 K and log g 5.0, with [M/H] −0.35, α 0.2 and [M/H] −2.2, α 0.35. These are model parameters. The model files came from the public SAND archive linked by Roman Gerasimov. [SAND models](https://romanger.com/models.html)

## Request-to-response flow

1. On FITS selection the browser calls `/api/fits/hdus`. AstroController enumerates compatible wavelength, flux and uncertainty tables so the researcher can identify the desired observation. The analysis request then supplies the file, method, reference family and selected HDU.
2. SpectrumImport selects a loader creator. Its factory method creates the format adapter.
3. The adapter converts measurements into Bin records in micrometers.
4. The quality chain removes contamination, verifies coverage and checks SNR.
5. Spectra normalizes the accepted data and computes features.
6. A Classifier strategy returns the closest reference, distance and selection cutoff.
7. OverlaySampler produces a bounded display series. The facade publishes local progress events.
8. CandidateStore saves the result in Pending state.
9. The browser renders the result and allowed review actions.
10. A later review checks the supplied version and transition before a conditional SQL update. CSV export reads the stored decisions.

![Analysis sequence](uml/sequence.svg)

## Persistence and concurrency

SQLite stores one row per analysis. Its JSON payload includes the result and overlay, so the detail endpoint continues to work after restart. Review updates increment a version and update only the matching version. A competing review receives HTTP 409 and can reload the current state. The connection pool has one connection for this local deployment.

CSV export encloses text fields in quotes, escapes embedded quotes and prefixes formula-leading names. Review state is independent of the automated candidate cutoff.

## UML

- [Class diagram](uml/classes.svg)
- [Use-case diagram](uml/use-cases.svg)
- [Review-state diagram](uml/review-state.svg)

The matching PlantUML files are in the same directory.
