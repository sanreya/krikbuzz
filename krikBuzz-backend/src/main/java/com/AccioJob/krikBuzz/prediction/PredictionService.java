package com.AccioJob.krikBuzz.prediction;

import com.AccioJob.krikBuzz.Entity.Match;
import com.AccioJob.krikBuzz.Enum.MatchStatus;
import com.AccioJob.krikBuzz.live.Ball;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.time.Duration;
import java.util.*;

@Service
public class PredictionService {
    private final WindowRepository windows;
    private final PredictionRepository predictions;
    private final RedisLeaderboardService rankings;
    private final EntityManager em;
    private final JdbcTemplate jdbc;
    private final Duration duration;
    private final ApplicationEventPublisher events;
    public PredictionService(WindowRepository windows, PredictionRepository predictions, RedisLeaderboardService rankings,
            EntityManager em, JdbcTemplate jdbc, ApplicationEventPublisher events,
            @Value("${prediction.window-seconds:300}") long seconds) {
        this.windows = windows; this.predictions = predictions; this.rankings = rankings;
        this.em = em; this.jdbc = jdbc; this.events = events; this.duration = Duration.ofSeconds(seconds);
    }
    public record ResultsScored(String matchId) {}
    public Match lockMatch(String id) {
        Match match = em.find(Match.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (match == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found");
        return match;
    }
    // Called inside the generation transaction. The same match lock is used for submissions.
    public boolean mayGenerate(String id, Ball previous, Instant now) {
        Match match = lockMatch(id);
        if (previous != null && previous.innings() == 2 &&
                (previous.legalBalls() >= 120 || previous.wickets() >= 10)) return false;
        boolean inningsEnded = previous != null && (previous.legalBalls() >= 120 || previous.wickets() >= 10);
        boolean boundary = previous == null || inningsEnded ||
                (previous.legal() && previous.legalBalls() % 6 == 0);
        if (!boundary) return true;
        int innings = previous == null ? 1 : previous.innings() + (inningsEnded ? 1 : 0);
        int over = previous == null || inningsEnded ? 1 : previous.legalBalls() / 6 + 1;
        var window = windows.findByMatchIdAndInningsAndOver(id, innings, over);
        if (window.isEmpty()) {
            windows.save(PredictionWindow.builder().matchId(id).innings(innings).over(over)
                    .opensAt(now).closesAt(now.plus(duration)).build());
            match.setStatus(MatchStatus.LIVE);
            return duration.isZero();
        }
        return !now.isBefore(window.get().getClosesAt());
    }
    // Called after the final delivery of an over is persisted in the same transaction.
    public void settle(Ball ball) {
        if (!(ball.legal() && ball.legalBalls() % 6 == 0) && ball.wickets() < 10 && ball.legalBalls() < 120) return;
        var window = windows.findByMatchIdAndInningsAndOver(ball.matchId(), ball.innings(), ball.over()).orElseThrow();
        if (window.getActualBucket() != null) return;
        Integer runs = jdbc.queryForObject("SELECT COALESCE(SUM(runs), 0) FROM live_ball WHERE match_id=? AND innings=? AND over_no=?",
                Integer.class, ball.matchId(), ball.innings(), ball.over());
        RunBucket actual = RunBucket.of(runs == null ? 0 : runs);
        window.setActualRuns(runs);
        window.setActualBucket(actual);
        windows.save(window);
        // Open the next window in the same transaction as the final ball.
        // Subscribers can fetch it as soon as the ball is broadcast.
        boolean inningsEnded = ball.legalBalls() >= 120 || ball.wickets() >= 10;
        if (!(inningsEnded && ball.innings() == 2)) {
            int nextInnings = inningsEnded ? ball.innings() + 1 : ball.innings();
            int nextOver = inningsEnded ? 1 : ball.legalBalls() / 6 + 1;
            Instant opensAt = Instant.now();
            if (windows.findByMatchIdAndInningsAndOver(ball.matchId(), nextInnings, nextOver).isEmpty()) {
                windows.save(PredictionWindow.builder().matchId(ball.matchId()).innings(nextInnings)
                        .over(nextOver).opensAt(opensAt).closesAt(opensAt.plus(duration)).build());
            }
        }
        for (Prediction p : predictions.findByWindowId(window.getId())) {
            p.setPoints(p.getBucket().pointsFor(actual));
            predictions.save(p);
        }
        events.publishEvent(new ResultsScored(ball.matchId()));
    }
    @Transactional
    public Map<String, Object> submit(String id, long userId, int innings, int over, RunBucket bucket) {
        Match match = lockMatch(id);
        var window = windows.findByMatchIdAndInningsAndOver(id, innings, over)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Prediction window is not open"));
        Instant now = Instant.now();
        if (bucket == null || match.getStatus() != MatchStatus.LIVE || now.isBefore(window.getOpensAt())
                || match.getEndTime() == null || !now.isBefore(match.getEndTime())
                || !now.isBefore(window.getClosesAt()) || window.getActualBucket() != null)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Prediction window is closed");
        if (predictions.findByWindowIdAndUserId(window.getId(), userId).isPresent())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You already predicted this over");
        Prediction p = predictions.save(Prediction.builder().window(window).userId(userId)
                .bucket(bucket).submittedAt(now).build());
        return Map.of("bucket", p.getBucket(), "innings", innings, "over", over);
    }
    @Transactional(readOnly=true)
    public Map<String, Object> state(String id, Long userId) {
        var latest = windows.findFirstByMatchIdOrderByIdDesc(id);
        if (latest.isEmpty()) return Map.of("open", false);
        var w = latest.get();
        var result = new LinkedHashMap<String, Object>();
        result.put("innings", w.getInnings()); result.put("over", w.getOver());
        result.put("opensAt", w.getOpensAt()); result.put("closesAt", w.getClosesAt());
        var match = em.find(Match.class, id);
        Instant now = Instant.now();
        result.put("open", match != null && match.getStatus() == MatchStatus.LIVE
                && match.getEndTime() != null && now.isBefore(match.getEndTime())
                && !now.isBefore(w.getOpensAt()) && now.isBefore(w.getClosesAt()) && w.getActualBucket() == null);
        result.put("actualBucket", w.getActualBucket()); result.put("actualRuns", w.getActualRuns());
        var mine = userId == null ? Optional.<Prediction>empty() : predictions.findByWindowIdAndUserId(w.getId(), userId);
        result.put("myBucket", mine.map(Prediction::getBucket).orElse(null));
        result.put("myPoints", mine.map(Prediction::getPoints).orElse(null));
        return result;
    }
    public record Leader(Long userId, String name, int points, int correctGuesses, long totalResponseMs) {}
    public List<Leader> leaderboard(String id) {
        return rankings.leaderboard(id);
    }
}

