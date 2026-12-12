# Testing

Verification completed on December 7, 2026 using Maven 3.9.11 and Java 21, with Java 17 compilation. The final Maven run passed 28 tests with zero failures, errors or skipped checks.

| Module / suite | Checks | Coverage |
| --- | --- | --- |
| contracts / EventStoreTest | 3 | Transaction rollback, retained event after negative confirmation, inbox retry and duplicate behavior |
| catalog / ProvidersTest | 4 | IGDB authentication and ID mapping, Steam response conversion, normalized-query caching |
| library / RulesTest | 3 | Half-star ratings, allowed states, session dates/durations |
| library / SteamLoginTest | 2 | Provider-confirmed identity and one-time challenge, rejected missing challenge |
| sync / ImportersTest | 3 | Steam conversion and duplicate app IDs, empty/private distinction, demo strategy selection |
| library / ReviewArtworkTest | 2 | Legacy shelves and reviews, bundled and remote covers |
| sync / SteamPlayersTest | 6 | Custom URL, privacy, display-name search, valid destinations, outage, official keyed lookup |
| sync / ImportSetupTest | 1 | Linked user with missing provider key and independent demo import |
| analytics / RecapTest | 2 | Zero totals, yearly recap and current shelf calculation |
| analytics / ProjectionTest | 2 | Duplicate delivery and older-state suppression |

Run all modules with `mvn clean verify`.

## Black-box acceptance

The four application JARs and RabbitMQ 4.0.5 were run as separate processes. The HTTP script uses a fresh profile and tests the following sequence.

1. Search the catalog and add a game.
2. Reject an invalid transition and rating, then save valid updates and a public review.
3. Log sessions in two calendar years and verify year-specific event-driven statistics.
4. Import the two-game demo twice through RabbitMQ and verify that ratings, states and diary totals are preserved.
5. Create a second local profile and verify an independent shelf and access to the shared review feed.

The consumer recovery check then stops analytics, logs a session, restarts analytics and verifies one projected 37-minute session. These scenarios passed. The output is retained in [acceptance-results.txt](acceptance-results.txt).

Run against Docker with `bash acceptance/run.sh`. The script builds/starts services, executes the normal scenario, briefly stops analytics, records a session and confirms the resumed projection. It uses new profiles and retains existing user data.

For an already running native deployment, run `python3 acceptance/check.py normal`.

## Browser and provider checks

A Chromium browser performed live Steam Store search, adding Portal 2, updating its status, publishing a review, logging a session, running the broker-backed demo import and viewing the recap and community feed. The browser scenarios passed.

The four service health endpoints returned HTTP 200. The Compose configuration was parsed, and its HTTP health commands were executed successfully against the running processes.

Live IGDB calls and authenticated Steam owned-library imports require user credentials that were unavailable during verification. Their provider payloads and callback verification were covered using controlled HTTP responses. The public Steam Store catalog request was exercised live.

Container builds and execution were unavailable in the authoring environment. The verified deployment used separate JVMs and a real RabbitMQ server.

The JUnit suite summaries are in [test-results.txt](test-results.txt).

Mobile browser checks at 390 pixels wide passed without page-level horizontal overflow, and a search or analysis action completed successfully.

## Community regression checks
`CommunityTest` validates directory search and privacy, favorites ownership, unique case-insensitive usernames, following and reviews, and opt-in Steam identity sharing. `SteamPlayersTest` adds the pasted Steam search URL case. `acceptance/community.py` tests the deployed API using two independent cookie jars. On this revision all 48 packaged JUnit tests and the community HTTP acceptance script passed. HTTP checks were run with RabbitMQ listeners disabled because the test environment has no broker; broker-dependent import acceptance was not rerun. Chromium navigation was blocked by environment policy, so visual browser interaction was not verified.
