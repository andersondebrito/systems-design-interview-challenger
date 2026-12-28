package io.github.systemsdesignchallenger.search.application;

import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class OutboxRelay {
  private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

  private final CatalogStore store;
  private final UnitOfWork unitOfWork;
  private final EventPublisher publisher;
  private final Clock clock;
  private final SearchMetrics metrics;
  private final int batchSize;

  public OutboxRelay(
      CatalogStore store,
      UnitOfWork unitOfWork,
      EventPublisher publisher,
      Clock clock,
      SearchMetrics metrics,
      int batchSize) {
    this.store = store;
    this.unitOfWork = unitOfWork;
    this.publisher = publisher;
    this.clock = clock;
    this.metrics = metrics;
    this.batchSize = batchSize;
  }

  public int publishBatch() {
    var claimed = unitOfWork.call(() -> store.claimUnpublished(batchSize));
    int published = 0;
    for (CatalogStore.OutboxRecord event : claimed) {
      try {
        publisher.publish(event.partitionKey(), event.payload());
        unitOfWork.call(() -> {
          store.markPublished(event.eventId(), clock.instant());
          return null;
        });
        published++;
        metrics.record("relay", "published");
      } catch (RuntimeException ex) {
        metrics.record("relay", "retry");
        log.warn("Outbox publish failed event={}", event.eventId());
        break;
      }
    }
    return published;
  }
}
