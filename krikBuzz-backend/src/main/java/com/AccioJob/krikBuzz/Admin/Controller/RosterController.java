package com.AccioJob.krikBuzz.Admin.Controller;

import com.AccioJob.krikBuzz.Entity.*;
import com.AccioJob.krikBuzz.Enum.PlayerRole;
import com.AccioJob.krikBuzz.Repository.*;
import java.time.LocalDate;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin")
public class RosterController {
    private final PlayerRepository players;
    private final TeamRepository teams;
    private final TeamPlayerRepository memberships;

    public RosterController(PlayerRepository players, TeamRepository teams, TeamPlayerRepository memberships) {
        this.players = players;
        this.teams = teams;
        this.memberships = memberships;
    }

    public record PlayerInput(String name, String country, LocalDate dateOfBirth, String battingStyle,
                              String bowlingStyle, PlayerRole role, String imageUrl) {}
    public record TeamInput(String name, String shortName, String country, String logoUrl, List<Long> playerIds) {}
    public record TeamView(Long id, String name, String shortName, String country, String logoUrl, List<Long> playerIds) {}
    public record SquadInput(List<Long> playerIds, Long captainId) {}
    public record SquadView(Long teamId, List<Long> playerIds, Long captainId) {}
    private static class RequestFailure extends RuntimeException {
        final HttpStatus status;
        RequestFailure(HttpStatus status, String message) { super(message); this.status = status; }
    }
    private String required(String value, String label, int max) {
        if (value == null || value.isBlank() || value.trim().length() > max)
            throw new RequestFailure(HttpStatus.BAD_REQUEST, label + " is required and must be at most " + max + " characters.");
        return value.trim();
    }
    private String optional(String value, int max) {
        if (value == null || value.isBlank()) return null;
        if (value.trim().length() > max) throw new RequestFailure(HttpStatus.BAD_REQUEST, "A field exceeds " + max + " characters.");
        return value.trim();
    }
    private Player player(Long id) {
        return players.findById(id).orElseThrow(() -> new RequestFailure(HttpStatus.NOT_FOUND, "Player not found."));
    }
    private Team team(Long id) {
        return teams.findById(id).orElseThrow(() -> new RequestFailure(HttpStatus.NOT_FOUND, "Team not found."));
    }
    private TeamView view(Team team) {
        return new TeamView(team.getId(), team.getName(), team.getShortName(), team.getCountry(), team.getLogoUrl(),
            memberships.findByTeamId(team.getId()).stream().filter(m -> Boolean.TRUE.equals(m.getActive()))
                .map(m -> m.getPlayer().getId()).toList());
    }
    @GetMapping("/players")
    public List<Player> listPlayers() { return players.findAll(); }

    @PostMapping("/players")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Player createPlayer(@RequestBody PlayerInput input) { return savePlayer(new Player(null, null, null, null, null, null, null), input); }

    @PutMapping("/players/{id}")
    @Transactional
    public Player updatePlayer(@PathVariable Long id, @RequestBody PlayerInput input) { return savePlayer(player(id), input); }

    private Player savePlayer(Player p, PlayerInput input) {
        p.setName(required(input.name(), "Name", 150));
        p.setCountry(required(input.country(), "Country", 100));
        if (input.dateOfBirth() != null && input.dateOfBirth().isAfter(LocalDate.now()))
            throw new RequestFailure(HttpStatus.BAD_REQUEST, "Date of birth cannot be in the future.");
        p.setDateOfBirth(input.dateOfBirth());
        p.setBattingStyle(optional(input.battingStyle(), 50));
        p.setBowlingStyle(optional(input.bowlingStyle(), 100));
        p.setRole(input.role());
        p.setImageUrl(optional(input.imageUrl(), 2000));
        return players.save(p);
    }
    @DeleteMapping("/players/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void deletePlayer(@PathVariable Long id) {
        Player p = player(id);
        memberships.deleteByPlayerId(id);
        players.delete(p);
        players.flush();
    }
    @GetMapping("/teams")
    @Transactional(readOnly = true)
    public List<TeamView> listTeams() { return teams.findAll().stream().map(this::view).toList(); }

    @GetMapping("/teams/{id}/squad")
    @Transactional(readOnly = true)
    public SquadView squad(@PathVariable Long id) {
        team(id);
        List<TeamPlayer> playingXi = memberships.findByTeamIdOrderByIdAsc(id).stream()
                .filter(member -> Boolean.TRUE.equals(member.getActive()) && Boolean.TRUE.equals(member.getPlayingXi()))
                .toList();
        Long captainId = playingXi.stream().filter(member -> Boolean.TRUE.equals(member.getCaptain()))
                .map(member -> member.getPlayer().getId()).findFirst().orElse(null);
        return new SquadView(id, playingXi.stream().map(member -> member.getPlayer().getId()).toList(), captainId);
    }

