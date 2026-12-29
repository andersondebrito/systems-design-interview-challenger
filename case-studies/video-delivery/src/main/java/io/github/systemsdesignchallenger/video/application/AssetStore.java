package io.github.systemsdesignchallenger.video.application;

import io.github.systemsdesignchallenger.video.domain.AssetStatus;
import io.github.systemsdesignchallenger.video.domain.ObjectKey;
import io.github.systemsdesignchallenger.video.domain.OwnerId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AssetStore {
  void insert(AssetRecord asset);

  Optional<AssetRecord> find(UUID id);

  Optional<AssetRecord> lock(UUID id);

  void update(AssetRecord asset);

  Optional<IdempotencyHit> findIdempotency(OwnerId owner, String key);

  void insertIdempotency(OwnerId owner, String key, String hash, UUID assetId, Instant now);

  void insertOutbox(OutboxEvent event);

  List<OutboxEvent> unpublished(int limit);

  void markPublished(UUID eventId, Instant now);

  boolean alreadyProcessed(UUID assetId, long version);

  void markProcessed(UUID assetId, long version, Instant now);

  int unpublishedCount();

  int countByStatus(AssetStatus status);

  ObjectKey manifestKey(AssetRecord asset);
}
