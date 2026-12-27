package com.AccioJob.krikBuzz.prediction;

import java.util.List;

public interface LeaderboardService {
    List<PredictionService.Leader> leaderboard(String matchId);
}
