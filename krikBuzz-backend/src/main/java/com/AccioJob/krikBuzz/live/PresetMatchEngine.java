package com.AccioJob.krikBuzz.live;

import com.AccioJob.krikBuzz.Entity.*;
import com.AccioJob.krikBuzz.Enum.*;
import com.AccioJob.krikBuzz.Repository.*;
import com.AccioJob.krikBuzz.match.Orchestrator.Orchestrator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.sql.Timestamp;
import java.util.*;

/** Called within the live service transaction. Preserves both the score log and cricket tables. */
@Service
public class PresetMatchEngine {
    private final Orchestrator setup;
    private final MatchRepository matches;
    private final MatchSquadRepository squads;
    private final InningsRepository innings;
    private final OverRepository overs;
    private final BallGenerator generator;
    private final JdbcTemplate jdbc;
    public PresetMatchEngine(Orchestrator setup, MatchRepository matches, MatchSquadRepository squads,
                             InningsRepository innings, OverRepository overs, BallGenerator generator, JdbcTemplate jdbc) {
        this.setup = setup; this.matches = matches; this.squads = squads; this.innings = innings;
        this.overs = overs; this.generator = generator; this.jdbc = jdbc;
    }

    public Ball advance(Ball previous, String requested) {
        String id;
        Ball prior = previous;
        if (requested != null && !"demo".equals(requested) &&
                (previous == null || !requested.equals(previous.matchId()))) {
            Match selected = matches.findById(requested).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found"));
            if (selected.getStatus() == MatchStatus.COMPLETED)
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Match has ended");
            if (jdbc.queryForObject("SELECT COUNT(*) FROM balls WHERE match_id = ?", Long.class, requested) > 0)
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Match has already started");
            id = requested;
            prior = null;
        } else if (previous == null || !matches.existsById(previous.matchId()) ||
                (previous.innings() >= 2 && finished(previous))) {
            id = setup.simulate().id();
            prior = null;
        } else {
            id = previous.matchId();
        }
        Match match = matches.findById(id).orElseThrow();
        if (match.getStatus() == MatchStatus.COMPLETED)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Match has ended");
        Innings first = innings.findByMatchIdAndInningsNumber(id, 1).orElseThrow();
        int number = prior == null ? 1 : prior.innings() + (finished(prior) ? 1 : 0);
        Innings in = number == 1 ? first : innings.findByMatchIdAndInningsNumber(id, 2)
                .orElseGet(() -> innings.save(Innings.builder().match(match).inningsNumber(2)
                        .battingTeam(first.getBowlingTeam()).bowlingTeam(first.getBattingTeam())
                        .totalRuns(0).totalWickets(0).legalBalls(0).status(InningsStatus.NOT_STARTED).build()));
        List<Player> batting = players(id, in.getBattingTeam().getId());
        List<Player> bowling = players(id, in.getBowlingTeam().getId()).stream()
                .filter(p -> p.getRole() == PlayerRole.BOWLER || p.getRole() == PlayerRole.ALL_ROUNDER).toList();
        if (batting.size() != 11 || bowling.isEmpty())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Match requires a valid playing XI");
        Ball current = prior != null && !finished(prior) ? prior : null;
        int striker = current == null ? 0 : current.nextStriker();
        int partner = current == null ? 1 : current.nextPartner();
        Ball ball = generator.next(prior, System.currentTimeMillis(), batting, bowling)
                .inMatch(id, previous == null ? 1 : previous.seq() + 1);
        Player batter = batting.get(striker), nonStriker = batting.get(partner);
        Player bowler = bowling.get((ball.over() - 1) % bowling.size());
        Instant now = Instant.ofEpochMilli(ball.createdAt());
        if (in.getStartedAt() == null) in.setStartedAt(now);
        in.setTotalRuns(ball.total()); in.setTotalWickets(ball.wickets()); in.setLegalBalls(ball.legalBalls());
        in.setStriker(batting.get(ball.nextStriker())); in.setNonStriker(batting.get(ball.nextPartner()));
        in.setCurrentBowler(bowler);
        in.setStatus(finished(ball) ? InningsStatus.COMPLETED : InningsStatus.LIVE);
        if (finished(ball)) in.setEndedAt(now);
        innings.save(in);
        Over over = overs.findByInningsIdAndOverNumber(in.getId(), ball.over())
                .orElseGet(() -> Over.builder().innings(in).overNumber(ball.over()).totalRuns(0)
                        .wickets(0).legalBalls(0).status(OverStatus.NOT_STARTED).bowler(bowler).build());
        if (over.getStartedAt() == null) over.setStartedAt(now);
        over.setTotalRuns(over.getTotalRuns() + ball.runs());
        over.setWickets(over.getWickets() + (ball.wicket() ? 1 : 0));
        over.setLegalBalls(over.getLegalBalls() + (ball.legal() ? 1 : 0));
        boolean overDone = over.getLegalBalls() == 6 || finished(ball);
        over.setStatus(overDone ? OverStatus.COMPLETED : OverStatus.IN_PROGRESS);
        if (overDone) over.setCompletedAt(now);
        overs.save(over);
        match.setStatus(number == 2 && finished(ball) ? MatchStatus.COMPLETED : MatchStatus.LIVE);
        match.setCurrentInningsNumber(number);
        if (match.getStartTime() == null) match.setStartTime(now);
        if (match.getStatus() == MatchStatus.COMPLETED) match.setEndTime(now);
        matches.save(match);
        jdbc.update("INSERT INTO balls (match_id,innings_id,over_id,sequence_number,delivery_number,batter_id,non_striker_id,bowler_id,batter_runs,extra_runs,total_runs,extras_type,is_legal_delivery,is_wicket,wicket_type,dismissed_player_id,created_at) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                id, in.getId(), over.getId(), ball.seq(), ball.delivery(), batter.getId(), nonStriker.getId(),
                bowler.getId(), ball.legal() ? ball.runs() : 0, ball.legal() ? 0 : ball.runs(), ball.runs(),
                ball.legal() ? "NONE" : "WIDE", ball.legal(), ball.wicket(), ball.wicket() ? "BOWLED" : null,
                ball.wicket() ? batter.getId() : null,
                Timestamp.from(now));
        Long ballId = jdbc.queryForObject("SELECT id FROM balls WHERE match_id = ? AND sequence_number = ?",
                Long.class, id, ball.seq());
        jdbc.update("INSERT INTO ball_commentaries (ball_id, commentary, model_name, status, generated_at) VALUES (?,?,?,?,?)",
                ballId, ball.commentary(), "template", "GENERATED", Timestamp.from(now));
        double rate = ball.legalBalls() == 0 ? 0 : Math.round(ball.total() * 600.0 / ball.legalBalls()) / 100.0;
        int updated = jdbc.update("UPDATE match_scorecards SET total_runs=?, wickets=?, legal_balls=?, run_rate=?, last_sequence_number=?, updated_at=? WHERE innings_id=?",
                ball.total(), ball.wickets(), ball.legalBalls(), rate, ball.seq(), Timestamp.from(now), in.getId());
        if (updated == 0) jdbc.update("INSERT INTO match_scorecards (match_id,innings_id,total_runs,wickets,legal_balls,run_rate,last_sequence_number,updated_at) VALUES (?,?,?,?,?,?,?,?)",
                id, in.getId(), ball.total(), ball.wickets(), ball.legalBalls(), rate, ball.seq(), Timestamp.from(now));
        return ball;
    }
    private boolean finished(Ball ball) { return ball.legalBalls() >= 120 || ball.wickets() >= 10; }
    private List<Player> players(String matchId, Long teamId) {
        return squads.findPlayingXi(matchId, teamId).stream().map(MatchSquad::getPlayer)
                .sorted(Comparator.comparingInt((Player p) -> switch (p.getRole()) {
                    case BATTER -> 0; case ALL_ROUNDER -> 1; case WICKET_KEEPER -> 2; case BOWLER -> 3;
                }).thenComparing(Player::getId)).toList();
    }
}
