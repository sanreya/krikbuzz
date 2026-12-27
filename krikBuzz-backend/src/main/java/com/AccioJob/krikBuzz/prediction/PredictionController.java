package com.AccioJob.krikBuzz.prediction;

import com.AccioJob.krikBuzz.Auth.CustomUserDetails;
import com.AccioJob.krikBuzz.Enum.UserRole;
import com.AccioJob.krikBuzz.Repository.MatchRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;

@RestController
@RequestMapping("/matches/{id}")
public class PredictionController {
    private final PredictionService service;
    private final MatchRepository matches;
    public PredictionController(PredictionService service, MatchRepository matches) {
        this.service = service; this.matches = matches;
    }
    private void check(String id) {
        if (!matches.existsById(id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found");
    }
    public record Request(int innings, int over, RunBucket bucket) {}
    @GetMapping("/predictions") public Map<String, Object> state(@PathVariable String id,
            @AuthenticationPrincipal CustomUserDetails principal) {
        check(id);
        return service.state(id, principal == null ? null : principal.getUser().getId());
    }
    @PostMapping("/predictions") public Map<String, Object> submit(@PathVariable String id,
            @AuthenticationPrincipal CustomUserDetails principal, @RequestBody Request request) {
        if (principal == null || principal.getUser().getRole() != UserRole.FAN)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Fan account required");
        if (request.bucket() == null || request.innings() < 1 || request.over() < 1)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid prediction");
        return service.submit(id, principal.getUser().getId(), request.innings(), request.over(), request.bucket());
    }
    @GetMapping("/leaderboard") public List<PredictionService.Leader> leaderboard(@PathVariable String id) {
        check(id); return service.leaderboard(id);
    }
}

