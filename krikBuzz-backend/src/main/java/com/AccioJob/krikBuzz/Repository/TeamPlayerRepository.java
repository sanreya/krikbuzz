package com.AccioJob.krikBuzz.Repository;
import com.AccioJob.krikBuzz.Entity.TeamPlayer;
import org.springframework.data.jpa.repository.*;
import java.util.List;
public interface TeamPlayerRepository extends JpaRepository<TeamPlayer, Long> {
    List<TeamPlayer> findByTeamId(Long teamId);
    List<TeamPlayer> findByTeamIdOrderByIdAsc(Long teamId);
    void deleteByTeamId(Long teamId);
    void deleteByPlayerId(Long playerId);
    @Query("select tp from TeamPlayer tp join fetch tp.team join fetch tp.player where tp.active = true")
    List<TeamPlayer> findActiveWithTeamAndPlayer();
}
