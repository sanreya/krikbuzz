package com.AccioJob.krikBuzz.match.Service;

import com.AccioJob.krikBuzz.Entity.*;
import com.AccioJob.krikBuzz.Enum.*;
import com.AccioJob.krikBuzz.Repository.*;
import com.AccioJob.krikBuzz.match.DTO.SetupData;
import com.AccioJob.krikBuzz.match.Exception.MatchSetupException;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class MatchScheduleService {
    private static final Duration MATCH_WINDOW = Duration.ofHours(4);
    private final MatchRepository matches;
    private final TeamRepository teams;
    private final TeamPlayerRepository memberships;
    private final TeamSetupService setup;
    private final TossService toss;
    private final InningsService innings;
    private final TransactionTemplate transactions;
    private final MatchSetupService automaticSetup;

    public record Side(Long teamId, List<Long> playerIds, Long captainId) {}
    public record Request(Instant startTime, String venue, Side home, Side away) {}
    public record Booking(String id, String name, MatchStatus status, Instant startTime, Instant endTime) {}

    // Serialize bookings within this application instance through transaction commit.
    public synchronized Booking schedule(Request request) {
        return transactions.execute(status -> {
            Instant start = request.startTime();
            if (start == null || !start.isAfter(Instant.now()))
                throw new MatchSetupException("Choose a future start time.");
            Instant end = start.plus(MATCH_WINDOW);
            if (matches.existsByStatusInAndStartTimeLessThanAndEndTimeGreaterThan(
                    List.of(MatchStatus.UPCOMING, MatchStatus.LIVE, MatchStatus.COMPLETED), end, start))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "That four-hour slot overlaps another match.");
            if (request.venue() != null && request.venue().length() > 150)
                throw new MatchSetupException("Venue must be at most 150 characters.");
            var home = select(request.home());
            var away = select(request.away());
            Match match = setup.create(new SetupData(home, away));
            match.setStartTime(start);
            match.setEndTime(end);
            match.setVenue(request.venue());
            match = toss.toss(match);
            innings.initializeFirst(match);
            return new Booking(match.getId(), match.getMatchName(), match.getStatus(), start, end);
        });
    }

    // Keep one match running or booked, leaving admin bookings in place.
    public synchronized void scheduleAutomatically() {
        transactions.executeWithoutResult(status -> {
            Instant now = Instant.now();
            List<MatchStatus> active = List.of(MatchStatus.UPCOMING, MatchStatus.LIVE, MatchStatus.COMPLETED);
            List<Match> booked = matches.findByStatusInAndEndTimeGreaterThanOrderByStartTimeAsc(active, now).stream()
                    .filter(m -> m.getStartTime() != null)
                    .toList();
            Instant start = now.plusSeconds(1);
            for (Match match : booked) {
                if (!match.getStartTime().isAfter(now)) {
                    if (match.getEndTime().isAfter(now.plusSeconds(60))) return;
                    if (match.getEndTime().isAfter(start)) start = match.getEndTime();
                }
            }
            Instant end = start.plus(MATCH_WINDOW);
            for (Match match : booked) {
                if (match.getStartTime().isBefore(end) && match.getEndTime().isAfter(start)) return;
            }
            Match match = setup.create(automaticSetup.prepare());
            match.setStartTime(start);
            match.setEndTime(end);
            match = toss.toss(match);
            innings.initializeFirst(match);
        });
    }

    private SetupData.Selection select(Side side) {
        if (side == null || side.teamId() == null)
            throw new MatchSetupException("Choose a team for each side.");
        Team team = teams.findById(side.teamId()).orElseThrow(() -> new MatchSetupException("Team not found."));
        List<TeamPlayer> teamPlayers = memberships.findByTeamIdOrderByIdAsc(team.getId());
        boolean useSavedSquad = side.playerIds() == null || side.playerIds().isEmpty();
        List<Long> playerIds = useSavedSquad
                ? teamPlayers.stream().filter(member -> Boolean.TRUE.equals(member.getActive())
                        && Boolean.TRUE.equals(member.getPlayingXi()))
                        .map(member -> member.getPlayer().getId()).toList()
                : side.playerIds();
        if (playerIds.size() != 11 || new HashSet<>(playerIds).size() != 11)
            throw new MatchSetupException("The team must have a saved playing XI of 11 distinct players.");

        Map<Long, TeamPlayer> available = new HashMap<>();
        for (TeamPlayer member : teamPlayers)
            if (Boolean.TRUE.equals(member.getActive())) available.put(member.getPlayer().getId(), member);
        List<Player> players = new ArrayList<>();
        for (Long id : playerIds) {
            TeamPlayer member = available.get(id);
            if (member == null)
                throw new MatchSetupException("Every selected player must be an active member of the team.");
            players.add(member.getPlayer());
        }
        Long captainId = side.captainId() != null ? side.captainId()
                : teamPlayers.stream().filter(member -> Boolean.TRUE.equals(member.getActive())
                        && Boolean.TRUE.equals(member.getPlayingXi()) && Boolean.TRUE.equals(member.getCaptain()))
                        .map(member -> member.getPlayer().getId()).findFirst().orElse(null);
        Player captain = players.stream().filter(p -> p.getId().equals(captainId)).findFirst()
                .orElseThrow(() -> new MatchSetupException("Choose a captain from the playing XI."));
        Player keeper = players.stream().filter(p -> p.getRole() == PlayerRole.WICKET_KEEPER).findFirst()
                .orElseThrow(() -> new MatchSetupException("Each XI needs a wicketkeeper."));
        if (players.stream().noneMatch(p -> p.getRole() == PlayerRole.BOWLER || p.getRole() == PlayerRole.ALL_ROUNDER))
            throw new MatchSetupException("Each XI needs a bowler or all rounder.");
        return new SetupData.Selection(team, players, captain, keeper);
    }

    public List<Booking> list() {
        return matches.findAllByOrderByStartTimeAsc().stream()
                .map(m -> new Booking(m.getId(), m.getMatchName(), m.getStatus(), m.getStartTime(), m.getEndTime())).toList();
    }
}
