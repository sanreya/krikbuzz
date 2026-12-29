# Krikbuzz Live

A cricket match centre with a Spring Boot backend and a responsive React client. It supports scheduled simulated matches, live scores and AI commentary, match-specific AI Q&A, over predictions, leaderboards, and moderated fan chat.

## Project layout

- `krikBuzz-backend/` — Java 25, Spring Boot, PostgreSQL, WebSockets and optional Redis.
- `krikbuzz-frontend/` — React, TypeScript and Vite.
- [Architecture](architecture.md) — component boundaries, data flow and operational limits.
- `requirements.md` — original project brief and evaluation checklist.
- [AI usage log](AI_USAGE.md) — recorded AI assistance.
- [Data model](krikBuzz-backend/docs/data-model.md) — entity relationships and schema reference.

## Run locally

Install JDK 25, PostgreSQL, Docker and Node.js compatible with the frontend's
Vite version. The local Maven run uses the `local` Spring profile and connects
to PostgreSQL at `localhost:5432/krikbuzz` and Redis at `localhost:6379`.
Start Redis from the repository root.

```powershell
docker compose -f krikBuzz-backend/compose.local.yml up -d redis
```

Start the backend in PowerShell.

```powershell
cd krikBuzz-backend
.\mvnw.cmd spring-boot:run
```

The backend defaults to port 8080 and connects to `localhost:5432/krikbuzz`. Override the connection before starting if needed.

The local profile enables Redis live delivery and leaderboard caching. If your
terminal has remote connection variables from an earlier deployment, remove
the overrides before starting locally. Set `SPRING_DATA_REDIS_URL` to
`redis://localhost:6379` and `LIVE_REDIS_ENABLED` to `true` if needed.
The local profile expects an existing schema and disables Flyway for that
reason. For a new empty database, start once with `SPRING_FLYWAY_ENABLED=true`.
For an IDE run, select the `local` Spring profile.

To run the local backend against Upstash instead, use the launcher from the
repository root.

```powershell
.\krikBuzz-backend\start-upstash-local.ps1
```

Paste the full Redis connection URL from the Upstash console at the hidden
prompt. The launcher uses the local PostgreSQL database and enables Redis
live delivery and leaderboard caching for that process. Check the console
for `Redis live delivery enabled` and, when a ball is generated,
`Redis ball published` and `Redis ball notification received`.

```powershell
$env:DATABASE_URL = "jdbc:postgresql://localhost:5432/krikbuzz"
$env:DATABASE_USER = "your_database_user"
$env:DATABASE_PASSWORD = "your_database_password"
.\mvnw.cmd spring-boot:run
```

In another terminal, from the repository root, start the frontend.

```powershell
cd krikbuzz-frontend
npm install
npm run dev
```

Open the URL printed by Vite. Its development proxy forwards `/api` requests and WebSocket traffic to port 8080. The frontend's `.env.example` lists the API and WebSocket base URL overrides.

The backend's `krikBuzz-backend/.env.example` lists local environment settings. Set these variables in your shell or IDE before starting Spring Boot. Spring Boot does not automatically load this file.

## Offline scorecard PWA

Open a match while online to save its score and delivery history on the device. The **Saved scorecards** link opens read-only innings summaries with batting runs, balls faced and strike rate. Saved scores show their last save time and can be viewed without signing in. Live updates, chat and predictions require a connection.

The production build generates a versioned service worker that caches the app shell. The installable app opens the saved scorecards page by default. Serve `dist` over HTTPS or localhost with SPA fallback to `index.html` for routes such as `/offline-scorecards`.

To try it locally, start the backend, then run the following from `krikbuzz-frontend`.

```powershell
npm run build
npm run preview
```

Open a match online and allow the service worker to install. Switch the browser to offline mode, then reload **Saved scorecards**. Service worker registration is enabled in production builds only.

## Match workflow

