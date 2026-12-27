# Krikbuzz Live Architecture

## Overview

Krikbuzz Live combines a React match centre with a Spring Boot application. PostgreSQL stores match state and the delivery log. WebSockets deliver live balls to browsers. Redis can distribute notifications between backend instances and cache leaderboard results.

## Components

| Component | Location | Responsibility |
| --- | --- | --- |
| Web client | `krikbuzz-frontend/src` | Match views, sign-in, scheduling, squads, predictions and chat |
| REST controllers | Backend `Auth`, `Admin`, `live`, `prediction`, `chat` | HTTP entry points and request handling |
| Match setup | `match/Service`, `match/Orchestrator` | Team selection, squads, toss and innings initialization |
| Simulation | `live/LiveScheduler`, `LiveMatchService`, `PresetMatchEngine`, `BallGenerator` | Advance scheduled matches and persist deliveries |
| Live delivery | `LiveBallStore`, `LiveHub`, `LiveSocketConfig` | Ordered replay and WebSocket fan-out |
| Predictions | `prediction` | Prediction windows, scoring and leaderboard |
| Chat | `chat` | Submission limits, moderation and published message history |
| Commentary | `live/CommentaryWorker` | Asynchronous Groq commentary jobs |
| Persistence | JPA, JDBC and Flyway | Entity mappings and delivery-related tables |

Flyway manages PostgreSQL schema changes through `krikBuzz-backend/src/main/resources/db/migration`. Hibernate validates mappings at startup. See the [database schema report](krikBuzz-backend/docs/database-schema-report.md) for table mappings and existing Neon migration guidance.

Backend paths in this document are relative to `krikBuzz-backend/src/main/java/com/AccioJob/krikBuzz` unless stated otherwise.

## System flow

```mermaid
flowchart LR
    UI[React client] -->|REST| API[Spring Boot controllers]
    UI <-->|WebSocket| Hub[Local live hub]
    API --> Setup[Match setup and fan services]
    Setup --> DB[(PostgreSQL)]
    Scheduler[Scheduled tick] --> Live[Live match service]
    Live --> Engine[Match engine]
    Engine --> DB
    Live -->|After commit| Hub
    Live -->|Optional notification| Redis[(Redis Pub/Sub)]
    Redis --> Refresh[Instance log refresh]
    Refresh --> DB
    Refresh --> Hub
    DB --> Worker[Commentary worker]
    Worker --> Groq[Groq]
    Worker --> DB
    Worker --> Hub
```

## Match setup and progression

An administrator configures each team's playing XI and captain. Scheduling validates the two sides and reserves a future four-hour slot. The setup flow records the participating teams and selected players, performs the toss and initializes the first innings. Match squads preserve the selection for that match independently of later roster edits.

At each scheduler tick, `LiveMatchService` checks the scheduled time windows. It marks expired matches completed and selects a due match. With no due match, no delivery is generated. The default tick interval is 3,000 ms. Automatic scheduling books available four-hour slots using eligible teams and respects existing bookings.

Before each over, including the first, a prediction window opens. The engine waits for the window to close before generating the next delivery. The default window is 300 seconds. An innings ends at 120 legal balls or 10 wickets. The simulator uses the selected players and updates innings, over and match state as it advances.

## Delivery transaction and replay

```mermaid
sequenceDiagram
    participant S as Scheduler
    participant L as LiveMatchService
    participant E as Match engine
    participant D as PostgreSQL
    participant H as WebSocket hub
    S->>L: Generate
    L->>D: Lock match and check prediction window
    L->>E: Advance match
    E->>D: Update state and insert ball records
    L->>D: Insert live log and optional commentary job
    L->>D: Settle completed over predictions
    D-->>L: Commit
    L->>H: Broadcast locally or notify through Redis
```

The globally increasing `seq` in `live_ball` is the replay cursor. The transaction also writes player-linked `balls`, `ball_commentaries` and `match_scorecards`, alongside JPA-managed match, innings and over state. Publication follows the transaction commit.

Connect to `/api/matches/demo/live-socket?matchId={id}&since={seq}`. The handler replays persisted balls after the cursor for the selected match and then sends live messages. Generation and subscription are synchronized within the application instance. The hub maintains a cursor and outbound queue per connection, suppresses duplicate balls, and closes slow clients when their pending live messages exceed the configured code limit of 2,048. Replay queues are not bounded.

