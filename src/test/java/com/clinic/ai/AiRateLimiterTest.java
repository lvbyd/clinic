package com.clinic.ai;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiRateLimiterTest {
    @Test
    void allowsTenMessagesPerAccountInOneMinute() {
        AiRateLimiter limiter = new AiRateLimiter();
        for (int i = 0; i < 10; i++) {
            assertTrue(limiter.tryAcquire(99L));
        }
        assertFalse(limiter.tryAcquire(99L));
        assertTrue(limiter.tryAcquire(100L));
    }
}