1. Sign in with an account that can administer teams and matches.
2. Use **Squads** to select a playing XI and captain for each team. Each XI needs 11 distinct active team members, a wicketkeeper, and a bowler or all-rounder.
3. Use **Schedule** to choose two teams, a future start time and a venue. A booking reserves a four-hour slot and cannot overlap another booking.
4. The scheduler advances matches in their scheduled window. Before each over, a prediction window opens and play waits until it closes. Signed-in fans can submit one bucket prediction per over.
5. Follow the live match centre for scores, ball commentary, predictions, leaderboard and fan chat. Open **Ask AI** to ask a question about the selected match.

The startup roster initializer fills missing team membership links from existing player and team records. It preserves existing links. National teams use matching countries; franchise rosters are deterministic demo allocations. The initializer does not create the underlying team and player catalogue. Configure playing XIs before scheduling.

The generator checks scheduled matches every 3,000 ms. Automatic scheduling books a four-hour match slot when one is available and eligible teams exist. Admin bookings retain their slots. Without a due match, no balls are generated. Prediction windows default to 300 seconds and pause play.

## API overview

All paths below include the backend's `/api` context path.

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/api/health`, `/api/actuator/health` | Application health |
| POST | `/api/auth/signup`, `/api/auth/login` | Create an account or sign in |
| GET | `/api/matches`, `/api/matches/{id}` | List matches or read match state |
| GET | `/api/matches/{id}/balls?since=12` | Read balls after the given sequence |
| POST | `/api/matches/{id}/ask`, `/api/matches/{id}/questions` | Ask AI a question about this match |
| GET | `/api/matches/{id}/questions/quota` | Read the shared allowance for the current over |
| WS | `/ws?matchId={id}&since={seq}` | Development proxy for replay and live ball messages |
| WS | `/api/matches/demo/live-socket?matchId={id}&since={seq}` | Direct backend socket |
| POST | `/api/matches/schedule` | Schedule a match |
| POST | `/api/matches/{id}/simulate` | Request a simulation tick for a scheduled match |
| GET, POST | `/api/matches/{id}/predictions` | Read the window or submit a pick |
| GET | `/api/matches/{id}/leaderboard` | Read prediction rankings |
| GET, POST | `/api/matches/{id}/chat` | Read published messages or submit one |
| GET, POST | `/api/admin/teams`, `/api/admin/players` | Manage team and player records |
| GET, PUT | `/api/admin/teams/{id}/squad` | Read or save the playing XI and captain |

A prediction body can be `{"innings":1,"over":1,"bucket":"6-10"}`. Buckets are `0-5`, `6-10` and `11+`. Exact picks earn 10 points and adjacent picks earn 3. The leaderboard ranks exact guesses, breaking ties by combined response time and then user ID.

A chat submission accepts `{"text":"Great over!"}` or `{"content":"Great over!"}`. Approved messages are published. Blocked messages return HTTP 422. Each fan can submit five messages per match in a rolling 10-second window. Further submissions return HTTP 429. The client polls published messages every 1.5 seconds while chat is open.

Save the `matchId` and `seq` of each processed ball for reconnects. The socket sends missed balls in order before live updates. HTTP replay also accepts `sinceMatchId` when using the `demo` alias. See [reconnect and replay](krikBuzz-backend/docs/reconnect-replay.md) for protocol background.

The Vite development server maps `/ws` to the backend's
`/api/matches/demo/live-socket`, preserving query parameters. Production uses
the backend path directly. `VITE_WS_BASE_URL` can override the socket origin
and API prefix, for example `wss://your-backend.example/api`. Rebuild the
frontend after changing Vite environment variables.

The `LiveSocketFanoutTest` opens 50 real WebSocket connections, checks delivery
within one second, and checks replay before subsequent live delivery. Run it
from `krikBuzz-backend` with
`.\mvnw.cmd -Dtest=LiveSocketFanoutTest test`.
This is a local single-instance integration test. Production and multi-instance
latency require separate measurement.

## Configuration

