package io.github.systemsdesignchallenger.analytics.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DomainRulesTest {
  @Test
  void eventTypesAndTenantsAreBounded() {
    assertEquals(EventType.CLICK, EventType.parse("CLICK"));
    assertThrows(AnalyticsException.class, () -> EventType.parse("EMAIL"));
    assertEquals("tenant-north", TenantId.parse("tenant-north").value());
    assertThrows(AnalyticsException.class, () -> TenantId.parse("Tenant North"));
    ActorId.parse("producer-north");
    assertThrows(AnalyticsException.class, () -> ActorId.parse(""));
  }

  @Test
  void skewRetentionAndQueryWindowAreEnforced() {
    Instant now = Instant.parse("2026-12-29T18:00:00Z");
    EventTime.rejectSkew(now, now, Duration.ofMinutes(5), Duration.ofDays(7));
    assertThrows(
        AnalyticsException.class,
        () -> EventTime.rejectSkew(now.plus(Duration.ofMinutes(6)), now, Duration.ofMinutes(5), Duration.ofDays(7)));
    assertThrows(
        AnalyticsException.class,
        () -> EventTime.rejectSkew(now.minus(Duration.ofDays(8)), now, Duration.ofMinutes(5), Duration.ofDays(7)));
    QueryWindow.parse(now, now.plus(Duration.ofHours(1)), Duration.ofHours(24));
    assertThrows(
        AnalyticsException.class,
        () -> QueryWindow.parse(now, now.plus(Duration.ofHours(25)), Duration.ofHours(24)));
    assertThrows(AnalyticsException.class, () -> QueryWindow.parse(now, now, Duration.ofHours(24)));
  }

  @Test
  void ingestBoundsRejectOversizedBatchesAndForeignTenants() {
    IngestBounds.requireEventId(UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"));
    assertThrows(AnalyticsException.class, () -> IngestBounds.requireEventId(null));
    IngestBounds.requireBatch(List.of("a"), 20);
    assertThrows(AnalyticsException.class, () -> IngestBounds.requireBatch(List.of(), 20));
    assertThrows(AnalyticsException.class, () -> IngestBounds.requireBatch(List.of("a", "b"), 1));
    IngestBounds.requireQueueCapacity(10, 5, 20);
    AnalyticsException full = assertThrows(
        AnalyticsException.class, () -> IngestBounds.requireQueueCapacity(20, 1, 20));
    assertEquals(AnalyticsException.Kind.UNAVAILABLE, full.kind());
    IngestBounds.requirePayloadSize(100, 8192);
    assertThrows(AnalyticsException.class, () -> IngestBounds.requirePayloadSize(9000, 8192));
    TenantId north = TenantId.parse("tenant-north");
    assertEquals(north, IngestBounds.trustedTenant(north, "tenant-north"));
    assertEquals(north, IngestBounds.trustedTenant(north, null));
    AnalyticsException forbidden = assertThrows(
        AnalyticsException.class, () -> IngestBounds.trustedTenant(north, "tenant-south"));
    assertEquals(AnalyticsException.Kind.FORBIDDEN, forbidden.kind());
  }
}
