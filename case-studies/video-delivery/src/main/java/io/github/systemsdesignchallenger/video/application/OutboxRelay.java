package io.github.systemsdesignchallenger.video.application;

import io.github.systemsdesignchallenger.video.domain.AssetEvent;
import java.time.Clock;
import java.util.List;

public final class OutboxRelay {
  private final AssetStore store;
  private final TranscodeService transcoder;
  private final UnitOfWork unitOfWork;
  private final Clock clock;
  private final VideoMetrics metrics;
  private final int batchSize;
  private final int maxAttempts;

  public OutboxRelay(
      AssetStore store,
      TranscodeService transcoder,
      UnitOfWork unitOfWork,
      Clock clock,
      VideoMetrics metrics,
      int batchSize,
      int maxAttempts) {
    this.store = store;
    this.transcoder = transcoder;
    this.unitOfWork = unitOfWork;
    this.clock = clock;
    this.metrics = metrics;
    this.batchSize = batchSize;
    this.maxAttempts = maxAttempts;
  }

  public int publishBatch() {
    List<OutboxEvent> batch = unitOfWork.call(() -> store.unpublished(batchSize));
    int published = 0;
    for (OutboxEvent event : batch) {
      if (AssetEvent.UPLOAD_COMPLETED.equals(event.eventType())) {
        transcoder.process(event.assetId());
        var current = store.find(event.assetId());
        if (current.isPresent()
            && current.get().status() == io.github.systemsdesignchallenger.video.domain.AssetStatus.PROCESSING
            && current.get().attemptCount() < maxAttempts) {
          metrics.record("relay", "retry");
          continue;
        }
      }
      unitOfWork.call(() -> {
        store.markPublished(event.eventId(), clock.instant());
        return null;
      });
      published++;
      metrics.record("relay", "published");
    }
    return published;
  }
}
