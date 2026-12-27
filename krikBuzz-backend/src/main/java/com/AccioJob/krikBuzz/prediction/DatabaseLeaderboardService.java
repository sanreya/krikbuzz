package com.AccioJob.krikBuzz.prediction;

import com.AccioJob.krikBuzz.Repository.UserRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
@ConditionalOnProperty(name = "leaderboard.redis.enabled", havingValue = "false")
public class DatabaseLeaderboardService extends DatabaseLeaderboardSupport {
    public DatabaseLeaderboardService(PredictionRepository predictions, UserRepository users) {
        super(predictions, users);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PredictionService.Leader> leaderboard(String matchId) {
        return leaders(loadScores(matchId));
    }
}
