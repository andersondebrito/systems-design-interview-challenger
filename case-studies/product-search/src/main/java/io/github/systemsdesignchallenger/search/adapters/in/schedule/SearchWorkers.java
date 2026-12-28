package io.github.systemsdesignchallenger.search.adapters.in.schedule;

import io.github.systemsdesignchallenger.search.application.OutboxRelay;
import io.github.systemsdesignchallenger.search.application.ProductIndex;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.workers", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SearchWorkers {
  private static final Logger log = LoggerFactory.getLogger(SearchWorkers.class);

  private final OutboxRelay relay;
  private final ProductIndex index;

  public SearchWorkers(OutboxRelay relay, ProductIndex index) {
    this.relay = relay;
    this.index = index;
  }

  @Scheduled(fixedDelayString = "${app.workers.relay-delay-ms:400}")
  public void publishOutbox() {
    try {
      index.ensureAlias();
      relay.publishBatch();
    } catch (RuntimeException ex) {
      log.warn("Outbox relay skipped because a dependency was unavailable");
    }
  }
}
