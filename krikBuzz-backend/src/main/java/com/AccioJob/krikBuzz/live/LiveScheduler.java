package com.AccioJob.krikBuzz.live;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.context.event.EventListener;
import org.springframework.boot.context.event.ApplicationReadyEvent;

@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "live.simulation.enabled", havingValue = "true", matchIfMissing = true)
public class LiveScheduler {
    private final LiveMatchService matches;
    private volatile boolean ready;
    public LiveScheduler(LiveMatchService matches) { this.matches = matches; }
    @Scheduled(fixedRateString = "${live.simulation.interval-ms:3000}")
    public void tick() { if (ready) {

        System.out.println("SIMULATOR TICK");matches.generate();
    } }
    @EventListener public void ready(ApplicationReadyEvent event) { ready = true; }
}
