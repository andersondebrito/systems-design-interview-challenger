package io.github.systemsdesignchallenger.notifications.adapters.in.kafka;

import io.github.systemsdesignchallenger.notifications.application.DeliveryService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class NotificationEventListener {
  private final DeliveryService deliveries;

  public NotificationEventListener(DeliveryService deliveries) {
    this.deliveries = deliveries;
  }

  @KafkaListener(topics = "${app.kafka.topic}", groupId = "${app.kafka.group}")
  public void onEvent(String payload) {
    deliveries.apply(payload);
  }
}
