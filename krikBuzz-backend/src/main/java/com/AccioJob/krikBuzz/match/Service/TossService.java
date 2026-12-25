package com.AccioJob.krikBuzz.match.Service;

import com.AccioJob.krikBuzz.Entity.Match;
import com.AccioJob.krikBuzz.Entity.Team;
import com.AccioJob.krikBuzz.Enum.TossDecision;
import com.AccioJob.krikBuzz.Repository.MatchRepository;
import com.AccioJob.krikBuzz.Repository.MatchTeamRepository;
import com.AccioJob.krikBuzz.match.Exception.MatchSetupException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.concurrent.ThreadLocalRandom;

@Service @RequiredArgsConstructor
public class TossService {
    private final MatchTeamRepository teams;
    private final MatchRepository matches;

    public Match toss(Match match) {
        var participants = teams.findByMatchId(match.getId());
        if (participants.size() != 2 || participants.get(0).getTeam().getId().equals(participants.get(1).getTeam().getId()))
            throw new MatchSetupException("A toss requires two distinct participating teams");
        Team winner = participants.get(ThreadLocalRandom.current().nextInt(2)).getTeam();
        match.setTossWinner(winner);
        match.setTossDecision(ThreadLocalRandom.current().nextBoolean() ? TossDecision.BAT : TossDecision.BOWL);
        return matches.save(match);
    }
}
