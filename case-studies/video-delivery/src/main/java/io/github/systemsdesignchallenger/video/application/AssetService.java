package io.github.systemsdesignchallenger.video.application;

import io.github.systemsdesignchallenger.video.domain.AssetEvent;
import io.github.systemsdesignchallenger.video.domain.AssetLifecycle;
import io.github.systemsdesignchallenger.video.domain.AssetStatus;
import io.github.systemsdesignchallenger.video.domain.AssetTitle;
import io.github.systemsdesignchallenger.video.domain.ByteSize;
import io.github.systemsdesignchallenger.video.domain.IdempotencyKey;
import io.github.systemsdesignchallenger.video.domain.MediaType;
import io.github.systemsdesignchallenger.video.domain.Mp4Header;
import io.github.systemsdesignchallenger.video.domain.ObjectKey;
import io.github.systemsdesignchallenger.video.domain.OwnerId;
import io.github.systemsdesignchallenger.video.domain.PlaybackGrant;
import io.github.systemsdesignchallenger.video.domain.RequestFingerprint;
import io.github.systemsdesignchallenger.video.domain.VideoException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

public final class AssetService {
  private static final Logger log = LoggerFactory.getLogger(AssetService.class);

  private final AssetStore store;
  private final ObjectStore objects;
  private final UnitOfWork unitOfWork;
  private final Clock clock;
  private final VideoMetrics metrics;
  private final int maxBytes;
  private final Duration sessionTtl;
  private final Duration putTtl;
  private final Duration playbackTtl;

  public AssetService(
      AssetStore store,
      ObjectStore objects,
      UnitOfWork unitOfWork,
      Clock clock,
      VideoMetrics metrics,
      int maxBytes,
      Duration sessionTtl,
      Duration putTtl,
      Duration playbackTtl) {
    this.store = store;
    this.objects = objects;
    this.unitOfWork = unitOfWork;
    this.clock = clock;
    this.metrics = metrics;
    this.maxBytes = maxBytes;
    this.sessionTtl = sessionTtl;
    this.putTtl = putTtl;
    this.playbackTtl = playbackTtl;
  }

  public UploadSession create(OwnerId owner, IdempotencyKey key, String title, String contentType, int sizeBytes) {
    AssetTitle parsedTitle = new AssetTitle(title);
    MediaType type = new MediaType(contentType);
    ByteSize size = new ByteSize(sizeBytes);
    size.requireAtMost(maxBytes);
    String hash = RequestFingerprint.sha256(parsedTitle.value() + "|" + type.value() + "|" + size.value());
    return unitOfWork.call(() -> {
      var existing = store.findIdempotency(owner, key.value());
      if (existing.isPresent()) {
        if (!existing.get().requestHash().equals(hash)) {
          throw new VideoException(VideoException.Kind.IDEMPOTENCY_CONFLICT, "Idempotency-Key was reused with different content");
        }
        AssetRecord replay = requireOwned(existing.get().assetId(), owner);
        return sessionOf(replay);
      }
      Instant now = clock.instant();
      UUID id = UUID.randomUUID();
      ObjectKey objectKey = ObjectKey.source(owner, id);
      AssetRecord asset = new AssetRecord(
          id,
          owner,
          parsedTitle.value(),
          type.value(),
          size.value(),
          objectKey,
          null,
          AssetStatus.PENDING_UPLOAD,
          0,
          0,
          null,
          now.plus(sessionTtl),
          now,
          now);
      store.insert(asset);
      store.insertIdempotency(owner, key.value(), hash, id, now);
      metrics.record("create", "accepted");
      log.info("Created upload session assetId={} status={}", id, asset.status());
      return sessionOf(asset);
    });
  }

  public AssetView complete(OwnerId owner, UUID assetId) {
    return unitOfWork.call(() -> {
      AssetRecord asset = lockOwned(assetId, owner);
      if (clock.instant().isAfter(asset.uploadExpiresAt()) && asset.status() == AssetStatus.PENDING_UPLOAD) {
        throw new VideoException(VideoException.Kind.CONFLICT, "Upload session expired");
      }
      AssetStatus next = AssetLifecycle.complete(asset.status());
      if (next == asset.status()) {
        metrics.record("complete", "replay");
        return view(asset);
      }
      ObjectHead head = objects.head(asset.objectKey());
      if (!asset.objectKey().value().equals(head.key())) {
        throw new VideoException(VideoException.Kind.INVALID_REQUEST, "Uploaded object key does not match the session");
      }
      ByteSize uploaded = new ByteSize(Math.toIntExact(head.sizeBytes()));
      uploaded.requireAtMost(maxBytes);
      if (uploaded.value() != asset.declaredSizeBytes()) {
        throw new VideoException(VideoException.Kind.INVALID_REQUEST, "Uploaded size does not match the declared size");
      }
      new MediaType(head.contentType());
      Mp4Header.requireFtyp(head.prefix());
      Instant now = clock.instant();
      AssetRecord updated = copy(asset, next, asset.version() + 1, asset.attemptCount(), null, asset.manifestKey(), now);
      store.update(updated);
      store.insertOutbox(event(updated, AssetEvent.UPLOAD_COMPLETED, now));
      metrics.record("complete", "accepted");
      log.info("Completed upload assetId={} status={}", assetId, updated.status());
      return view(updated);
    });
  }

  public AssetView get(OwnerId owner, UUID assetId) {
    return view(requireOwned(assetId, owner));
  }

