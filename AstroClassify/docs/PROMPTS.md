# AI-assisted development record

## User-supplied instructions

The project was implemented with ChatGPT/Codex from the assignment and application description supplied in the conversation.

The user requested a complete monolithic application with context, requirements, use cases, architecture and UML. The assignment called for at least seven design patterns, unit tests, acceptance tests, refactoring explanations, source/setup instructions and a narrated demonstration. The chosen application was AstroClassify, an ultracool-dwarf spectrum analysis and review tool. The final technology choice was Java Spring Boot.

The requested functions included CSV/FITS upload, normalization, signal-to-noise filtering, J/H/K ratios, ratio/Random-Forest/template classification, reference overlays, candidate review and CSV export. The user later clarified the desired delivery with the exact instruction, “no give me the code to run it all.”

## Implementation decisions made with AI assistance

The assistant translated those instructions into a Java 17 Spring Boot application and selected SQLite for a local persistent catalog. It chose a small reproducible input set, explicit reference provenance, simple classroom feature windows, a synthetic forest and optimistic version checks for review actions. The resulting code and tests are included in this repository.

The user did not supply the actual trained research forest or the complete calibrated PASSAGE selection configuration in this request. The application documents its synthetic training data and classroom cutoffs in DESIGN.md. Bundled measured/model references have their own provenance in references/README.md.

## Reproduction prompts

The prompts below are written for reproducing or extending this implementation. They summarize the requirements and subsequent decisions used in implementation.

> Build a Java 17 Spring Boot monolith called AstroClassify. Accept CSV and binary-table FITS spectra. Use one common spectrum representation with wavelengths in micrometers. Validate inputs, normalize flux and error together, calculate SNR and J/H/K features, select a classifier and persist the analysis. Serve a browser interface with an actual data-driven overlay and review actions.

> Implement Strategy, Adapter, Factory Method, Facade, Chain of Responsibility, Observer and State in the normal request path. Link each pattern to the concrete classes. Keep scientific assumptions and demo training data visible in the documentation.

> Add unit tests for scientific calculations, input adapters and state transitions. Add HTTP acceptance tests for a valid upload, a rejected input, candidate acceptance, conflicting reviews and CSV export.

> Refactor overlay construction out of the orchestration facade. Preserve the public response fields. Keep the generated version for comparison and explain the maintenance benefit.

> Package the source, tests, setup instructions, PlantUML, rendered diagrams and a timed code walkthrough for a local Mac demonstration.

## Responsibility

Review the named source classes and run the tests before recording. Use the script as a guide and explain the implementation in your own words. Any changes to scientific interpretation should be checked against the verified research pipeline.

## Screenshot follow-up

Inspect FITS files on selection, present named spectral HDUs, run the chosen observation and keep its index in the result and catalog.
