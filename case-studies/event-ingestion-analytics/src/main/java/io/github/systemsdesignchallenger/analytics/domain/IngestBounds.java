package io.github.systemsdesignchallenger.analytics.domain;

import java.util.List;
import java.util.UUID;

public final class IngestBounds {
  private IngestBounds() {}

  public static UUID requireEventId(UUID eventId) {
    if (eventId == null) {
      throw new AnalyticsException(AnalyticsException.Kind.INVALID_REQUEST, "eventId is required");
    }
    return eventId;
  }

  public static void requireBatch(List<?> events, int maxBatchSize) {
    if (events == null || events.isEmpty()) {
      throw new AnalyticsException(AnalyticsException.Kind.INVALID_REQUEST, "At least one event is required");
    }
    if (maxBatchSize < 1) {
      throw new AnalyticsException(AnalyticsException.Kind.INVALID_REQUEST, "Batch limit is invalid");
    }
    if (events.size() > maxBatchSize) {
      throw new AnalyticsException(AnalyticsException.Kind.INVALID_REQUEST, "Batch exceeds the configured limit");
    }
  }

  public static void requireQueueCapacity(int unpublished, int incoming, int maxUnpublished) {
    if (unpublished < 0 || incoming < 0 || maxUnpublished < 1) {
      throw new AnalyticsException(AnalyticsException.Kind.INVALID_REQUEST, "Queue bounds are invalid");
    }
    if (unpublished + incoming > maxUnpublished) {
      throw new AnalyticsException(AnalyticsException.Kind.UNAVAILABLE, "Ingest queue is full");
    }
  }

  public static void requirePayloadSize(int bytes, int maxBytes) {
    if (bytes < 0 || maxBytes < 1) {
      throw new AnalyticsException(AnalyticsException.Kind.INVALID_REQUEST, "Payload bounds are invalid");
    }
    if (bytes > maxBytes) {
      throw new AnalyticsException(AnalyticsException.Kind.INVALID_REQUEST, "Event payload is oversized");
    }
  }

  public static TenantId trustedTenant(TenantId identityTenant, String claimedTenant) {
    if (identityTenant == null) {
      throw new AnalyticsException(AnalyticsException.Kind.FORBIDDEN, "Tenant identity is required");
    }
    if (claimedTenant != null && !claimedTenant.isBlank() && !identityTenant.value().equals(claimedTenant)) {
      throw new AnalyticsException(AnalyticsException.Kind.FORBIDDEN, "Tenant does not match the authenticated identity");
    }
    return identityTenant;
  }
}
