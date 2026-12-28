package com.AccioJob.krikBuzz.live;

import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.socket.WebSocketSession;
import com.AccioJob.krikBuzz.Repository.MatchRepository;
import com.AccioJob.krikBuzz.prediction.PredictionService;
import com.AccioJob.krikBuzz.Enum.MatchStatus;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class LiveMatchService {
    private static final Logger log = LoggerFactory.getLogger(LiveMatchService.class);
    private String generationState;
    private final LiveBallStore store;
    private final BallGenerator generator;
    private final LiveHub hub;
    private final TransactionTemplate transactions;
    private final ObjectProvider<RedisBallPublisher> redis;
    private final MatchRepository matchRepository;
    private final PresetMatchEngine engine;
    private final PredictionService predictions;
    private final CommentaryWorker commentary;
    public LiveMatchService(LiveBallStore store, BallGenerator generator, LiveHub hub,
                            TransactionTemplate transactions, ObjectProvider<RedisBallPublisher> redis,
                            MatchRepository matchRepository, PresetMatchEngine engine, PredictionService predictions,
                            CommentaryWorker commentary) {
        this.store = store;
        this.generator = generator;
        this.hub = hub;
        this.transactions = transactions;
        this.redis = redis;
        this.matchRepository = matchRepository;
        this.engine = engine;
        this.predictions = predictions;
        this.commentary = commentary;
    }
    // Serialize generation and subscription so replay always precedes live messages.
    public synchronized Ball generate() {
        return generateForMatch(null);
    }
    public synchronized Ball generateForMatch(String requestedMatch) {
        Ball next = transactions.execute(status -> {
            Instant now = Instant.now();
            var expired = matchRepository.findByStatusInAndEndTimeLessThanEqual(
                    List.of(MatchStatus.UPCOMING, MatchStatus.LIVE), now);
            expired.forEach(m -> m.setStatus(MatchStatus.COMPLETED));
            matchRepository.saveAll(expired);
            var due = matchRepository.findByStatusInAndStartTimeLessThanEqualAndEndTimeGreaterThanOrderByStartTimeAsc(
                    List.of(MatchStatus.UPCOMING, MatchStatus.LIVE), now, now);
            if (requestedMatch != null && due.stream().noneMatch(m -> m.getId().equals(requestedMatch)))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Match is outside its scheduled window");
            if (due.isEmpty()) {
                logGenerationState("No scheduled match is due");
                return null;
            }
            String target = requestedMatch == null ? due.get(0).getId() : requestedMatch;
            predictions.lockMatch(target);
            Ball previous = store.last().orElse(null);
            Ball matchPrevious = store.last(target).orElse(null);
            if (!predictions.mayGenerate(target, matchPrevious, now)) {
                boolean finished = matchPrevious != null && matchPrevious.innings() == 2
                        && (matchPrevious.legalBalls() >= 120 || matchPrevious.wickets() >= 10);
                logGenerationState("Match " + target + (finished
                        ? " has finished" : " is waiting for its prediction window to close"));
                return null;
            }
            generationState = null;
            Ball ball = engine.advance(previous, target);
            store.insert(ball);
            commentary.enqueue(ball);
            predictions.settle(ball);
            return ball;
        });
        if (next == null) return null;
        log.info("Ball committed matchId={} seq={} innings={} over={}",
                next.matchId(), next.seq(), next.innings(), next.over());
        RedisBallPublisher publisher = redis.getIfAvailable();
        if (publisher == null) {
            log.info("Broadcasting locally matchId={} seq={} subscribers={}",
                    next.matchId(), next.seq(), hub.subscriberCount(next.matchId()));
            hub.broadcast(next);
        } else {
            try {
                publisher.publish(next.seq());
            } catch (RuntimeException unavailable) {
                log.warn("Redis notification failed matchId={} seq={}; refreshing local clients ({})",
                        next.matchId(), next.seq(), unavailable.getClass().getSimpleName());
                refreshFromStore();
            }
        }
        return next;
    }
    private void logGenerationState(String state) {
        if (!state.equals(generationState)) {
            log.info("Simulation paused: {}", state);
            generationState = state;
        }
    }
    // Redis is a wake-up signal. The committed database log supplies ordering and recovery.
    public synchronized void refreshFromStore() {
        long since = hub.minimumSequence();
        if (since != Long.MAX_VALUE) {
            var balls = store.after(since);
            if (!balls.isEmpty()) {
                log.info("Refreshing {} committed balls after seq={}", balls.size(), since);
                balls.forEach(hub::broadcast);
            }
        }
    }
    public synchronized void subscribe(WebSocketSession session, String savedMatchId, long since) {
        String current = store.last().map(Ball::matchId).orElse("demo");
        String target = savedMatchId != null && matchRepository.existsById(savedMatchId) ? savedMatchId : current;
        long cursor = target.equals(savedMatchId) ? since : 0;
        List<Ball> missed = store.after(target, cursor);
        hub.add(session, target, cursor);
        log.info("WebSocket subscribed matchId={} since={} replayCount={}", target, cursor, missed.size());
        if (savedMatchId != null && !savedMatchId.equals(target)) hub.matchChanged(session, target);
        missed.forEach(ball -> hub.send(session, ball));
    }
    public List<Ball> after(long since) { return store.after(since); }
    public synchronized void commentaryUpdated(long seq) {
        store.bySequence(seq).ifPresent(hub::commentaryUpdated);
    }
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
