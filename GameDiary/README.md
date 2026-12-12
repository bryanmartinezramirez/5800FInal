# Playmark

Java 17 · Spring Boot 3.5.8 · RabbitMQ · H2 · four independent service processes

Playmark lets players search for games, keep a personal shelf, track play status, publish reviews, log dated sessions and view a recap. Steam imports run through RabbitMQ. The browser calls the library service, which coordinates the other services over HTTP or durable messages.

## Playmark community

Open **Community → Edit my profile**. Set a unique username (3–24 letters, numbers or underscores), a bio, and up to four favorite games from your collection. Select **Publish my member profile and collection** and save. Search members by username or display name, open a profile, see favorites and public game reviews, and follow or unfollow a member. Switch the review feed to Following to read reviews from players you follow. Use a second browser or a private window to create another local identity for demonstration. The community works without Steam credentials.

Profiles are browser-cookie identities in this class project, not password-based cross-device accounts. The member directory and collections are opt-in; explicitly published reviews remain public. To display your Steam avatar and linked profile, sign in with Steam first and select the separate sharing checkbox in member settings. A missing Steam avatar falls back to initials. The member API does not return the private browser identity token.

Expand **Find someone on Steam** in Community to look up an exact Steam profile URL, SteamID64 or custom URL. A Steam display-name search URL such as `https://steamcommunity.com/search/users/#text=castroirocz` opens Valve's search results instead of being rejected as a profile URL. Select an actual result and copy its `/id/...` or `/profiles/...` address for a preview. This is not an in-app global Steam display-name search; Playmark's own member directory is searched directly. Steam OpenID sign-in and real library import remain separate; a Web API key is required for the latter.

To test the new features against a running native deployment, run `python3 acceptance/community.py` from the GameDiary project directory. The test creates two isolated local identities, validates public collections, follows, the following feed, private visibility and Steam search-link routing.

## Run with Java and a local broker

Use JDK 17 or 21, Maven 3.9+ and RabbitMQ. On a Mac with Homebrew, install them and select JDK 17.

```bash
brew install openjdk@17 maven rabbitmq
export JAVA_HOME="$(brew --prefix openjdk@17)/libexec/openjdk.jdk/Contents/Home"
export PATH="$JAVA_HOME/bin:$PATH"
brew services start rabbitmq

mvn clean verify
bash run-local.sh
```

The local launcher starts all four JARs and writes logs under `data/logs`. Press Ctrl+C to stop its service processes. RabbitMQ continues under Homebrew. For native runs, export API credentials as environment variables before starting the launcher. Local broker defaults use guest/guest. Use `BROKER_HOST`, `BROKER_USER` and `BROKER_PASSWORD` to select a different local broker.

To run the black-box check against this deployment, use a second Terminal from the GameDiary source folder.

```bash
python3 acceptance/check.py normal
```

## Run with Docker

```bash
docker compose up -d --build --wait
```

Open http://localhost:8080. The default Steam Store search needs internet access. The demo catalog and demo import supply repeatable inputs without external credentials.

```bash
# Run the complete black-box acceptance and consumer-restart checks.
bash acceptance/run.sh

# Inspect the broker and service logs.
docker compose logs --tail=100 sync library analytics

# Stop the services while keeping the persistent volumes.
docker compose down
```

## Use the website

Use Discover to search for a title. Add a result to My library and open its entry. A game begins in Backlog. Move it to Playing before completing it. Publish a review with a rating in half-star increments between 0.5 and 5. The Community view displays reviews from every local profile.

Use Session diary to record a game, date and duration in minutes. Yearly recap eventually reflects the event received by the analytics service. The recap counts diary sessions in the selected year and reports the current shelf completion state. Each imported game's Steam lifetime minutes are shown on its entry.

Account & imports lets you choose a profile name, connect a Steam identity and queue an import. Demo import sends two games through the same broker-backed application flow as a live import. Repeating an import updates the imported minute count and preserves your reviews and play status.

## Configure live integrations

```bash
cp .env.example .env
```

Edit the local file in your editor.

| Setting | Purpose |
| --- | --- |
| `IGDB_CLIENT_ID` | Twitch application client ID |
| `IGDB_CLIENT_SECRET` | Twitch application secret |
| `STEAM_API_KEY` | Steam Web API key for GetOwnedGames |
| `PUBLIC_BASE_URL` | Browser origin for Steam OpenID, initially http://localhost:8080 |
| `BROKER_PASSWORD` | Local RabbitMQ password, set before first startup |

Recreate services after changing settings.

```bash
docker compose up -d --build --wait
```

For IGDB, register a Twitch developer application and use its client credentials. The catalog requests an app access token, caches it until close to expiration and sends the IGDB search server-side. [IGDB authentication](https://api-docs.igdb.com/#authentication)

For Steam, get a Web API key, put it in `STEAM_API_KEY`, and use **Sign in with Steam** in the application. The callback validates the returned identifier, challenge state, signed fields, response age and Steam's verification response. Then select **Import owned games**. Steam game details must be accessible to the API. The adapter distinguishes an empty public library from an inaccessible response. [Steam API key registration](https://steamcommunity.com/dev/apikey) · [Steam authentication](https://partner.steamgames.com/doc/features/auth) · [GetOwnedGames](https://partner.steamgames.com/doc/webapi/IPlayerService)

Keep the browser URL consistent with `PUBLIC_BASE_URL` when linking Steam. For the default setup, use `http://localhost:8080`.

The public Steam Store search endpoint provides a convenient live catalog without a key. Its response shape is handled by an adapter and tested using controlled data. IGDB is available as a documented catalog provider when credentials are supplied. A ten-minute cache reduces repeated external requests.

## Service responsibilities

| Service | Default port | Owned data |
| --- | --- | --- |
| library | 8080 | Browser profiles, shelf, states, reviews, diary, event inbox/outbox |
| catalog | 8081 | Search results and game metadata cache |
| sync | 8082 | Verified account links, import jobs, event inbox/outbox |
| analytics | 8083 | Session and shelf projections, consumed-event IDs |
| RabbitMQ | 5672 internal, 15672 management | Durable queues and persistent messages |

Each service has its own H2 database file. The shared contracts module contains DTOs, messaging support and common HTTP configuration. Database connections stay within their owning service.

The browser-local profile cookie is this classroom application's identity mechanism. The Docker deployment exposes the library UI and broker management on loopback, with the other HTTP services on the Compose network.

## Documentation

- [Requirements, use cases and communication flow](docs/DESIGN.md)
- [Seven patterns and concrete code locations](docs/PATTERNS.md)
- [Refactoring and history](docs/REFACTORING.md)
- [AI instructions](docs/PROMPTS.md)
- [Tests and observed verification](docs/TESTING.md)

PlantUML sources and SVG renderings are in `docs/uml`. The library module serves the browser interface from `src/main/resources/static`.
