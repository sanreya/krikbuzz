package com.AccioJob.krikBuzz.match.DTO;

import com.AccioJob.krikBuzz.Enum.*;
import java.util.List;

public record MatchCreationResponse(
        String id,
        String matchName,
        MatchType matchType,
        int oversPerInnings,
        MatchStatus status,
        List<SquadInfo> teams,
        TeamInfo tossWinner,
        TossDecision tossDecision,
        TeamInfo battingTeam,
        TeamInfo bowlingTeam,
        PlayerInfo striker,
        PlayerInfo nonStriker,
        PlayerInfo openingBowler) {
    public record TeamInfo(Long id, String name, String shortName) {}
    public record PlayerInfo(Long id, String name, PlayerRole role) {}
    public record SquadInfo(TeamInfo team, List<PlayerInfo> playingXi, PlayerInfo captain, PlayerInfo wicketkeeper) {}
}
