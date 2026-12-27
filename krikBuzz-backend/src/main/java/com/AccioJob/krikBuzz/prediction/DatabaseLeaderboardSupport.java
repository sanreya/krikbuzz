package com.AccioJob.krikBuzz.prediction;

import com.AccioJob.krikBuzz.Repository.UserRepository;
import java.time.Duration;
import java.util.*;
import static com.AccioJob.krikBuzz.prediction.PredictionService.Leader;

abstract class DatabaseLeaderboardSupport implements LeaderboardService {
    protected static final long SCALE = 1_000_000_000_000L;
    protected final PredictionRepository predictions;
    private final UserRepository users;

    DatabaseLeaderboardSupport(PredictionRepository predictions, UserRepository users) {
        this.predictions = predictions;
        this.users = users;
    }

    protected record Score(int correct, long millis) {
        long encoded() { return correct * SCALE - millis; }
    }

    protected Map<Long, Score> loadScores(String matchId) {
        Map<Long, Score> scores = new HashMap<>();
        for (Prediction p : predictions.findByWindowMatchId(matchId)) {
            if (p.getPoints() == null || p.getPoints() != 10) continue;
            long latency = Math.max(0, Duration.between(p.getWindow().getOpensAt(), p.getSubmittedAt()).toMillis());
            scores.compute(p.getUserId(), (id, old) -> old == null ? new Score(1, latency)
                    : new Score(old.correct() + 1, old.millis() + latency));
        }
        return scores;
    }

    protected List<Leader> leaders(Map<Long, Score> scores) {
        Map<Long, String> names = new HashMap<>();
        users.findAllById(scores.keySet()).forEach(u -> names.put(u.getId(), u.getName()));
        return scores.entrySet().stream().map(e -> new Leader(e.getKey(), names.getOrDefault(e.getKey(), "Fan"),
                        e.getValue().correct() * 10, e.getValue().correct(), e.getValue().millis()))
                .sorted(Comparator.comparingInt(Leader::correctGuesses).reversed()
                        .thenComparingLong(Leader::totalResponseMs).thenComparing(Leader::userId)).toList();
    }
}