| Variable | Default | Purpose |
| --- | --- | --- |
| `PORT` | `8080` | Backend HTTP port |
| `DATABASE_URL` | `jdbc:postgresql://localhost:5432/krikbuzz` | JDBC connection URL |
| `DATABASE_USER` | `postgres` | Database user |
| `DATABASE_PASSWORD` | `root` | Database password |
| `SIMULATION_ENABLED` | `true` | Enable scheduled generation |
| `LIVE_REDIS_ENABLED` | `false` | Enable Redis live notifications |
| `REDIS_HOST`, `REDIS_PORT` | `localhost`, `6379` | Redis connection |
| `LEADERBOARD_REDIS_ENABLED` | `true` | Enable Redis leaderboard cache |
| `GROQ_API_KEY` | empty | Enable AI ball commentary and match Q&A |
| `GROQ_MODEL` | `openai/gpt-oss-20b` | Groq model for commentary and Q&A |
| `OPENAI_API_KEY` | empty | Enable AI chat moderation |
| `CHAT_MODERATION_MODEL` | `gpt-4o-mini` | Chat moderation model |

Spring properties `live.simulation.interval-ms` and `prediction.window-seconds` control the tick interval and prediction window. Pass them as application arguments, for example `--prediction.window-seconds=30`, for a shorter local demo.

Commentary starts with a score-based template. With a Groq key, a background worker attempts a factual line from stored ball data for every delivery. The template remains if generation fails. Chat uses a local profanity filter when the AI provider is unavailable or unconfigured.

### AI commentary and match Q&A

