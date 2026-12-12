# AI-assisted development record

## User-supplied instructions

The assignment required a second application in a different domain, built with distributed components. It specified at least seven design patterns, an open public API call, a student-created REST API, RabbitMQ or Kafka, unit and acceptance tests, refactoring evidence, UML, setup instructions and a narrated code demonstration.

The selected idea was Playmark, a game-tracking and review website with Java Spring Boot, IGDB/Steam integration, RabbitMQ and four services. The attached notes outlined catalog search, a persistent library, half-star reviews, dated play sessions, state tracking, account import and analytics. The user later clarified, “no give me the code to run it all.”

## Implementation decisions made with AI assistance

The assistant chose four separate Spring Boot modules for library, catalog, synchronization and analytics, plus a shared contracts JAR. It implemented H2 databases owned by each service, a browser-local profile, a persistent outbox and inbox, verified Steam OpenID linkage, provider adapters and demo import data. The browser serves from the library service.

Live Steam Store search is available without credentials. IGDB client credentials and a Steam Web API key are supplied locally when those integrations are used. Public reviews provide the implemented social feature.

## Reproduction prompts

These prompts summarize the implemented requirements and design decisions. They can be used to reproduce or extend the code.

> Build a Java 17 distributed Playmark application with independent library, catalog, sync and analytics services. Give each service its own database. Serve a browser UI from the library service. Use REST for interactive reads and RabbitMQ for imported-library results and statistics events.

> Add Steam Store and IGDB catalog adapters, Steam OpenID linkage, Steam GetOwnedGames import and a repeatable demo import strategy. Expose the student's REST API for search, shelf, review, diary, status, jobs and statistics.

> Implement Adapter, Strategy, Factory Method, State, Command, Builder and Proxy in the live application flow. Explain the specific classes and why each pattern fits.

> Commit a business write and its outgoing event in one database transaction. Use publisher confirmations, persistent queues and a transactional consumer inbox. Preserve reviews on repeated imports, keep Steam lifetime minutes separate from dated diary totals and prevent older status versions from overwriting newer ones.

> Include unit tests for rules, provider mapping, OpenID validation, event retry behavior, yearly aggregation and duplicate delivery. Add black-box acceptance tests and a consumer-stop/restart scenario against a real broker.

> Refactor the import listener out of ImportJobs into a dedicated worker and command object. Keep job behavior and transaction boundaries intact. Include before/after evidence and setup instructions.

## Responsibility

The code is AI-assisted coursework that the student should review, test and be able to explain. The video guide points to the runtime call paths and important failure cases.

## Screenshot follow-up

Rename GameDiary to Playmark, show cover art on public reviews and existing shelves, look up Steam players, and surface configuration and import errors in the relevant controls.


### UI refresh
User requested a simpler, attractive, artwork-led gaming interface inspired by Letterboxd, and a new name. Renamed the public-facing application Playmark, added a discovery landing page, a curated set of five existing demo games, responsive top navigation, and collection status filters. Kept existing service endpoints and Java design patterns.

## Community iteration
User requested a Letterboxd-like game community with searchable members, favorite games, follows, public collections and reviews, plus clearer Steam setup. Added persistent opt-in member profiles and a following feed, preserved existing public reviews, and accepted pasted Steam search links as links to external search results. Kept Steam imports behind the official API configuration and retained the existing Java service boundaries.
