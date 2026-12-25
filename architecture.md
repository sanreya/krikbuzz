# Krikbuzz Live — Architecture

> A real-time cricket match centre built with Java, Spring Boot, PostgreSQL, Redis and WebSockets.
>
> This document describes the architecture for our implementation. It captures the decisions and design direction discussed so far; details marked **TBD** should be finalized during implementation.

## 1. Goals

Krikbuzz Live should provide:

- A live match centre with a correct scoreboard and ball-by-ball commentary.
- A server-driven match simulator that continuously generates deliveries for a demo match.
- Reliable real-time delivery of match events to connected clients.
- Replay of missed events when a client reconnects.
- Persistent match, team, player, ball and user data.
- Predictions, leaderboard, fan chat and AI-powered match assistance as the product evolves.
- An architecture that can scale horizontally without coupling match simulation to individual WebSocket connections.

## 2. Technology Stack

| Layer | Technology | Responsibility |
|---|---|---|
| Backend | Java + Spring Boot | REST APIs, domain logic and orchestration |
| Persistence | PostgreSQL | Durable application and match data |
| ORM | Spring Data JPA / Hibernate | Entity mapping and repository access |
| Real-time transport | WebSocket | Push live match events to clients |
| Messaging | Redis Pub/Sub | Distribute events between backend instances |
| Authentication | Spring Security | Email/password authentication and role-based access |
| Build | Maven | Dependency and build management |
| Frontend | TBD | Web/mobile-first match centre |

Redis is used as the real-time distribution layer, not as the system of record. PostgreSQL remains the durable source of truth.

## 3. High-Level Architecture

```mermaid
flowchart TB
    Client[Web / Mobile Client]
    API[Spring Boot API]
    Security[Spring Security]
    MatchSimulator[Match Simulator]
    MatchSetup[Match Setup]
    TeamSetup[Team Setup]
    MatchEngine[Match Engine / Ball Generation]
    EventPublisher[Match Event Publisher]
    Redis[(Redis Pub/Sub)]
    WS[WebSocket Hub]
    DB[(PostgreSQL)]

    Client -->|HTTPS REST| API
    Client <-->|WebSocket| WS
    API --> Security
    API --> DB
    API --> MatchSetup
    MatchSimulator --> MatchSetup
    MatchSetup --> TeamSetup
    TeamSetup --> DB
    MatchSimulator --> MatchEngine
    MatchEngine --> DB
    MatchEngine --> EventPublisher
    EventPublisher --> Redis
    Redis --> WS
    WS -->|Live match events| Client
```

### Main architectural rule

The match-generation flow must not depend on connected users. The simulator creates match events; those events are persisted and published. WebSocket nodes consume the published events and fan them out to clients.

## 4. Backend Modules

Suggested package/module boundaries:

```text
com.krikbuzz
├── auth
│   ├── controller
│   ├── service
│   ├── repository
│   ├── entity
│   └── security
├── user
├── team
├── player
├── match
│   ├── controller
│   ├── service
│   ├── entity
│   └── repository
├── matchsetup
├── simulator
├── innings
├── delivery
├── scorecard
├── realtime
│   ├── websocket
│   ├── publisher
│   ├── subscriber
│   └── event
├── prediction
├── leaderboard
├── chat
└── ai
```

The exact package structure can change as implementation grows; the important part is keeping domain logic, persistence, simulation and real-time delivery separated.

## 5. Match Creation and Setup Flow

The match simulator is the entry point for creating and running a demo match.

```mermaid
sequenceDiagram
    participant Simulator as MatchSimulator
    participant Setup as MatchSetup
    participant TeamSetup as TeamSetup
    participant TeamRepo as Team / Player Repositories
    participant MatchRepo as Match Repository

    Simulator->>Setup: createMatch()
    Setup->>TeamRepo: Select two eligible teams
    TeamRepo-->>Setup: Teams and team-player mappings
    Setup->>TeamSetup: prepareMatchTeams()
    TeamSetup->>TeamRepo: Fetch active players for both teams
    TeamRepo-->>TeamSetup: Player data
    TeamSetup-->>Setup: MatchTeam and MatchSquad data
    Setup->>MatchRepo: Persist match and participants
    MatchRepo-->>Setup: Created match
    Setup-->>Simulator: Match context
```

### Responsibilities

**MatchSimulator**
- Coordinates the lifecycle of a simulated match.
- Requests match setup before starting delivery generation.
- Runs the match progression loop for the demo match.
- Passes the prepared match context to the match engine.
- Does not own team/player selection or WebSocket broadcasting.

**MatchSetup**
- Selects two eligible teams for a new match.
- Coordinates the setup of both sides.
- Creates the match record and its participating match teams.
- Ensures the match has a complete, valid set of participants before simulation starts.

