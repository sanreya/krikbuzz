package com.AccioJob.krikBuzz.match.Service;

import com.AccioJob.krikBuzz.match.Exception.MatchSetupException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class AutomaticMatchScheduler {
    private final MatchScheduleService scheduling;

    // Check for the next four-hour slot, including after an application restart.
    @Scheduled(fixedDelayString = "${matches.auto.check-interval-ms:30000}")
    public void scheduleNext() {
        try {
            scheduling.scheduleAutomatically();
        } catch (MatchSetupException ex) {
            log.debug("Automatic match waiting for eligible teams: {}", ex.getMessage());
        }
    }
}
