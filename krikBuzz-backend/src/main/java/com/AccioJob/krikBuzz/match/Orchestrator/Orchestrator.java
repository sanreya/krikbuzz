package com.AccioJob.krikBuzz.match.Orchestrator;

import com.AccioJob.krikBuzz.Entity.*;
import com.AccioJob.krikBuzz.match.DTO.MatchCreationResponse;
import com.AccioJob.krikBuzz.match.DTO.SetupData;
import com.AccioJob.krikBuzz.match.Service.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import static com.AccioJob.krikBuzz.match.DTO.MatchCreationResponse.*;

@Service @RequiredArgsConstructor
public class Orchestrator {
    private final MatchSetupService setup;
    private final TeamSetupService teamSetup;
    private final TossService toss;
    private final InningsService innings;

    @Transactional
    public MatchCreationResponse simulate() {
        SetupData data = setup.prepare();
        Match match = teamSetup.create(data);
        match = toss.toss(match);
        Innings first = innings.initializeFirst(match);
        return new MatchCreationResponse(match.getId(), match.getMatchName(), match.getMatchType(),
                match.getOversPerInnings(), match.getStatus(), List.of(squad(data.home()), squad(data.away())),
                team(match.getTossWinner()), match.getTossDecision(), team(first.getBattingTeam()),
                team(first.getBowlingTeam()), player(first.getStriker()), player(first.getNonStriker()),
                player(first.getCurrentBowler()));
    }
    private SquadInfo squad(SetupData.Selection selection) {
        return new SquadInfo(team(selection.team()), selection.players().stream().map(this::player).toList(),
                player(selection.captain()), player(selection.keeper()));
    }
    private TeamInfo team(Team t) { return new TeamInfo(t.getId(), t.getName(), t.getShortName()); }
    private PlayerInfo player(Player p) { return new PlayerInfo(p.getId(), p.getName(), p.getRole()); }
}
