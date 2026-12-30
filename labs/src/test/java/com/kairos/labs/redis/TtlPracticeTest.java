package com.kairos.labs.redis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

class TtlPracticeTest {
    private static final Instant END = Instant.parse("2026-12-20T04:00:00Z");

    @Test
    void differentWriteTimesHaveTheSameDeadline() {
        assertEquals(Duration.ofHours(4), TtlPractice.remaining(END.minusSeconds(10800), END));
        assertEquals(Duration.ofMinutes(90), TtlPractice.remaining(END.minusSeconds(1800), END));
    }

    @Test
    void rejectExpiredCache() {
        Instant deadline = END.plus(Duration.ofHours(1));
        assertThrows(IllegalArgumentException.class, () -> TtlPractice.remaining(deadline, END));
        assertThrows(IllegalArgumentException.class, () -> TtlPractice.remaining(deadline.plusSeconds(1), END));
    }
}
