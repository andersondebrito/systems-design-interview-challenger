package io.github.systemsdesignchallenger.video.application;

import io.github.systemsdesignchallenger.video.domain.AssetEvent;
import io.github.systemsdesignchallenger.video.domain.AssetLifecycle;
import io.github.systemsdesignchallenger.video.domain.AssetStatus;
import io.github.systemsdesignchallenger.video.domain.ObjectKey;
import io.github.systemsdesignchallenger.video.domain.VideoException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class TranscodeService {
  private static final Logger log = LoggerFactory.getLogger(TranscodeService.class);

  private final AssetStore store;
  private final ObjectStore objects;
  private final UnitOfWork unitOfWork;
  private final Clock clock;
  private final VideoMetrics metrics;
  private final TranscodeSwitch transcodeSwitch;
  private final int maxAttempts;

  public TranscodeService(
      AssetStore store,
      ObjectStore objects,
      UnitOfWork unitOfWork,
      Clock clock,
      VideoMetrics metrics,
      TranscodeSwitch transcodeSwitch,
      int maxAttempts) {
    this.store = store;
    this.objects = objects;
    this.unitOfWork = unitOfWork;
    this.clock = clock;
    this.metrics = metrics;
    this.transcodeSwitch = transcodeSwitch;
    this.maxAttempts = maxAttempts;
  }

  public void process(UUID assetId) {
    unitOfWork.call(() -> {
      AssetRecord asset = store.lock(assetId).orElse(null);
      if (asset == null || asset.status() == AssetStatus.DELETED) {
        metrics.record("transcode", "ignored");
        return null;
      }
      if (store.alreadyProcessed(asset.id(), asset.version()) || asset.status() == AssetStatus.READY) {
        metrics.record("transcode", "duplicate");
        return null;
      }
      if (asset.status() != AssetStatus.PROCESSING && asset.status() != AssetStatus.FAILED) {
        metrics.record("transcode", "ignored");
        return null;
      }
      Instant now = clock.instant();
      int attempts = asset.attemptCount() + 1;
      try {
        if (transcodeSwitch.consumeFailure()) {
          throw new VideoException(VideoException.Kind.UNAVAILABLE, "Simulated transcoder failed");
        }
        ObjectKey manifestKey = ObjectKey.manifest(asset.ownerId(), asset.id());
        String manifest = """
            {"assetId":"%s","transcoder":"simulated","label":"mock","renditions":["source"],"note":"No FFmpeg run. This manifest is generated metadata only."}
            """.formatted(asset.id()).trim();
        objects.put(manifestKey, manifest.getBytes(StandardCharsets.UTF_8), "application/json");
        AssetStatus ready = AssetLifecycle.markReady(asset.status());
        AssetRecord updated = new AssetRecord(
            asset.id(),
            asset.ownerId(),
            asset.title(),
            asset.contentType(),
            asset.declaredSizeBytes(),
            asset.objectKey(),
            manifestKey,
            ready,
            asset.version(),
            attempts,
            null,
            asset.uploadExpiresAt(),
            asset.createdAt(),
            now);
        store.update(updated);
        store.markProcessed(asset.id(), asset.version(), now);
        store.insertOutbox(new OutboxEvent(
            UUID.randomUUID(),
            asset.id(),
            AssetEvent.READY,
            AssetEvent.VERSION,
            "{\"assetId\":\"" + asset.id() + "\",\"transcoder\":\"simulated\"}",
            now));
        metrics.record("transcode", "ready");
        log.info("Simulated transcode finished assetId={} status={}", asset.id(), ready);
      } catch (RuntimeException ex) {
        AssetStatus failed = attempts >= maxAttempts ? AssetLifecycle.markFailed(AssetStatus.PROCESSING) : AssetStatus.PROCESSING;
        AssetRecord updated = new AssetRecord(
            asset.id(),
            asset.ownerId(),
            asset.title(),
            asset.contentType(),
            asset.declaredSizeBytes(),
            asset.objectKey(),
            asset.manifestKey(),
            failed,
            asset.version(),
            attempts,
            "simulated-transcoder-failed",
            asset.uploadExpiresAt(),
            asset.createdAt(),
            now);
        store.update(updated);
        if (failed == AssetStatus.FAILED) {
          store.insertOutbox(new OutboxEvent(
              UUID.randomUUID(),
              asset.id(),
              AssetEvent.FAILED,
              AssetEvent.VERSION,
              "{\"assetId\":\"" + asset.id() + "\",\"transcoder\":\"simulated\"}",
              now));
        }
        metrics.record("transcode", failed == AssetStatus.FAILED ? "failed" : "retry");
        log.warn("Simulated transcode failed assetId={} attempts={}", asset.id(), attempts);
      }
      return null;
    });
  }
}
