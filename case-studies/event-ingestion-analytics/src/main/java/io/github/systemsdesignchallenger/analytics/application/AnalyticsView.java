package io.github.systemsdesignchallenger.analytics.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class AnalyticsView {
  private AnalyticsView() {}

  public record AcceptResponse(int accepted, int duplicates, List<AcceptedItem> events) {}

  public record AcceptedItem(UUID eventId, String status) {}

  public record MetricsResponse(
      String tenantId, Instant from, Instant to, String bucket, String type, List<WindowCount> windows) {}

  public record WindowCount(Instant windowStart, Instant windowEnd, String eventType, long count) {}

  public record RetentionResponse(int deletedRows) {}

  public record RecomputeResponse(int replayed, int skippedLate) {}

  public record DiagnosticsResponse(int unpublished, int lateEvents, int deadLetters, int inboxRows) {}
}