Create a key in the [Groq console](https://console.groq.com/keys). Set it in
the backend environment before starting Spring Boot.

```powershell
$env:GROQ_API_KEY = "your-groq-key"
cd krikBuzz-backend
.\mvnw.cmd spring-boot:run
```

For IntelliJ, set `GROQ_API_KEY` in the backend run configuration's environment
variables and restart it. Keep the key out of the frontend configuration.
The default model is `openai/gpt-oss-20b`. A `GROQ_MODEL` override must support
the reasoning settings used by the backend.

Every delivery queues a commentary job when the key is configured, including
extras. Generated lines are saved for live display and replay while scoring
continues. Each job makes at most one Groq attempt. If generation fails or no
key is configured, the template remains.

Open **Match centre → Ask AI** to ask independent questions about the selected
match. The UI explains the match-only scope. Answers use match metadata, playing
XIs, recorded innings statistics and the latest 12 deliveries. Unrelated questions
and questions without enough recorded data receive a scope or availability
response. The answer displays the sequence used when available. Questions and
answers are kept in the current UI session.

For API access, send `POST /api/matches/{id}/ask` or `POST /api/matches/{id}/questions` with
`{"question":"Who has scored the most runs?"}`. Questions are limited to
300 characters. The response contains `status`, `answer` and
`throughSequence`. Status is `answered`, `out_of_scope` or `unavailable`.
Q&A returns HTTP 503 when Groq is unconfigured, busy or unavailable.

Each match shares five AI question attempts per innings and over across all
viewers. The allowance resets when play moves to the next over. Attempts sent
to Groq count even if the provider fails. Once the allowance is exhausted,
the endpoint returns HTTP 429 and the UI disables submission until the next
over. Groq's own rate limits still apply to commentary and Q&A together.

Q&A sends compact, question-relevant facts, including scorecards or recent
deliveries when needed. Identical questions for the same match snapshot reuse
an in-memory answer and still count toward the five-question allowance.
Completion tokens are capped at 384. Enable DEBUG logging for
`com.AccioJob.krikBuzz.matchqa.MatchQuestionService` to see Groq's reported
prompt and completion token counts.

Redis live notifications and leaderboard caching are independently configurable. PostgreSQL holds the authoritative records. For multiple instances, use the same database and Redis server, and enable the simulator on only one instance. See [Redis setup](krikBuzz-backend/docs/redis-pubsub.md).

## Checks

Run backend tests from `krikBuzz-backend` and frontend checks from `krikbuzz-frontend`.

```powershell
.\mvnw.cmd test
```

```powershell
npm run lint
npm run build
npm test
```

Backend tests use H2 and disable scheduled simulation. The Redis leaderboard integration test requires `REDIS_TEST_PORT` to point to a running Redis instance. The 50-client latency target and 100,000-fan capacity require load testing.

## Requirements checklist

Status reflects the current implementation. **Done** means implemented. **Partial** means some required behavior or verification remains. **Pending** means the feature is not implemented. See [requirements.md](requirements.md) for the original brief.

### Mandatory

| ID | Requirement | Status | Notes |
| --- | --- | --- | --- |
| M1 | Signup, login and fan/admin roles | Done | Account endpoints and server-side roles are implemented. |
| M2 | Sequenced deliveries and ball-accurate scoreboard | Done | Deliveries, legal-ball overs, wickets and run rate are persisted. |
| M3 | WebSocket fan-out within one second and ordered reconnect replay | Done | `/ws` is mapped by the Vite proxy. A 50-client local WebSocket integration test verifies latency and ordered replay. Production requires the equivalent gateway mapping. |
| M4 | Over predictions, locking, scoring and leaderboard | Done | One pick per window. Exact buckets earn 10 points and adjacent buckets earn 3. |
| M5 | Chat, five messages per 10 seconds and AI moderation | Done | The limit is five submissions per fan per match in a rolling 10-second window. The client polls for messages. |
| M6 | Grounded AI ball commentary and Ask the match | Done | Groq commentary and match-specific Q&A use stored match data when configured. |
| M7 | Responsive UI with loading, empty, error and accessibility states | Done | React provides the match centre and interface states. Broader accessibility testing remains useful. |

### Good to have and bonus

| ID | Requirement | Status | Notes |
| --- | --- | --- | --- |
| G1 | Redis pub/sub across two instances | Done | Optional live notifications and database recovery are implemented. See the [two-instance setup](krikBuzz-backend/docs/redis-pubsub.md) for verification. |
| G2 | AI innings summary with three highlights | Done | A background worker generates summaries for completed innings when Groq is configured. |
| Bonus | Offline scorecard PWA | Done | The production PWA caches the app shell and saves read-only scorecards for matches opened online. See [Offline scorecard PWA](#offline-scorecard-pwa). |

### Evaluation checklist

| Area | What to verify | Points |
| --- | --- | --- |
| Auth and roles | Signup, login and server-side roles | 10 |
| Live feed and data model | Sequenced balls, replay and score accuracy | 12 |
| Realtime | 50 clients receive each ball within one second and reconnect in order | 20 |
| Predictions and leaderboard | Window locking, scoring and duplicate prevention | 15 |
| Fan chat | Rate limiting and AI moderation | 10 |
| AI features | Grounded commentary and answers | 18 |
| Engineering | Tests, documentation, commits and UX | 15 |
| Bonus | Working bonus features | +30 |

## Database migrations and administrator accounts

The default `local` profile disables Flyway for existing local databases. Hibernate still validates the schema at startup. To enable migrations explicitly, start with the `prod` profile or set `SPRING_FLYWAY_ENABLED=true`.

Flyway manages the backend schema when enabled through
`krikBuzz-backend/src/main/resources/db/migration/V1__initial_schema.sql`.
The redundant `schema.sql` has been removed. Hibernate validates the schema
at startup. See the [database schema report](krikBuzz-backend/docs/database-schema-report.md)
for entity mappings, foreign keys and guidance for an existing Neon database.
The [architecture document](architecture.md) describes how persistence fits
into the application.
The `users` table stores the account name, email, password hash, role,
active flag and timestamps. Administrator accounts use the `ADMIN` role.
Public signup creates `FAN` accounts. No shared administrator credentials
are included in the schema or repository. An administrator account must
be provisioned separately with a password hash compatible with the
application's password encoder.
