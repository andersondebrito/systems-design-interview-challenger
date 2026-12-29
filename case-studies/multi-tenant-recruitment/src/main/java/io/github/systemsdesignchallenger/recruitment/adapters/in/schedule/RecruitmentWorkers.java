package io.github.systemsdesignchallenger.recruitment.adapters.in.schedule;

import io.github.systemsdesignchallenger.recruitment.application.OutboxRelay;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.workers", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RecruitmentWorkers {
  private final OutboxRelay relay;

  public RecruitmentWorkers(OutboxRelay relay) {
    this.relay = relay;
  }

  @Scheduled(fixedDelayString = "${app.workers.relay-delay-ms:500}")
  public void publishOutbox() {
    relay.publishBatch();
  }
}
