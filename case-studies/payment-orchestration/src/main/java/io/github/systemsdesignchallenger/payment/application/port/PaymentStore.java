package io.github.systemsdesignchallenger.payment.application.port;

import io.github.systemsdesignchallenger.payment.domain.PaymentStatus;
import io.github.systemsdesignchallenger.payment.domain.ProviderOutcome;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentStore {
  record PaymentRow(
      UUID id,
      String ownerId,
      PaymentStatus status,
      String currency,
      long amountMinor,
      long capturedMinor,
      long refundedMinor,
      long version,
      int reconcileAttempts,
      boolean manualReview,
      Instant createdAt,
      Instant updatedAt) {}

  record IdempotencyRow(String requestHash, int responseStatus, String responseBody) {}

  record OutboxRow(
      UUID eventId, String eventType, int eventVersion, UUID aggregateId, String partitionKey, String payload) {}

  record AttemptRow(UUID paymentId, String action, String providerKey, long amountMinor, ProviderOutcome outcome) {}

  record ReconciliationRow(
      UUID paymentId,
      PaymentStatus status,
      int reconcileAttempts,
      boolean manualReview,
      long capturedMinor,
      long refundedMinor) {}

  void insertPayment(PaymentRow row);

  Optional<PaymentRow> find(UUID id);

  Optional<PaymentRow> lock(UUID id);

  boolean updatePayment(PaymentRow row, long expectedVersion);

  void insertAttempt(
      UUID id, UUID paymentId, String action, String providerKey, long amountMinor, ProviderOutcome outcome, Instant at);

  Optional<AttemptRow> latestAttempt(UUID paymentId);

  int refundAttemptCount(UUID paymentId);

  Optional<IdempotencyRow> findIdempotency(String ownerId, String action, String key);

  void insertIdempotency(
      String ownerId, String action, String key, String hash, int status, String body, Instant at);

  void insertOutbox(OutboxRow row, Instant at);

  List<OutboxRow> claimUnpublished(int limit);

  void markPublished(UUID eventId, Instant at);

  void markPublishFailed(UUID eventId, String error);

  boolean insertInbox(UUID eventId, Instant at);

  boolean webhookSeen(UUID callbackId);

  void insertWebhook(UUID callbackId, UUID paymentId, Instant at);

  List<ReconciliationRow> reconciliationReport();

  List<PaymentRow> listUnknown();

  int unpublishedCount();

  int unknownCount();

  int paymentCount();

  int inboxCount();
}
