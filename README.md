# Krikbuzz Live

Spring Boot cricket match centre. The demo generator runs automatically while the server is running.

## Run locally

Install JDK 21 or newer, then run from the project directory in PowerShell.

```powershell
.\mvnw.cmd spring-boot:run
```

Start PostgreSQL and create a database named `krikbuzz` if it does not already exist. The application connects to `localhost:5432/krikbuzz` by default. Schema initialization runs on startup.

## Match generation

The live match starts automatically and generates a delivery every 3 seconds. Each match has two innings, ending each innings at 120 legal balls or 10 wickets. A new match is selected automatically afterward. Wides add one run and do not count toward the over. Strike changes on odd runs and at over boundaries. Sequence numbers continue across matches and restarts.

- `GET http://localhost:8080/api/matches` lists the demo match.
- `GET http://localhost:8080/api/matches/demo` returns the current score and run rate.
- `GET http://localhost:8080/api/matches/demo/balls?since=12` returns deliveries with sequence numbers greater than 12 in ascending order.
- Connect to `ws://localhost:8080/api/matches/demo/live-socket?matchId=demo&since=12` for replay followed by live messages. Save the received `matchId` and `seq` on each ball and pass them on reconnect. See [reconnect and match changes](docs/reconnect-replay.md).
- `POST /api/matches/demo/simulate` generates one delivery immediately and requires an admin bearer token.

The generator selects teams and players from the PostgreSQL catalogue. At startup, teams without roster links receive links to existing players. National teams use matching player countries. Franchise teams receive deterministic, role-balanced demo rosters prioritized by country because the catalogue has no franchise affiliations. Existing links are preserved.

Each delivery is saved with player IDs in `balls`. Match setup, innings, overs, scorecards and commentary are also persisted. The `live_ball` table holds the replay log. Commentary currently uses score-based templates and requires no LLM key.

## Optional configuration

Environment variables can be set before starting the server.

| Variable | Default | Purpose |
| --- | --- | --- |
| `PORT` | `8080` | HTTP port |
| `SIMULATION_ENABLED` | `true` | Enable the automatic generator |
| `DATABASE_URL` | `jdbc:postgresql://localhost:5432/krikbuzz` | JDBC connection URL |
| `DATABASE_USER` | `postgres` | Database username |
| `DATABASE_PASSWORD` | `root` | Database password |

If your PostgreSQL credentials or connection differ, override the defaults before starting.

```powershell
$env:DATABASE_URL = "jdbc:postgresql://localhost:5432/krikbuzz"
$env:DATABASE_USER = "your_database_user"
$env:DATABASE_PASSWORD = "your_database_password"
.\mvnw.cmd spring-boot:run
```

The application initializes its live tables and Hibernate-managed tables on startup. Use one generator instance per database. Optional Redis fan-out is described in [Redis pub/sub setup](docs/redis-pubsub.md).

For a different interval, set `live.simulation.interval-ms` in `application.properties` or pass `--live.simulation.interval-ms=2000` as an application argument.

## Tests

```powershell
.\mvnw.cmd test
```

Tests use an in-memory H2 database with the scheduler disabled.

## Backend architecture

The backend uses Java 21 and Spring Boot. Spring MVC serves the REST API, Spring Data JPA manages match setup and user entities, and JDBC stores the live delivery log in PostgreSQL. Spring WebSocket handles connected clients.

The simulator creates a delivery on a schedule. The service commits the delivery before notifying the WebSocket hub. The hub queues messages per client. The stored sequence is also the replay cursor. Clients should save both `matchId` and `seq` and reconnect with both values. See [reconnect and match changes](docs/reconnect-replay.md).

### Redis pub/sub

Redis is optional and disabled by default. With `LIVE_REDIS_ENABLED=true`, the generator publishes the committed sequence to `krikbuzz:live:demo`. Each application instance receives the notification, reads the PostgreSQL log in order and broadcasts to its local clients. A periodic refresh every three seconds recovers missed notifications. Redis does not retain the delivery history.

Run one simulator and multiple WebSocket-serving instances against the same PostgreSQL and Redis services. The current sequence allocator assumes one writer. See [Redis setup and two-instance verification](docs/redis-pubsub.md) for commands.

At larger scale, database replay and per-client queues are likely pressure points. Measure delivery latency, queue depth and database load before adding more instances. The 50-client latency target and 100,000-fan capacity have not been verified here.

## API and contract status

The application context path is `/api`. The live socket is currently registered at `/api/matches/demo/live-socket`, with `matchId` and `since` query parameters. The requested `/ws` route is still outstanding.

| Requested contract | Status | Current implementation |
| --- | --- | --- |
| `GET /api/health` | Pending | Actuator health is available at `/api/actuator/health`. The exact route and response remain outstanding. |
| Signup and login with bearer token | Done | `POST /api/auth/signup` and `POST /api/auth/login` return an auth response. |
| Match list and ball replay | Done | `GET /api/matches` and `GET /api/matches/{id}/balls?since=12` are available. |
| WebSocket at `/ws` | Partial | The live socket supports replay and ball messages at the path above. |
| Prediction endpoint | Pending | No prediction endpoint yet. |
| Leaderboard endpoint | Pending | No leaderboard endpoint yet. |
| Chat endpoint | Pending | No chat endpoint yet. |
| Ask endpoint | Pending | No Ask the match endpoint yet. |
| Admin simulation endpoint | Done | `POST /api/matches/{id}/simulate` generates a delivery. |

## Requirements checklist

Status reflects the code currently in the repository. Done means the feature is implemented. Partial means some requested behavior or verification remains. Pending means no implementation was found.

### Mandatory

| ID | Requirement | Status | Notes |
| --- | --- | --- | --- |
| M1 | Signup, login and server-side fan/admin roles | Done | Auth endpoints and role support are present. |
| M2 | Sequenced deliveries and ball-accurate scoreboard | Done | PostgreSQL stores deliveries. The score includes runs, wickets, legal-ball overs and run rate. |
| M3 | Realtime fan-out within one second and ordered reconnect replay | Partial | Fan-out and ordered replay are implemented. The requested socket path is outstanding and the 50-client latency target remains unverified. |
| M4 | Over predictions, locking, scoring and live leaderboard | Pending | Prediction storage, endpoints and scoring are outstanding. |
| M5 | Realtime chat, rate limiting and AI moderation | Pending | Chat and moderation are outstanding. |
| M6 | Grounded AI commentary and Ask the match | Partial | Each ball has deterministic commentary from its data. An LLM integration and grounded Q&A are outstanding. |
| M7 | Responsive UI with loading, empty, error and accessibility states | Pending | No web client is present in this repository. |

### Good to have and bonus

| ID | Requirement | Status | Notes |
| --- | --- | --- | --- |
| G1 | Redis pub/sub across two instances | Done | Optional Redis fan-out and database recovery are implemented. Follow the setup guide to verify two instances locally. |
| G2 | AI innings summary with three highlights | Pending | No summary generator yet. |
| Bonus | Wicket push notifications | Pending | No push notification implementation yet. |
| Bonus | Offline scorecard PWA | Pending | No PWA yet. |
| Bonus | Voice Ask the match | Pending | No voice input or Q&A yet. |

See [requirements.md.txt](requirements.md) for the full evaluation checklist and [match creation](docs/match-creation.md) for the separate team selection, toss and innings setup flow.
