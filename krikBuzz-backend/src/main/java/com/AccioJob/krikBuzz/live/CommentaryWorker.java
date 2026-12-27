package com.AccioJob.krikBuzz.live;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
@EnableScheduling
public class CommentaryWorker {
    private static final URI ENDPOINT = URI.create("https://api.groq.com/openai/v1/chat/completions");
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final LiveBallStore store;
    private final LiveHub hub;
    private final ObjectProvider<RedisBallPublisher> redis;
    private final ObjectMapper json;
    private final String key;
    private final String model;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final AtomicBoolean busy = new AtomicBoolean();

    public CommentaryWorker(JdbcTemplate jdbc, TransactionTemplate transactions, LiveBallStore store,
                            LiveHub hub, ObjectProvider<RedisBallPublisher> redis, ObjectMapper json,
                            @Value("${commentary.groq.api-key:}") String key,
                            @Value("${commentary.groq.model:openai/gpt-oss-20b}") String model) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.store = store;
        this.hub = hub;
        this.redis = redis;
        this.json = json;
        this.key = key.trim();
        this.model = model;
    }

    // Spread three AI lines across the legal deliveries of each over.
    static boolean selected(Ball ball) {
        if (!ball.legal() || ball.legalBalls() <= 0) return false;
        int position = ball.legalBalls() % 6;
        return position == 2 || position == 4 || position == 0;
    }

    // Called in the same transaction as the ball insert.
    public void enqueue(Ball ball) {
        if (!selected(ball)) return;
        if (!key.isEmpty()) jdbc.update(
                "INSERT INTO commentary_jobs (seq,state,attempts,available_at) VALUES (?,'WAIT',0,?)",
                ball.seq(), System.currentTimeMillis());
    }

    @Scheduled(fixedDelay = 500)
    public void tick() {
        if (key.isEmpty() || !busy.compareAndSet(false, true)) return;
        Thread.ofVirtual().start(() -> {
            try { processOne(); }
            catch (RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger(CommentaryWorker.class)
                        .warn("Commentary worker failed ({})", e.getClass().getSimpleName());
            } finally { busy.set(false); }
        });
    }

    void processOne() {
        long now = System.currentTimeMillis();
        // Do not retry paid requests. Failed jobs retain their template line.
        jdbc.update("UPDATE commentary_jobs SET state='FAILED' WHERE state IN ('WAIT','RUNNING') AND available_at <= ? AND attempts >= 1", now);
        List<Long> candidates = jdbc.queryForList(
                "SELECT seq FROM commentary_jobs WHERE state = 'WAIT' AND available_at <= ? AND attempts < 1 ORDER BY seq FETCH FIRST 1 ROW ONLY",
                Long.class, now);
        if (candidates.isEmpty()) return;
        long seq = candidates.getFirst();
        int claimed = jdbc.update(
                "UPDATE commentary_jobs SET state='RUNNING', attempts=attempts+1, available_at=? WHERE seq=? AND state='WAIT' AND available_at <= ? AND attempts < 1",
                now + 60000, seq, now);
        if (claimed == 0) return;
        try {
            Ball ball = store.bySequence(seq).orElseThrow();
            // Discard unselected jobs left over from the previous per-ball policy.
            if (!selected(ball)) {
                jdbc.update("UPDATE commentary_jobs SET state='SKIPPED' WHERE seq=?", seq);
                return;
            }
            String line = generate(ball);
            transactions.executeWithoutResult(status -> {
                jdbc.update("UPDATE live_ball SET commentary=? WHERE seq=?", line, seq);
                jdbc.update("UPDATE ball_commentaries SET commentary=?, model_name=?, status='GENERATED', generated_at=? WHERE ball_id IN (SELECT id FROM balls WHERE match_id=? AND sequence_number=?)",
                        line, model, new Timestamp(System.currentTimeMillis()), ball.matchId(), seq);
                jdbc.update("UPDATE commentary_jobs SET state='DONE' WHERE seq=?", seq);
            });
        } catch (Exception e) {
            jdbc.update("UPDATE commentary_jobs SET state='FAILED' WHERE seq=?", seq);
            return;
        }
        store.bySequence(seq).ifPresent(hub::commentaryUpdated);
        RedisBallPublisher publisher = redis.getIfAvailable();
        if (publisher != null) {
            try { publisher.commentary(seq); }
            catch (RuntimeException ignored) { /* Replays read the saved line. */ }
        }
    }

    String generate(Ball ball) throws Exception {
        String outcome = !ball.legal() ? "wide, 1 extra" : ball.wicket() ? "wicket"
                : ball.runs() + " runs";
        String facts = ball.bowler() + " to " + ball.batter() + ": " + outcome
                + ". Score " + ball.total() + "/" + ball.wickets() + ".";
        var body = Map.of("model", model, "temperature", 0.5, "max_completion_tokens", 256,
                "reasoning_effort", "low", "messages", List.of(
                        Map.of("role", "system", "content", "Write one vivid cricket commentary sentence, max 20 words. Use only supplied facts. Output only the sentence."),
                        Map.of("role", "user", "content", facts)));
        var request = HttpRequest.newBuilder(ENDPOINT).timeout(Duration.ofSeconds(15))
                .header("Authorization", "Bearer " + key).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) throw new IllegalStateException("Groq request failed");
        String line = json.readTree(response.body()).path("choices").path(0).path("message")
                .path("content").asString().trim().replaceAll("\\s+", " ");
        if (line.isBlank() || line.length() > 500) throw new IllegalStateException("Invalid commentary");
        return line;
    }
}
