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

## Data model

The following entity relationship diagram shows the foreign keys in the
initial PostgreSQL migration. ID fields without a database foreign key are
listed separately below.

```mermaid
erDiagram
    TEAMS ||--o{ TEAM_PLAYERS : registers
    PLAYERS ||--o{ TEAM_PLAYERS : joins
    TEAMS o|--o{ MATCHES : wins_toss
    MATCHES ||--o{ MATCH_TEAMS : contains
    TEAMS ||--o{ MATCH_TEAMS : participates
    MATCH_TEAMS ||--o{ MATCH_SQUADS : selects
    PLAYERS ||--o{ MATCH_SQUADS : selected_as
    MATCHES ||--o{ INNINGS : contains
    TEAMS ||--o{ INNINGS : bats_or_bowls
    PLAYERS o|--o{ INNINGS : striker_partner_or_bowler
    INNINGS ||--o{ OVERS : contains
    PLAYERS o|--o{ OVERS : bowls
    BALLS o|--o{ BALL_COMMENTARIES : has
    LIVE_BALL ||--o| COMMENTARY_JOBS : queues
    FAN_CHAT_MESSAGES ||--o| FAN_CHAT_PUBLICATIONS : publishes
    PREDICTION_WINDOWS ||--o{ PREDICTIONS : accepts

    USERS {
        bigint id PK
        string email
        string role
    }
    PLAYERS {
        bigint id PK
        string name
        string role
    }
    TEAMS {
        bigint id PK
        string name
        string short_name
    }
    TEAM_PLAYERS {
        bigint id PK
        bigint team_id FK
        bigint player_id FK
        boolean is_playing_xi
        boolean is_captain
    }
    MATCHES {
        string id PK
        bigint toss_winner_team_id FK
        string status
    }
    MATCH_TEAMS {
        bigint id PK
        string match_id FK
        bigint team_id FK
    }
    MATCH_SQUADS {
        bigint id PK
        string match_id FK
        bigint team_id FK
        bigint player_id FK
    }
    INNINGS {
        bigint id PK
        string match_id FK
        int innings_number
        int total_runs
        int total_wickets
    }
    OVERS {
        bigint id PK
        bigint innings_id FK
        int over_number
    }
    LIVE_BALL {
        bigint seq PK
        string match_id
        int innings
        int delivery
    }
    BALLS {
        bigint id PK
        string match_id
        bigint innings_id
        bigint over_id
    }
    BALL_COMMENTARIES {
        bigint id PK
        bigint ball_id FK
    }
    COMMENTARY_JOBS {
        bigint seq PK, FK
        string state
    }
    MATCH_SCORECARDS {
        bigint id PK
        string match_id
        bigint innings_id
    }
    FAN_CHAT_MESSAGES {
        bigint id PK
        string match_id
        bigint user_id
        string moderation_state
    }
    FAN_CHAT_PUBLICATIONS {
        bigint id PK
        bigint message_id FK
    }
    PREDICTION_WINDOWS {
        bigint id PK
        string match_id
        int innings_number
        int over_number
    }
    PREDICTIONS {
        bigint id PK
        bigint window_id FK
        bigint user_id
        string bucket
    }
    MATCH_QUESTION_QUOTA {
        string match_id PK
        int innings PK
        int over_no PK
        int used
    }
    INNINGS_SUMMARY_JOBS {
        string match_id PK
        int innings PK
        string state
    }
```

### Relationship and storage decisions

- `team_players` stores registered membership and the team's default XI.
  `match_squads` captures the match-specific selection. Its
  `(match_id, team_id)` references the unique pair in `match_teams`.
- `innings` references batting and bowling teams and optional striker,
  non-striker and current bowler players. `overs` references its innings
  and optional bowler.
- `live_ball.seq` is the global replay cursor. `balls` stores detailed
  deliveries and `match_scorecards` stores innings totals. Their match,
  innings and player ID fields are scalar values where the migration
  does not declare foreign keys.