**TeamSetup**
- Loads the selected team's active players through the team-player relationship.
- Builds the match-specific squad/participant representation.
- Keeps the match's selected players separate from the team's current roster.
- Applies playing-XI/substitute rules when those rules are implemented.

**Important data distinction:** `teams` and `team_players` represent the maintained team roster. Match-specific participants belong to the match and should be stored separately (for example, `match_teams` and `match_squads`). A later change to a team's roster must not rewrite the participants of a historical match.

## 6. Match and Delivery Lifecycle

After setup, the simulator drives the match engine. The engine is responsible for cricket rules and state transitions.

```mermaid
flowchart TD
    Start[Prepared Match Context]
    Innings[Start / Resume Innings]
    Select[Select striker, non-striker and bowler]
    Generate[Generate delivery outcome]
    Apply[Apply cricket rules and update innings state]
    Persist[Persist delivery and updated match state]
    Publish[Publish match event]
    More{Innings / match complete?}
    Next[Prepare next delivery]
    End[Complete match]

    Start --> Innings --> Select --> Generate --> Apply --> Persist --> Publish --> More
    More -->|No| Next --> Select
    More -->|Yes| End
```

A delivery should be represented as a durable domain event with a monotonically increasing sequence number within its match. The event should contain enough information for clients to update the score and render the ball feed without having to infer cricket rules.

### Delivery processing order

1. Generate the delivery outcome.
2. Apply cricket rules (runs, wickets, extras, legal/illegal delivery, strike rotation and over progression).
3. Update the in-memory match state.
4. Persist the delivery and the corresponding score/state changes in a database transaction.
5. After a successful commit, publish the event to Redis.
6. WebSocket subscribers fan the event out to clients.

Do not publish an event before its database transaction commits. Otherwise, a client could receive an event that cannot yet be recovered from PostgreSQL.

## 7. Persistence Model

The following is the conceptual model. It is not a replacement for the SQL schema or the final JPA entity definitions.

```mermaid
erDiagram
    USERS {
        bigint id PK
        string name
        string email UK
        string password_hash
        string role
    }
    TEAMS {
        bigint id PK
        string name
    }
    PLAYERS {
        bigint id PK
        string name
    }
    TEAM_PLAYERS {
        bigint id PK
        bigint team_id FK
        bigint player_id FK
        boolean is_active
    }
    MATCHES {
        bigint id PK
        string status
        timestamp started_at
    }
    MATCH_TEAMS {
        bigint id PK
        bigint match_id FK
        bigint team_id FK
        string innings_position
    }
    MATCH_SQUADS {
        bigint id PK
        bigint match_team_id FK
        bigint player_id FK
        string participation_role
    }
    INNINGS {
        bigint id PK
        bigint match_id FK
        int innings_number
    }
    DELIVERIES {
        bigint id PK
        bigint match_id FK
        bigint innings_id FK
        bigint seq
        int over_number
        int ball_number
        int total_runs
        boolean legal_delivery
    }

    TEAMS ||--o{ TEAM_PLAYERS : has
    PLAYERS ||--o{ TEAM_PLAYERS : belongs_to
    MATCHES ||--o{ MATCH_TEAMS : contains
    TEAMS ||--o{ MATCH_TEAMS : participates
    MATCH_TEAMS ||--o{ MATCH_SQUADS : selects
    PLAYERS ||--o{ MATCH_SQUADS : selected_as
    MATCHES ||--o{ INNINGS : has
    INNINGS ||--o{ DELIVERIES : contains
    MATCHES ||--o{ DELIVERIES : sequences
```

### Core tables

| Table | Purpose |
|---|---|
| `users` | Login identity, password hash and role |
| `teams` | Team master data |
| `players` | Player master data |
| `team_players` | Team roster membership and active status |
| `matches` | Match identity, status and lifecycle |
| `match_teams` | Teams participating in a particular match |
| `match_squads` | Players selected for a particular match team |
| `innings` | Innings-level state |
| `deliveries` | Persisted ball-by-ball events and sequence numbers |

### Data integrity and sequencing

- Enforce unique `(team_id, player_id)` membership in `team_players`.
- Enforce unique `(match_id, seq)` for delivery sequence numbers.
- Enforce unique participation of a team within a match.
- Store timestamps with timezone (`TIMESTAMPTZ`).
- Keep password hashes only; never store plaintext passwords.
- Use database transactions for delivery persistence and score updates.
- Decide and document whether `over_number` and `ball_number` are zero- or one-based; use one convention consistently.
- Overs must be calculated from legal deliveries, not simply the count of delivery records.

## 8. Real-Time Event Distribution

### Event flow

