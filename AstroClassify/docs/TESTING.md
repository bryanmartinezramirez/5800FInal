# Testing

Verification completed on December 7, 2026 using Maven 3.9.11 and Java 21, with compilation targeting Java 17. The final Maven run passed 15 tests with zero failures, errors or skipped checks.

| Suite | Checks | Coverage |
| --- | --- | --- |
| ScienceTest | 8 | Normalization, ratio windows, SNR boundary, contamination and coverage, interpolation gaps, FITS/CSV equivalence, all classifiers, review transitions |
| OverlayTest | 1 | Missing reference coverage and preserved observed flux |
| ReferenceTest | 2 | Custom text model/provenance and packaged SpeX/SAND reference loading |
| WebAcceptanceTest | 4 | HDU discovery, explicit selection, provenance, Upload/review/reopen/export flow, stale review conflict, invalid and low-SNR rejection |

Run `mvn test` or `mvn clean verify`. Docker's build stage also runs the tests.

The HTTP acceptance tests run through Spring MVC, multipart parsing, the application services and an in-memory SQLite database. They exercise actual request handlers and state persistence.

The running application was additionally checked through a Chromium browser. It uploaded the included FITS spectrum, displayed its overlay, accepted the candidate, downloaded the CSV and rejected the low-SNR input. A native server response reported all three reference families. The provided Compose health command also returned success against the running server.

The container configuration passed Docker Compose parsing. Container image builds and execution were unavailable in the authoring environment. The native application and web behavior were exercised directly.

A summary of the JUnit suite reports is in [test-results.txt](test-results.txt).

Mobile browser checks at 390 pixels wide passed without page-level horizontal overflow, and a search or analysis action completed successfully.
