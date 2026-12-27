package com.AccioJob.krikBuzz.match;

import com.AccioJob.krikBuzz.Entity.MatchSquad;
import com.AccioJob.krikBuzz.Entity.MatchTeam;
import com.AccioJob.krikBuzz.Enum.PlayerRole;
import com.AccioJob.krikBuzz.Repository.MatchRepository;
import com.AccioJob.krikBuzz.Repository.MatchSquadRepository;
import com.AccioJob.krikBuzz.Repository.MatchTeamRepository;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/matches/{id}/squads")
@RequiredArgsConstructor
public class MatchSquadsController {
    private final MatchRepository matches;
    private final MatchTeamRepository teams;
    private final MatchSquadRepository squads;

    public record PlayerView(Long id, String name, String country, LocalDate dateOfBirth,
                             PlayerRole role, String battingStyle, String bowlingStyle,
                             String imageUrl, boolean captain, boolean wicketkeeper) {}
    public record TeamView(Long id, String name, String shortName, String logoUrl,
                           boolean home, List<PlayerView> players) {}

    @GetMapping
    @Transactional(readOnly = true)
    public List<TeamView> list(@PathVariable String id) {
        if (!matches.existsById(id))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found.");
        return teams.findByMatchId(id).stream()
                .sorted(Comparator.comparing((MatchTeam team) -> !Boolean.TRUE.equals(team.getHome()))
                        .thenComparing(MatchTeam::getId))
                .map(team -> view(id, team)).toList();
    }

    private TeamView view(String matchId, MatchTeam side) {
        var team = side.getTeam();
        var players = squads.findPlayingXi(matchId, team.getId()).stream()
                .map(this::player).toList();
        return new TeamView(team.getId(), team.getName(), team.getShortName(), team.getLogoUrl(),
                Boolean.TRUE.equals(side.getHome()), players);
    }

    private PlayerView player(MatchSquad entry) {
        var player = entry.getPlayer();
        return new PlayerView(player.getId(), player.getName(), player.getCountry(), player.getDateOfBirth(),
                player.getRole(), player.getBattingStyle(), player.getBowlingStyle(), player.getImageUrl(),
                Boolean.TRUE.equals(entry.getCaptain()), Boolean.TRUE.equals(entry.getWicketkeeper()));
    }
}
