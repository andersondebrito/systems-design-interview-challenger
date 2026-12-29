package io.github.systemsdesignchallenger.recruitment.application;

import io.github.systemsdesignchallenger.recruitment.application.port.RecruitmentStore;
import io.github.systemsdesignchallenger.recruitment.application.port.UnitOfWork;
import io.github.systemsdesignchallenger.recruitment.domain.RecruitmentEvent;
import io.github.systemsdesignchallenger.recruitment.domain.TenantId;
import java.time.Clock;
import java.util.UUID;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

public final class NotificationConsumer {
  private final RecruitmentStore store;
  private final UnitOfWork unitOfWork;
  private final Clock clock;
  private final ObjectMapper mapper;
  private final RecruitmentMetrics metrics;

  public NotificationConsumer(
      RecruitmentStore store,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      RecruitmentMetrics metrics) {
    this.store = store;
    this.unitOfWork = unitOfWork;
    this.clock = clock;
    this.mapper = mapper;
    this.metrics = metrics;
  }

  public boolean applyEvent(String payload) {
    JsonNode node = mapper.readTree(payload);
    UUID eventId = UUID.fromString(node.get("eventId").asText());
    String type = node.get("eventType").asText();
    return Boolean.TRUE.equals(unitOfWork.call(() -> {
      if (!store.insertInbox(eventId, clock.instant())) {
        metrics.record("consume", "duplicate");
        return false;
      }
      if (RecruitmentEvent.APPLICATION_STATUS_CHANGED.equals(type)) {
        store.insertNotification(
            eventId,
            TenantId.parse(node.get("tenantId").asText()),
            UUID.fromString(node.get("applicationId").asText()),
            node.get("status").asText(),
            clock.instant());
      }
      metrics.record("consume", "applied");
      return true;
    }));
  }
}
