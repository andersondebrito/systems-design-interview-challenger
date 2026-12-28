package io.github.systemsdesignchallenger.notifications.adapters.in.schedule;

import io.github.systemsdesignchallenger.notifications.application.DeliveryService;
import io.github.systemsdesignchallenger.notifications.application.OutboxRelay;
import io.github.systemsdesignchallenger.notifications.application.RetryScheduler;
import io.github.systemsdesignchallenger.notifications.config.AppProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.workers", name = "enabled", havingValue = "true", matchIfMissing = true)
public class NotificationWorkers {
  private final OutboxRelay relay;
  private final RetryScheduler retries;
  private final DeliveryService deliveries;
  private final AppProperties properties;

  public NotificationWorkers(
      OutboxRelay relay, RetryScheduler retries, DeliveryService deliveries, AppProperties properties) {
    this.relay = relay;
    this.retries = retries;
    this.deliveries = deliveries;
    this.properties = properties;
  }

  @Scheduled(fixedDelayString = "${app.workers.relay-delay-ms:500}")
  public void publishOutbox() {
    relay.publishBatch();
  }

  @Scheduled(fixedDelayString = "${app.workers.retry-delay-ms:500}")
  public void publishDueRetries() {
    retries.publishDue();
  }

  @Scheduled(fixedDelayString = "${app.workers.recover-delay-ms:1000}")
  public void recoverStale() {
    deliveries.recoverStale(properties.workers().batchSize());
  }
}
