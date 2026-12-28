package io.github.systemsdesignchallenger.feed.adapters.in.schedule;

import io.github.systemsdesignchallenger.feed.application.FanoutService;
import io.github.systemsdesignchallenger.feed.application.OutboxRelay;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.workers", name = "enabled", havingValue = "true", matchIfMissing = true)
public class FeedWorkers {
  private final OutboxRelay relay;
  private final FanoutService fanout;

  public FeedWorkers(OutboxRelay relay, FanoutService fanout) {
    this.relay = relay;
    this.fanout = fanout;
  }

  @Scheduled(fixedDelayString = "${app.workers.relay-delay-ms:400}")
  public void publishOutbox() {
    relay.publishBatch();
  }

  @Scheduled(fixedDelayString = "${app.workers.fanout-delay-ms:400}")
  public void fanout() {
    fanout.processJobs(10);
  }
}
