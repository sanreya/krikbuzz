package com.AccioJob.krikBuzz.match.Service;

import com.AccioJob.krikBuzz.Entity.*;
import com.AccioJob.krikBuzz.Enum.*;
import com.AccioJob.krikBuzz.Repository.*;
import com.AccioJob.krikBuzz.match.Exception.MatchSetupException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.*;

@Service @RequiredArgsConstructor
public class InningsService {
    private final MatchTeamRepository teams;
    private final MatchSquadRepository squads;
    private final InningsRepository innings;
    private final OverRepository overs;

    public Innings initializeFirst(Match match) {
        var participants = teams.findByMatchId(match.getId());
        if (participants.size() != 2 || match.getTossWinner() == null || match.getTossDecision() == null)
            throw new MatchSetupException("A valid toss and two teams are required");
        Team winner = match.getTossWinner();
        Team other = participants.stream().map(MatchTeam::getTeam)
                .filter(t -> !t.getId().equals(winner.getId())).findFirst()
                .orElseThrow(() -> new MatchSetupException("Toss winner must participate in the match"));
        if (participants.stream().noneMatch(t -> t.getTeam().getId().equals(winner.getId())))
            throw new MatchSetupException("Toss winner must participate in the match");
        Team batting = match.getTossDecision() == TossDecision.BAT ? winner : other;
        Team bowling = match.getTossDecision() == TossDecision.BAT ? other : winner;
        var batters = new ArrayList<>(squads.findPlayingXi(match.getId(), batting.getId()).stream()
                .map(MatchSquad::getPlayer).toList());
        var bowlingSquad = squads.findPlayingXi(match.getId(), bowling.getId());
        var bowlers = bowlingSquad.stream()
                .map(MatchSquad::getPlayer)
                .filter(p -> p.getRole() == PlayerRole.BOWLER || p.getRole() == PlayerRole.ALL_ROUNDER).toList();
        if (batters.size() < 2 || bowlers.isEmpty())
            throw new MatchSetupException("Two opening batters and an eligible bowler are required");
        Collections.shuffle(batters);
        Player striker = batters.get(0);
        Player nonStriker = batters.stream().filter(p -> !p.getId().equals(striker.getId())).findFirst()
                .orElseThrow(() -> new MatchSetupException("Opening batters must be distinct"));
        Player bowler = bowlers.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(bowlers.size()));
        if (bowlingSquad.stream()
                .noneMatch(s -> s.getPlayer().getId().equals(bowler.getId())))
            throw new MatchSetupException("Opening bowler must belong to the bowling XI");
        Innings first = innings.save(Innings.builder().match(match).battingTeam(batting).bowlingTeam(bowling)
                .inningsNumber(1).totalRuns(0).totalWickets(0).legalBalls(0).status(InningsStatus.NOT_STARTED)
                .striker(striker).nonStriker(nonStriker).currentBowler(bowler).build());
        overs.save(Over.builder().innings(first).overNumber(1).totalRuns(0).wickets(0).legalBalls(0)
                .status(OverStatus.NOT_STARTED).bowler(bowler).build());
        return first;
    }
}
