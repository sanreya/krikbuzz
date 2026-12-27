# Krikbuzz Live frontend

Responsive React + TypeScript match centre for the Krikbuzz Spring Boot API.

## Run locally

Start the backend on port `8080`, then run:

```powershell
npm install
npm run dev
```

Vite proxies `/api` requests and the live WebSocket to `http://localhost:8080`, so the backend does not need a separate browser CORS configuration. Copy `.env.example` to `.env` only when overriding the defaults.

Admins configure a team's playing XI and captain from **Squads** before scheduling. The schedule form then needs only the teams, start time, and venue.

## Checks

```powershell
npm run lint
npm run build
```

The live socket uses `/ws` and resumes with the latest match ID and delivery sequence. Vite proxies it to the backend's `/api/matches/demo/live-socket` route. Production gateways need the same mapping. `VITE_WS_BASE_URL` can override the socket origin and path prefix.
