package com.AccioJob.krikBuzz.match.Service;

import com.AccioJob.krikBuzz.match.Exception.MatchSetupException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.time.Instant;

@Component
@ConditionalOnProperty(name = {"live.simulation.enabled", "live.auto-schedule.enabled"},
        havingValue = "true", matchIfMissing = true)
public class AutomaticMatchScheduler {
    private static final Logger log = LoggerFactory.getLogger(AutomaticMatchScheduler.class);
    private static final long SLOT_SECONDS = 4 * 60 * 60;
    private final MatchScheduleService scheduling;
    private final MatchSetupService setup;
    private volatile boolean ready;

    public AutomaticMatchScheduler(MatchScheduleService scheduling, MatchSetupService setup) {
        this.scheduling = scheduling;
        this.setup = setup;
    }

    @EventListener
    public void onReady(ApplicationReadyEvent event) {
        ready = true;
        createForCurrentSlot();
    }

    @Scheduled(cron = "0 0 */4 * * *", zone = "UTC")
    public void tick() {
        if (ready) createForCurrentSlot();
    }

    private void createForCurrentSlot() {
        long now = Instant.now().getEpochSecond();
        Instant end = Instant.ofEpochSecond((Math.floorDiv(now, SLOT_SECONDS) + 1) * SLOT_SECONDS);
        try {
            var booking = scheduling.scheduleAutomatic(setup, end);
            if (booking.isPresent()) log.info("Automatically scheduled match {}", booking.get().id());
            else log.info("Automatic match skipped because the slot is occupied");
        } catch (MatchSetupException unavailable) {
            log.warn("Automatic match skipped: {}", unavailable.getMessage());
        }
    }
}
