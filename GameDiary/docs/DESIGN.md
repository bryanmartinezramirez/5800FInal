# Playmark design

## Context and scope

A player wants a single place to record games, opinions and play sessions. External platforms supply owned-game information, while the player supplies ratings, review text and dated sessions. Playmark separates interactive library operations from catalog requests, import work and analytics projection.

The classroom build implements discovery, a persistent shelf, half-star ratings, illustrated public reviews, Steam profile lookup, play states, sessions, account import and a yearly recap. Browser-local profiles let two browser sessions demonstrate independent libraries and shared community reviews.

## Requirements and use cases

| ID | Action | Result | Alternative or failure |
| --- | --- | --- | --- |
| G1 | Search Steam Store, IGDB or demo catalog | Internal Game records with metadata | Show provider failure or missing credential message |
| G2 | Add a title to a shelf | Unique game entry in Backlog | Repeat add preserves user-written fields |
| G3 | Update play status | Valid transition with a new version | Reject stale edits and invalid transitions |
| G4 | Publish rating and review | Review appears in the community view | Rating must be 0.5–5 in half-star increments, text up to 1,500 characters |
| G5 | Log a session | Dated session and event committed together | Date must be through the server's current day, duration 1–1,440 minutes |
| G6 | Link Steam and request import | Verified ID, queued job and eventually applied games | Inaccessible data or provider errors create a failed job |
| G7 | View yearly recap | Diary minutes, sessions, most-played game and current shelf completion | Empty profiles return zero-valued totals |
| G8 | Read another profile's review | Community reviews visible across local profiles | Personal shelf and diary stay scoped to the profile cookie |
| G10 | Find a Steam player | Public identity preview from a custom name, ID or profile URL | Display-name queries open Steam Community search and restricted fields remain private |
| G9 | Resume an interrupted consumer | Queued events appear after restart | Duplicate events are ignored by persistent inbox IDs |

## Service boundaries

![Component diagram](uml/components.svg)

| Service | Owns | Calls or consumes |
| --- | --- | --- |
| Library | Profile cookie identities, shelf, reviews, diary, review status, outbox and inbox | Catalog HTTP, sync HTTP, analytics HTTP, import result queue |
| Catalog | Ten-minute search cache and canonical metadata | Steam Store or IGDB HTTPS |
| Sync | Steam IDs, import job lifecycle, import outbox and inbox | Steam player lookup, owned-games HTTPS, command and applied-result queues |
| Analytics | Session facts, latest shelf states, consumed message IDs | Diary and status queue |

Each application has a separate Spring Boot entry point and its own database. The shared contracts JAR carries wire records and infrastructure code. Service-owned domain tables are accessed only through their owning service.

Four containers can run on one Docker host for a portable demonstration. The HTTP and AMQP boundaries also allow placement on separate hosts by changing environment variables. Import latency is decoupled from the HTTP request that creates the job.

## REST API

The browser uses the library service on port 8080.

| Method | Endpoint | Contract |
| --- | --- | --- |
| GET/PATCH | `/api/profile` | Read or update the local display name |
| GET | `/api/games/search?q=Portal&provider=steam` | Search the selected catalog |
| GET | `/api/games/{id}` | Cached game metadata |
| GET/POST | `/api/library` | Read shelf or add a previously searched game ID |
| PATCH | `/api/library/{id}/status` | Target status plus current version |
| POST | `/api/reviews` | Game ID, rating and text |
| GET/POST | `/api/diary` | List sessions or log ID, day and minutes |
| GET | `/api/statistics?year=2026` | Annual diary and current shelf metrics |
| GET | `/api/feed` | Up to 50 newest public reviews |
| GET | `/api/accounts/steam` | Linked Steam ID and live import readiness |
| GET | `/api/players/steam?q=...` | Public Steam profile lookup and display-name search link |
| GET | `/api/games/providers` | Provider availability flags |
| GET | `/api/accounts/steam/connect` | Begin Steam OpenID |
| POST | `/api/accounts/steam/sync` | Mode DEMO or STEAM, returning a job with HTTP 202 |
| GET | `/api/jobs/{id}` | State and message for this profile's job |

