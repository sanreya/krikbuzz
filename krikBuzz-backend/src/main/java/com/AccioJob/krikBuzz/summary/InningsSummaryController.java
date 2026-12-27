package com.AccioJob.krikBuzz.summary;

import com.AccioJob.krikBuzz.Repository.MatchRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/matches/{matchId}/innings-summaries")
public class InningsSummaryController {
    public record Summary(int innings, String battingTeam, int runs, int wickets,
                          String status, String summary, List<String> highlights) {}
    private final JdbcTemplate jdbc;
    private final MatchRepository matches;
    private final ObjectMapper json;
    private final boolean configured;

    public InningsSummaryController(JdbcTemplate jdbc, MatchRepository matches, ObjectMapper json,
            @Value("${commentary.groq.api-key:}") String key) {
        this.jdbc = jdbc;
        this.matches = matches;
        this.json = json;
        this.configured = !key.isBlank();
    }

    @GetMapping
    public List<Summary> list(@PathVariable String matchId) {
        if (!matches.existsById(matchId))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found.");
        return jdbc.query("""
                SELECT i.innings_number,t.name,i.total_runs,i.total_wickets,s.state,s.summary,s.highlights
                FROM innings i JOIN teams t ON t.id=i.batting_team_id
                LEFT JOIN innings_summary_jobs s ON s.match_id=i.match_id AND s.innings=i.innings_number
                WHERE i.match_id=? AND i.status='COMPLETED' ORDER BY i.innings_number
                """, (r, n) -> {
            String state = r.getString(5);
            String status = "READY".equals(state) ? "ready" : !configured || "FAILED".equals(state)
                    ? "unavailable" : "pending";
            List<String> highlights = new ArrayList<>();
            if ("ready".equals(status)) {
                var array = json.readTree(r.getString(7));
                for (int i = 0; i < array.size(); i++) highlights.add(array.path(i).asString());
            }
            return new Summary(r.getInt(1), r.getString(2), r.getInt(3), r.getInt(4),
                    status, r.getString(6), highlights);
        }, matchId);
    }
}
