package com.AccioJob.krikBuzz.match.Service;

import com.AccioJob.krikBuzz.Entity.*;
import com.AccioJob.krikBuzz.Enum.*;

import com.AccioJob.krikBuzz.Repository.*;
import com.AccioJob.krikBuzz.match.DTO.SetupData;
import com.AccioJob.krikBuzz.match.Exception.MatchSetupException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;

@Service @RequiredArgsConstructor
public class TeamSetupService {
    private final MatchRepository matches;
    private final MatchTeamRepository teams;
    private final MatchSquadRepository squads;

    // Called inside the orchestrator's transaction.
    public Match create(SetupData data) {
        var home = data.home(); var away = data.away();
        if (home.team().getId().equals(away.team().getId()))
            throw new MatchSetupException("Teams must be distinct");
        Set<Long> ids = new HashSet<>();
        for (var side : List.of(home, away)) {
            if (side.players().size() != 11 || !side.players().contains(side.captain()) || !side.players().contains(side.keeper())
                    || side.keeper().getRole() != PlayerRole.WICKET_KEEPER)
                throw new MatchSetupException("Invalid playing XI, captain or wicketkeeper");
            for (Player player : side.players()) if (!ids.add(player.getId()))
                throw new MatchSetupException("A player cannot be selected more than once");
        }
        Match match = Match.builder().id(UUID.randomUUID().toString())
                .matchName(home.team().getShortName() + " vs " + away.team().getShortName())
                .matchType(MatchType.T20).status(MatchStatus.UPCOMING).oversPerInnings(20)
                .currentInningsNumber(1).build();
        match = matches.save(match);
        persistSide(match, home, true);
        persistSide(match, away, false);
        return match;
    }
    private void persistSide(Match match, SetupData.Selection side, boolean home) {
        MatchTeam mt = teams.save(MatchTeam.builder()
                .match(match).team(side.team()).home(home).build());
        List<MatchSquad> entries = new ArrayList<>();
        for (Player p : side.players()) {
            entries.add(MatchSquad.builder().matchTeam(mt).player(p).playingXi(true)
                    .captain(p.getId().equals(side.captain().getId()))
                    .wicketkeeper(p.getId().equals(side.keeper().getId())).build());
        }
        squads.saveAll(entries);
    }
}
