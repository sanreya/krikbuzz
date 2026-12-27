package com.AccioJob.krikBuzz.prediction;

import com.AccioJob.krikBuzz.Repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.event.TransactionalEventListener;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import static com.AccioJob.krikBuzz.prediction.PredictionService.Leader;

/** A rebuildable Redis sorted set backed by committed prediction results. */
@Service
public class RedisLeaderboardService {
    // A correct guess outweighs all response time in a T20 match.
    private static final long SCALE = 1_000_000_000_000L;
    private static final DefaultRedisScript<Long> REPLACE = new DefaultRedisScript<>("""
        local old = redis.call('GET', KEYS[2])
        if old and tonumber(old) > tonumber(ARGV[1]) then return 0 end
        redis.call('DEL', KEYS[1])
        for i = 2, #ARGV, 2 do
            redis.call('ZADD', KEYS[1], ARGV[i+1], ARGV[i])
        end
        redis.call('EXPIRE', KEYS[1], 86400)
        redis.call('SET', KEYS[2], ARGV[1], 'EX', 86400)
        return 1
        """, Long.class);
    private final PredictionRepository predictions;
    private final UserRepository users;
    private final StringRedisTemplate redis;
    private final boolean enabled;

    public RedisLeaderboardService(PredictionRepository predictions, UserRepository users,
            StringRedisTemplate redis, @Value("${leaderboard.redis.enabled:true}") boolean enabled) {
        this.predictions = predictions; this.users = users; this.redis = redis; this.enabled = enabled;
    }
    private record Score(int correct, long millis) {
        long encoded() { return correct * SCALE - millis; }
    }
    @TransactionalEventListener
    @Transactional(propagation=Propagation.REQUIRES_NEW, readOnly=true)
    public void resultsScored(PredictionService.ResultsScored event) {
        if (enabled) leaderboard(event.matchId());
    }
    @Transactional(readOnly=true)
    public List<Leader> leaderboard(String matchId) {
        long revision = predictions.latestScoredWindow(matchId);
        if (revision == 0) return List.of();
        String tag = Base64.getUrlEncoder().withoutPadding().encodeToString(matchId.getBytes(StandardCharsets.UTF_8));
        String key = "krikbuzz:leaderboard:{" + tag + "}";
        String version = key + ":version";
        if (enabled) {
            try {
                if (Long.toString(revision).equals(redis.opsForValue().get(version))) {
                    Map<Long, Score> cached = new HashMap<>();
                    var entries = redis.opsForZSet().reverseRangeWithScores(key, 0, -1);
                    if (entries != null) for (var entry : entries) {
                        long encoded = Math.round(entry.getScore());
                        int correct = (int) ((encoded + SCALE - 1) / SCALE);
                        cached.put(Long.valueOf(entry.getValue()), new Score(correct, correct * SCALE - encoded));
                    }
                    return leaders(cached);
                }
            } catch (DataAccessException unavailable) {
                // The database remains available if Redis is down.
            }
        }
        Map<Long, Score> scores = new HashMap<>();
        for (Prediction p : predictions.findByWindowMatchId(matchId)) {
            if (p.getPoints() == null || p.getPoints() != 10) continue;
            long latency = Math.max(0, Duration.between(p.getWindow().getOpensAt(), p.getSubmittedAt()).toMillis());
            scores.compute(p.getUserId(), (id, old) -> old == null ? new Score(1, latency)
                    : new Score(old.correct() + 1, old.millis() + latency));
        }
        // Keep the encoded scores exactly representable by Redis doubles.
        boolean encodable = scores.values().stream().allMatch(s -> s.millis() < SCALE
                && s.encoded() > 0 && s.encoded() < (1L << 53));
        if (enabled && encodable) {
            List<String> args = new ArrayList<>();
            args.add(Long.toString(revision));
            scores.forEach((id, score) -> { args.add(id.toString()); args.add(Long.toString(score.encoded())); });
            try {
                redis.execute(REPLACE, List.of(key, version), args.toArray());
            } catch (DataAccessException unavailable) {
                // A later request will rebuild the cache.
            }
        }
        return leaders(scores);
    }
    private List<Leader> leaders(Map<Long, Score> scores) {
        Map<Long, String> names = new HashMap<>();
        users.findAllById(scores.keySet()).forEach(u -> names.put(u.getId(), u.getName()));
        return scores.entrySet().stream().map(e -> new Leader(e.getKey(), names.getOrDefault(e.getKey(), "Fan"),
                        e.getValue().correct() * 10, e.getValue().correct(), e.getValue().millis()))
                .sorted(Comparator.comparingInt(Leader::correctGuesses).reversed()
                        .thenComparingLong(Leader::totalResponseMs).thenComparing(Leader::userId)).toList();
    }
}
