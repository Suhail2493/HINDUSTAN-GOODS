package com.store.config;

import com.store.exception.RateLimitException;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class RateLimitService {

    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    public void checkLimit(String key, int capacity, Duration refillDuration) {
        Bucket bucket = buckets.computeIfAbsent(key, k -> createBucket(capacity, refillDuration));
        if (!bucket.tryConsume(1)) {
            throw new RateLimitException("Too many requests. Please try again shortly.");
        }
    }

    private Bucket createBucket(int capacity, Duration refillDuration) {
        Bandwidth limit = Bandwidth.builder()
                .capacity(capacity)
                .refillGreedy(capacity, refillDuration)
                .build();
        return Bucket.builder().addLimit(limit).build();
    }
}
