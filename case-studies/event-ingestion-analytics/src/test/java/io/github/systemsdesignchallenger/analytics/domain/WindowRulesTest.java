package io.github.systemsdesignchallenger.analytics.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class WindowRulesTest {
  private static final Instant T0 = Instant.parse("2026-12-29T18:00:00Z");

  @Test
  void tumblingWindowsAreHalfOpenUtcMinutes() {
    assertEquals(T0, WindowRules.windowStart(T0, Duration.ofMinutes(1)));
    assertEquals(T0.plusSeconds(60), WindowRules.windowEnd(T0, Duration.ofMinutes(1)));
    Instant lastTick = Instant.parse("2026-12-29T18:00:59.999Z");
    assertEquals(T0, WindowRules.windowStart(lastTick, Duration.ofMinutes(1)));
    Instant next = Instant.parse("2026-12-29T18:01:00Z");
    assertEquals(next, WindowRules.windowStart(next, Duration.ofMinutes(1)));
  }

  @Test
  void lateWhenWatermarkReachesWindowEndPlusLateness() {
    Instant windowEnd = Instant.parse("2026-12-29T18:01:00Z");
    Duration lateness = Duration.ofMinutes(2);
    assertFalse(WindowRules.isLate(null, windowEnd, lateness));
    assertFalse(WindowRules.isLate(Instant.parse("2026-12-29T18:02:59.999Z"), windowEnd, lateness));
    assertTrue(WindowRules.isLate(Instant.parse("2026-12-29T18:03:00Z"), windowEnd, lateness));
  }

  @Test
  void watermarkAdvancesToMaxEventTime() {
    Instant first = WindowRules.advance(null, T0);
    assertEquals(T0, first);
    assertEquals(T0, WindowRules.advance(first, T0.minusSeconds(10)));
    assertEquals(T0.plusSeconds(5), WindowRules.advance(first, T0.plusSeconds(5)));
  }

  @Test
  void onlyOneMinuteBucketIsAccepted() {
    WindowRules.requireBucket("1m");
    assertThrows(AnalyticsException.class, () -> WindowRules.requireBucket("5m"));
  }
}
