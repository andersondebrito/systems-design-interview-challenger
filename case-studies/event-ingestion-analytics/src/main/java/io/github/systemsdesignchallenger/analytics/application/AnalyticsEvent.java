package io.github.systemsdesignchallenger.analytics.application;

import java.time.Instant;
import java.util.UUID;

public record AnalyticsEvent(
    UUID eventId, int eventVersion, String tenantId, String eventType, Instant occurredAt, Instant acceptedAt) {
  public static final int SCHEMA_VERSION = 1;
}
