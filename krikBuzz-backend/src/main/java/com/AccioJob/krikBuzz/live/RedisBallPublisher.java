package com.AccioJob.krikBuzz.live;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component
@ConditionalOnProperty(name = "live.redis.enabled", havingValue = "true")
public class RedisBallPublisher {
    private static final Logger log = LoggerFactory.getLogger(RedisBallPublisher.class);
    static final String CHANNEL = "krikbuzz:live:demo";
    private final StringRedisTemplate redis;

    public RedisBallPublisher(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public void publish(long seq) {
        Long subscribers = redis.convertAndSend(CHANNEL, Long.toString(seq));
        log.info("Redis ball published seq={} channel={} subscribers={}", seq, CHANNEL, subscribers);
    }
    public void commentary(long seq) {
        redis.convertAndSend(CHANNEL, "commentary:" + seq);
    }
}
