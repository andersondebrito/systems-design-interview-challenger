package io.github.systemsdesignchallenger.analytics.application;

import io.github.systemsdesignchallenger.analytics.application.port.AnalyticsStore;
import io.github.systemsdesignchallenger.analytics.application.port.UnitOfWork;
import io.github.systemsdesignchallenger.analytics.config.AppProperties;
import io.github.systemsdesignchallenger.analytics.domain.AnalyticsException;
import io.github.systemsdesignchallenger.analytics.domain.EventTime;
import io.github.systemsdesignchallenger.analytics.domain.EventType;
import io.github.systemsdesignchallenger.analytics.domain.IngestBounds;
import io.github.systemsdesignchallenger.analytics.domain.QueryWindow;
import io.github.systemsdesignchallenger.analytics.domain.TenantId;
import io.github.systemsdesignchallenger.analytics.domain.WindowRules;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import tools.jackson.databind.ObjectMapper;

public final class IngestService {
  private final AnalyticsStore store;
  private final UnitOfWork unitOfWork;
  private final Clock clock;
  private final ObjectMapper mapper;
  private final AnalyticsMetrics metrics;
  private final AppProperties properties;

  public IngestService(
      AnalyticsStore store,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      AnalyticsMetrics metrics,
      AppProperties properties) {
    this.store = store;
    this.unitOfWork = unitOfWork;
    this.clock = clock;
    this.mapper = mapper;
    this.metrics = metrics;
    this.properties = properties;
  }

  public AnalyticsView.AcceptResponse accept(TenantId identityTenant, List<IncomingEvent> events) {
    IngestBounds.requireBatch(events, properties.ingest().maxBatchSize());
    Instant now = clock.instant();
    for (IncomingEvent event : events) {
      validate(identityTenant, event, now);
    }
    return unitOfWork.call(() -> {
      IngestBounds.requireQueueCapacity(
          store.unpublishedCount(), events.size(), properties.ingest().maxUnpublished());
      List<AnalyticsView.AcceptedItem> items = new ArrayList<>();
      int accepted = 0;
      int duplicates = 0;
      for (IncomingEvent event : events) {
        TenantId tenant = IngestBounds.trustedTenant(identityTenant, event.tenant());
        EventType type = EventType.parse(event.eventType());
        boolean inserted = store.insertAccepted(tenant, event.eventId(), type, event.occurredAt(), now);
        if (!inserted) {
          duplicates++;
          items.add(new AnalyticsView.AcceptedItem(event.eventId(), "DUPLICATE"));
          metrics.record("ingest", "duplicate");
          continue;
        }
        AnalyticsEvent payload = new AnalyticsEvent(
            event.eventId(), AnalyticsEvent.SCHEMA_VERSION, tenant.value(), type.name(), event.occurredAt(), now);
        String json = mapper.writeValueAsString(payload);
        IngestBounds.requirePayloadSize(json.length(), properties.ingest().maxPayloadBytes());
        store.insertOutbox(event.eventId(), tenant, tenant.value(), json, now);
        accepted++;
        items.add(new AnalyticsView.AcceptedItem(event.eventId(), "ACCEPTED"));
        metrics.record("ingest", "accepted");
      }
      metrics.setUnpublished(store.unpublishedCount());
      return new AnalyticsView.AcceptResponse(accepted, duplicates, items);
    });
  }

  public AnalyticsView.MetricsResponse metrics(
      TenantId identityTenant, Instant from, Instant to, String bucket, String type) {
    WindowRules.requireBucket(bucket);
    QueryWindow window = QueryWindow.parse(from, to, properties.windows().maxQueryWindow());
    EventType eventType = type == null || type.isBlank() ? null : EventType.parse(type);
    List<AnalyticsView.WindowCount> windows = store.queryAggregates(identityTenant, window.from(), window.to(), eventType)
        .stream()
        .map(row -> new AnalyticsView.WindowCount(
            row.windowStart(), row.windowEnd(), row.eventType().name(), row.eventCount()))
        .toList();
    return new AnalyticsView.MetricsResponse(
        identityTenant.value(), window.from(), window.to(), bucket, eventType == null ? null : eventType.name(), windows);
  }

  public AnalyticsView.RetentionResponse retain() {
    Instant cutoff = clock.instant().minus(properties.ingest().retention());
    int deleted = unitOfWork.call(() -> store.deleteExpired(cutoff));
    metrics.record("retention", "deleted");
    return new AnalyticsView.RetentionResponse(deleted);
  }

  public AnalyticsView.RecomputeResponse recompute(TenantId tenantId, Instant from, Instant to) {
    QueryWindow window = QueryWindow.parse(from, to, properties.windows().maxQueryWindow());
    return unitOfWork.call(() -> {
      store.deleteAggregates(tenantId, window.from(), window.to());
      List<AnalyticsStore.AcceptedEvent> accepted =
          store.acceptedInWindow(tenantId, window.from(), window.to(), 1000);
      int replayed = 0;
      int skippedLate = 0;
      Instant now = clock.instant();
      for (AnalyticsStore.AcceptedEvent event : accepted) {
        Instant start = WindowRules.windowStart(event.occurredAt(), properties.windows().width());
        Instant end = start.plus(properties.windows().width());
        store.incrementAggregate(event.tenantId(), event.eventType(), start, end, now);
        replayed++;
      }
      metrics.record("recompute", "applied");
      return new AnalyticsView.RecomputeResponse(replayed, skippedLate);
    });
  }

  public AnalyticsView.DiagnosticsResponse diagnostics() {
    AnalyticsStore.Diagnostics diagnostics = store.diagnostics();
    metrics.setUnpublished(diagnostics.unpublished());
    return new AnalyticsView.DiagnosticsResponse(
        diagnostics.unpublished(), diagnostics.lateEvents(), diagnostics.deadLetters(), diagnostics.inboxRows());
  }

  private void validate(TenantId identityTenant, IncomingEvent event, Instant now) {
    if (event == null) {
      throw new AnalyticsException(AnalyticsException.Kind.INVALID_REQUEST, "Event is required");
    }
    IngestBounds.requireEventId(event.eventId());
    IngestBounds.trustedTenant(identityTenant, event.tenant());
    EventType.parse(event.eventType());
    EventTime.rejectSkew(
        event.occurredAt(), now, properties.ingest().futureSkew(), properties.ingest().retention());
  }

  public record IncomingEvent(UUID eventId, String tenant, String eventType, Instant occurredAt) {}
}
