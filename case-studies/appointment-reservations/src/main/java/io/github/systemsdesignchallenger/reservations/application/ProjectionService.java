package io.github.systemsdesignchallenger.reservations.application;

import io.github.systemsdesignchallenger.reservations.domain.ReservationEvent;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.ObjectMapper;

public final class ProjectionService {
  private static final Logger log = LoggerFactory.getLogger(ProjectionService.class);

  private final ReservationStore store;
  private final UnitOfWork unitOfWork;
  private final Clock clock;
  private final ObjectMapper mapper;
  private final ReservationMetrics metrics;

  public ProjectionService(
      ReservationStore store,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      ReservationMetrics metrics) {
    this.store = store;
    this.unitOfWork = unitOfWork;
    this.clock = clock;
    this.mapper = mapper;
    this.metrics = metrics;
  }

  public boolean apply(String payload) {
    ReservationEvent event = read(payload);
    Instant now = clock.instant();
    return unitOfWork.call(() -> {
      if (!store.insertInbox(event.eventId(), now)) {
        metrics.record("project", "duplicate");
        return false;
      }
      String status = switch (event.status()) {
        case "HELD" -> "HELD";
        case "CONFIRMED" -> "CONFIRMED";
        default -> "AVAILABLE";
      };
      store.upsertProjection(
          event.slotId(),
          "AVAILABLE".equals(status) ? null : event.reservationId(),
          status,
          event.eventId(),
          now);
      metrics.record("project", "applied");
      log.info("Projected event type={} slot={}", event.eventType(), event.slotId());
      return true;
    });
  }

  private ReservationEvent read(String payload) {
    try {
      return mapper.readValue(payload, ReservationEvent.class);
    } catch (Exception ex) {
      throw new IllegalArgumentException("Event payload is invalid", ex);
    }
  }
}
