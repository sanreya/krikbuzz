package com.AccioJob.krikBuzz.prediction;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
public interface WindowRepository extends JpaRepository<PredictionWindow, Long> {
    Optional<PredictionWindow> findByMatchIdAndInningsAndOver(String matchId, int innings, int over);
    Optional<PredictionWindow> findFirstByMatchIdOrderByIdDesc(String matchId);
}

