
package com.AccioJob.krikBuzz.live;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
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

    @Bean
    RedisMessageListenerContainer liveRedisListener(
            RedisConnectionFactory factory,
            LiveMatchService matches) {

        log.info("========== REDIS LISTENER INITIALIZATION ==========");
        log.info("Redis connection factory: {}", factory.getClass().getName());
        log.info("Redis channel: {}", RedisBallPublisher.CHANNEL);

        RedisMessageListenerContainer container =
                new RedisMessageListenerContainer();

        container.setConnectionFactory(factory);

        // Retry subscription if Redis temporarily becomes unavailable.
        container.setRecoveryInterval(5000);

        // Log errors occurring during message processing.
        container.setErrorHandler(error ->
                log.error("Redis message listener encountered an error", error)
        );

        container.addMessageListener((message, pattern) -> {

            String payload = new String(
                    message.getBody(),
                    java.nio.charset.StandardCharsets.UTF_8
            );

            log.debug("Redis message received: {}", payload);

            try {
                if (payload.startsWith("commentary:")) {

                    String sequence = payload.substring(11);

                    log.debug("Processing commentary update: {}", sequence);

                    matches.commentaryUpdated(Long.parseLong(sequence));

                } else {

                    log.debug("Refreshing match data from Redis notification");

                    matches.refreshFromStore();
                }

            } catch (NumberFormatException e) {

                log.warn("Invalid commentary sequence received: {}", payload, e);

            } catch (RuntimeException e) {

                log.error("Failed to process Redis message: {}", payload, e);
                throw e;
            }

        }, new ChannelTopic(RedisBallPublisher.CHANNEL));

        log.info("Redis listener bean configured successfully.");
        log.info("==================================================");

        return container;
    }

    @Bean
    RedisRecovery redisRecovery(LiveMatchService matches) {
        log.info("Registering Redis recovery scheduler");
        return new RedisRecovery(matches);
    }

    static class RedisRecovery {

        private static final Logger log =
                LoggerFactory.getLogger(RedisRecovery.class);

        private final LiveMatchService matches;

        RedisRecovery(LiveMatchService matches) {
            this.matches = matches;
        }

        @Scheduled(fixedDelay = 3000)
        public void recover() {
            try {
                log.debug("Running Redis recovery: refreshing match data");
                matches.refreshFromStore();
            } catch (RuntimeException e) {
                log.error("Redis recovery failed", e);
            }
        }
    }
}
