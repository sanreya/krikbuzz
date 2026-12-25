package com.AccioJob.krikBuzz.match.Service;

import com.AccioJob.krikBuzz.Entity.*;
import com.AccioJob.krikBuzz.Enum.PlayerRole;
import com.AccioJob.krikBuzz.Repository.*;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

/** Populate missing roster links from the preset catalogue without changing existing links. */
@Service
public class PresetRosterInitializer implements ApplicationRunner {
    private final TeamRepository teams;
    private final PlayerRepository players;
    private final TeamPlayerRepository memberships;
    public PresetRosterInitializer(TeamRepository teams, PlayerRepository players, TeamPlayerRepository memberships) {
        this.teams = teams; this.players = players; this.memberships = memberships;
    }
    @Override @Transactional
    public void run(ApplicationArguments args) {
        List<Team> allTeams = new ArrayList<>(teams.findAll());
        allTeams.sort(Comparator.comparing(Team::getId));
        List<Player> allPlayers = new ArrayList<>(players.findAll());
        allPlayers.sort(Comparator.comparing(Player::getId));
        Set<Long> linkedTeams = new HashSet<>();
        memberships.findAll().forEach(link -> linkedTeams.add(link.getTeam().getId()));
        List<Team> franchises = allTeams.stream().filter(t -> allPlayers.stream()
                .noneMatch(p -> sameCountry(t.getName(), p.getCountry()))).toList();
        List<TeamPlayer> links = new ArrayList<>();
        for (Team team : allTeams) {
            if (linkedTeams.contains(team.getId())) continue;
            List<Player> roster;
            if (!franchises.contains(team)) {
                roster = allPlayers.stream().filter(p -> sameCountry(team.getName(), p.getCountry())).toList();
            } else {
                // The preset has no franchise affiliations. Allocate a reproducible demo XI pool
                // by role, prioritizing the team's country, across otherwise unlinked franchises.
                int index = franchises.indexOf(team);
                roster = new ArrayList<>();
                for (PlayerRole role : PlayerRole.values()) {
                    List<Player> pool = new ArrayList<>(allPlayers.stream().filter(p -> p.getRole() == role).toList());
                    pool.sort(Comparator.<Player, Boolean>comparing(p -> !sameCountry(team.getCountry(), p.getCountry()))
                            .thenComparing(Player::getId));
                    for (int slot = 0; slot < 5; slot++) {
                        int position = slot * franchises.size() + index;
                        if (position < pool.size()) roster.add(pool.get(position));
                    }
                }
            }
            for (Player player : roster) links.add(TeamPlayer.builder().team(team).player(player).active(true).build());
        }
        memberships.saveAll(links);
    }
    private boolean sameCountry(String a, String b) {
        return a != null && b != null && a.trim().equalsIgnoreCase(b.trim());
    }
}
