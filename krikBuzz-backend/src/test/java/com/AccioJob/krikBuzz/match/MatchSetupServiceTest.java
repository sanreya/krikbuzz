package com.AccioJob.krikBuzz.match;

import com.AccioJob.krikBuzz.Entity.Team;
import com.AccioJob.krikBuzz.Repository.TeamPlayerRepository;
import com.AccioJob.krikBuzz.Repository.TeamRepository;
import com.AccioJob.krikBuzz.match.Exception.MatchSetupException;
import com.AccioJob.krikBuzz.match.Service.MatchSetupService;
import com.AccioJob.krikBuzz.match.Service.TeamSelectionService;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MatchSetupServiceTest {
    private final TeamRepository teams = mock(TeamRepository.class);
    private final TeamPlayerRepository memberships = mock(TeamPlayerRepository.class);
    private final MatchSetupService service = new MatchSetupService(teams, memberships, new TeamSelectionService());

    @Test void rejectsFewerThanTwoTeams() {
        when(teams.findAll()).thenReturn(List.of(Team.builder().id(1L).build()));
        assertThrows(MatchSetupException.class, service::prepare);
        verifyNoInteractions(memberships);
    }

    @Test void rejectsTeamsWithoutActivePlayers() {
        when(teams.findAll()).thenReturn(List.of(Team.builder().id(1L).build(), Team.builder().id(2L).build()));
        when(memberships.findActiveWithTeamAndPlayer()).thenReturn(List.of());
        assertThrows(MatchSetupException.class, service::prepare);
    }
}
