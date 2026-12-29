package io.github.systemsdesignchallenger.checkout.adapters.in.kafka;

import io.github.systemsdesignchallenger.checkout.application.SagaOrchestrator;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class CheckoutEventListener {
  private final SagaOrchestrator saga;

  public CheckoutEventListener(SagaOrchestrator saga) {
    this.saga = saga;
  }

  @KafkaListener(topics = "${app.kafka.topic}", groupId = "${app.kafka.group}")
  public void onEvent(String payload) {
    saga.applyEvent(payload);
  }
}
