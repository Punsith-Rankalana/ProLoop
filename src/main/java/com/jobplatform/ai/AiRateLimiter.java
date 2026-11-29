package com.jobplatform.ai;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Simple per-user sliding window: at most N AI calls per minute. In memory, so it resets on restart. */
@Component
@RequiredArgsConstructor
public class AiRateLimiter {

    private static final long WINDOW_MILLIS = 60_000L;

    private final AiProperties props;
    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();

    /** True if the call is allowed (and counted), false if the user is over the limit. */
    public boolean tryAcquire(String userId) {
        long now = System.currentTimeMillis();
        Deque<Long> window = hits.computeIfAbsent(userId, id -> new ArrayDeque<>());
        synchronized (window) {
            while (!window.isEmpty() && window.peekFirst() < now - WINDOW_MILLIS) {
                window.pollFirst();
            }
            if (window.size() >= props.getRateLimitPerMinute()) {
                return false;
            }
            window.addLast(now);
            return true;
        }
    }
}
