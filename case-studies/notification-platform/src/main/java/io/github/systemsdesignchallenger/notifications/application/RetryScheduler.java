package io.github.systemsdesignchallenger.notifications.application;

import io.github.systemsdesignchallenger.notifications.domain.Notification;
import io.github.systemsdesignchallenger.notifications.domain.NotificationEvent;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import tools.jackson.databind.ObjectMapper;

public final class RetryScheduler {
  private final NotificationStore store;
  private final UnitOfWork unitOfWork;
  private final Clock clock;
  private final ObjectMapper mapper;
  private final NotificationMetrics metrics;
  private final int batchSize;

  public RetryScheduler(
      NotificationStore store,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      NotificationMetrics metrics,
      int batchSize) {
    this.store = store;
    this.unitOfWork = unitOfWork;
    this.clock = clock;
    this.mapper = mapper;
    this.metrics = metrics;
    this.batchSize = batchSize;
  }

  public int publishDue() {
    Instant now = clock.instant();
    return unitOfWork.call(() -> {
      int published = 0;
      for (Notification due : store.claimDueRetries(now, batchSize)) {
        NotificationEvent event = new NotificationEvent(
            UUID.randomUUID(),
            NotificationEvent.RETRY_DUE,
            NotificationEvent.VERSION,
            now,
            due.correlationId(),
            due.id(),
            due.recipient().value(),
            due.status().name());
        store.insertOutbox(event, write(event));
        published++;
        metrics.record("retry_schedule", "due");
      }
      return published;
    });
  }

  private String write(Object value) {
    try {
      return mapper.writeValueAsString(value);
    } catch (Exception ex) {
      throw new IllegalStateException("JSON serialization failed", ex);
    }
  }
}
