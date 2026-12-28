package io.github.systemsdesignchallenger.messaging.application;

import io.github.systemsdesignchallenger.messaging.domain.MessageEvent;
import java.time.Clock;
import tools.jackson.databind.ObjectMapper;

public final class ProjectionService {
  private final MessagingStore store;
  private final UnitOfWork unitOfWork;
  private final Clock clock;
  private final ObjectMapper mapper;
  private final MessagingMetrics metrics;

  public ProjectionService(
      MessagingStore store, UnitOfWork unitOfWork, Clock clock, ObjectMapper mapper, MessagingMetrics metrics) {
    this.store = store;
    this.unitOfWork = unitOfWork;
    this.clock = clock;
    this.mapper = mapper;
    this.metrics = metrics;
  }

  public void apply(String payload) {
    MessageEvent event = mapper.readValue(payload, MessageEvent.class);
    if (event.eventVersion() != MessageEvent.VERSION || !MessageEvent.PERSISTED.equals(event.eventType())) {
      metrics.record("projection", "ignored");
      return;
    }
    unitOfWork.call(() -> {
      if (store.inboxContains(event.eventId())) {
        metrics.record("projection", "duplicate");
        return null;
      }
      if (!store.projected(event.messageId())) {
        store.insertProjection(event.messageId(), event.conversationId(), event.sequence(), clock.instant());
      }
      store.insertInbox(event.eventId(), clock.instant());
      metrics.record("projection", "applied");
      return null;
    });
  }
}
