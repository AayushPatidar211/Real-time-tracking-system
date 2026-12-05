package com.transport.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import org.springframework.stereotype.Service;

import java.time.Duration;

@Service
public class RateLimitService {

    private final Cache<String, Bucket> buckets = Caffeine.newBuilder()
            .maximumSize(10_000)
            .expireAfterAccess(Duration.ofMinutes(15))
            .build();

    public boolean tryConsumeAuth(String clientKey) {
        return resolveBucket("auth:" + clientKey, 25, Duration.ofMinutes(1)).tryConsume(1);
    }

    public boolean tryConsumeGeoapifyClient(String clientKey) {
        return resolveBucket("geo:" + clientKey, 90, Duration.ofMinutes(1)).tryConsume(1);
    }

    public boolean tryConsumeSearch(String clientKey) {
        return resolveBucket("search:" + clientKey, 40, Duration.ofMinutes(1)).tryConsume(1);
    }

    public boolean tryConsumeGeneralApi(String clientKey) {
        return resolveBucket("api:" + clientKey, 200, Duration.ofMinutes(1)).tryConsume(1);
    }

    private Bucket resolveBucket(String key, long capacity, Duration period) {
        return buckets.get(key, k -> Bucket.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(capacity)
                        .refillGreedy(capacity, period)
                        .build())
                .build());
    }
}
