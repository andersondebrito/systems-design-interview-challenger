package io.github.systemsdesignchallenger.checkout.adapters.in.schedule;

import io.github.systemsdesignchallenger.checkout.application.OutboxRelay;
import io.github.systemsdesignchallenger.checkout.application.SagaOrchestrator;
import io.github.systemsdesignchallenger.checkout.config.AppProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.workers", name = "enabled", havingValue = "true", matchIfMissing = true)
public class CheckoutWorkers {
  private final OutboxRelay relay;
  private final SagaOrchestrator saga;
  private final AppProperties properties;

  public CheckoutWorkers(OutboxRelay relay, SagaOrchestrator saga, AppProperties properties) {
    this.relay = relay;
    this.saga = saga;
    this.properties = properties;
  }

  @Scheduled(fixedDelayString = "${app.workers.relay-delay-ms:500}")
  public void publishOutbox() {
    relay.publishBatch();
  }

  @Scheduled(fixedDelayString = "${app.workers.saga-delay-ms:500}")
  public void advanceSaga() {
    saga.advanceDue(properties.workers().batchSize());
  }
}