Messages have types `ball`, `commentary` or `match_changed`. Save both match ID and sequence after processing each ball. The socket route is fixed even when selecting a specific match ID. If the supplied ID is missing or unknown, the service chooses the most recent logged match. The HTTP replay endpoint accepts `since` and `sinceMatchId` for the `demo` alias.

## Redis distribution

With `LIVE_REDIS_ENABLED=true`, the writer publishes a sequence notification on `krikbuzz:live:demo` after committing. Each instance refreshes the PostgreSQL log in sequence order and forwards matching balls to its local clients. A three-second periodic refresh recovers missed notifications. Commentary updates use a separate message prefix on the same channel.

Redis is optional for a single instance. For multiple instances, share PostgreSQL and Redis and run only one simulator. Sequence allocation uses the last stored sequence, so concurrent writers are unsupported. Redis Pub/Sub has no durable backlog. Reconnect replay reads PostgreSQL.

## Predictions and leaderboard

A prediction window identifies the match, innings and over, with opening and closing timestamps. A match lock coordinates generation and submissions. Each fan can submit one pick per window. Buckets are `0-5`, `6-10` and `11+`. After the over or an innings-ending partial over, the service totals runs including extras and scores exact picks at 10, adjacent picks at 3 and other picks at 0.

Leaderboard rankings include exact guesses only. They sort by correct guesses descending, combined response time ascending, then user ID. A Redis sorted set caches results and can be rebuilt from persisted predictions. Leaderboard caching is enabled by default and falls back to PostgreSQL if Redis is unavailable. It is independent of live notification configuration.

## Fan chat

Chat submissions are associated with a match, innings and over. The backend permits five submissions per user per match in a rolling 10-second window, including blocked and unreviewed submissions. The moderation provider reviews text before an approved message receives a publication record. When the provider is unavailable or unconfigured, a local profanity filter is used. Blocked submissions return HTTP 422 and do not appear in published history.

The React chat panel polls the history endpoint every 1.5 seconds while open, using the publication ID as its cursor. Initial history returns up to 50 messages and subsequent requests return up to 100.

## AI commentary

Each ball immediately receives a template line. When `GROQ_API_KEY` is set, the delivery transaction also inserts a commentary job for every delivery, including extras. Background workers generate a short line from ball data and score, save the result and notify viewers. Each job makes at most one provider attempt. The original template remains available if generation fails. Existing deliveries are not backfilled.

## API boundaries

| Area | Routes under `/api` |
| --- | --- |
| Accounts | `POST /auth/signup`, `POST /auth/login` |
| Matches | `GET /matches`, `GET /matches/{id}`, `POST /matches/schedule` |
| Deliveries | `GET /matches/{id}/balls`, `POST /matches/{id}/simulate` |
| Live socket | `/matches/demo/live-socket` |
| Predictions | `GET /matches/{id}/predictions`, `POST /matches/{id}/predictions`, `GET /matches/{id}/leaderboard` |
| Chat | `GET /matches/{id}/chat`, `POST /matches/{id}/chat` |
| Roster management | `/admin/teams`, `/admin/players`, `/admin/teams/{id}/squad` |
| Match questions | `POST /matches/{id}/ask`, `POST /matches/{id}/questions` |
| Health | `/health`, `/actuator/health` |

## Operations and limits

The frontend development server proxies API and socket traffic to the backend. See [README](README.md) for startup, environment variables and test commands. The backend also includes [Redis setup](krikBuzz-backend/docs/redis-pubsub.md) and [replay notes](krikBuzz-backend/docs/reconnect-replay.md).

The current design uses a single simulation writer. Replay reads all matching balls in one query, and each client has its own outbound queue and sender. Large reconnect bursts, slow consumers and repeated log reads are potential bottlenecks. The 50-client one-second delivery target and 100,000-fan capacity remain unverified. Load testing should measure end-to-end latency, queue depth, replay duration and database load.

Match questions use stored match context. The frontend development proxy maps `/ws` to the backend socket route. Wicket push notifications and voice questions remain outside the implemented scope.
