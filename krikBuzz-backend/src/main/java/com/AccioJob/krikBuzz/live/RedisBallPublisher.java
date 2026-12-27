package com.AccioJob.krikBuzz.live;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "live.redis.enabled", havingValue = "true")
public class RedisBallPublisher {
    static final String CHANNEL = "krikbuzz:live:demo";
    private final StringRedisTemplate redis;

    public RedisBallPublisher(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public void publish(long seq) {
        redis.convertAndSend(CHANNEL, Long.toString(seq));
    }
    public void commentary(long seq) {
        redis.convertAndSend(CHANNEL, "commentary:" + seq);
    }
}
