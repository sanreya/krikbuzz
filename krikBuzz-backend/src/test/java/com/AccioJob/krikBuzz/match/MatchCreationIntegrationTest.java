package com.AccioJob.krikBuzz.match;

import com.AccioJob.krikBuzz.Entity.*;
import com.AccioJob.krikBuzz.Enum.*;
import com.AccioJob.krikBuzz.Repository.*;
import com.AccioJob.krikBuzz.Admin.Controller.RosterController;
import com.AccioJob.krikBuzz.match.Orchestrator.Orchestrator;
import com.AccioJob.krikBuzz.match.Service.MatchScheduleService;
import com.AccioJob.krikBuzz.match.Service.MatchSetupService;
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
    @Autowired MatchSetupService automaticSetup;
    @Autowired RosterController rosterController;
    @Autowired MatchRepository matches;
    @Autowired MatchTeamRepository matchTeams;
    @Autowired MatchSquadRepository squads;
    @Autowired InningsRepository innings;
    @MockitoSpyBean OverRepository overs;
    @Autowired TeamRepository teams;
    @Autowired TeamPlayerRepository memberships;
    @Autowired jakarta.persistence.EntityManagerFactory emf;
    @Autowired com.AccioJob.krikBuzz.matchqa.MatchContextService questionContext;
    @Autowired com.AccioJob.krikBuzz.live.LiveBallStore liveBalls;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired com.AccioJob.krikBuzz.matchqa.QuestionQuotaService questionQuota;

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
    @Test void questionContextContainsOnlySelectedMatchFacts() {
        var match = orchestrator.simulate();
        var first = questionContext.snapshot(match.id());
        assertEquals(2, first.teams().size());
        assertTrue(first.teams().stream().allMatch(team -> team.playingXi().size() == 11));
        assertEquals(0, first.throughSequence());
        var ball = new com.AccioJob.krikBuzz.live.Ball(900001, 1, 1, 1, true, 4, false,
                "Player 1-0", "Player 2-1", 4, 0, 1, "Four", System.currentTimeMillis(), 0, 1, match.id());
        liveBalls.insert(ball);
        try {
            var context = questionContext.snapshot(match.id());
            assertEquals(900001, context.throughSequence());
            assertEquals(4, context.innings().getFirst().runs());
            assertEquals(4, context.innings().getFirst().batting().getFirst().runs());
            assertEquals(1, context.recent().size());
        } finally {
            jdbc.update("DELETE FROM live_ball WHERE seq=?", ball.seq());
        }
    }
    @Test void questionQuotaResetsForTheNextOver() {
        var match = orchestrator.simulate();
        var ball = new com.AccioJob.krikBuzz.live.Ball(900002, 1, 1, 6, true, 0, false,
                "Batter", "Bowler", 0, 0, 6, "Dot ball", System.currentTimeMillis(), 0, 1, match.id());
        try {
            for (int i = 0; i < 5; i++) assertEquals(4 - i, questionQuota.reserve(match.id()).remaining());
            var error = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                    () -> questionQuota.reserve(match.id()));
            assertEquals(429, error.getStatusCode().value());
            liveBalls.insert(ball);
            var next = questionQuota.state(match.id());
            assertEquals(2, next.over());
            assertEquals(5, next.remaining());
            assertEquals(4, questionQuota.reserve(match.id()).remaining());
        } finally {
            jdbc.update("DELETE FROM live_ball WHERE seq=?", ball.seq());
            jdbc.update("DELETE FROM match_question_quota WHERE match_id=?", match.id());
        }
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
    @Test void automaticBookingCreatesRandomXisAndSkipsOccupiedSlot() {
        var end = java.time.Instant.now().plusSeconds(4 * 60 * 60);
        var booking = scheduling.scheduleAutomatic(automaticSetup, end).orElseThrow();
        assertEquals(22, squads.count());
        assertEquals(2, matchTeams.count());
        assertEquals(1, innings.count());
        assertEquals(end, booking.endTime());
        assertTrue(scheduling.scheduleAutomatic(automaticSetup, end).isEmpty());
        assertEquals(1, matches.count());
    }
    @Test void rollsBackWhenOverCannotBeSaved() {
        doThrow(new IllegalStateException("simulated failure")).when(overs).save(any(Over.class));
        assertThrows(IllegalStateException.class, () -> orchestrator.simulate());
        assertEquals(0, matches.count()); assertEquals(0, matchTeams.count());
        assertEquals(0, squads.count()); assertEquals(0, innings.count()); assertEquals(0, overs.count());
    }
}
