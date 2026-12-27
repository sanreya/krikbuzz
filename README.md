# Krikbuzz Live

A cricket match centre with a Spring Boot backend and a responsive React client. It supports scheduled simulated matches, live scores and commentary, over predictions, leaderboards, and moderated fan chat.

## Project layout

- `krikBuzz-backend/` — Java 25, Spring Boot, PostgreSQL, WebSockets and optional Redis.
- `krikbuzz-frontend/` — React, TypeScript and Vite.
- `architecture.md` — component boundaries, data flow and operational limits.
- `requirements.md` — original project brief and evaluation checklist.

## Run locally

Install JDK 25, PostgreSQL and Node.js compatible with the frontend's Vite version. Create a PostgreSQL database named `krikbuzz`. From the repository root, start the backend in PowerShell.

```powershell
cd krikBuzz-backend
.\mvnw.cmd spring-boot:run
```

The backend defaults to port 8080 and connects to `localhost:5432/krikbuzz`. Override the connection before starting if needed.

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

## Match workflow

1. Sign in with an account that can administer teams and matches.
2. Use **Squads** to select a playing XI and captain for each team. Each XI needs 11 distinct active team members, a wicketkeeper, and a bowler or all-rounder.
3. Use **Schedule** to choose two teams, a future start time and a venue. A booking reserves a four-hour slot and cannot overlap another booking.
4. The scheduler advances matches in their scheduled window. Before each over, a prediction window opens and play waits until it closes. Signed-in fans can submit one bucket prediction per over.
5. Follow the live match centre for scores, ball commentary, predictions, leaderboard and fan chat.

The startup roster initializer fills missing team membership links from existing player and team records. It preserves existing links. National teams use matching countries; franchise rosters are deterministic demo allocations. The initializer does not create the underlying team and player catalogue. Configure playing XIs before scheduling.

The generator checks scheduled matches rather than creating a new fixture on every completion. Without a scheduled match in its time window, it produces no balls. The default scheduler tick is 3,750 ms and prediction windows default to 300 seconds.

## API overview

All paths below include the backend's `/api` context path.

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/api/actuator/health` | Application health |
| POST | `/api/auth/signup`, `/api/auth/login` | Create an account or sign in |
| GET | `/api/matches`, `/api/matches/{id}` | List matches or read match state |
| GET | `/api/matches/{id}/balls?since=12` | Read balls after the given sequence |
| WS | `/api/matches/demo/live-socket?matchId={id}&since={seq}` | Replay and live ball messages |
| POST | `/api/matches/schedule` | Schedule a match |
| POST | `/api/matches/{id}/simulate` | Request a simulation tick for a scheduled match |
| GET, POST | `/api/matches/{id}/predictions` | Read the window or submit a pick |
| GET | `/api/matches/{id}/leaderboard` | Read prediction rankings |
| GET, POST | `/api/matches/{id}/chat` | Read published messages or submit one |
| GET, POST | `/api/admin/teams`, `/api/admin/players` | Manage team and player records |
| GET, PUT | `/api/admin/teams/{id}/squad` | Read or save the playing XI and captain |

A prediction body can be `{"innings":1,"over":1,"bucket":"6-10"}`. Buckets are `0-5`, `6-10` and `11+`. Exact picks earn 10 points and adjacent picks earn 3. The leaderboard ranks exact guesses, breaking ties by combined response time and then user ID.

A chat submission uses `{"content":"Great over!"}`. Approved messages are published. Blocked messages return HTTP 422. The limit is five submissions per match over. The client polls published messages every 1.5 seconds while chat is open.

Save the `matchId` and `seq` of each processed ball for reconnects. The socket sends missed balls in order before live updates. HTTP replay also accepts `sinceMatchId` when using the `demo` alias. See [reconnect and replay](krikBuzz-backend/docs/reconnect-replay.md) for protocol background.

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
| `GROQ_API_KEY` | empty | Enable generated ball commentary |
| `GROQ_MODEL` | `openai/gpt-oss-20b` | Commentary model |
| `OPENAI_API_KEY` | empty | Enable AI chat moderation |
| `CHAT_MODERATION_MODEL` | `gpt-4o-mini` | Chat moderation model |

Spring properties `live.simulation.interval-ms` and `prediction.window-seconds` control the tick interval and prediction window. Pass them as application arguments, for example `--prediction.window-seconds=30`, for a shorter local demo.

Commentary starts with a score-based template. With a Groq key, a background worker generates a factual line from stored ball data and retries failed jobs up to three times. The template remains if generation fails. Chat uses a local profanity filter when the AI provider is unavailable or unconfigured.

Redis live notifications and leaderboard caching are independently configurable. PostgreSQL holds the authoritative records. For multiple instances, use the same database and Redis server, and enable the simulator on only one instance. See [Redis setup](krikBuzz-backend/docs/redis-pubsub.md).

## Checks

Run backend tests from `krikBuzz-backend` and frontend checks from `krikbuzz-frontend`.

```powershell
.\mvnw.cmd test
```

```powershell
npm run lint
npm run build
```

Backend tests use H2 and disable scheduled simulation. The Redis leaderboard integration test requires `REDIS_TEST_PORT` to point to a running Redis instance. The 50-client latency target and 100,000-fan capacity require load testing.

## Current scope

Live scores, replay, scheduling, roster management, predictions, leaderboard, chat and commentary are implemented. The requested `/ws` and `/api/health` contract paths, grounded Ask the match, innings summaries, wicket push notifications, offline PWA and voice questions remain outstanding. Chat currently uses a five-message per-over limit and client polling.
