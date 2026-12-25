package com.AccioJob.krikBuzz.Repository;
import com.AccioJob.krikBuzz.Entity.MatchSquad;
import org.springframework.data.jpa.repository.*;
import java.util.List;
public interface MatchSquadRepository extends JpaRepository<MatchSquad, Long> {
    @Query("select s from MatchSquad s join fetch s.player join fetch s.matchTeam mt where mt.match.id = :matchId and mt.team.id = :teamId and s.playingXi = true order by s.id")
    List<MatchSquad> findPlayingXi(String matchId, Long teamId);
}
