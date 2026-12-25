package com.AccioJob.krikBuzz.match;

import com.AccioJob.krikBuzz.Entity.*;
import com.AccioJob.krikBuzz.Enum.*;
import com.AccioJob.krikBuzz.Repository.*;
import com.AccioJob.krikBuzz.match.Service.*;
import com.AccioJob.krikBuzz.match.Exception.MatchSetupException;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TossAndInningsTest {
    private final Team a = Team.builder().id(1L).build();
    private final Team b = Team.builder().id(2L).build();
    private final Match match = Match.builder().id("m").tossWinner(a).build();
    private final MatchTeamRepository teams = mock(MatchTeamRepository.class);
    private final MatchSquadRepository squads = mock(MatchSquadRepository.class);
    private final InningsRepository innings = mock(InningsRepository.class);
    private final OverRepository overs = mock(OverRepository.class);
    private void participants() {
        when(teams.findByMatchId("m")).thenReturn(List.of(
                MatchTeam.builder().team(a).build(), MatchTeam.builder().team(b).build()));
    }
    @Test void tossAlwaysUsesParticipant() {
        participants();
        MatchRepository matches = mock(MatchRepository.class);
        when(matches.save(match)).thenReturn(match);
        new TossService(teams, matches).toss(match);
        assertTrue(Set.of(1L, 2L).contains(match.getTossWinner().getId()));
        assertNotNull(match.getTossDecision());
    }
    @Test void bowlDecisionMakesOtherTeamBat() {
        participants(); match.setTossDecision(TossDecision.BOWL);
        var p1 = mock(Player.class); when(p1.getId()).thenReturn(1L);
        var p2 = mock(Player.class); when(p2.getId()).thenReturn(2L);
        var p3 = mock(Player.class); when(p3.getId()).thenReturn(3L); when(p3.getRole()).thenReturn(PlayerRole.BOWLER);
        when(squads.findPlayingXi("m", 2L)).thenReturn(List.of(
                MatchSquad.builder().player(p1).build(), MatchSquad.builder().player(p2).build()));
        when(squads.findPlayingXi("m", 1L)).thenReturn(List.of(MatchSquad.builder().player(p3).build()));
        when(innings.save(any())).thenAnswer(i -> i.getArgument(0));
        Innings result = new InningsService(teams, squads, innings, overs).initializeFirst(match);
        assertEquals(b, result.getBattingTeam()); assertEquals(a, result.getBowlingTeam());
        assertNotEquals(result.getStriker().getId(), result.getNonStriker().getId());
        assertEquals(p3, result.getCurrentBowler());
        verify(overs).save(any(Over.class));
    }
    @Test void rejectsNonParticipantTossWinner() {
        participants(); match.setTossWinner(Team.builder().id(3L).build()); match.setTossDecision(TossDecision.BAT);
        assertThrows(MatchSetupException.class, () -> new InningsService(teams, squads, innings, overs).initializeFirst(match));
        verifyNoInteractions(innings, overs);
    }
}
