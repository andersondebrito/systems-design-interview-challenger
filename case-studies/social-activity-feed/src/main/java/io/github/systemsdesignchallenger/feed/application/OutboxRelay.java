package io.github.systemsdesignchallenger.feed.application;

import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class OutboxRelay {
  private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

  private final FeedStore store;
  private final UnitOfWork unitOfWork;
  private final EventPublisher publisher;
  private final Clock clock;
  private final FeedMetrics metrics;
  private final int batchSize;

  public OutboxRelay(
      FeedStore store,
      UnitOfWork unitOfWork,
      EventPublisher publisher,
      Clock clock,
      FeedMetrics metrics,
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
    for (FeedStore.OutboxRecord event : claimed) {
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
