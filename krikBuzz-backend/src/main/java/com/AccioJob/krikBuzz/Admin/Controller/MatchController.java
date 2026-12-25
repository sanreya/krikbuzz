package com.AccioJob.krikBuzz.Admin.Controller;

import com.AccioJob.krikBuzz.match.DTO.MatchCreationResponse;
import com.AccioJob.krikBuzz.match.Orchestrator.Orchestrator;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController @RequiredArgsConstructor
@RequestMapping("/matches")
public class MatchController {
    private final Orchestrator orchestrator;

    @PostMapping("/simulate")
    public MatchCreationResponse simulate() {
        return orchestrator.simulate();
    }
}