- Predictions reference a prediction window and are unique per
  `(window_id, user_id)`. Chat publications reference messages.
  User and match IDs in chat, prediction windows and several background
  tables are scalar references without database foreign-key constraints.
- Question quotas use `(match_id, innings, over_no)` as their primary key.
  Innings summary jobs use `(match_id, innings)`. Commentary jobs reference
  the live-ball sequence.

The diagram highlights keys and core fields. The
[initial migration](krikBuzz-backend/src/main/resources/db/migration/V1__initial_schema.sql)
defines all columns, indexes and constraints.

Backend paths in this document are relative to `krikBuzz-backend/src/main/java/com/AccioJob/krikBuzz` unless stated otherwise.

## System flow

```mermaid
flowchart LR
    UI[React client] -->|REST| API[Spring Boot controllers]
    UI <-->|WebSocket /ws| Gateway[Docker gateway]
    Gateway <-->|Internal socket| Hub[Local live hub]
    Gateway -->|REST| API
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

At each scheduler tick, `LiveMatchService` checks the scheduled time windows. It marks expired matches completed and selects a due match. With no due match, no delivery is generated. The default tick interval is 3,000 ms. An automatic job creates random eligible fixtures at four-hour UTC boundaries and attempts to fill the current slot on startup. It skips occupied slots and uses the same setup services as manual scheduling.

Automatic fixtures have their own IDs. The `demo` alias resolves to the
most recently logged match. A fixture can end before its four-hour slot, and
the simulator does not loop that fixture indefinitely.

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

Each ball immediately receives a template line. When `GROQ_API_KEY` is set,
the transaction queues commentary for the second, fourth and sixth legal
deliveries of each over. The worker attempts each selected job once, saves
successful output and notifies viewers. The template remains if generation
fails. Existing deliveries are not backfilled.

## Match questions and innings summaries

The match question service builds compact context from stored match facts.
It limits questions per match and over, caches repeated questions for the
same snapshot, and can return an unavailable or out-of-scope answer.
The innings summary worker processes completed innings using Groq when
configured. It validates a summary and exactly three highlights before
saving them. The UI displays pending or unavailable states when appropriate.

## API boundaries

| Area | Routes under `/api` |
| --- | --- |
| Accounts | `POST /auth/signup`, `POST /auth/login` |
| Matches | `GET /matches`, `GET /matches/{id}`, `POST /matches/schedule` |
| Deliveries | `GET /matches/{id}/balls`, `POST /matches/{id}/simulate` |
| Live socket | `/matches/demo/live-socket` internally, `/ws` through the Docker gateway or Vite |
| Predictions | `GET /matches/{id}/predictions`, `POST /matches/{id}/predictions`, `GET /matches/{id}/leaderboard` |
| Chat | `GET /matches/{id}/chat`, `POST /matches/{id}/chat` |
| Match questions | `POST /matches/{id}/ask`, `POST /matches/{id}/questions`, `GET /matches/{id}/questions/quota` |
| Innings summaries | `GET /matches/{id}/innings-summaries` |
| Roster management | `/admin/teams`, `/admin/players`, `/admin/teams/{id}/squad` |
| Health | `/health`, `/actuator/health` |

## Operations and limits

The frontend development server proxies API and socket traffic to the
configured backend. The Docker image runs a Caddy gateway for the production
`/ws` mapping. See [README](README.md) for startup, environment variables and
test commands. The backend also includes [Redis setup](krikBuzz-backend/docs/redis-pubsub.md)
and [replay notes](krikBuzz-backend/docs/reconnect-replay.md).

The current design uses a single simulation writer. Replay reads all matching
balls in one query, and each client has its own outbound queue and sender.
Large reconnect bursts, slow consumers and repeated log reads are potential
bottlenecks. The local 50-client one-second delivery test passed. Production
latency and 100,000-fan capacity remain unverified. Load testing should measure
end-to-end latency, queue depth, replay duration and database load.

Offline scorecards are available in the production PWA. Wicket push
notifications and voice questions remain outside the implemented scope.
The match-centre Squads tab currently shows a placeholder even though
administrators can configure team squads.
