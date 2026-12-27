package com.AccioJob.krikBuzz.match;

import com.AccioJob.krikBuzz.Entity.*;
import com.AccioJob.krikBuzz.Enum.*;
import com.AccioJob.krikBuzz.Repository.*;
import com.AccioJob.krikBuzz.Admin.Controller.RosterController;
import com.AccioJob.krikBuzz.match.Orchestrator.Orchestrator;
import com.AccioJob.krikBuzz.match.Service.MatchScheduleService;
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
    @Autowired MatchScheduleService scheduling;
    @Autowired RosterController rosterController;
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
    @Test void schedulesMatchUsingSavedTeamSquads() {
        List<Team> selectedTeams = teams.findAll().stream()
                .sorted(Comparator.comparing(Team::getId)).toList();
        for (Team team : selectedTeams) {
            List<TeamPlayer> members = memberships.findByTeamIdOrderByIdAsc(team.getId());
            List<Long> playerIds = members.stream().map(member -> member.getPlayer().getId()).toList();
            Long captainId = playerIds.getFirst();
            rosterController.saveSquad(team.getId(), new RosterController.SquadInput(playerIds, captainId));
        }

        var booking = scheduling.schedule(new MatchScheduleService.Request(
                java.time.Instant.now().plusSeconds(86_400), "Test ground",
                new MatchScheduleService.Side(selectedTeams.get(0).getId(), null, null),
                new MatchScheduleService.Side(selectedTeams.get(1).getId(), null, null)));

        assertEquals(2, matchTeams.count());
        assertEquals(22, squads.count());
        assertEquals(2, squads.findAll().stream().filter(squad -> Boolean.TRUE.equals(squad.getCaptain())).count());
        assertEquals("T1 vs T2", booking.name());
    }
    @Test void rollsBackWhenOverCannotBeSaved() {
        doThrow(new IllegalStateException("simulated failure")).when(overs).save(any(Over.class));
        assertThrows(IllegalStateException.class, () -> orchestrator.simulate());
        assertEquals(0, matches.count()); assertEquals(0, matchTeams.count());
        assertEquals(0, squads.count()); assertEquals(0, innings.count()); assertEquals(0, overs.count());
    }
}
