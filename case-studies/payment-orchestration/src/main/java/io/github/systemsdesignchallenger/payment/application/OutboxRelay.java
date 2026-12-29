package io.github.systemsdesignchallenger.payment.application;

import io.github.systemsdesignchallenger.payment.application.port.EventPublisher;
import io.github.systemsdesignchallenger.payment.application.port.PaymentStore;
import io.github.systemsdesignchallenger.payment.application.port.UnitOfWork;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class OutboxRelay {
  private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

  private final PaymentStore store;
  private final UnitOfWork unitOfWork;
  private final EventPublisher publisher;
  private final Clock clock;
  private final RelayCrashSwitch crashSwitch;
  private final PaymentMetrics metrics;
  private final int batchSize;

  public OutboxRelay(
      PaymentStore store,
      UnitOfWork unitOfWork,
      EventPublisher publisher,
      Clock clock,
      RelayCrashSwitch crashSwitch,
      PaymentMetrics metrics,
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
    for (PaymentStore.OutboxRow event : claimed) {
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