```mermaid
sequenceDiagram
    participant Engine as Match Engine
    participant DB as PostgreSQL
    participant Publisher as Redis Publisher
    participant Redis as Redis
    participant Subscriber as Redis Subscriber
    participant Hub as WebSocket Hub
    participant Fan as Connected Fan

    Engine->>DB: Save delivery + sequence
    DB-->>Engine: Transaction committed
    Engine->>Publisher: Publish MatchBallEvent
    Publisher->>Redis: PUBLISH match:{matchId}
    Redis-->>Subscriber: Deliver event
    Subscriber->>Hub: Forward event
    Hub->>Fan: WebSocket message
```

### Redis channel convention

Use one channel per match:

```text
match:{matchId}
```

Example:

```text
match:42
```

A Redis message should carry a versioned event envelope, conceptually:

```json
{
  "type": "BALL",
  "version": 1,
  "matchId": 42,
  "seq": 105,
  "occurredAt": "2026-12-25T12:00:00Z",
  "payload": {
    "inningsNumber": 1,
    "overNumber": 12,
    "ballNumber": 3,
    "runs": 4,
    "isWicket": false
  }
}
```

The exact payload fields should be aligned with the delivery entity and API response DTO.

### Why Redis Pub/Sub?

Redis Pub/Sub allows multiple backend instances to receive the same match event. Each instance can then send the event to the WebSocket clients connected to that instance.

**Important limitation:** Redis Pub/Sub is at-most-once and does not retain messages for disconnected subscribers. Therefore it is only the live fan-out mechanism. PostgreSQL delivery records provide replay and recovery. If durable broker-level consumption/retries become necessary, evaluate Redis Streams or a dedicated message broker.

## 9. WebSocket Connection and Reconnection

A client connects with a match identifier and its last processed sequence number:

```text
/ws?matchId={matchId}&since={lastSeenSeq}
```

### Reconnection strategy

1. Client opens the WebSocket and sends `matchId` and `since`.
2. Server validates access and registers the connection for the match.
3. Server obtains all persisted deliveries with `seq > since`, ordered by `seq`.
4. Server sends the missed events in ascending sequence order.
5. Server continues delivering live events.
6. Client ignores duplicate sequence numbers and applies only the next expected event.

**Race-condition requirement:** replay and live subscription must be coordinated so that an event committed during the replay window is neither lost nor delivered out of order. A simple “query history, then subscribe” implementation is not sufficient by itself. Use a buffering/catch-up strategy: establish live subscription first, buffer incoming events, fetch persisted events after the client's sequence, send the ordered catch-up, then drain buffered events while deduplicating by sequence.

The server should bound replay batch sizes and support pagination for long disconnections.

## 10. Authentication and Authorization

- Use Spring Security for authentication and endpoint authorization.
- Support email/password signup and login.
- Hash passwords using a password encoder such as BCrypt.
- Issue a signed bearer token after successful login.
- Define server-enforced roles such as `FAN` and `ADMIN`.
- Protect administrative match controls (including manual simulation triggers) with the admin role.
- Validate WebSocket authentication during the handshake; do not trust a user ID or role supplied by the client.
- Keep authorization checks in the backend, not only in the UI.

## 11. Planned Product Modules

These modules are part of the product direction, but their detailed schemas and workflows are still to be designed.

### Predictions and leaderboard
- Fans predict the run bucket for the next over.
- A prediction is associated with a user, match, innings and over.
- Lock predictions when the over begins.
- Permit at most one prediction per fan per over.
- Score predictions after the over and derive the leaderboard from persisted results.

### Fan chat
- Persist messages by match and user.
- Broadcast new messages through the real-time layer.
- Apply per-user rate limiting.
- Run moderation before accepting a message; reject disallowed content with an appropriate client error.

### AI features
- Generate ball commentary asynchronously from persisted ball data so AI latency never blocks the live score event.
- Ground “Ask the match” answers in stored match data.
- For numerical/statistical questions, retrieve the relevant database facts rather than asking the model to invent or estimate them.
- Refuse or clearly qualify questions that cannot be answered from available match data.
- Treat AI moderation and generated text as separate concerns from the authoritative match state.

## 12. API Surface

The following endpoints reflect the project requirements and are an implementation contract to preserve.

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/api/health` | Health check |
| POST | `/api/auth/signup` | Register a fan |
| POST | `/api/auth/login` | Authenticate |
| GET | `/api/matches` | List matches |
| GET | `/api/matches/{id}` | Match details (planned) |
| GET | `/api/matches/{id}/balls?since={seq}` | Fetch missed balls after a sequence |
| POST | `/api/matches/{id}/predictions` | Submit an over prediction |
| GET | `/api/matches/{id}/leaderboard` | Get prediction leaderboard |
| POST | `/api/matches/{id}/chat` | Submit a chat message |
| POST | `/api/matches/{id}/ask` | Ask a match question |
| POST | `/api/matches/{id}/simulate` | Admin-only simulation control |
| WS | `/ws?matchId={id}&since={seq}` | Receive live events and catch up |

The required response shapes and request fields should be kept compatible with the project brief / evaluator contract.

## 13. Reliability, Scaling and Performance

### Target event path

```text
Match Engine
   -> PostgreSQL commit
   -> Redis publish
   -> Redis subscribers on each app instance
   -> local WebSocket connections
   -> Fans
