package com.AccioJob.krikBuzz.live;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import com.AccioJob.krikBuzz.Repository.MatchRepository;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/matches")
public class LiveMatchController {
    private final LiveMatchService matches;
    private final MatchRepository repository;
    public LiveMatchController(LiveMatchService matches, MatchRepository repository) {
        this.matches = matches;
        this.repository = repository;
    }
    @GetMapping public List<Map<String, Object>> list() { return List.of(matches.score()); }
    private void check(String id) {
        if (!"demo".equals(id) && !matches.hasStream(id) && !repository.existsById(id))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found");
    }
    @GetMapping("/{id}") public Map<String, Object> score(@PathVariable String id) {
        check(id);
        return "demo".equals(id) ? matches.score() : matches.score(id);
    }
    @GetMapping("/{id}/balls")
    public Map<String, Object> balls(@PathVariable String id, @RequestParam(defaultValue = "0") long since,
                                     @RequestParam(required = false) String sinceMatchId) {
        check(id);
        if (since < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "since must be non-negative");
        String target = "demo".equals(id) ? matches.currentMatchId() : id;
        long cursor = sinceMatchId != null && !sinceMatchId.equals(target) ? 0 : since;
        return Map.of("matchId", target, "balls", matches.after(target, cursor));
    }
    @PostMapping("/{id}/simulate")
    public Ball simulate(@PathVariable String id) {
        check(id);
        return "demo".equals(id) ? matches.generate() : matches.generateForMatch(id);
    }
}
