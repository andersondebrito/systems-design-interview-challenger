package io.github.systemsdesignchallenger.payment.adapters.in.schedule;

import io.github.systemsdesignchallenger.payment.application.OutboxRelay;
import io.github.systemsdesignchallenger.payment.application.PaymentService;
import io.github.systemsdesignchallenger.payment.config.AppProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.workers", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PaymentWorkers {
  private final OutboxRelay relay;
  private final PaymentService payments;
  private final AppProperties properties;

  public PaymentWorkers(OutboxRelay relay, PaymentService payments, AppProperties properties) {
    this.relay = relay;
    this.payments = payments;
    this.properties = properties;
  }

  @Scheduled(fixedDelayString = "${app.workers.relay-delay-ms:500}")
  public void publishOutbox() {
    relay.publishBatch();
  }

  @Scheduled(fixedDelayString = "${app.workers.reconcile-delay-ms:1000}")
  public void reconcileUnknown() {
    payments.reconcileDue(properties.workers().batchSize());
  }
}
