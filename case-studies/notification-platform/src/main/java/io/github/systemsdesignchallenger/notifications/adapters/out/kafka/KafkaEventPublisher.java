package io.github.systemsdesignchallenger.notifications.adapters.out.kafka;

import io.github.systemsdesignchallenger.notifications.application.EventPublisher;
import java.util.concurrent.TimeUnit;
import org.springframework.kafka.core.KafkaTemplate;

public final class KafkaEventPublisher implements EventPublisher {
  private final KafkaTemplate<String, String> kafka;
  private final String topic;

  public KafkaEventPublisher(KafkaTemplate<String, String> kafka, String topic) {
    this.kafka = kafka;
    this.topic = topic;
  }

  @Override
  public void publish(String key, String payload) {
    try {
      kafka.send(topic, key, payload).get(5, TimeUnit.SECONDS);
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Kafka publish interrupted", ex);
    } catch (Exception ex) {
      throw new IllegalStateException("Kafka publish failed", ex);
    }
  }
}
