package io.github.systemsdesignchallenger.payment.adapters.in.kafka;

import io.github.systemsdesignchallenger.payment.application.PaymentService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class PaymentEventListener {
  private final PaymentService payments;

  public PaymentEventListener(PaymentService payments) {
    this.payments = payments;
  }

  @KafkaListener(topics = "${app.kafka.topic}", groupId = "${app.kafka.group}")
  public void onEvent(String payload) {
    payments.applyEvent(payload);
  }
}
