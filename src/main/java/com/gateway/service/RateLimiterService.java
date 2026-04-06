package com.gateway.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Range;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

// @RequiredArgsConstructor (Lombok): auto-generates a constructor for all final fields
// Spring uses that constructor to inject ReactiveRedisTemplate automatically
@Service
@RequiredArgsConstructor
public class RateLimiterService {

    // Injected by Spring from RedisConfig.java → the @Bean we created
    private final ReactiveRedisTemplate<String, String> redisTemplate;

    // Reads from application.yml → rate-limit.requests-per-minute
    // Default is 10 if not set
    @Value("${rate-limit.requests-per-minute:10}")
    private int requestsPerMinute;

    private static final long   WINDOW_MILLIS = 60_000L;   // 60 seconds in ms
    private static final String KEY_PREFIX    = "rate_limit:";
    // Redis key format: "rate_limit:alice", "rate_limit:bob" etc.

    // ── Main Method ─────────────────────────────────────────────────────────
    // Called by RateLimiterFilter for every request
    // Returns a Mono (reactive) because Redis calls are async
    public Mono<RateLimitResult> checkRateLimit(String userId) {
        String key         = KEY_PREFIX + userId;         // e.g. "rate_limit:alice"
        long   now         = Instant.now().toEpochMilli();// current time in ms
        long   windowStart = now - WINDOW_MILLIS;         // 60 seconds ago
        
        // Step 1: Remove entries older than the 60s window
        //         removeRangeByScore removes all entries with score between 0 and windowStart
        //         score = timestamp, so this removes requests older than 60s
        return redisTemplate.opsForZSet()
                .removeRangeByScore(key, Range.closed(0.0, (double) windowStart))

                // Step 2: Count how many entries remain (= requests in last 60s)
                .then(redisTemplate.opsForZSet()
                        .count(key, Range.closed((double) windowStart, (double) now)))

                // Step 3: Decide — allow or reject
                .flatMap(count -> {
                    if (count < requestsPerMinute) {
                        // ── ALLOW ──────────────────────────────────────────
                        // Record this request: add entry with score = current timestamp
                        // UUID as member makes each entry unique
                        return redisTemplate.opsForZSet()
                                .add(key, UUID.randomUUID().toString(), now)
                                // Set key to expire after 2 minutes (cleanup)
                                .then(redisTemplate.expire(key, Duration.ofMinutes(2)))
                                .thenReturn(new RateLimitResult(true, count + 1, 0L));
                    }

                    // ── REJECT ────────────────────────────────────────────
                    // Find the OLDEST entry (index 0) to know when a slot opens up
                    // When oldest entry + 60s passes, its slot becomes available
                    return redisTemplate.opsForZSet()
                            .rangeWithScores(key, Range.closed(0L, 0L))  // get index 0
                            .next()
                            .map(tuple -> {
                                long oldestTs      = tuple.getScore().longValue(); // oldest request time
                                long slotOpensAt   = oldestTs + WINDOW_MILLIS;    // when it leaves the window
                                long retryAfterMs  = Math.max(1000L, slotOpensAt - now); // how long to wait
                                return new RateLimitResult(false, count, retryAfterMs);
                            })
                            .defaultIfEmpty(new RateLimitResult(false, count, WINDOW_MILLIS));
                });
    }

    // ── Result Record ────────────────────────────────────────────────────────
    // A simple data container returned by checkRateLimit()
    // Java record = immutable class with auto-generated constructor, getters, equals, hashCode
    //
    // allowed          → true = request is permitted, false = rate limited
    // currentCount     → how many requests this user has made in the current window
    // retryAfterMillis → only used when allowed=false: how long until a slot opens
    public record RateLimitResult(boolean allowed, long currentCount, long retryAfterMillis) {}
}
