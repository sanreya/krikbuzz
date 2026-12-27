package com.AccioJob.krikBuzz.matchqa;

import com.AccioJob.krikBuzz.Entity.Match;
import com.AccioJob.krikBuzz.Enum.MatchStatus;
import com.AccioJob.krikBuzz.live.Ball;
import com.AccioJob.krikBuzz.live.LiveBallStore;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class QuestionQuotaService {
    public static final int LIMIT = 5;
    public record Quota(int innings, int over, int remaining, int limit) {}
    private final EntityManager em;
    private final LiveBallStore balls;
    private final JdbcTemplate jdbc;

    public QuestionQuotaService(EntityManager em, LiveBallStore balls, JdbcTemplate jdbc) {
        this.em = em;
        this.balls = balls;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public Quota state(String matchId) {
        Match match = em.find(Match.class, matchId);
        if (match == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found.");
        int[] over = currentOver(match, balls.last(matchId).orElse(null));
        return quota(matchId, over[0], over[1]);
    }

    @Transactional
    public Quota reserve(String matchId) {
        // The simulator uses the same match lock when advancing deliveries.
        Match match = em.find(Match.class, matchId, LockModeType.PESSIMISTIC_WRITE);
        if (match == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found.");
        int[] over = currentOver(match, balls.last(matchId).orElse(null));
        Quota quota = quota(matchId, over[0], over[1]);
        if (quota.remaining() == 0)
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "All 5 AI questions for this over have been used.");
        if (quota.remaining() == LIMIT) {
            jdbc.update("INSERT INTO match_question_quota (match_id,innings,over_no,used) VALUES (?,?,?,1)",
                    matchId, over[0], over[1]);
        } else {
            jdbc.update("UPDATE match_question_quota SET used=used+1 WHERE match_id=? AND innings=? AND over_no=?",
                    matchId, over[0], over[1]);
        }
        return new Quota(over[0], over[1], quota.remaining() - 1, LIMIT);
    }

    private Quota quota(String id, int innings, int over) {
        var counts = jdbc.queryForList("SELECT used FROM match_question_quota WHERE match_id=? AND innings=? AND over_no=?",
                Integer.class, id, innings, over);
        int used = counts.isEmpty() ? 0 : counts.getFirst();
        return new Quota(innings, over, Math.max(0, LIMIT - used), LIMIT);
    }

    static int[] currentOver(Match match, Ball last) {
        if (last == null) return new int[]{1, 1};
        boolean ended = last.legalBalls() >= 120 || last.wickets() >= 10;
        if (match.getStatus() == MatchStatus.COMPLETED || match.getStatus() == MatchStatus.ABANDONED
                || (last.innings() >= 2 && ended))
            return new int[]{last.innings(), last.over()};
        if (ended) return new int[]{last.innings() + 1, 1};
        return new int[]{last.innings(), Math.min(20, last.legalBalls() / 6 + 1)};
    }
}
