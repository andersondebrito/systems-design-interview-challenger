package io.github.systemsdesignchallenger.analytics.application;

import io.github.systemsdesignchallenger.analytics.application.port.AnalyticsStore;
import io.github.systemsdesignchallenger.analytics.application.port.UnitOfWork;
import io.github.systemsdesignchallenger.analytics.config.AppProperties;
import io.github.systemsdesignchallenger.analytics.domain.EventTime;
import io.github.systemsdesignchallenger.analytics.domain.EventType;
import io.github.systemsdesignchallenger.analytics.domain.IngestBounds;
import io.github.systemsdesignchallenger.analytics.domain.TenantId;
import io.github.systemsdesignchallenger.analytics.domain.WindowRules;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

public final class AggregationConsumer {
  private final AnalyticsStore store;
  private final UnitOfWork unitOfWork;
  private final Clock clock;
  private final ObjectMapper mapper;
  private final AnalyticsMetrics metrics;
  private final ConsumerCrashSwitch crashSwitch;
  private final AppProperties properties;

  public AggregationConsumer(
      AnalyticsStore store,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      AnalyticsMetrics metrics,
      ConsumerCrashSwitch crashSwitch,
      AppProperties properties) {
    this.store = store;
    this.unitOfWork = unitOfWork;
    this.clock = clock;
    this.mapper = mapper;
    this.metrics = metrics;
    this.crashSwitch = crashSwitch;
    this.properties = properties;
  }

  public ApplyResult applyEvent(String payload, int partitionId) {
    long started = System.nanoTime();
    try {
      IngestBounds.requirePayloadSize(payload == null ? 0 : payload.length(), properties.ingest().maxPayloadBytes());
      Parsed parsed = parse(payload);
      ApplyResult result = unitOfWork.call(() -> applyParsed(parsed, partitionId));
      if (crashSwitch.consumeAfterCommit()) {
        throw new IllegalStateException("Injected crash after commit before ack");
      }
      metrics.recordProcessing(System.nanoTime() - started);
      return result;
    } catch (RuntimeException ex) {
      if (ex instanceof IllegalStateException && ex.getMessage() != null && ex.getMessage().contains("Injected crash")) {
        throw ex;
      }
      if (isPoison(ex)) {
        quarantinePoison(payload, reason(ex));
        metrics.record("consume", "invalid");
        metrics.recordProcessing(System.nanoTime() - started);
        return ApplyResult.INVALID;
      }
      throw ex;
    }
  }

  private ApplyResult applyParsed(Parsed parsed, int partitionId) {
    if (crashSwitch.consumeBeforeCommit()) {
      throw new IllegalStateException("Injected rollback before ack");
    }
    Instant now = clock.instant();
    if (!store.insertInbox(parsed.eventId(), parsed.tenantId(), now, "APPLIED")) {
      metrics.record("consume", "duplicate");
      return ApplyResult.DUPLICATE;
    }
    Instant watermark = store.lockWatermark(partitionId).orElse(null);
    Instant windowStart = WindowRules.windowStart(parsed.occurredAt(), properties.windows().width());
    Instant windowEnd = windowStart.plus(properties.windows().width());
    if (WindowRules.isLate(watermark, windowEnd, properties.windows().allowedLateness())) {
      store.insertLate(
          parsed.eventId(), parsed.tenantId(), parsed.eventType(), parsed.occurredAt(), watermark, now);
      store.upsertWatermark(partitionId, WindowRules.advance(watermark, parsed.occurredAt()), now);
      metrics.record("consume", "late");
      return ApplyResult.LATE;
    }
    store.incrementAggregate(parsed.tenantId(), parsed.eventType(), windowStart, windowEnd, now);
    store.upsertWatermark(partitionId, WindowRules.advance(watermark, parsed.occurredAt()), now);
    metrics.record("consume", "applied");
    return ApplyResult.APPLIED;
  }

  private Parsed parse(String payload) {
    JsonNode node = mapper.readTree(payload);
    if (node.get("eventVersion") == null || node.get("eventVersion").asInt() != AnalyticsEvent.SCHEMA_VERSION) {
      throw new IllegalArgumentException("Unsupported schema version");
    }
    UUID eventId = UUID.fromString(node.get("eventId").asText());
    TenantId tenantId = TenantId.parse(node.get("tenantId").asText());
    EventType eventType = EventType.parse(node.get("eventType").asText());
    Instant occurredAt = Instant.parse(node.get("occurredAt").asText());
    EventTime.rejectSkew(
        occurredAt, clock.instant(), properties.ingest().futureSkew(), properties.ingest().retention());
    return new Parsed(eventId, tenantId, eventType, occurredAt);
  }

  private void quarantinePoison(String payload, String reason) {
    String bounded = payload == null ? "" : payload;
    if (bounded.length() > properties.ingest().maxPayloadBytes()) {
      bounded = bounded.substring(0, properties.ingest().maxPayloadBytes());
    }
    String stored = bounded;
    unitOfWork.call(() -> {
      store.insertDeadLetter(UUID.randomUUID(), stored, reason, clock.instant());
      return null;
    });
  }

  private static boolean isPoison(RuntimeException ex) {
    String name = ex.getClass().getName().toLowerCase();
    String cause = ex.getCause() == null ? "" : ex.getCause().getClass().getName().toLowerCase();
    return ex instanceof IllegalArgumentException
        || ex instanceof java.time.format.DateTimeParseException
        || ex instanceof io.github.systemsdesignchallenger.analytics.domain.AnalyticsException
        || name.contains("jackson")
        || name.contains("json")
        || name.contains("streamread")
        || cause.contains("jackson")
        || cause.contains("json")
        || cause.contains("streamread");
  }

  private static String reason(RuntimeException ex) {
    String message = ex.getMessage() == null ? "invalid" : ex.getMessage();
    return message.length() <= 64 ? message : message.substring(0, 64);
  }

  private record Parsed(UUID eventId, TenantId tenantId, EventType eventType, Instant occurredAt) {}

  public enum ApplyResult {
    APPLIED,
    DUPLICATE,
    LATE,
    INVALID
  }
}
