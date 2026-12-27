package com.AccioJob.krikBuzz.matchqa;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/matches/{matchId}")
public class MatchQuestionController {
    public record Question(@NotBlank @Size(max = 300) String question) {}
    private final MatchQuestionService service;
    private final QuestionQuotaService quota;
    public MatchQuestionController(MatchQuestionService service, QuestionQuotaService quota) {
        this.service = service;
        this.quota = quota;
    }

    @GetMapping("/questions/quota")
    public QuestionQuotaService.Quota quota(@PathVariable String matchId) {
        return quota.state(matchId);
    }

    @PostMapping({"/questions", "/ask"})
    public MatchQuestionService.Answer ask(@PathVariable String matchId, @Valid @RequestBody Question request) {
        return service.ask(matchId, request.question().trim());
    }
}
