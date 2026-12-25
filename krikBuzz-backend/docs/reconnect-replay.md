# Reconnect and match changes

The live socket follows the active match. Save both `matchId` and `seq` from each processed ball. Sequence numbers remain globally increasing across matches and restarts.

Connect using the saved pair, for example

```text
ws://localhost:8080/api/matches/demo/live-socket?matchId=demo&since=12
```

For the same match, the server sends every ball after `since` in order, then continues live. If the active match has changed, it sends `{"type":"match_changed","matchId":"..."}`, then every ball from the new match, followed by live balls. Connected clients also receive this event when the match changes. A ball message includes `type`, `matchId`, `seq` and `ball`.

Use the new match ID and the last processed sequence on the next reconnect. On `match_changed`, clear the previous match's score and feed, and save the new ID with sequence zero. For each ball, update the feed before saving its cursor. Use local storage for a browser that must survive page reloads.

```javascript
const key = "krikbuzz:cursor";
let cursor = JSON.parse(localStorage.getItem(key) || "null");
let retry = 1000;

function connect() {
  const url = new URL("ws://localhost:8080/api/matches/demo/live-socket");
  if (cursor) {
    url.searchParams.set("matchId", cursor.matchId);
    url.searchParams.set("since", String(cursor.seq));
  }
  const socket = new WebSocket(url);
  socket.onopen = () => { retry = 1000; };
  socket.onmessage = ({ data }) => {
    const event = JSON.parse(data);
    if (event.type === "match_changed") {
      // Clear the displayed score and feed here.
      cursor = { matchId: event.matchId, seq: 0 };
    } else if (event.type === "ball") {
      if (cursor?.matchId === event.matchId && event.seq <= cursor.seq) return;
      // Apply event.ball to the displayed score and feed here.
      cursor = { matchId: event.matchId, seq: event.seq };
    } else return;
    localStorage.setItem(key, JSON.stringify(cursor));
  };
  socket.onclose = () => {
    setTimeout(connect, retry);
    retry = Math.min(retry * 2, 30000);
  };
}
connect();
```

Use `wss:` when the page is served over HTTPS. Persist the displayed score/feed too if you want to restore it after a page reload, or fetch the current score and historical balls on page load.

HTTP replay also accepts a saved identity using `GET /api/matches/demo/balls?since=12&sinceMatchId=demo`. A different active match resets the cursor to zero. The response includes the target `matchId`.

The demo automatically starts a fresh synthetic match after two innings. To start a stream for an existing match ID, use the existing admin simulation endpoint `POST /api/matches/{id}/simulate`. This writes the first ball immediately and subsequent simulator ticks continue that stream. The simulator still uses synthetic deliveries and player names. Run one simulator instance per database.
