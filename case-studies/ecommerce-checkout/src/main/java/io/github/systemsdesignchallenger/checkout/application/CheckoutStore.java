package io.github.systemsdesignchallenger.checkout.application;

import io.github.systemsdesignchallenger.checkout.domain.CheckoutEvent;
import io.github.systemsdesignchallenger.checkout.domain.CheckoutStatus;
import io.github.systemsdesignchallenger.checkout.domain.OwnerId;
import io.github.systemsdesignchallenger.checkout.domain.SagaStep;
import io.github.systemsdesignchallenger.checkout.domain.Sku;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CheckoutStore {
  Optional<CatalogItem> findCatalog(Sku sku);

  void insertCheckout(CheckoutRecord checkout);

  Optional<CheckoutRecord> findCheckout(UUID id);

  Optional<CheckoutRecord> lockCheckout(UUID id);

  boolean updateStatus(UUID id, CheckoutStatus from, CheckoutStatus to, Instant now, Instant paymentDeadline);

  List<CheckoutRecord> claimActive(int batchSize);

  Optional<StoredResponse> findIdempotency(OwnerId owner, String action, String key);

  void saveIdempotency(OwnerId owner, String action, String key, StoredResponse response, Instant now);

  void upsertSagaStep(UUID checkoutId, SagaStep step, UUID stepId, String status, Instant now);

  void insertOutbox(CheckoutEvent event, String payload);

  List<OutboxRecord> claimUnpublished(int batchSize);

  void markPublished(UUID eventId, Instant now);

  void markPublishFailed(UUID eventId, String error);

  boolean insertInbox(UUID eventId, Instant now);

  int unpublishedCount();

  record OutboxRecord(UUID eventId, String partitionKey, String payload) {}
}
