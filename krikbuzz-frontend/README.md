# Krikbuzz Live frontend

Responsive React + TypeScript match centre for the Krikbuzz Spring Boot API.

## Run locally

Run:

```powershell
npm install
npm run dev
```

Vite proxies `/api` requests and the live WebSocket to the hosted backend
configured as `backendTarget` in `vite.config.ts`. To use a local backend,
change that target to `http://localhost:8080`. Copy `.env.example` to
`.env` only when overriding the frontend defaults.

The shared API URL lives in `src/config.ts`. Development defaults to `/api`, and production defaults to `https://krikbuzz-backend.onrender.com/api`. Set `VITE_API_BASE_URL` in a local `.env` file or in the hosting provider's environment variables to override it. Vite reads this value at build time, so redeploy after changing it.

Admins configure a team's playing XI and captain from **Squads** before
manual scheduling. The schedule form then needs only the teams, start time,
and venue. Automatic fixtures select eligible XIs independently.

## Checks

```powershell
npm run lint
npm run build
npm test
```

## Offline scorecards

Opening a match while online saves its latest score and delivery history on the device. The **Saved scorecards** link opens read-only batting summaries, including when the backend or internet is unavailable. The installed app opens this page by default. Scores remain at their last saved values until the match is opened online again. Chat, predictions and live updates require a connection.

The production build generates a versioned service worker and precaches the app shell. Serve `dist` over HTTPS (or localhost) with SPA fallback to `index.html` for routes such as `/offline-scorecards`. Service workers are enabled in production builds, not Vite development mode.

To try it locally, run `npm run build` and `npm run preview`, open a match with the backend available, then switch the browser offline and reload **Saved scorecards**. The first online visit must finish installing the service worker.

The live socket uses `/ws` and resumes with the latest match ID and delivery
sequence. Vite proxies it to the backend's `/api/matches/demo/live-socket`
route. The backend Docker image provides this mapping through Caddy in
production. `VITE_WS_BASE_URL` can override the socket origin and path prefix.
