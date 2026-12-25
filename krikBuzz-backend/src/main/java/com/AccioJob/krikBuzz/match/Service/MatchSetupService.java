package com.AccioJob.krikBuzz.match.Service;

import com.AccioJob.krikBuzz.Entity.*;
import com.AccioJob.krikBuzz.Repository.*;
import com.AccioJob.krikBuzz.match.DTO.SetupData;
import com.AccioJob.krikBuzz.match.Exception.MatchSetupException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.*;

@Service @RequiredArgsConstructor
public class MatchSetupService {
    private final TeamRepository teams;
    private final TeamPlayerRepository teamPlayers;
    private final TeamSelectionService selection;

    public SetupData prepare() {
        List<Team> available = new ArrayList<>(teams.findAll());
        if (available.size() < 2) throw new MatchSetupException("At least two teams are required");
        Collections.shuffle(available);
        Map<Long, List<Player>> players = new HashMap<>();
        for (TeamPlayer membership : teamPlayers.findActiveWithTeamAndPlayer()) {
            players.computeIfAbsent(membership.getTeam().getId(), ignored -> new ArrayList<>()).add(membership.getPlayer());
        }
        String lastReason = "No eligible team pair";
        for (int i = 0; i < available.size(); i++) {
            for (int j = i + 1; j < available.size(); j++) {
                Team a = available.get(i), b = available.get(j);
                try {
                    var pair = selection.select(a, players.getOrDefault(a.getId(), List.of()),
                            b, players.getOrDefault(b.getId(), List.of()));
                    return new SetupData(pair.home(), pair.away());
                } catch (MatchSetupException ex) {
                    lastReason = ex.getMessage();
                }
            }
        }
        throw new MatchSetupException("No eligible pair of teams: " + lastReason);
    }
}
