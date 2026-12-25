package com.AccioJob.krikBuzz.Repository;
import com.AccioJob.krikBuzz.Entity.MatchTeam;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface MatchTeamRepository extends JpaRepository<MatchTeam, Long> {
    List<MatchTeam> findByMatchId(String matchId);
}
