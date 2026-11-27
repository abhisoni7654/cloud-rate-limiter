package com.example.cloud_rate_limiter.limiter;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class RateLimiterService {

    private static final String LUA_SCRIPT = """
        local key = KEYS[1]
        local capacity = tonumber(ARGV[1])
        local refill_rate = tonumber(ARGV[2])
        local now_ms = tonumber(ARGV[3])

        local bucket = redis.call('HMGET', key, 'tokens', 'last_refill')
        local tokens = tonumber(bucket[1])
        local last_refill = tonumber(bucket[2])

        if tokens == nil then
            tokens = capacity
            last_refill = now_ms
        else
            local elapsed_sec = math.max(0, (now_ms - last_refill) / 1000.0)
            tokens = math.min(capacity, tokens + (elapsed_sec * refill_rate))
            last_refill = now_ms
        end

        local allowed = 0

        if tokens >= 1 then
            tokens = tokens - 1
            allowed = 1
        end

        redis.call('HSET', key, 'tokens', tokens, 'last_refill', last_refill)
        redis.call('PEXPIRE', key, 60000)

        return allowed
        """;

    private final StringRedisTemplate redisTemplate;
    private final DefaultRedisScript<Long> tokenBucketScript;
    private final int capacity;
    private final double refillRatePerSecond;

    public RateLimiterService(
            StringRedisTemplate redisTemplate,
            @Value("${rate-limiter.capacity}") int capacity,
            @Value("${rate-limiter.refill-tokens-per-second}") double refillRatePerSecond) {

        this.redisTemplate = redisTemplate;
        this.tokenBucketScript = new DefaultRedisScript<>(LUA_SCRIPT, Long.class);
        this.capacity = capacity;
        this.refillRatePerSecond = refillRatePerSecond;
    }

    public boolean isAllowed(String clientIp) {
        String key = "rate_limit:" + clientIp;
        long nowMs = System.currentTimeMillis();

        try {
            System.out.println("REDIS CONNECTION: " +
                redisTemplate.getConnectionFactory()
                        .getConnection()
                        .ping());
            Long result = redisTemplate.execute(
                    tokenBucketScript,
                    List.of(key),
                    String.valueOf(capacity),
                    String.valueOf(refillRatePerSecond),
                    String.valueOf(nowMs)
            );


            return result != null && result == 1L;

        } catch (Exception e) {
            // fail open if redis is unavailable
            System.err.println("Redis unavailable, failing open: " + e.getMessage());
            return true;
        }
    }
}