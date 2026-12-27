package com.AccioJob.krikBuzz.prediction;

import com.AccioJob.krikBuzz.Entity.User;
import com.AccioJob.krikBuzz.Repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.context.ApplicationEventPublisher;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="REDIS_TEST_PORT", matches="[0-9]+")
@SpringBootTest(properties={"leaderboard.redis.enabled=true",
        "spring.data.redis.port=${REDIS_TEST_PORT:6379}",
        "spring.datasource.url=jdbc:h2:mem:redisleaderboard;DB_CLOSE_DELAY=-1"})
@ActiveProfiles("test")
@Transactional
class RedisLeaderboardIntegrationTest {
    @Autowired RedisLeaderboardService rankings;
    @Autowired PredictionRepository predictions;
    @Autowired WindowRepository windows;
    @Autowired UserRepository users;
    @Autowired StringRedisTemplate redis;
    @Autowired TransactionTemplate transactions;
    @Autowired ApplicationEventPublisher events;

    @Test
    @Transactional(propagation=Propagation.NOT_SUPPORTED)
    void updatesRedisAfterCommit() {
        String match = UUID.randomUUID().toString();
        String key = "krikbuzz:leaderboard:{" + Base64.getUrlEncoder().withoutPadding()
                .encodeToString(match.getBytes(StandardCharsets.UTF_8)) + "}";
        try {
            transactions.executeWithoutResult(status -> {
                var first = window(match, 1, Instant.now().minusSeconds(400));
                pick(first, 12345L, 1000, RunBucket.LOW, 10);
                events.publishEvent(new PredictionService.ResultsScored(match));
                assertFalse(Boolean.TRUE.equals(redis.hasKey(key)));
            });
            assertEquals(1L, redis.opsForZSet().zCard(key));
        } finally {
            redis.delete(java.util.List.of(key, key + ":version"));
        }
    }

    @Test void ranksExactGuessesByCountThenSpeedAndRebuilds() {
        String match = UUID.randomUUID().toString();
        String key = "krikbuzz:leaderboard:{" + Base64.getUrlEncoder().withoutPadding()
                .encodeToString(match.getBytes(StandardCharsets.UTF_8)) + "}";
        Instant start = Instant.now().minusSeconds(600);
        Long slow = user("slow", match), fast = user("fast", match), near = user("near", match);
        try {
            var first = window(match, 1, start);
            pick(first, slow, 9000, RunBucket.LOW, 10);
            pick(first, fast, 1000, RunBucket.LOW, 10);
            pick(first, near, 500, RunBucket.MEDIUM, 3);
            var board = rankings.leaderboard(match);
            assertEquals(2, board.size());
            assertEquals(fast, board.get(0).userId());
            assertEquals(1000, board.get(0).totalResponseMs());
            assertEquals(2L, redis.opsForZSet().zCard(key));
            assertEquals(board, rankings.leaderboard(match));
            var second = window(match, 2, start.plusSeconds(300));
            pick(second, slow, 2000, RunBucket.LOW, 10);
            var updated = rankings.leaderboard(match);
            assertEquals(slow, updated.get(0).userId());
            assertEquals(2, updated.get(0).correctGuesses());
            assertEquals(updated, rankings.leaderboard(match));
        } finally {
            redis.delete(java.util.List.of(key, key + ":version"));
        }
    }
    private Long user(String name, String match) {
        return users.save(User.builder().name(name).email(name + match + "@example.test").password("test").build()).getId();
    }
    private PredictionWindow window(String match, int over, Instant start) {
        return windows.save(PredictionWindow.builder().matchId(match).innings(1).over(over)
                .opensAt(start).closesAt(start.plusSeconds(300)).actualBucket(RunBucket.LOW).build());
    }
    private void pick(PredictionWindow window, Long user, long ms, RunBucket bucket, int points) {
        predictions.save(Prediction.builder().window(window).userId(user).bucket(bucket)
                .submittedAt(window.getOpensAt().plusMillis(ms)).points(points).build());
    }
}
