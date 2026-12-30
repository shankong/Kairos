package com.kairos.labs.redis;

import java.time.Duration;
import java.time.Instant;

public class TtlPractice {
    static Duration remaining(Instant now, Instant end) {
        Instant deadline = end.plus(Duration.ofHours(1));
        Duration ttl = Duration.between(now, deadline);
        if (ttl.isNegative() || ttl.isZero()) {
            throw new IllegalArgumentException("缓存截止时间已过");
        }
        return ttl;
    }

    public static void main(String[] args) {
        Instant end = Instant.parse("2026-12-20T04:00:00Z");
        Instant publish = Instant.parse("2026-12-20T01:00:00Z");
        Instant firstBuyer = Instant.parse("2026-12-20T03:30:00Z");
        System.out.println(remaining(publish, end).toSeconds());
        System.out.println(remaining(firstBuyer, end).toSeconds());
    }
}
