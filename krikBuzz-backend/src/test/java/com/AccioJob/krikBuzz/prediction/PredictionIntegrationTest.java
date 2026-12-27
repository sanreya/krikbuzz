package com.AccioJob.krikBuzz.prediction;

import com.AccioJob.krikBuzz.Entity.Match;
import com.AccioJob.krikBuzz.Entity.User;
import com.AccioJob.krikBuzz.Enum.MatchStatus;
import com.AccioJob.krikBuzz.Enum.MatchType;
import com.AccioJob.krikBuzz.Repository.MatchRepository;
import com.AccioJob.krikBuzz.Repository.UserRepository;
import com.AccioJob.krikBuzz.live.Ball;
import com.AccioJob.krikBuzz.live.LiveBallStore;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties="spring.datasource.url=jdbc:h2:mem:prediction;DB_CLOSE_DELAY=-1")
@ActiveProfiles("test")
@Transactional
class PredictionIntegrationTest {
    @Autowired PredictionService service;
    @Autowired WindowRepository windows;
    @Autowired PredictionRepository predictions;
    @Autowired MatchRepository matches;
    @Autowired UserRepository users;
    @Autowired LiveBallStore balls;
    @Autowired tools.jackson.databind.ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    @Test void windowLocksAndScoresOnce() {
        Instant now = Instant.now();
        String id = "prediction-test";
        matches.save(Match.builder().id(id).matchName("Test").matchType(MatchType.T20)
                .status(MatchStatus.UPCOMING).startTime(now.minusSeconds(1))
                .endTime(now.plusSeconds(20000)).build());
        Long exact = users.save(User.builder().name("Exact").email("exact@example.test").password("test").build()).getId();
        Long adjacent = users.save(User.builder().name("Adjacent").email("adjacent@example.test").password("test").build()).getId();
        assertFalse(service.mayGenerate(id, null, now));
        var window = windows.findByMatchIdAndInningsAndOver(id, 1, 1).orElseThrow();
        assertEquals(300, java.time.Duration.between(window.getOpensAt(), window.getClosesAt()).getSeconds());
        service.submit(id, exact, 1, 1, RunBucket.MEDIUM);
        service.submit(id, adjacent, 1, 1, RunBucket.LOW);
        predictions.flush();
        assertEquals(id, jdbc.queryForObject("SELECT match_id FROM predictions WHERE user_id=?", String.class, exact));
        assertEquals("6-10", jdbc.queryForObject("SELECT bucket FROM predictions WHERE user_id=?", String.class, exact));
        assertEquals("PENDING", jdbc.queryForObject("SELECT status FROM predictions WHERE user_id=?", String.class, exact));
        window.setClosesAt(now.minusSeconds(1));
        window.setOpensAt(now.minusSeconds(301));
        windows.save(window);
        assertTrue(service.mayGenerate(id, null, Instant.now()));
        assertThrows(ResponseStatusException.class, () -> service.submit(id, exact, 1, 1, RunBucket.HIGH));
        Ball last = null;
        for (int i = 1; i <= 6; i++) {
            last = new Ball(i, 1, 1, i, true, 1, false, "Batter", "Bowler", i, 0, i,
                    "One run", now.toEpochMilli(), 0, 1, id);
            balls.insert(last);
        }
        service.settle(last);
        service.settle(last);
        predictions.flush();
        assertEquals(10, jdbc.queryForObject("SELECT points_awarded FROM predictions WHERE user_id=?", Integer.class, exact));
        assertEquals("SCORED", jdbc.queryForObject("SELECT status FROM predictions WHERE user_id=?", String.class, exact));
        assertEquals(10, predictions.findByWindowIdAndUserId(window.getId(), exact).orElseThrow().getPoints());
        assertEquals(3, predictions.findByWindowIdAndUserId(window.getId(), adjacent).orElseThrow().getPoints());
        assertEquals("Exact", service.leaderboard(id).get(0).name());
        assertFalse(service.mayGenerate(id, last, Instant.now()));
        assertTrue(windows.findByMatchIdAndInningsAndOver(id, 1, 2).isPresent());
    }

    @Test void bucketBoundariesAndScoring() {
        assertEquals(RunBucket.LOW, RunBucket.of(5));
        assertEquals(RunBucket.MEDIUM, RunBucket.of(6));
        assertEquals(RunBucket.MEDIUM, RunBucket.of(10));
        assertEquals(RunBucket.HIGH, RunBucket.of(11));
        assertEquals(0, RunBucket.LOW.pointsFor(RunBucket.HIGH));
        assertEquals("\"6-10\"", json.writeValueAsString(RunBucket.MEDIUM));
        assertEquals(RunBucket.HIGH, json.readValue("\"11+\"", RunBucket.class));
    }

    @Test void rejectsDuplicatePicksDuringOpenWindow() {
        Instant now = Instant.now();
        String id = "duplicate-test";
        matches.save(Match.builder().id(id).matchName("Test").matchType(MatchType.T20)
                .status(MatchStatus.UPCOMING).startTime(now.minusSeconds(1))
                .endTime(now.plusSeconds(20000)).build());
        service.mayGenerate(id, null, now);
        service.submit(id, 123L, 1, 1, RunBucket.LOW);
        assertThrows(ResponseStatusException.class, () -> service.submit(id, 123L, 1, 1, RunBucket.HIGH));
    }
}
