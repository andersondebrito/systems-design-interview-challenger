package io.github.systemsdesignchallenger.analytics.adapters.in.schedule;

import io.github.systemsdesignchallenger.analytics.application.OutboxRelay;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.workers", name = "enabled", havingValue = "true", matchIfMissing = true)
public class AnalyticsWorkers {
  private final OutboxRelay relay;

  public AnalyticsWorkers(OutboxRelay relay) {
    this.relay = relay;
  }

  @Scheduled(fixedDelayString = "${app.workers.relay-delay-ms:500}")
  public void publishOutbox() {
    relay.publishBatch();
  }
}
