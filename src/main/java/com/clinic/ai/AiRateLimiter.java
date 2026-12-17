package com.clinic.ai;

import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class AiRateLimiter {
    private static final int LIMIT_PER_MINUTE = 10;
    private static final long WINDOW_MILLIS = 60_000L;
    private final ConcurrentHashMap<Long, Deque<Long>> windows = new ConcurrentHashMap<>();

    public boolean tryAcquire(Long userId) {
        Deque<Long> window = windows.computeIfAbsent(userId, ignored -> new ArrayDeque<>());
        long now = System.currentTimeMillis();
        synchronized (window) {
            while (!window.isEmpty() && now - window.peekFirst() >= WINDOW_MILLIS) {
                window.removeFirst();
            }
            if (window.size() >= LIMIT_PER_MINUTE) {
                return false;
            }
            window.addLast(now);
            return true;
        }
    }
}
