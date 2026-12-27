package com.AccioJob.krikBuzz.Admin.Controller;

import com.AccioJob.krikBuzz.match.Service.MatchScheduleService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController @RequiredArgsConstructor
@RequestMapping("/matches")
public class MatchController {
    private final MatchScheduleService scheduling;

    @PostMapping("/schedule")
    @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public MatchScheduleService.Booking schedule(@RequestBody MatchScheduleService.Request request) {
        return scheduling.schedule(request);
    }
}
