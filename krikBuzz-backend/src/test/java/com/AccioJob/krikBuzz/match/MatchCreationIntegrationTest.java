package com.AccioJob.krikBuzz.match;

import com.AccioJob.krikBuzz.Entity.*;
import com.AccioJob.krikBuzz.Enum.*;
import com.AccioJob.krikBuzz.Repository.*;
import com.AccioJob.krikBuzz.match.Orchestrator.Orchestrator;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest @ActiveProfiles("test")
class MatchCreationIntegrationTest {
    @Autowired Orchestrator orchestrator;
    @Autowired MatchRepository matches;
    @Autowired MatchTeamRepository matchTeams;
    @Autowired MatchSquadRepository squads;
    @Autowired InningsRepository innings;
    @MockitoSpyBean OverRepository overs;
    @Autowired TeamRepository teams;
    @Autowired TeamPlayerRepository memberships;
    @Autowired jakarta.persistence.EntityManagerFactory emf;

    @BeforeEach void seed() {
        overs.deleteAllInBatch(); innings.deleteAllInBatch(); squads.deleteAllInBatch();
        matchTeams.deleteAllInBatch(); matches.deleteAllInBatch(); memberships.deleteAllInBatch(); teams.deleteAllInBatch();
        for (int side = 1; side <= 2; side++) {
            Team team = teams.save(Team.builder().name("Team " + side).shortName("T" + side).build());
            for (int i = 0; i < 11; i++) {
                PlayerRole role = i == 0 ? PlayerRole.WICKET_KEEPER : i == 1 ? PlayerRole.BOWLER : PlayerRole.BATTER;
                Player player = new Player("Player " + side + "-" + i, "Country", null, null, null, role, null);
                var em = emf.createEntityManager();
                try {
                    em.getTransaction().begin(); em.persist(player); em.getTransaction().commit();
                } finally { em.close(); }
                memberships.save(TeamPlayer.builder().team(team).player(player).active(true).build());
            }
        }
    }
    @Test void createsCompleteMatch() {
        var response = orchestrator.simulate();
        assertEquals(1, matches.count()); assertEquals(2, matchTeams.count());
        assertEquals(22, squads.count()); assertEquals(1, innings.count()); assertEquals(1, overs.count());
        assertTrue(squads.findAll().stream().allMatch(s -> Boolean.TRUE.equals(s.getPlayingXi())));
        assertEquals(2, squads.findAll().stream().filter(s -> Boolean.TRUE.equals(s.getCaptain())).count());
        assertEquals(2, squads.findAll().stream().filter(s -> Boolean.TRUE.equals(s.getWicketkeeper())).count());
        assertNotEquals(response.battingTeam().id(), response.bowlingTeam().id());
        assertEquals(response.tossDecision() == TossDecision.BAT ? response.tossWinner().id() : response.bowlingTeam().id(),
                response.tossDecision() == TossDecision.BAT ? response.battingTeam().id() : response.tossWinner().id());
        assertNotEquals(response.striker().id(), response.nonStriker().id());
        var bowling = squads.findPlayingXi(response.id(), response.bowlingTeam().id());
        assertTrue(bowling.stream().anyMatch(s -> s.getPlayer().getId().equals(response.openingBowler().id())));
    }
    @Test void rollsBackWhenOverCannotBeSaved() {
        doThrow(new IllegalStateException("simulated failure")).when(overs).save(any(Over.class));
        assertThrows(IllegalStateException.class, () -> orchestrator.simulate());
        assertEquals(0, matches.count()); assertEquals(0, matchTeams.count());
        assertEquals(0, squads.count()); assertEquals(0, innings.count()); assertEquals(0, overs.count());
    }
}
