package com.AccioJob.krikBuzz.prediction;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
public interface PredictionRepository extends JpaRepository<Prediction, Long> {
    Optional<Prediction> findByWindowIdAndUserId(Long windowId, Long userId);
    List<Prediction> findByWindowId(Long windowId);
    List<Prediction> findByWindowMatchId(String matchId);
    @Query("select coalesce(max(p.window.id), 0) from Prediction p where p.window.matchId = :id and p.points is not null")
    long latestScoredWindow(@Param("id") String id);
}

