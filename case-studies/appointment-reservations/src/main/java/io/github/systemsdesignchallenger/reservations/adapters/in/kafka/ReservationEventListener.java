package io.github.systemsdesignchallenger.reservations.adapters.in.kafka;

import io.github.systemsdesignchallenger.reservations.application.ProjectionService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class ReservationEventListener {
  private final ProjectionService projections;

  public ReservationEventListener(ProjectionService projections) {
    this.projections = projections;
  }

  @KafkaListener(topics = "${app.kafka.topic}", groupId = "${app.kafka.group}")
  public void onEvent(String payload) {
    projections.apply(payload);
  }
}