    @PutMapping("/teams/{id}/squad")
    @Transactional
    public SquadView saveSquad(@PathVariable Long id, @RequestBody SquadInput input) {
        Team selectedTeam = team(id);
        List<Long> playerIds = input.playerIds();
        if (playerIds == null || playerIds.size() != 11 || new HashSet<>(playerIds).size() != 11
                || playerIds.stream().anyMatch(Objects::isNull))
            throw new RequestFailure(HttpStatus.BAD_REQUEST, "Select 11 distinct players for the playing XI.");
        if (input.captainId() == null || !playerIds.contains(input.captainId()))
            throw new RequestFailure(HttpStatus.BAD_REQUEST, "Choose a captain from the playing XI.");

        List<Player> selectedPlayers = playerIds.stream().map(this::player).toList();
        if (selectedPlayers.stream().noneMatch(player -> player.getRole() == PlayerRole.WICKET_KEEPER))
            throw new RequestFailure(HttpStatus.BAD_REQUEST, "The playing XI needs a wicketkeeper.");
        if (selectedPlayers.stream().noneMatch(player -> player.getRole() == PlayerRole.BOWLER
                || player.getRole() == PlayerRole.ALL_ROUNDER))
            throw new RequestFailure(HttpStatus.BAD_REQUEST, "The playing XI needs a bowler or all rounder.");

        Map<Long, TeamPlayer> existing = new HashMap<>();
        memberships.findByTeamIdOrderByIdAsc(id).forEach(member -> existing.put(member.getPlayer().getId(), member));
        Set<Long> selectedIds = new LinkedHashSet<>(playerIds);
        existing.values().forEach(member -> {
            boolean selected = selectedIds.contains(member.getPlayer().getId());
            member.setPlayingXi(selected);
            member.setCaptain(selected && member.getPlayer().getId().equals(input.captainId()));
            if (selected) member.setActive(true);
        });
        for (Player selectedPlayer : selectedPlayers) {
            if (!existing.containsKey(selectedPlayer.getId())) {
                memberships.save(TeamPlayer.builder().team(selectedTeam).player(selectedPlayer).active(true)
                        .playingXi(true).captain(selectedPlayer.getId().equals(input.captainId())).build());
            }
        }
        memberships.flush();
        return new SquadView(id, playerIds, input.captainId());
    }

    @PostMapping("/teams")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public TeamView createTeam(@RequestBody TeamInput input) { return saveTeam(new Team(), input); }

    @PutMapping("/teams/{id}")
    @Transactional
    public TeamView updateTeam(@PathVariable Long id, @RequestBody TeamInput input) { return saveTeam(team(id), input); }

    private TeamView saveTeam(Team team, TeamInput input) {
        team.setName(required(input.name(), "Team name", 200));
        team.setShortName(required(input.shortName(), "Short name", 20));
        team.setCountry(optional(input.country(), 100));
        team.setLogoUrl(optional(input.logoUrl(), 2000));
        Set<Long> ids = input.playerIds() == null ? Set.of() : new LinkedHashSet<>(input.playerIds());
        Map<Long, Player> selected = new HashMap<>();
        for (Long id : ids) {
            if (id == null) throw new RequestFailure(HttpStatus.BAD_REQUEST, "Invalid player.");
            selected.put(id, player(id));
        }
        teams.saveAndFlush(team);
        List<TeamPlayer> existing = memberships.findByTeamId(team.getId());
        for (TeamPlayer membership : existing) {
            Long id = membership.getPlayer().getId();
            boolean active = selected.remove(id) != null;
            membership.setActive(active);
            if (!active) {
                membership.setPlayingXi(false);
                membership.setCaptain(false);
            }
        }
        for (Player p : selected.values())
            memberships.save(TeamPlayer.builder().team(team).player(p).active(true).build());
        memberships.flush();
        return view(team);
    }
    @DeleteMapping("/teams/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void deleteTeam(@PathVariable Long id) {
        Team t = team(id);
        memberships.deleteByTeamId(id);
        teams.delete(t);
        teams.flush();
    }
    @ExceptionHandler(RequestFailure.class)
    public ResponseEntity<Map<String, String>> requestFailure(RequestFailure ex) {
        return ResponseEntity.status(ex.status).body(Map.of("message", ex.getMessage()));
    }
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> conflict(DataIntegrityViolationException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message",
            "This record duplicates an existing team name or is referenced by a match."));
    }
}
