package io.github.systemsdesignchallenger.reservations.adapters.in.schedule;

import io.github.systemsdesignchallenger.reservations.application.OutboxRelay;
import io.github.systemsdesignchallenger.reservations.application.ReservationService;
import io.github.systemsdesignchallenger.reservations.config.AppProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.workers", name = "enabled", havingValue = "true", matchIfMissing = true)
public class ReservationWorkers {
  private final ReservationService reservations;
  private final OutboxRelay relay;
  private final AppProperties properties;

  public ReservationWorkers(ReservationService reservations, OutboxRelay relay, AppProperties properties) {
    this.reservations = reservations;
    this.relay = relay;
    this.properties = properties;
  }

  @Scheduled(fixedDelayString = "${app.workers.expiry-delay-ms:1000}")
  public void expireHolds() {
    reservations.expireDue(properties.workers().batchSize());
  }

  @Scheduled(fixedDelayString = "${app.workers.relay-delay-ms:500}")
  public void publishOutbox() {
    relay.publishBatch();
  }
}
