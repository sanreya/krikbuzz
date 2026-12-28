package com.AccioJob.krikBuzz.live;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.context.event.EventListener;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "live.simulation.enabled", havingValue = "true", matchIfMissing = true)
public class LiveScheduler {
    private static final Logger log = LoggerFactory.getLogger(LiveScheduler.class);
    private final LiveMatchService matches;
    private volatile boolean ready;
    public LiveScheduler(LiveMatchService matches) { this.matches = matches; }
    @Scheduled(fixedRateString = "${live.simulation.interval-ms:3000}")
    public void tick() { if (ready) matches.generate(); }
    @EventListener public void ready(ApplicationReadyEvent event) {
        ready = true;
        log.info("Live simulation scheduler ready");
    }
}
