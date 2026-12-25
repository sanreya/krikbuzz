package com.AccioJob.krikBuzz.live;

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
    @Bean
    RedisMessageListenerContainer liveRedisListener(RedisConnectionFactory factory, LiveMatchService matches) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(factory);
        container.addMessageListener((message, pattern) -> matches.refreshFromStore(),
                new ChannelTopic(RedisBallPublisher.CHANNEL));
        return container;
    }

    // Pub/sub has no backlog. Recover committed balls if a notification was missed.
    @Bean
    RedisRecovery redisRecovery(LiveMatchService matches) {
        return new RedisRecovery(matches);
    }

    static class RedisRecovery {
        private final LiveMatchService matches;
        RedisRecovery(LiveMatchService matches) { this.matches = matches; }
        @Scheduled(fixedDelay = 3000)
        public void recover() { matches.refreshFromStore(); }
    }
}