Internal APIs expose catalog search/details, sync account/jobs and analytics statistics. Compose exposes their ports only to other containers.

## Message contracts

All messages use JSON inside an Envelope with an event ID, route/type, player ID and body. A direct durable exchange named `gamediary.events.v1` routes messages to durable queues.

| Routing key | Queue | Publisher → consumer | Body |
| --- | --- | --- | --- |
| `import.request` | `sync.requests` | Sync → sync worker | Job ID, player, import mode |
| `import.result` | `library.imports` | Sync worker → library | Job ID and list of owned games |
| `import.applied` | `sync.applied` | Library → sync | Job ID and title count |
| `diary.logged` | `analytics.events` | Library → analytics | Session ID, game ID/title, date, minutes |
| `library.status` | `analytics.events` | Library → analytics | Game ID/title, status and version |

![Import sequence](uml/sequence.svg)

## Import flow

1. The browser requests an import. The library service forwards it with the current profile.
2. Sync writes the job and command event in one database transaction and responds with HTTP 202.
3. EventStore publishes the outbox row using RabbitMQ publisher confirms.
4. ImportWorker receives the message, claims its ID inside a transaction and constructs ImportLibraryCommand.
5. The command executes on ImportJobs, which selects the creator and strategy. SteamImport calls GetOwnedGames, while DemoCreator returns a fixed two-game response.
6. The worker records the result event and changes the job to Applying.
7. Library consumes the result and merges titles. Existing play status, ratings and reviews are preserved. Imported lifetime minutes use the maximum seen value.
8. Library publishes new shelf state facts and an applied confirmation in the same transaction.
9. Sync marks the job Complete only after the applied confirmation.
10. Analytics projects state facts and the browser polls for completion.

## Delivery and transaction behavior

A local outbox row is committed together with its business write. A scheduled publisher removes the row after a broker acknowledgment and successful routing. Negative confirmations, unroutable messages or connection failures retain the row for retry.

A crash between broker acceptance and outbox deletion can create a duplicate delivery. Consumers insert the event ID into an inbox table in the same transaction as their state changes. A completed duplicate returns immediately. A rolled-back transaction also rolls back its inbox claim so a retry can run.

The broker's default persistent delivery mode and durable queues preserve accepted messages. Listener auto acknowledgment occurs after successful invocation and transaction completion. The deployment has one replica per service and a separate file database per service. In this topology, the scheduled publisher runs once per producing process.

State facts include versions. Analytics applies a status only when its version is newer, which handles delayed older messages. Session facts are keyed by session ID, and the inbox also suppresses redelivery.

Provider errors handled by the worker produce a failed import with an actionable message. A new import request retries the external operation. Infrastructure failures roll back and leave work for redelivery. Consumer poison-message policies and a production database/replica topology are future deployment work.

## Metric definitions

Diary minutes and session count are filtered by the selected calendar year. Most played is the highest sum of diary minutes per game in that year. Shelf game count and completed count reflect current status. Completion percent is current completed games divided by current shelf size. Steam playtime is an all-time counter, so it is stored on each entry without adding it to dated diary totals.

## UML

- [Class diagram](uml/classes.svg)
- [Use-case diagram](uml/use-cases.svg)
- [Game-state diagram](uml/play-state.svg)

PlantUML sources are beside each SVG.

## Integration references

[IGDB API](https://api-docs.igdb.com/) · [Steam GetOwnedGames](https://partner.steamgames.com/doc/webapi/IPlayerService) · [Steam OpenID](https://partner.steamgames.com/doc/features/auth) · [RabbitMQ confirms and acknowledgments](https://www.rabbitmq.com/docs/confirms)

## Community extension
The existing library service owns members, favorites and follows in its existing H2 database. CommunityController resolves the current browser identity using Profiles, then delegates directory operations to Community. Public usernames are separate from private cookie IDs. A member opts into public collection sharing and can optionally expose a linked Steam identity/Steam avatar, retrieved through the existing sync service. The following review query joins follows with public member profiles. The new feature does not add a deployment unit or change the four-service architecture. Steam search links are recognized by the sync service; the external search is completed on Steam, not scraped or impersonated.
