package com.AccioJob.krikBuzz.match.Service;

import com.AccioJob.krikBuzz.Entity.*;
import com.AccioJob.krikBuzz.Enum.PlayerRole;
import com.AccioJob.krikBuzz.match.DTO.SetupData.Selection;
import com.AccioJob.krikBuzz.match.Exception.MatchSetupException;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class TeamSelectionService {
    public SetupPair select(Team first, List<Player> firstPlayers, Team second, List<Player> secondPlayers) {
        if (first.getId().equals(second.getId())) throw new MatchSetupException("Teams must be distinct");
        List<Player> a = shuffledDistinct(firstPlayers);
        List<Player> b = shuffledDistinct(secondPlayers);
        validatePool(a);
        validatePool(b);
        // Reserve a keeper and a bowler for each side before filling the remaining places.
        // Prefer players exclusive to the first side to leave shared players available to the second.
        for (Player ak : a) if (ak.getRole() == PlayerRole.WICKET_KEEPER)
            for (Player ab : a) if (isBowler(ab) && !same(ak, ab))
                for (Player bk : b) if (bk.getRole() == PlayerRole.WICKET_KEEPER && !same(ak, bk) && !same(ab, bk))
                    for (Player bb : b) if (isBowler(bb) && !same(ak, bb) && !same(ab, bb) && !same(bk, bb)) {
                        List<Player> xiA = new ArrayList<>(List.of(ak, ab));
                        Set<Long> reserved = new HashSet<>(List.of(ak.getId(), ab.getId(), bk.getId(), bb.getId()));
                        Set<Long> bIds = new HashSet<>();
                        b.forEach(p -> bIds.add(p.getId()));
                        List<Player> candidates = new ArrayList<>();
                        for (Player p : a) if (!reserved.contains(p.getId())) candidates.add(p);
                        candidates.sort(Comparator.comparing(p -> bIds.contains(p.getId())));
                        for (Player p : candidates) if (xiA.size() < 11) xiA.add(p);
                        if (xiA.size() != 11) continue;
                        Set<Long> used = new HashSet<>();
                        xiA.forEach(p -> used.add(p.getId()));
                        List<Player> xiB = new ArrayList<>(List.of(bk, bb));
                        used.add(bk.getId()); used.add(bb.getId());
                        for (Player p : b) if (xiB.size() < 11 && used.add(p.getId())) xiB.add(p);
                        if (xiB.size() == 11) {
                            return new SetupPair(new Selection(first, List.copyOf(xiA), random(xiA), ak),
                                    new Selection(second, List.copyOf(xiB), random(xiB), bk));
                        }
                    }
        throw new MatchSetupException("A distinct playing XI with a keeper and bowler could not be selected for both teams");
    }

    private void validatePool(List<Player> players) {
        if (players.size() < 11) throw new MatchSetupException("A team has fewer than 11 active players");
        if (players.stream().noneMatch(p -> p.getRole() == PlayerRole.WICKET_KEEPER))
            throw new MatchSetupException("A team has no eligible wicketkeeper");
        if (players.stream().noneMatch(this::isBowler))
            throw new MatchSetupException("A team has no eligible bowler");
    }
    private boolean isBowler(Player p) {
        return p.getRole() == PlayerRole.BOWLER || p.getRole() == PlayerRole.ALL_ROUNDER;
    }
    private boolean same(Player a, Player b) { return a.getId().equals(b.getId()); }
    private List<Player> shuffledDistinct(List<Player> players) {
        Map<Long, Player> unique = new LinkedHashMap<>();
        for (Player p : players) unique.putIfAbsent(p.getId(), p);
        List<Player> result = new ArrayList<>(unique.values());
        Collections.shuffle(result);
        return result;
    }
    private Player random(List<Player> players) { return players.get(ThreadLocalRandom.current().nextInt(players.size())); }
    public record SetupPair(Selection home, Selection away) {}
}
