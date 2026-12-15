package com.github.ketanbage282.distributed_lock_spring_boot_starter;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

public class RedisLockStore implements LockStore {

    // Delete the key only if its value is still my token. Runs atomically inside Redis.
    private static final DefaultRedisScript<Long> RELEASE = new DefaultRedisScript<>("""
            if redis.call('GET', KEYS[1]) == ARGV[1] then
              return redis.call('DEL', KEYS[1])
            end
            return 0
            """, Long.class);

    // Extend the key's expiry only if its value is still my token.
    private static final DefaultRedisScript<Long> RENEW = new DefaultRedisScript<>("""
            if redis.call('GET', KEYS[1]) == ARGV[1] then
              return redis.call('PEXPIRE', KEYS[1], ARGV[2])
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;
    private final String keyPrefix;

    public RedisLockStore(StringRedisTemplate redis, String keyPrefix) {
        this.redis = redis;
        this.keyPrefix = keyPrefix;
    }

    @Override
    public Optional<String> tryAcquire(String key, Duration lease) {
        String token = UUID.randomUUID().toString();
        // One atomic Redis command: set the key only if it does not exist, with an expiry.
        Boolean acquired = redis.opsForValue().setIfAbsent(keyPrefix + key, token, lease);
        return Boolean.TRUE.equals(acquired) ? Optional.of(token) : Optional.empty();
    }

    @Override
    public boolean release(String key, String token) {
        Long deleted = redis.execute(RELEASE, List.of(keyPrefix + key), token);
        return Long.valueOf(1).equals(deleted);
    }

    @Override
    public boolean renew(String key, String token, Duration lease) {
        Long renewed = redis.execute(RENEW, List.of(keyPrefix + key), token,
                String.valueOf(Math.max(1, lease.toMillis())));
        return Long.valueOf(1).equals(renewed);
    }
}