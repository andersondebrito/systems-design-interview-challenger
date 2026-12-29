package io.github.systemsdesignchallenger.recruitment.adapters.in.kafka;

import io.github.systemsdesignchallenger.recruitment.application.NotificationConsumer;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class RecruitmentEventListener {
  private final NotificationConsumer consumer;

  public RecruitmentEventListener(NotificationConsumer consumer) {
    this.consumer = consumer;
  }

  @KafkaListener(topics = "${app.kafka.topic}", groupId = "${app.kafka.group}")
  public void onEvent(String payload) {
    consumer.applyEvent(payload);
  }
}