```

### Scaling to many connected fans

- Run multiple stateless Spring Boot application instances behind a load balancer.
- Keep WebSocket connections distributed across instances.
- Use Redis Pub/Sub to broadcast each match event to all instances.
- Each instance sends the event only to its own connected clients.
- Avoid querying PostgreSQL separately for every connected user on every ball.
- Use bounded outbound queues and disconnect or degrade slow consumers safely.
- Monitor active WebSocket connections, event fan-out latency, publish/subscribe throughput, dropped/slow clients, database query latency and Redis health.

Redis Pub/Sub fan-out does not itself guarantee delivery within a target latency. Load testing with concurrent clients is required. The initial evaluator target is 50 clients receiving each ball within one second; larger fan counts are a scalability goal to validate with tests.

### Failure and recovery behaviour

| Failure | Expected behaviour |
|---|---|
| Client disconnects | Reconnect with last processed `seq`; replay missed deliveries |
| WebSocket instance restarts | Client reconnects to another instance and catches up from PostgreSQL |
| Redis temporarily unavailable | Persisted deliveries remain safe; reconnect/catch-up repairs client state |
| AI provider slow/unavailable | Live score and ball event continue; AI output may arrive later or be omitted |
| Client is slow | Bound per-client queue; do not allow one client to stall match generation |
| Duplicate event | Client/server deduplicates using `(matchId, seq)` |

## 14. Observability and Testing

Track at minimum:

- Match simulator state and delivery-generation errors.
- Delivery persistence latency and transaction failures.
- Redis publish and subscriber processing latency.
- WebSocket connection count and per-match subscriber count.
- End-to-end ball event latency.
- Replay duration, replay size and sequence gaps.
- AI generation latency, failures and moderation outcomes.

Testing should include:

- Unit tests for cricket scoring and innings progression.
- Repository tests for constraints and sequence allocation.
- Integration tests for delivery transaction + event publication.
- WebSocket tests for live delivery, reconnect replay, ordering and deduplication.
- Multi-instance tests proving Redis fan-out across application nodes.
- Load tests with at least the required 50 concurrent clients, then progressively higher concurrency.
- Security tests for role enforcement and WebSocket authentication.

## 15. Implementation Phases

### Phase 1 — Match foundation
- Finalize PostgreSQL schema and JPA entities.
- Implement teams, players and team roster management.
- Implement `MatchSimulator`, `MatchSetup` and `TeamSetup`.
- Create match-specific teams and squads.
- Implement innings and delivery generation.
- Persist deliveries with per-match sequence numbers.
- Calculate the scoreboard from authoritative match state.

### Phase 2 — Live delivery
- Implement Redis publisher/subscriber.
- Implement WebSocket match subscriptions.
- Implement ordered replay and reconnect handling.
- Test event fan-out across multiple backend instances.

### Phase 3 — Accounts and fan features
- Complete signup/login and role-based access.
- Add predictions and scoring.
- Add leaderboard.
- Add persisted match chat, rate limiting and moderation.

### Phase 4 — AI and product polish
- Add asynchronous ball commentary.
- Add data-grounded “Ask the match”.
- Add innings summaries and other enhancements.
- Complete responsive UI, accessibility and operational monitoring.

## 16. Open Design Decisions

The following should be decided explicitly rather than assumed:

1. Exact cricket simulation rules and how realistic/random the demo match should be.
2. Playing XI and substitute selection rules.
3. Whether match state is rebuilt from deliveries or maintained as a transactional snapshot.
4. Exact delivery event DTO and sequence allocation strategy.
5. WebSocket authentication mechanism and subscription authorization.
6. Replay pagination limits and the implementation of the replay/live race-free handoff.
7. Prediction scoring rules and leaderboard tie-breaking.
8. Chat moderation provider, timeout and fallback behaviour.
9. AI provider, prompt/version management and data retrieval strategy.
10. Whether Redis Pub/Sub remains sufficient after load testing or a durable stream/broker is needed.

---

## Architecture Principles

1. **PostgreSQL is the source of truth.** Redis is for live distribution, not durable match history.
2. **Persist before publish.** A live event must be recoverable.
3. **Sequence every delivery.** Sequence numbers enable ordering, deduplication and replay.
4. **Separate roster from match selection.** Historical match squads must not change when a team's roster changes.
5. **Keep simulation independent of clients.** Match generation must continue even when no fans are connected.
6. **Keep AI off the critical scoring path.** AI must never delay authoritative score updates.
7. **Enforce security server-side.** Roles and permissions are not frontend concerns.
