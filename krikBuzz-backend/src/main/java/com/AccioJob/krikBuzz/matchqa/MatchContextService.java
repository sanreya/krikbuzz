package com.AccioJob.krikBuzz.matchqa;

import com.AccioJob.krikBuzz.Repository.MatchRepository;
import com.AccioJob.krikBuzz.live.Ball;
import com.AccioJob.krikBuzz.live.LiveBallStore;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

@Service
public class MatchContextService {
    public record TeamInfo(String name, List<String> playingXi) {}
    public record InningsInfo(int number, String battingTeam, String bowlingTeam, int runs,
                              int wickets, int legalBalls, List<PlayerStats> batting, List<BowlingStats> bowling) {}
    public record PlayerStats(String name, int runs, int balls, boolean dismissed) {}
    public record BowlingStats(String name, int runs, int legalBalls, int wickets) {}
    public record Delivery(int innings, int over, int delivery, String batter, String bowler,
                           int runs, boolean legal, boolean wicket) {}
    public record Context(String match, String format, String venue, String status, String toss,
                          List<TeamInfo> teams, List<InningsInfo> innings, List<Delivery> recent,
                          long throughSequence) {}

    private final MatchRepository matches;
    private final LiveBallStore balls;
    private final JdbcTemplate jdbc;

    public MatchContextService(MatchRepository matches, LiveBallStore balls, JdbcTemplate jdbc) {
        this.matches = matches;
        this.balls = balls;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public Context snapshot(String id) {
        var match = matches.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found."));
        var teams = jdbc.query("SELECT t.id,t.name FROM match_teams mt JOIN teams t ON t.id=mt.team_id WHERE mt.match_id=? ORDER BY mt.id",
                (r, n) -> new AbstractMap.SimpleImmutableEntry<>(r.getLong(1), r.getString(2)), id)
                .stream().map(team -> new TeamInfo(team.getValue(), jdbc.queryForList(
                        "SELECT p.name FROM match_squads s JOIN players p ON p.id=s.player_id WHERE s.match_id=? AND s.team_id=? AND s.is_playing_xi=true ORDER BY s.id",
                        String.class, id, team.getKey()))).toList();
        var names = jdbc.query("SELECT i.innings_number, b.name, w.name FROM innings i JOIN teams b ON b.id=i.batting_team_id JOIN teams w ON w.id=i.bowling_team_id WHERE i.match_id=? ORDER BY i.innings_number",
                (r, n) -> new String[]{r.getString(1), r.getString(2), r.getString(3)}, id);
        List<Ball> deliveries = balls.after(id, 0);
        Map<Integer, List<Ball>> byInnings = new LinkedHashMap<>();
        for (Ball ball : deliveries) byInnings.computeIfAbsent(ball.innings(), ignored -> new ArrayList<>()).add(ball);
        List<InningsInfo> innings = new ArrayList<>();
        for (var entry : byInnings.entrySet()) {
            var list = entry.getValue();
            Ball last = list.getLast();
            String[] teamNames = names.stream().filter(n -> n[0].equals(entry.getKey().toString())).findFirst()
                    .orElse(new String[]{"", "unknown", "unknown"});
            Map<String, int[]> batting = new LinkedHashMap<>();
            Map<String, int[]> bowling = new LinkedHashMap<>();
            for (Ball b : list) {
                int[] bat = batting.computeIfAbsent(b.batter(), ignored -> new int[3]);
                if (b.legal()) { bat[0] += b.runs(); bat[1]++; }
                if (b.wicket()) bat[2] = 1;
                int[] bowl = bowling.computeIfAbsent(b.bowler(), ignored -> new int[3]);
                bowl[0] += b.runs();
                if (b.legal()) bowl[1]++;
                if (b.wicket()) bowl[2]++;
            }
            innings.add(new InningsInfo(entry.getKey(), teamNames[1], teamNames[2], last.total(),
                    last.wickets(), last.legalBalls(),
                    batting.entrySet().stream().map(e -> new PlayerStats(e.getKey(), e.getValue()[0], e.getValue()[1], e.getValue()[2] != 0)).toList(),
                    bowling.entrySet().stream().map(e -> new BowlingStats(e.getKey(), e.getValue()[0], e.getValue()[1], e.getValue()[2])).toList()));
        }
        List<Delivery> recent = deliveries.stream().skip(Math.max(0, deliveries.size() - 12))
                .map(b -> new Delivery(b.innings(), b.over(), b.delivery(), b.batter(), b.bowler(), b.runs(), b.legal(), b.wicket())).toList();
        String toss = match.getTossWinner() == null || match.getTossDecision() == null ? "Not recorded"
                : match.getTossWinner().getName() + " chose to " + match.getTossDecision();
        return new Context(match.getMatchName(), String.valueOf(match.getMatchType()), match.getVenue(),
                String.valueOf(match.getStatus()), toss, teams, innings, recent,
                deliveries.isEmpty() ? 0 : deliveries.getLast().seq());
    }
}
