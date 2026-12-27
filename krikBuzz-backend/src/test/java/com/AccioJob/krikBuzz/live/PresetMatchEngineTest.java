package com.AccioJob.krikBuzz.live;

import com.AccioJob.krikBuzz.Entity.*;
import com.AccioJob.krikBuzz.Enum.PlayerRole;
import com.AccioJob.krikBuzz.Repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:preset;DB_CLOSE_DELAY=-1", "prediction.window-seconds=0"})
@ActiveProfiles("test")
class PresetMatchEngineTest {
    @Autowired LiveMatchService live;
    @Autowired TeamRepository teams;
    @Autowired PlayerRepository players;
    @Autowired TeamPlayerRepository links;
    @Autowired MatchRepository matches;
    @Autowired JdbcTemplate jdbc;
    @Autowired com.AccioJob.krikBuzz.match.Orchestrator.Orchestrator orchestrator;

    @Test void savesPresetPlayersAndScoresInCricketTables() {
        for (int side = 1; side <= 2; side++) {
            Team team = teams.save(Team.builder().name("Preset " + side).shortName("P" + side).build());
            for (int i = 0; i < 11; i++) {
                PlayerRole role = i == 0 ? PlayerRole.WICKET_KEEPER : i == 1 ? PlayerRole.BOWLER : PlayerRole.BATTER;
                Player player = players.save(new Player("Preset player " + side + "-" + i, "Country",
                        null, null, null, role, null));
                links.save(TeamPlayer.builder().team(team).player(player).active(true).build());
            }
        }
        var created = orchestrator.simulate();
        var match = matches.findById(created.id()).orElseThrow();
        match.setStartTime(java.time.Instant.now().minusSeconds(1));
        match.setEndTime(java.time.Instant.now().plusSeconds(3600));
        matches.save(match);
        Ball first = live.generate();
        Ball second = live.generate();
        assertTrue(matches.existsById(first.matchId()));
        assertTrue(first.batter().startsWith("Preset player"));
        assertTrue(first.bowler().startsWith("Preset player"));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM balls", Integer.class));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM ball_commentaries", Integer.class));
        assertEquals(second.seq(), jdbc.queryForObject("SELECT last_sequence_number FROM match_scorecards", Long.class));
        assertEquals(2, live.after(first.matchId(), 0).size());
    }
}
