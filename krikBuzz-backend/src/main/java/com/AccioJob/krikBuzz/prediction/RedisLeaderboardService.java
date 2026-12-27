package com.AccioJob.krikBuzz.prediction;

import com.AccioJob.krikBuzz.Repository.UserRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.event.TransactionalEventListener;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** A rebuildable Redis sorted set backed by committed prediction results. */
@Service
@ConditionalOnProperty(name = "leaderboard.redis.enabled", havingValue = "true", matchIfMissing = true)
public class RedisLeaderboardService extends DatabaseLeaderboardSupport {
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
    private final StringRedisTemplate redis;

    public RedisLeaderboardService(PredictionRepository predictions, UserRepository users, StringRedisTemplate redis) {
        super(predictions, users);
        this.redis = redis;
    }

    @TransactionalEventListener
    @Transactional(propagation=Propagation.REQUIRES_NEW, readOnly=true)
    public void resultsScored(PredictionService.ResultsScored event) {
        leaderboard(event.matchId());
    }

    @Override
    @Transactional(readOnly=true)
    public List<PredictionService.Leader> leaderboard(String matchId) {
        long revision = predictions.latestScoredWindow(matchId);
        if (revision == 0) return List.of();
        String tag = Base64.getUrlEncoder().withoutPadding().encodeToString(matchId.getBytes(StandardCharsets.UTF_8));
        String key = "krikbuzz:leaderboard:{" + tag + "}";
        String version = key + ":version";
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
        Map<Long, Score> scores = loadScores(matchId);
        // Keep the encoded scores exactly representable by Redis doubles.
        boolean encodable = scores.values().stream().allMatch(s -> s.millis() < SCALE
                && s.encoded() > 0 && s.encoded() < (1L << 53));
        if (encodable) {
            List<String> args = new ArrayList<>();
            args.add(Long.toString(revision));
            scores.forEach((id, score) -> { args.add(id.toString()); args.add(Long.toString(score.encoded())); });
            redis.execute(REPLACE, List.of(key, version), args.toArray());
        }
        return leaders(scores);
    }
}
