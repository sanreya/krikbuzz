package com.AccioJob.krikBuzz.live;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public class LiveBallStore {
    private final JdbcTemplate jdbc;
    public LiveBallStore(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    private static final RowMapper<Ball> MAPPER = (r, n) -> new Ball(
            r.getLong("seq"), r.getInt("innings"), r.getInt("over_no"),
            r.getInt("delivery"), r.getBoolean("legal"), r.getInt("runs"),
            r.getBoolean("wicket"), r.getString("batter"), r.getString("bowler"),
            r.getInt("total"), r.getInt("wickets"), r.getInt("legal_balls"),
            r.getString("commentary"), r.getLong("created_at"),
            r.getInt("next_striker"), r.getInt("next_partner"), r.getString("match_id"));

    public List<Ball> after(long seq) {
        return jdbc.query("SELECT * FROM live_ball WHERE seq > ? ORDER BY seq", MAPPER, seq);
    }
    public List<Ball> after(String matchId, long seq) {
        return jdbc.query("SELECT * FROM live_ball WHERE match_id = ? AND seq > ? ORDER BY seq",
                MAPPER, matchId, seq);
    }
    public Optional<Ball> last(String matchId) {
        return jdbc.query("SELECT * FROM live_ball WHERE match_id = ? ORDER BY seq DESC FETCH FIRST 1 ROW ONLY",
                MAPPER, matchId).stream().findFirst();
    }
    public Optional<Ball> last() {
        return jdbc.query("SELECT * FROM live_ball ORDER BY seq DESC FETCH FIRST 1 ROW ONLY", MAPPER)
                .stream().findFirst();
    }
    public Optional<Ball> bySequence(long seq) {
        return jdbc.query("SELECT * FROM live_ball WHERE seq = ?", MAPPER, seq).stream().findFirst();
    }
    public void insert(Ball b) {
        jdbc.update("INSERT INTO live_ball (seq,innings,over_no,delivery,legal,runs,wicket,batter,bowler,total,wickets,legal_balls,commentary,created_at,next_striker,next_partner,match_id) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                b.seq(), b.innings(), b.over(), b.delivery(), b.legal(), b.runs(), b.wicket(),
                b.batter(), b.bowler(), b.total(), b.wickets(), b.legalBalls(), b.commentary(), b.createdAt(),
                b.nextStriker(), b.nextPartner(), b.matchId());
    }
}