  public PlaybackView playback(OwnerId owner, UUID assetId) {
    AssetRecord asset = requireOwned(assetId, owner);
    AssetLifecycle.requirePlayback(asset.status());
    PlaybackGrant grant = PlaybackGrant.issue(asset.id(), clock.instant(), playbackTtl);
    grant.requireAsset(assetId);
    SignedUrl signed = objects.presignGet(asset.objectKey(), playbackTtl);
    metrics.record("playback", "issued");
    log.info("Issued playback grant assetId={} expiresAt={}", assetId, grant.expiresAt());
    return new PlaybackView(
        asset.id(),
        signed.url(),
        grant.expiresAt(),
        "Playback URLs expire after the configured TTL. The object store enforces the signature lifetime.");
  }

  public AssetView delete(OwnerId owner, UUID assetId) {
    return unitOfWork.call(() -> {
      AssetRecord asset = lockOwned(assetId, owner);
      AssetStatus next = AssetLifecycle.delete(asset.status());
      if (asset.status() == AssetStatus.DELETED) {
        metrics.record("delete", "replay");
        return view(asset);
      }
      Instant now = clock.instant();
      AssetRecord updated = copy(asset, next, asset.version() + 1, asset.attemptCount(), asset.lastError(), asset.manifestKey(), now);
      store.update(updated);
      store.insertOutbox(event(updated, AssetEvent.DELETED, now));
      objects.delete(asset.objectKey());
      if (asset.manifestKey() != null) {
        objects.delete(asset.manifestKey());
      }
      metrics.record("delete", "accepted");
      log.info("Deleted assetId={}", assetId);
      return view(updated);
    });
  }

  public AssetView retry(UUID assetId) {
    return unitOfWork.call(() -> {
      AssetRecord asset = store.lock(assetId)
          .orElseThrow(() -> new VideoException(VideoException.Kind.NOT_FOUND, "Asset was not found"));
      AssetStatus next = AssetLifecycle.retry(asset.status());
      if (next == asset.status()) {
        return view(asset);
      }
      Instant now = clock.instant();
      AssetRecord updated = copy(asset, next, asset.version() + 1, asset.attemptCount(), null, asset.manifestKey(), now);
      store.update(updated);
      store.insertOutbox(event(updated, AssetEvent.UPLOAD_COMPLETED, now));
      metrics.record("retry", "accepted");
      return view(updated);
    });
  }

  public Diagnostics diagnostics() {
    return new Diagnostics(
        store.unpublishedCount(),
        store.countByStatus(AssetStatus.PENDING_UPLOAD),
        store.countByStatus(AssetStatus.PROCESSING),
        store.countByStatus(AssetStatus.READY),
        store.countByStatus(AssetStatus.FAILED),
        objects.ping(),
        "simulated");
  }

  private UploadSession sessionOf(AssetRecord asset) {
    if (asset.status() != AssetStatus.PENDING_UPLOAD) {
      return new UploadSession(
          asset.id(), asset.status().name(), asset.objectKey().value(), null, null, asset.uploadExpiresAt());
    }
    SignedUrl signed = objects.presignPut(asset.objectKey(), asset.contentType(), putTtl);
    return new UploadSession(
        asset.id(),
        asset.status().name(),
        asset.objectKey().value(),
        signed.url(),
        signed.expiresAt(),
        asset.uploadExpiresAt());
  }

  private AssetRecord requireOwned(UUID assetId, OwnerId owner) {
    AssetRecord asset = store.find(assetId)
        .orElseThrow(() -> new VideoException(VideoException.Kind.NOT_FOUND, "Asset was not found"));
    if (!asset.ownerId().equals(owner) || asset.status() == AssetStatus.DELETED) {
      throw new VideoException(VideoException.Kind.NOT_FOUND, "Asset was not found");
    }
    return asset;
  }

  private AssetRecord lockOwned(UUID assetId, OwnerId owner) {
    AssetRecord asset = store.lock(assetId)
        .orElseThrow(() -> new VideoException(VideoException.Kind.NOT_FOUND, "Asset was not found"));
    if (!asset.ownerId().equals(owner) || asset.status() == AssetStatus.DELETED) {
      throw new VideoException(VideoException.Kind.NOT_FOUND, "Asset was not found");
    }
    return asset;
  }

  private AssetView view(AssetRecord asset) {
    String transcoder = asset.status() == AssetStatus.READY ? "simulated" : null;
    return new AssetView(
        asset.id(),
        asset.title(),
        asset.contentType(),
        asset.declaredSizeBytes(),
        asset.status(),
        asset.version(),
        transcoder,
        asset.uploadExpiresAt(),
        asset.createdAt(),
        asset.updatedAt());
  }

  private static AssetRecord copy(
      AssetRecord asset,
      AssetStatus status,
      long version,
      int attempts,
      String error,
      ObjectKey manifest,
      Instant now) {
    return new AssetRecord(
        asset.id(),
        asset.ownerId(),
        asset.title(),
        asset.contentType(),
        asset.declaredSizeBytes(),
        asset.objectKey(),
        manifest,
        status,
        version,
        attempts,
        error,
        asset.uploadExpiresAt(),
        asset.createdAt(),
        now);
  }

  private static OutboxEvent event(AssetRecord asset, String type, Instant now) {
    String payload = "{\"assetId\":\"" + asset.id() + "\",\"status\":\"" + asset.status()
        + "\",\"version\":" + asset.version() + ",\"correlationId\":\"" + correlationId() + "\"}";
    return new OutboxEvent(UUID.randomUUID(), asset.id(), type, AssetEvent.VERSION, payload, now);
  }

  private static String correlationId() {
    String current = MDC.get("correlationId");
    return current == null || current.isBlank() ? UUID.randomUUID().toString() : current;
  }

  public record Diagnostics(
      int unpublished,
      int pendingUpload,
      int processing,
      int ready,
      int failed,
      boolean objectStoreAvailable,
      String transcoder) {}
}
