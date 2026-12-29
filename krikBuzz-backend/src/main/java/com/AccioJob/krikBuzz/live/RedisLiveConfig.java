
package com.AccioJob.krikBuzz.live;

import java.nio.charset.StandardCharsets;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;

import org.springframework.core.annotation.Order;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "live.redis.enabled", havingValue = "true")
public class RedisLiveConfig {

    private static final Logger log =
            LoggerFactory.getLogger(RedisLiveConfig.class);

    @EventListener
    public void applicationReady(ApplicationReadyEvent event) {
        log.info("==================================================");
        log.info("APPLICATION READY - REDIS LIVE DELIVERY ENABLED");
        log.info("Redis channel: {}", RedisBallPublisher.CHANNEL);
        log.info("==================================================");
    }

    /*
     * 1. Redis configuration diagnostics.
     * This logs the factory type without exposing credentials.
     */

    @Bean
    @Order(2)
    ApplicationRunner startRedisListenerAfterDiagnostics(
            RedisMessageListenerContainer container,
            StringRedisTemplate redis) {

        return args -> {

            log.info("Attempting to start Redis listener...");

            try {

                String response = redis.getConnectionFactory()
                        .getConnection()
                        .ping();

                log.info("Redis pre-start PING: {}", response);

                container.start();

                log.info("Redis listener started successfully.");

            } catch (Exception e) {

                log.error(
                        "Redis listener could not start. "
                                + "Application will remain running.",
                        e
                );
            }
        };
    }

    @Bean
    ApplicationRunner redisConfigurationCheck(
            RedisConnectionFactory factory) {

        return args -> {
            log.info("========== REDIS CONFIGURATION CHECK ==========");

            log.info("Connection factory: {}",
                    factory.getClass().getName());

            log.info("Redis channel: {}",
                    RedisBallPublisher.CHANNEL);

            log.info("Redis enabled: true");

            log.info("================================================");
        };
    }

    /*
     * 2. Test actual Redis connectivity using PING.
     */
    @Bean
    ApplicationRunner redisConnectionTest(
            StringRedisTemplate redis) {

        return args -> {

            log.info("========== REDIS PING TEST STARTED ==========");

            try {
                long start = System.currentTimeMillis();

                RedisConnection connection =
                        redis.getConnectionFactory().getConnection();

                try {
                    String response = connection.ping();

                    long duration =
                            System.currentTimeMillis() - start;

                    log.info("REDIS PING SUCCESS");
                    log.info("Redis response: {}", response);
                    log.info("Connection time: {} ms", duration);

                } finally {
                    connection.close();
                }

            } catch (Exception e) {

                log.error("REDIS PING FAILED");
                log.error("Exception type: {}", e.getClass().getName());
                log.error("Exception message: {}", e.getMessage());
                log.error("Full Redis connection exception:", e);
            }

            log.info("========== REDIS PING TEST COMPLETED ==========");
        };
    }

    /*
     * 3. Redis Pub/Sub listener.
     */
    @Bean
    RedisMessageListenerContainer liveRedisListener(
            RedisConnectionFactory factory,
            LiveMatchService matches) {

        log.info("========== REDIS LISTENER INITIALIZATION ==========");

        log.info("Redis connection factory: {}",
                factory.getClass().getName());

        log.info("Redis channel: {}",
                RedisBallPublisher.CHANNEL);

        RedisMessageListenerContainer container =
                new RedisMessageListenerContainer();

        //TODO : UNCOMMENT THESE TWO LATER
        //container.setConnectionFactory(factory);
        //container.setRecoveryInterval(5000);

        container.setAutoStartup(false);

        // Log errors occurring inside listener processing.
        container.setErrorHandler(error -> {
            log.error("REDIS LISTENER ERROR");
            log.error("Exception type: {}",
                    error.getClass().getName());
            log.error("Exception message: {}",
                    error.getMessage());
            log.error("Full listener exception:", error);
        });

        container.addMessageListener((message, pattern) -> {

            String payload = new String(
                    message.getBody(),
                    StandardCharsets.UTF_8
            );

            log.info("========== REDIS MESSAGE RECEIVED ==========");
            log.info("Channel: {}", RedisBallPublisher.CHANNEL);
            log.info("Payload: {}", payload);

            try {

                if (payload.startsWith("commentary:")) {

                    String sequence = payload.substring(11);

                    log.info("Processing commentary update: {}",
                            sequence);

                    matches.commentaryUpdated(
                            Long.parseLong(sequence)
                    );

                } else {

                    long sequence = Long.parseLong(payload);

                    log.info("Processing ball notification: {}",
                            sequence);

                    matches.refreshFromStore();
                }

                log.info("REDIS MESSAGE PROCESSED SUCCESSFULLY");

            } catch (NumberFormatException e) {

                log.warn("Invalid Redis payload received: {}", payload, e);

            } catch (RuntimeException e) {

                log.error("REDIS MESSAGE PROCESSING FAILED");
                log.error("Payload: {}", payload);
                log.error("Full processing exception:", e);

                throw e;
            }

        }, new ChannelTopic(RedisBallPublisher.CHANNEL));

        log.info("Redis listener bean configured successfully.");
        log.info("==================================================");

        return container;
    }

    /*
     * 4. Recovery scheduler.
     */
    @Bean
    RedisRecovery redisRecovery(LiveMatchService matches) {

        log.info("Registering Redis recovery scheduler");

        return new RedisRecovery(matches);
    }

    static class RedisRecovery {

        private static final Logger log =
                LoggerFactory.getLogger(RedisRecovery.class);

        private final LiveMatchService matches;

        private long recoveryCount = 0;

        RedisRecovery(LiveMatchService matches) {
            this.matches = matches;
        }

        @Scheduled(fixedDelay = 3000)
        public void recover() {

            recoveryCount++;

            try {

                log.debug(
                        "Redis fallback recovery started. Attempt={}",
                        recoveryCount
                );

                matches.refreshFromStore();

                log.debug(
                        "Redis fallback recovery successful. Attempt={}",
                        recoveryCount
                );

            } catch (RuntimeException e) {

                log.error(
                        "Redis fallback recovery failed. Attempt={}",
                        recoveryCount,
                        e
                );
            }
        }
    }
}
