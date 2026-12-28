package io.github.systemsdesignchallenger.notifications.application;

import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class OutboxRelay {
  private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

  private final NotificationStore store;
  private final UnitOfWork unitOfWork;
  private final EventPublisher publisher;
  private final Clock clock;
  private final RelayCrashSwitch crashSwitch;
  private final NotificationMetrics metrics;
  private final int batchSize;

  public OutboxRelay(
      NotificationStore store,
      UnitOfWork unitOfWork,
      EventPublisher publisher,
      Clock clock,
      RelayCrashSwitch crashSwitch,
      NotificationMetrics metrics,
      int batchSize) {
    this.store = store;
    this.unitOfWork = unitOfWork;
    this.publisher = publisher;
    this.clock = clock;
    this.crashSwitch = crashSwitch;
    this.metrics = metrics;
    this.batchSize = batchSize;
  }

  public int publishBatch() {
    var claimed = unitOfWork.call(() -> store.claimUnpublished(batchSize));
    int published = 0;
    for (NotificationStore.OutboxRecord event : claimed) {
      try {
        publisher.publish(event.partitionKey(), event.payload());
        if (crashSwitch.consume()) {
          throw new IllegalStateException("Injected crash after publish before mark");
        }
        unitOfWork.call(() -> {
          store.markPublished(event.eventId(), clock.instant());
          return null;
        });
        published++;
        metrics.record("relay", "published");
      } catch (RuntimeException ex) {
        unitOfWork.call(() -> {
          store.markPublishFailed(event.eventId(), trim(ex.getMessage()));
          return null;
        });
        metrics.record("relay", "retry");
        log.warn("Outbox publish failed event={}", event.eventId());
        break;
      }
    }
    return published;
  }

  private static String trim(String message) {
    if (message == null) {
      return "publish failed";
    }
    return message.length() <= 256 ? message : message.substring(0, 256);
  }
}
