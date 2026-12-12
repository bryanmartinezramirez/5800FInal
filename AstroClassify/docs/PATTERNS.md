# Seven design patterns

Paths below are relative to this project. Each pattern participates in the application's normal request flow.

| Pattern | Concrete code | Why it fits |
| --- | --- | --- |
| Strategy | [Classifier, Ratio and Template](../src/main/java/edu/cpp/astro/science/Classifier.java), [DemoForest](../src/main/java/edu/cpp/astro/science/DemoForest.java) | The facade uses one classification interface and selects interchangeable algorithms from the request |
| Adapter | [CsvAdapter](../src/main/java/edu/cpp/astro/io/SpectrumImport.java), [JwstFitsAdapter](../src/main/java/edu/cpp/astro/io/JwstFitsAdapter.java), [SandModelAdapter](../src/main/java/edu/cpp/astro/io/SandModelAdapter.java) | Different table layouts and units become common Bin records |
| Factory Method | [LoaderCreator, CsvCreator, FitsCreator](../src/main/java/edu/cpp/astro/io/SpectrumImport.java) | The superclass defines the loading workflow while subclasses override create() to supply a specific Loader |
| Facade | [ClassificationFacade](../src/main/java/edu/cpp/astro/service/ClassificationFacade.java) | The controller has one entry point for import, validation, normalization, matching, overlay and persistence |
| Chain of Responsibility | [QualityChain and its Check subclasses](../src/main/java/edu/cpp/astro/science/QualityChain.java) | Each handler checks or transforms the spectrum and delegates only if it succeeds |
| Observer | [ProgressObserver and Stage events](../src/main/java/edu/cpp/astro/service/ClassificationFacade.java) | The pipeline emits progress events without depending on the logging observer's implementation |
| State | [ReviewState](../src/main/java/edu/cpp/astro/review/ReviewState.java) | Each enum constant supplies permitted next states, and CandidateStore asks that state to validate the transition |

The factory selection helper chooses a creator by filename. Factory Method is implemented by the subclass overrides of create().

ReviewState uses behavior-bearing enum instances. Pending, Flagged, Accepted and Rejected have different transition behavior. Accepted and Rejected permit reopening to Pending.

The observer is a synchronous, in-process Spring application event listener. The browser receives the finished trace in the response. These events remain inside the monolithic process.

For the video, show the classifier interface and one implementation, the creator override, the chain's handle method, the facade run method, the event listener and the review-state enum.
