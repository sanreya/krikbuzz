# Redis pub/sub setup

RedisInsight connects to a Redis server. Start a server first if you only installed RedisInsight.

## Start Redis on Windows

With Docker Desktop running, use PowerShell.

```powershell
docker run --name krikbuzz-redis -p 127.0.0.1:6379:6379 -d redis:7-alpine
docker exec krikbuzz-redis redis-cli ping
```

The second command should return `PONG`. To restart an existing container, run `docker start krikbuzz-redis`.

In RedisInsight, choose Add Redis database and enter host `127.0.0.1`, port `6379`. Connect to the server. RedisInsight is optional for the application.

## Run the application

Keep PostgreSQL running. In PowerShell, from the project directory, run

```powershell
$env:LIVE_REDIS_ENABLED = "true"
$env:REDIS_HOST = "127.0.0.1"
$env:REDIS_PORT = "6379"
$env:PORT = "8080"
$env:SIMULATION_ENABLED = "true"
.\mvnw.cmd spring-boot:run
```

For a second instance, open another PowerShell window in the project directory. Use the same PostgreSQL database and Redis server. Run

```powershell
$env:LIVE_REDIS_ENABLED = "true"
$env:REDIS_HOST = "127.0.0.1"
$env:REDIS_PORT = "6379"
$env:PORT = "8081"
$env:SIMULATION_ENABLED = "false"
.\mvnw.cmd spring-boot:run
```

If you override database environment variables, set the same values in both windows. Run only one simulator and avoid simultaneous manual simulations across instances.

## Verify

Connect WebSocket clients to both instances using the existing live endpoint

- `ws://localhost:8080/api/matches/demo/live-socket?matchId=demo&since=0`
- `ws://localhost:8081/api/matches/demo/live-socket?matchId=demo&since=0`

Both should receive the same increasing ball sequences. To check replay, disconnect one client and reconnect with its last received sequence in `since`.

## How it works

The generator commits each ball to PostgreSQL, then publishes its sequence to `krikbuzz:live:demo`. Each instance receives the notification and reads committed balls in sequence order for its local WebSocket clients. Per-client cursors suppress duplicates. Redis pub/sub has no history, so a periodic database refresh also recovers missed notifications. A disconnected client replays from PostgreSQL using its last sequence.

Redis is disabled by default. With Redis enabled, a failed publish triggers a local refresh, and other instances recover on the periodic refresh. This is a single-writer demo setup. Multiple active generators need distributed coordination and a database-safe sequence allocator.
