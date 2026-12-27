package com.AccioJob.krikBuzz.Repository;
import com.AccioJob.krikBuzz.Entity.Match;
import org.springframework.data.jpa.repository.JpaRepository;
import com.AccioJob.krikBuzz.Enum.MatchStatus;
import java.time.Instant;
import java.util.List;
public interface MatchRepository extends JpaRepository<Match, String> {
    boolean existsByStatusInAndStartTimeLessThanAndEndTimeGreaterThan(List<MatchStatus> statuses, Instant end, Instant start);
    List<Match> findByStatusInAndStartTimeLessThanEqualAndEndTimeGreaterThanOrderByStartTimeAsc(
            List<MatchStatus> statuses, Instant now, Instant nowAgain);
    List<Match> findByStatusInAndEndTimeLessThanEqual(List<MatchStatus> statuses, Instant now);
    List<Match> findByStatusInAndEndTimeGreaterThanOrderByStartTimeAsc(List<MatchStatus> statuses, Instant now);
    List<Match> findAllByOrderByStartTimeAsc();
}
