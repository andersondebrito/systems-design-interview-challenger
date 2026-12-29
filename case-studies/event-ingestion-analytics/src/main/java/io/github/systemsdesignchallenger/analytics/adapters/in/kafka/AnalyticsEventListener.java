package io.github.systemsdesignchallenger.analytics.adapters.in.kafka;

import io.github.systemsdesignchallenger.analytics.application.AggregationConsumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.workers", name = "enabled", havingValue = "true", matchIfMissing = true)
public class AnalyticsEventListener {
  private final AggregationConsumer consumer;

  public AnalyticsEventListener(AggregationConsumer consumer) {
    this.consumer = consumer;
  }

  @KafkaListener(topics = "${app.kafka.topic}", groupId = "${app.kafka.group}")
  public void onEvent(ConsumerRecord<String, String> record, Acknowledgment acknowledgment) {
    consumer.applyEvent(record.value(), record.partition());
    acknowledgment.acknowledge();
  }
}
