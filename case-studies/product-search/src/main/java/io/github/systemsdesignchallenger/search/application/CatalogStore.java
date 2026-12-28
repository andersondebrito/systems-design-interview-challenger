package io.github.systemsdesignchallenger.search.application;

import io.github.systemsdesignchallenger.search.domain.ProductEvent;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CatalogStore {
  Optional<Account> findAccount(String username);

  Optional<StoredProduct> findProduct(UUID id);

  Optional<StoredProduct> findBySku(String tenantId, String sku);

  Optional<IdempotencyRecord> findIdempotency(String tenantId, String key);

  void insertProduct(StoredProduct product);

  void updateProduct(StoredProduct product);

  void insertIdempotency(String tenantId, String key, UUID productId, String hash);

  void insertOutbox(ProductEvent event, String payload);

  List<OutboxRecord> claimUnpublished(int limit);

  void markPublished(UUID eventId, Instant publishedAt);

  boolean inboxContains(UUID eventId);

  void insertInbox(UUID eventId, Instant processedAt);

  Optional<ProjectionRow> findProjection(UUID productId);

  void upsertProjection(UUID productId, long version, boolean tombstone, Instant updatedAt);

  List<StoredProduct> listLiveProducts();

  long maxCatalogVersion();

  long maxIndexedVersion();

  int unpublishedCount();

  void insertDeadLetter(UUID eventId, UUID productId, String reason, String payload, int attempts, Instant createdAt);

  List<DeadLetter> listDeadLetters();

  Optional<DeadLetter> findDeadLetter(UUID eventId);

  void markDeadLetterReplayed(UUID eventId, Instant replayedAt);

  void insertReindexRun(UUID id, String alias, String targetIndex, Instant watermark, Instant createdAt);

  void finishReindexRun(UUID id, String status, Instant finishedAt);

  record StoredProduct(
      UUID id,
      String tenantId,
      String sku,
      String name,
      String description,
      String category,
      int priceCents,
      String visibility,
      long version,
      Instant deletedAt,
      Instant createdAt,
      Instant updatedAt) {}

  record IdempotencyRecord(UUID productId, String requestHash) {}

  record OutboxRecord(UUID eventId, String partitionKey, String payload) {}

  record ProjectionRow(long appliedVersion, boolean tombstone) {}

  record DeadLetter(UUID eventId, UUID productId, String reason, String payload, int attempts) {}
}
