package com.AccioJob.krikBuzz.match;

import com.AccioJob.krikBuzz.Entity.*;
import com.AccioJob.krikBuzz.Enum.PlayerRole;
import com.AccioJob.krikBuzz.match.Exception.MatchSetupException;
import com.AccioJob.krikBuzz.match.Service.TeamSelectionService;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TeamSelectionServiceTest {
    private final TeamSelectionService service = new TeamSelectionService();
    static List<Player> players(int start) {
        List<Player> result = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            Player p = mock(Player.class);
            when(p.getId()).thenReturn((long) start + i);
            when(p.getRole()).thenReturn(i == 0 ? PlayerRole.WICKET_KEEPER : i == 1 ? PlayerRole.BOWLER : PlayerRole.BATTER);
            result.add(p);
        }
        return result;
    }
    @Test void selectsDistinctValidElevens() {
        var pair = service.select(Team.builder().id(1L).build(), players(1),
                Team.builder().id(2L).build(), players(12));
        assertEquals(11, pair.home().players().size());
        assertEquals(11, pair.away().players().size());
        assertTrue(pair.home().players().contains(pair.home().captain()));
        assertEquals(PlayerRole.WICKET_KEEPER, pair.away().keeper().getRole());
        Set<Long> ids = new HashSet<>();
        pair.home().players().forEach(p -> assertTrue(ids.add(p.getId())));
        pair.away().players().forEach(p -> assertTrue(ids.add(p.getId())));
    }
    @Test void rejectsMissingKeeperAndOverlappingPlayers() {
        var a = players(1); var b = players(12);
        when(b.get(0).getRole()).thenReturn(PlayerRole.BATTER);
        assertThrows(MatchSetupException.class, () -> service.select(
                Team.builder().id(1L).build(), a, Team.builder().id(2L).build(), b));
        assertThrows(MatchSetupException.class, () -> service.select(
                Team.builder().id(1L).build(), a, Team.builder().id(2L).build(), a));
    }
    @Test void rejectsIdenticalTeamsAndShortSquads() {
        var a = Team.builder().id(1L).build();
        assertThrows(MatchSetupException.class, () -> service.select(a, players(1), a, players(12)));
        assertThrows(MatchSetupException.class, () -> service.select(a, players(1).subList(0, 10),
                Team.builder().id(2L).build(), players(12)));
    }
}
