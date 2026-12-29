package io.github.systemsdesignchallenger.payment.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.systemsdesignchallenger.payment.application.port.PaymentProvider;
import io.github.systemsdesignchallenger.payment.application.port.PaymentStore;
import io.github.systemsdesignchallenger.payment.application.port.UnitOfWork;
import io.github.systemsdesignchallenger.payment.domain.IdempotencyKey;
import io.github.systemsdesignchallenger.payment.domain.OwnerId;
import io.github.systemsdesignchallenger.payment.domain.PaymentException;
import io.github.systemsdesignchallenger.payment.domain.ProviderOutcome;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class PaymentServiceTest {
  private final Clock clock = Clock.fixed(Instant.parse("2026-12-29T12:00:00Z"), ZoneOffset.UTC);
  private MemoryStore store;
  private MemoryProvider provider;
  private PaymentService payments;

  @BeforeEach
  void setUp() {
    store = new MemoryStore();
    provider = new MemoryProvider();
    payments = new PaymentService(
        store,
        provider,
        new DirectUnitOfWork(),
        clock,
        JsonMapper.builder().build(),
        (action, outcome) -> {},
        new RollbackSwitch(),
        "test-webhook-secret",
        Duration.ofMinutes(5),
        3);
  }

  @Test
  void createAuthorizeCaptureAndPartialThenFullRefund() {
    IdempotentResponse created = payments.create(OwnerId.parse("merchant-a"), IdempotencyKey.parse("create-key-1"), "USD", 1000);
    assertEquals(201, created.status());
    UUID id = idOf(created.body());
    assertEquals("AUTHORIZED", payments.get(OwnerId.parse("merchant-a"), id, false).status());
    payments.capture(OwnerId.parse("merchant-a"), id, IdempotencyKey.parse("capture-key-1"));
    assertEquals("CAPTURED", payments.get(OwnerId.parse("merchant-a"), id, false).status());
    payments.refund(OwnerId.parse("merchant-a"), id, IdempotencyKey.parse("refund-key-1"), 400);
    PaymentView partial = payments.get(OwnerId.parse("merchant-a"), id, false);
    assertEquals("CAPTURED", partial.status());
    assertEquals(400, partial.refundedMinor());
    payments.refund(OwnerId.parse("merchant-a"), id, IdempotencyKey.parse("refund-key-2"), 600);
    assertEquals("REFUNDED", payments.get(OwnerId.parse("merchant-a"), id, false).status());
    assertEquals(4, provider.effectCount());
  }

  @Test
  void conflictingIdempotencyKeyAndCaptureBeforeAuthorization() {
    payments.create(OwnerId.parse("merchant-a"), IdempotencyKey.parse("create-key-2"), "USD", 500);
    PaymentException conflict = assertThrows(
        PaymentException.class,
        () -> payments.create(OwnerId.parse("merchant-a"), IdempotencyKey.parse("create-key-2"), "USD", 501));
    assertEquals(PaymentException.Kind.IDEMPOTENCY_CONFLICT, conflict.kind());
    UUID pending = UUID.randomUUID();
    store.insertPayment(new PaymentStore.PaymentRow(
        pending, "merchant-a", io.github.systemsdesignchallenger.payment.domain.PaymentStatus.AUTH_PENDING,
        "USD", 500, 0, 0, 0, 0, false, clock.instant(), clock.instant()));
    assertThrows(
        PaymentException.class,
        () -> payments.capture(OwnerId.parse("merchant-a"), pending, IdempotencyKey.parse("capture-early")));
  }

  @Test
  void timeoutAfterAcceptStaysUnknownUntilReconcileAndDoesNotRetryBlindly() {
    provider.timeoutNext();
    IdempotentResponse created = payments.create(OwnerId.parse("merchant-a"), IdempotencyKey.parse("create-key-3"), "USD", 700);
    assertEquals(202, created.status());
    UUID id = idOf(created.body());
    assertEquals("UNKNOWN", payments.get(OwnerId.parse("merchant-a"), id, false).status());
    assertEquals(1, provider.effectCount());
    IdempotentResponse replay = payments.create(OwnerId.parse("merchant-a"), IdempotencyKey.parse("create-key-3"), "USD", 700);
    assertEquals(created.body(), replay.body());
    assertEquals(1, provider.effectCount());
    assertEquals("AUTHORIZED", payments.reconcile(id).status());
    assertThrows(PaymentException.class, () -> payments.reconcile(id));
    assertEquals(1, provider.effectCount());
  }

  @Test
  void declineDoesNotAuthorize() {
    provider.declineNext();
    IdempotentResponse created = payments.create(OwnerId.parse("merchant-a"), IdempotencyKey.parse("create-key-4"), "USD", 300);
    UUID id = idOf(created.body());
    assertEquals("DECLINED", payments.get(OwnerId.parse("merchant-a"), id, false).status());
    assertThrows(
        PaymentException.class,
        () -> payments.capture(OwnerId.parse("merchant-a"), id, IdempotencyKey.parse("capture-declined")));
  }

  private UUID idOf(String body) {
    try {
      return UUID.fromString(JsonMapper.builder().build().readTree(body).get("id").asText());
    } catch (Exception ex) {
      throw new IllegalStateException(ex);
    }
  }

  private static final class DirectUnitOfWork implements UnitOfWork {
    @Override
    public <T> T call(Supplier<T> work) {
      return work.get();
    }
  }

  private static final class MemoryProvider implements PaymentProvider {
    private final Map<String, ProviderOutcome> operations = new LinkedHashMap<>();
    private boolean timeout;
    private boolean decline;

    void timeoutNext() {
      timeout = true;
    }

    void declineNext() {
      decline = true;
    }

    @Override
    public Result authorize(UUID paymentId, String providerKey, long amountMinor) {
      return apply(providerKey, ProviderOutcome.AUTHORIZED);
    }

    @Override
    public Result capture(UUID paymentId, String providerKey, long amountMinor) {
      return apply(providerKey, ProviderOutcome.CAPTURED);
    }

    @Override
    public Result refund(UUID paymentId, String providerKey, long amountMinor) {
      return apply(providerKey, ProviderOutcome.REFUNDED);
    }

    @Override
    public Result status(UUID paymentId, String providerKey) {
      ProviderOutcome outcome = operations.get(providerKey);
      return outcome == null ? new Result(ProviderOutcome.MISSING, false) : new Result(outcome, true);
    }

    @Override
    public int effectCount() {
      return operations.size();
    }

    private Result apply(String key, ProviderOutcome success) {
      ProviderOutcome stored = operations.computeIfAbsent(key, ignored -> decline ? ProviderOutcome.DECLINED : success);
      decline = false;
      if (timeout && stored != ProviderOutcome.DECLINED) {
        timeout = false;
        return new Result(ProviderOutcome.UNKNOWN, true);
      }
      return new Result(stored, stored != ProviderOutcome.DECLINED);
    }
  }

  private static final class MemoryStore implements PaymentStore {
    private final Map<UUID, PaymentRow> payments = new LinkedHashMap<>();
    private final Map<String, IdempotencyRow> idempotency = new LinkedHashMap<>();
    private final List<AttemptRow> attempts = new ArrayList<>();
    private final List<OutboxRow> outbox = new ArrayList<>();
    private final AtomicInteger inbox = new AtomicInteger();

    @Override
    public void insertPayment(PaymentRow row) {
      payments.put(row.id(), row);
    }

    @Override
    public Optional<PaymentRow> find(UUID id) {
      return Optional.ofNullable(payments.get(id));
    }

    @Override
    public Optional<PaymentRow> lock(UUID id) {
      return find(id);
    }

    @Override
    public boolean updatePayment(PaymentRow row, long expectedVersion) {
      PaymentRow current = payments.get(row.id());
      if (current == null || current.version() != expectedVersion) {
        return false;
      }
      payments.put(row.id(), row);
      return true;
    }

    @Override
    public void insertAttempt(
        UUID id, UUID paymentId, String action, String providerKey, long amountMinor, ProviderOutcome outcome, Instant at) {
      boolean exists = attempts.stream().anyMatch(attempt -> attempt.providerKey().equals(providerKey));
      if (!exists) {
        attempts.add(new AttemptRow(paymentId, action, providerKey, amountMinor, outcome));
      }
    }

    @Override
    public Optional<AttemptRow> latestAttempt(UUID paymentId) {
      return attempts.stream().filter(attempt -> attempt.paymentId().equals(paymentId)).reduce((first, second) -> second);
    }

    @Override
    public int refundAttemptCount(UUID paymentId) {
      return (int) attempts.stream().filter(attempt -> attempt.paymentId().equals(paymentId) && "REFUND".equals(attempt.action())).count();
    }

    @Override
    public Optional<IdempotencyRow> findIdempotency(String ownerId, String action, String key) {
      return Optional.ofNullable(idempotency.get(ownerId + ":" + action + ":" + key));
    }

    @Override
    public void insertIdempotency(
        String ownerId, String action, String key, String hash, int status, String body, Instant at) {
      idempotency.putIfAbsent(ownerId + ":" + action + ":" + key, new IdempotencyRow(hash, status, body));
    }

    @Override
    public void insertOutbox(OutboxRow row, Instant at) {
      outbox.add(row);
    }

    @Override
    public List<OutboxRow> claimUnpublished(int limit) {
      return List.copyOf(outbox);
    }

    @Override
    public void markPublished(UUID eventId, Instant at) {}

    @Override
    public void markPublishFailed(UUID eventId, String error) {}

    @Override
    public boolean insertInbox(UUID eventId, Instant at) {
      inbox.incrementAndGet();
      return true;
    }

    @Override
    public boolean webhookSeen(UUID callbackId) {
      return false;
    }

    @Override
    public void insertWebhook(UUID callbackId, UUID paymentId, Instant at) {}

    @Override
    public List<ReconciliationRow> reconciliationReport() {
      return List.of();
    }

    @Override
    public List<PaymentRow> listUnknown() {
      return payments.values().stream().filter(row -> row.status().name().equals("UNKNOWN")).toList();
    }

    @Override
    public int unpublishedCount() {
      return outbox.size();
    }

    @Override
    public int unknownCount() {
      return listUnknown().size();
    }

    @Override
    public int paymentCount() {
      return payments.size();
    }

    @Override
    public int inboxCount() {
      return inbox.get();
    }
  }
}
