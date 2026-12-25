package com.AccioJob.krikBuzz.live;

import org.springframework.stereotype.Service;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.socket.WebSocketSession;
import com.AccioJob.krikBuzz.Repository.MatchRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class LiveMatchService {
    private final LiveBallStore store;
    private final BallGenerator generator;
    private final LiveHub hub;
    private final TransactionTemplate transactions;
    private final ObjectProvider<RedisBallPublisher> redis;
    private final MatchRepository matchRepository;
    private final PresetMatchEngine engine;
    public LiveMatchService(LiveBallStore store, BallGenerator generator, LiveHub hub,
                            TransactionTemplate transactions, ObjectProvider<RedisBallPublisher> redis,
                            MatchRepository matchRepository, PresetMatchEngine engine) {
        this.store = store;
        this.generator = generator;
        this.hub = hub;
        this.transactions = transactions;
        this.redis = redis;
        this.matchRepository = matchRepository;
        this.engine = engine;
    }
    // Serialize generation and subscription so replay always precedes live messages.
    public synchronized Ball generate() {
        return generateForMatch(null);
    }
    public synchronized Ball generateForMatch(String requestedMatch) {
        Ball next = transactions.execute(status -> {
            Ball previous = store.last().orElse(null);
            Ball ball = engine.advance(previous, requestedMatch);
            store.insert(ball);
            return ball;
        });
        RedisBallPublisher publisher = redis.getIfAvailable();
        if (publisher == null) {
            hub.broadcast(next);
        } else {
            try {
                publisher.publish(next.seq());
            } catch (RuntimeException unavailable) {
                org.slf4j.LoggerFactory.getLogger(LiveMatchService.class)
                        .warn("Redis notification failed; refreshing local clients", unavailable);
                refreshFromStore();
            }
        }
        return next;
    }
    // Redis is a wake-up signal. The committed database log supplies ordering and recovery.
    public synchronized void refreshFromStore() {
        long since = hub.minimumSequence();
        if (since != Long.MAX_VALUE) store.after(since).forEach(hub::broadcast);
    }
    public synchronized void subscribe(WebSocketSession session, String savedMatchId, long since) {
        String current = store.last().map(Ball::matchId).orElse("demo");
        boolean changed = savedMatchId != null && !savedMatchId.equals(current);
        long cursor = changed ? 0 : since;
        List<Ball> missed = store.after(current, cursor);
        hub.add(session, current, cursor);
        if (changed) hub.matchChanged(session, current);
        missed.forEach(ball -> hub.send(session, ball));
    }
    public List<Ball> after(long since) { return store.after(since); }
    public List<Ball> after(String matchId, long since) { return store.after(matchId, since); }
    public String currentMatchId() { return store.last().map(Ball::matchId).orElse("demo"); }
    public boolean hasStream(String id) { return store.last(id).isPresent(); }
    public Map<String, Object> score(String matchId) {
        Ball ball = store.last(matchId).orElse(null);
        if (ball == null) return Map.of("id", matchId, "status", "UPCOMING", "seq", 0);
        return scoreFor(ball);
    }
    public Map<String, Object> score() {
        Ball b = store.last().orElse(null);
        if (b == null) return Map.of("id", "demo", "name", "Mumbai Meteors vs Delhi Falcons",
                "status", "LIVE", "runs", 0, "wickets", 0, "overs", "0.0", "runRate", 0, "seq", 0, "innings", 1);
        return scoreFor(b);
    }
    private Map<String, Object> scoreFor(Ball b) {
        String overs = (b.legalBalls() / 6) + "." + (b.legalBalls() % 6);
        double rate = b.legalBalls() == 0 ? 0 : Math.round(b.total() * 600.0 / b.legalBalls()) / 100.0;
        String name = matchRepository.findById(b.matchId()).map(m -> m.getMatchName())
                .orElse("Mumbai Meteors vs Delhi Falcons");
        return Map.of("id", b.matchId(), "name", name, "status",
                b.matchId().equals(currentMatchId()) ? "LIVE" : "COMPLETED",
                "runs", b.total(), "wickets", b.wickets(), "overs", overs, "runRate", rate,
                "seq", b.seq(), "innings", b.innings());
    }
}
