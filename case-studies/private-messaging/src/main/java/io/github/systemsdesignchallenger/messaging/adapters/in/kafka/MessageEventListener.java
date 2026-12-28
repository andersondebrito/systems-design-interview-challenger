package io.github.systemsdesignchallenger.messaging.adapters.in.kafka;

import io.github.systemsdesignchallenger.messaging.application.ProjectionService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class MessageEventListener {
  private final ProjectionService projections;

  public MessageEventListener(ProjectionService projections) {
    this.projections = projections;
  }

  @KafkaListener(topics = "${app.kafka.topic}", groupId = "${app.kafka.group}")
  public void onEvent(String payload) {
    projections.apply(payload);
  }
}
