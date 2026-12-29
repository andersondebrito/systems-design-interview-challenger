package io.github.systemsdesignchallenger.payment.application;

import io.github.systemsdesignchallenger.payment.application.port.PaymentProvider;
import io.github.systemsdesignchallenger.payment.application.port.PaymentStore;
import io.github.systemsdesignchallenger.payment.application.port.UnitOfWork;
import io.github.systemsdesignchallenger.payment.domain.CurrencyCode;
import io.github.systemsdesignchallenger.payment.domain.IdempotencyKey;
import io.github.systemsdesignchallenger.payment.domain.Money;
import io.github.systemsdesignchallenger.payment.domain.OwnerId;
import io.github.systemsdesignchallenger.payment.domain.PaymentEvent;
import io.github.systemsdesignchallenger.payment.domain.PaymentException;
import io.github.systemsdesignchallenger.payment.domain.PaymentLifecycle;
import io.github.systemsdesignchallenger.payment.domain.PaymentStatus;
import io.github.systemsdesignchallenger.payment.domain.ProviderOutcome;
import io.github.systemsdesignchallenger.payment.domain.RequestFingerprint;
import io.github.systemsdesignchallenger.payment.domain.WebhookSignature;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

public final class PaymentService {
  private final PaymentStore store;
  private final PaymentProvider provider;
  private final UnitOfWork unitOfWork;
  private final Clock clock;
  private final ObjectMapper mapper;
  private final PaymentMetrics metrics;
  private final RollbackSwitch rollbackSwitch;
  private final String webhookSecret;
  private final Duration webhookTolerance;
  private final int reconcileBudget;

  public PaymentService(
      PaymentStore store,
      PaymentProvider provider,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      PaymentMetrics metrics,
      RollbackSwitch rollbackSwitch,
      String webhookSecret,
      Duration webhookTolerance,
      int reconcileBudget) {
    this.store = store;
    this.provider = provider;
    this.unitOfWork = unitOfWork;
    this.clock = clock;
    this.mapper = mapper;
    this.metrics = metrics;
    this.rollbackSwitch = rollbackSwitch;
    this.webhookSecret = webhookSecret;
    this.webhookTolerance = webhookTolerance;
    this.reconcileBudget = reconcileBudget;
  }

  public IdempotentResponse create(OwnerId owner, IdempotencyKey key, String currency, long amountMinor) {
    CurrencyCode parsedCurrency = new CurrencyCode(currency);
    Money amount = Money.ofMinor(amountMinor);
    String fingerprint = RequestFingerprint.of("CREATE\n" + parsedCurrency.value() + "\n" + amount.minorUnits());
    IdempotentResponse replay = replay(owner.value(), "CREATE", key.value(), fingerprint);
    if (replay != null) {
      metrics.record("create", "replay");
      return replay;
    }
    UUID paymentId = PaymentIds.createId(owner.value(), key.value());
    Instant now = clock.instant();
    unitOfWork.call(() -> {
      if (store.find(paymentId).isEmpty()) {
        store.insertPayment(new PaymentStore.PaymentRow(
            paymentId,
            owner.value(),
            PaymentStatus.CREATED,
            parsedCurrency.value(),
            amount.minorUnits(),
            0,
            0,
            0,
            0,
            false,
            now,
            now));
        PaymentStore.PaymentRow created = reload(paymentId);
        writeEvent(created, PaymentEvent.CREATED, now);
        PaymentLifecycle.require(PaymentStatus.CREATED, PaymentStatus.AUTH_PENDING);
        store.updatePayment(withStatus(created, PaymentStatus.AUTH_PENDING, now), created.version());
      }
      if (rollbackSwitch.consume()) {
        throw new IllegalStateException("Injected failure before commit");
      }
      return null;
    });
    PaymentProvider.Result result = provider.authorize(paymentId, PaymentIds.authorizeKey(paymentId), amount.minorUnits());
    return unitOfWork.call(() -> {
      PaymentStore.PaymentRow locked = lockOwned(owner, paymentId);
      if (locked.status() == PaymentStatus.AUTH_PENDING) {
        applyProviderResult(locked, "AUTHORIZE", PaymentIds.authorizeKey(paymentId), result, amount.minorUnits(), 0);
      }
      PaymentView view = toView(reload(paymentId));
      int status = view.status().equals("UNKNOWN") ? 202 : 201;
      String body = write(view);
      store.insertIdempotency(owner.value(), "CREATE", key.value(), fingerprint, status, body, clock.instant());
      IdempotentResponse stored = replay(owner.value(), "CREATE", key.value(), fingerprint);
      metrics.record("create", view.status().toLowerCase());
      return stored == null ? new IdempotentResponse(status, body) : stored;
    });
  }

  public PaymentView get(OwnerId owner, UUID id, boolean reviewer) {
    PaymentStore.PaymentRow row = store.find(id)
        .orElseThrow(() -> new PaymentException(PaymentException.Kind.NOT_FOUND, "Payment was not found"));
    if (!reviewer && !row.ownerId().equals(owner.value())) {
      throw new PaymentException(PaymentException.Kind.NOT_FOUND, "Payment was not found");
    }
    return toView(row);
  }

  public IdempotentResponse capture(OwnerId owner, UUID id, IdempotencyKey key) {
    String fingerprint = RequestFingerprint.of("CAPTURE\n" + id);
    IdempotentResponse replay = replay(owner.value(), "CAPTURE", key.value(), fingerprint);
    if (replay != null) {
      return replay;
    }
    PaymentStore.PaymentRow current = unitOfWork.call(() -> {
      PaymentStore.PaymentRow locked = lockOwned(owner, id);
      PaymentLifecycle.requireCaptureAllowed(locked.status());
      return locked;
    });
    PaymentProvider.Result result = provider.capture(id, PaymentIds.captureKey(id), current.amountMinor());
    return unitOfWork.call(() -> {
      PaymentStore.PaymentRow locked = lockOwned(owner, id);
      if (locked.status() == PaymentStatus.AUTHORIZED) {
        applyProviderResult(locked, "CAPTURE", PaymentIds.captureKey(id), result, current.amountMinor(), 0);
      } else if (locked.status() != PaymentStatus.CAPTURED && locked.status() != PaymentStatus.UNKNOWN) {
        throw new PaymentException(PaymentException.Kind.ILLEGAL_TRANSITION, "Capture requires AUTHORIZED");
      } else if (locked.status() == PaymentStatus.CAPTURED) {
        throw new PaymentException(PaymentException.Kind.CONFLICT, "Payment is already captured");
      }
      PaymentView view = toView(reload(id));
      int status = view.status().equals("UNKNOWN") ? 202 : 200;
      String body = write(view);
      store.insertIdempotency(owner.value(), "CAPTURE", key.value(), fingerprint, status, body, clock.instant());
      IdempotentResponse stored = replay(owner.value(), "CAPTURE", key.value(), fingerprint);
      metrics.record("capture", view.status().toLowerCase());
      return stored == null ? new IdempotentResponse(status, body) : stored;
    });
  }

  public IdempotentResponse refund(OwnerId owner, UUID id, IdempotencyKey key, long amountMinor) {
    Money amount = Money.ofMinor(amountMinor);
    String fingerprint = RequestFingerprint.of("REFUND\n" + id + "\n" + amount.minorUnits());
    IdempotentResponse replay = replay(owner.value(), "REFUND", key.value(), fingerprint);
    if (replay != null) {
      return replay;
    }
    record Prepared(String providerKey, long amount) {}
    Prepared prepared = unitOfWork.call(() -> {
      PaymentStore.PaymentRow locked = lockOwned(owner, id);
      PaymentLifecycle.requireRefundAllowed(
          locked.status(), locked.capturedMinor(), locked.refundedMinor(), amount.minorUnits());
      int sequence = store.refundAttemptCount(id) + 1;
      String providerKey = PaymentIds.refundKey(id, sequence);
      Instant now = clock.instant();
      store.insertAttempt(UUID.randomUUID(), id, "REFUND", providerKey, amount.minorUnits(), ProviderOutcome.UNKNOWN, now);
      store.updatePayment(
          new PaymentStore.PaymentRow(
              locked.id(),
              locked.ownerId(),
              locked.status(),
              locked.currency(),
              locked.amountMinor(),
              locked.capturedMinor(),
              locked.refundedMinor() + amount.minorUnits(),
              locked.version() + 1,
              locked.reconcileAttempts(),
              locked.manualReview(),
              locked.createdAt(),
              now),
          locked.version());
      return new Prepared(providerKey, amount.minorUnits());
    });
    PaymentProvider.Result result = provider.refund(id, prepared.providerKey(), prepared.amount());
    return unitOfWork.call(() -> {
      PaymentStore.PaymentRow locked = lockOwned(owner, id);
      if (locked.status() == PaymentStatus.CAPTURED || locked.status() == PaymentStatus.UNKNOWN) {
        applyReservedRefund(locked, prepared.providerKey(), result);
      }
      PaymentView view = toView(reload(id));
      int status = view.status().equals("UNKNOWN") ? 202 : 200;
      String body = write(view);
      store.insertIdempotency(owner.value(), "REFUND", key.value(), fingerprint, status, body, clock.instant());
      IdempotentResponse stored = replay(owner.value(), "REFUND", key.value(), fingerprint);
      metrics.record("refund", view.status().toLowerCase());
      return stored == null ? new IdempotentResponse(status, body) : stored;
    });
  }

  public PaymentView reconcile(UUID id) {
    PaymentStore.PaymentRow current = unitOfWork.call(() -> store.lock(id)
        .orElseThrow(() -> new PaymentException(PaymentException.Kind.NOT_FOUND, "Payment was not found")));
    if (current.status() != PaymentStatus.UNKNOWN) {
      throw new PaymentException(PaymentException.Kind.CONFLICT, "Payment is not waiting for reconciliation");
    }
    if (current.manualReview()) {
      throw new PaymentException(PaymentException.Kind.CONFLICT, "Payment is waiting for manual review");
    }
    PaymentStore.AttemptRow attempt = store.latestAttempt(id)
        .orElseThrow(() -> new PaymentException(PaymentException.Kind.CONFLICT, "Payment has no provider attempt"));
    PaymentProvider.Result lookup = provider.status(id, attempt.providerKey());
    return unitOfWork.call(() -> {
      PaymentStore.PaymentRow locked = store.lock(id)
          .orElseThrow(() -> new PaymentException(PaymentException.Kind.NOT_FOUND, "Payment was not found"));
      if (locked.status() != PaymentStatus.UNKNOWN) {
        return toView(locked);
      }
      Instant now = clock.instant();
      int attempts = locked.reconcileAttempts() + 1;
      if (lookup.outcome() == ProviderOutcome.UNKNOWN || lookup.outcome() == ProviderOutcome.MISSING) {
        boolean review = attempts >= reconcileBudget;
        store.updatePayment(
            new PaymentStore.PaymentRow(
                locked.id(),
                locked.ownerId(),
                PaymentStatus.UNKNOWN,
                locked.currency(),
                locked.amountMinor(),
                locked.capturedMinor(),
                locked.refundedMinor(),
                locked.version() + 1,
                attempts,
                review,
                locked.createdAt(),
                now),
            locked.version());
        metrics.record("reconcile", review ? "manual_review" : "still_unknown");
        return toView(reload(id));
      }
      applyResolved(locked, attempt, lookup.outcome(), now, attempts);
      metrics.record("reconcile", "resolved");
      return toView(reload(id));
    });
  }

  public PaymentView applyWebhook(String timestamp, String signature, String body) {
    WebhookSignature.verify(webhookSecret, timestamp, signature, body, clock.instant(), webhookTolerance);
    JsonNode node = read(body);
    UUID callbackId = UUID.fromString(required(node, "callbackId"));
    UUID paymentId = UUID.fromString(required(node, "paymentId"));
    String proposed = required(node, "status");
    PaymentStatus next = parseStatus(proposed);
    return unitOfWork.call(() -> {
      if (store.webhookSeen(callbackId)) {
        metrics.record("webhook", "duplicate");
        return toView(reload(paymentId));
      }
      PaymentStore.PaymentRow locked = store.lock(paymentId)
          .orElseThrow(() -> new PaymentException(PaymentException.Kind.NOT_FOUND, "Payment was not found"));
      store.insertWebhook(callbackId, paymentId, clock.instant());
      if (!PaymentLifecycle.canApply(locked.status(), next)) {
        metrics.record("webhook", "ignored");
        return toView(locked);
      }
      Instant now = clock.instant();
      long captured = locked.capturedMinor();
      long refunded = locked.refundedMinor();
      if (next == PaymentStatus.CAPTURED) {
        captured = locked.amountMinor();
      }
      if (next == PaymentStatus.REFUNDED) {
        refunded = locked.capturedMinor();
      }
      store.updatePayment(
          new PaymentStore.PaymentRow(
              locked.id(),
              locked.ownerId(),
              next,
              locked.currency(),
              locked.amountMinor(),
              captured,
              refunded,
              locked.version() + 1,
              locked.reconcileAttempts(),
              false,
              locked.createdAt(),
              now),
          locked.version());
      writeEvent(reload(paymentId), eventType(next), now);
      metrics.record("webhook", "applied");
      return toView(reload(paymentId));
    });
  }

  public boolean applyEvent(String payload) {
    JsonNode node = read(payload);
    UUID eventId = UUID.fromString(required(node, "eventId"));
    return unitOfWork.call(() -> store.insertInbox(eventId, clock.instant()));
  }

  public List<PaymentStore.ReconciliationRow> reconciliationReport() {
    return store.reconciliationReport();
  }

  public Diagnostics diagnostics() {
    return new Diagnostics(store.unpublishedCount(), store.unknownCount(), provider.effectCount(), store.inboxCount());
  }

  public int reconcileDue(int batchSize) {
    int resolved = 0;
    for (PaymentStore.PaymentRow row : store.listUnknown()) {
      if (resolved >= batchSize) {
        break;
      }
      if (row.manualReview()) {
        continue;
      }
      reconcile(row.id());
      resolved++;
    }
    return resolved;
  }

  private void applyReservedRefund(
      PaymentStore.PaymentRow locked, String providerKey, PaymentProvider.Result result) {
    Instant now = clock.instant();
    if (result.outcome() == ProviderOutcome.UNKNOWN) {
      PaymentLifecycle.require(locked.status(), PaymentStatus.UNKNOWN);
      store.updatePayment(withStatus(locked, PaymentStatus.UNKNOWN, now), locked.version());
      writeEvent(reload(locked.id()), PaymentEvent.UNKNOWN, now);
      return;
    }
    PaymentStatus next = locked.refundedMinor() >= locked.capturedMinor() ? PaymentStatus.REFUNDED : PaymentStatus.CAPTURED;
    if (next != locked.status()) {
      PaymentLifecycle.require(locked.status(), next);
    }
    store.updatePayment(withStatus(locked, next, now), locked.version());
    writeEvent(reload(locked.id()), eventType(next), now);
  }

  private void applyProviderResult(
      PaymentStore.PaymentRow locked,
      String action,
      String providerKey,
      PaymentProvider.Result result,
      long amountMinor,
      long refundDelta) {
    Instant now = clock.instant();
    store.insertAttempt(UUID.randomUUID(), locked.id(), action, providerKey, amountMinor, result.outcome(), now);
    PaymentStatus next = mapOutcome(action, result.outcome(), locked, refundDelta);
    if (result.outcome() == ProviderOutcome.UNKNOWN) {
      PaymentLifecycle.require(locked.status(), PaymentStatus.UNKNOWN);
      store.updatePayment(withStatus(locked, PaymentStatus.UNKNOWN, now), locked.version());
      writeEvent(reload(locked.id()), PaymentEvent.UNKNOWN, now);
      return;
    }
    if (next == locked.status() && "REFUND".equals(action) && result.outcome() == ProviderOutcome.REFUNDED) {
      long refunded = locked.refundedMinor() + refundDelta;
      PaymentStatus status = refunded == locked.capturedMinor() ? PaymentStatus.REFUNDED : PaymentStatus.CAPTURED;
      store.updatePayment(
          new PaymentStore.PaymentRow(
              locked.id(),
              locked.ownerId(),
              status,
              locked.currency(),
              locked.amountMinor(),
              locked.capturedMinor(),
              refunded,
              locked.version() + 1,
              locked.reconcileAttempts(),
              locked.manualReview(),
              locked.createdAt(),
              now),
          locked.version());
      writeEvent(reload(locked.id()), status == PaymentStatus.REFUNDED ? PaymentEvent.REFUNDED : PaymentEvent.CAPTURED, now);
      return;
    }
    PaymentLifecycle.require(locked.status(), next);
    long captured = next == PaymentStatus.CAPTURED ? locked.amountMinor() : locked.capturedMinor();
    store.updatePayment(
        new PaymentStore.PaymentRow(
            locked.id(),
            locked.ownerId(),
            next,
            locked.currency(),
            locked.amountMinor(),
            captured,
            locked.refundedMinor(),
            locked.version() + 1,
            locked.reconcileAttempts(),
            locked.manualReview(),
            locked.createdAt(),
            now),
        locked.version());
    writeEvent(reload(locked.id()), eventType(next), now);
  }

  private void applyResolved(
      PaymentStore.PaymentRow locked, PaymentStore.AttemptRow attempt, ProviderOutcome outcome, Instant now, int attempts) {
    long refundDelta = "REFUND".equals(attempt.action()) ? attempt.amountMinor() : 0;
    PaymentStatus next = mapOutcome(attempt.action(), outcome, locked, refundDelta);
    long captured = locked.capturedMinor();
    long refunded = locked.refundedMinor();
    if (next == PaymentStatus.CAPTURED && "CAPTURE".equals(attempt.action())) {
      captured = locked.amountMinor();
    }
    if ("REFUND".equals(attempt.action()) && outcome == ProviderOutcome.REFUNDED) {
      refunded = locked.refundedMinor();
      next = refunded >= locked.capturedMinor() ? PaymentStatus.REFUNDED : PaymentStatus.CAPTURED;
    }
    PaymentLifecycle.require(locked.status(), next);
    store.updatePayment(
        new PaymentStore.PaymentRow(
            locked.id(),
            locked.ownerId(),
            next,
            locked.currency(),
            locked.amountMinor(),
            captured,
            refunded,
            locked.version() + 1,
            attempts,
            false,
            locked.createdAt(),
            now),
        locked.version());
    writeEvent(reload(locked.id()), eventType(next), now);
  }

  private PaymentStatus mapOutcome(
      String action, ProviderOutcome outcome, PaymentStore.PaymentRow locked, long refundDelta) {
    return switch (outcome) {
      case AUTHORIZED -> PaymentStatus.AUTHORIZED;
      case CAPTURED -> PaymentStatus.CAPTURED;
      case REFUNDED -> locked.refundedMinor() + refundDelta >= locked.capturedMinor() && locked.capturedMinor() > 0
          ? PaymentStatus.REFUNDED
          : PaymentStatus.CAPTURED;
      case DECLINED -> PaymentStatus.DECLINED;
      case UNKNOWN, MISSING -> PaymentStatus.UNKNOWN;
    };
  }

  private IdempotentResponse replay(String owner, String action, String key, String fingerprint) {
    return unitOfWork.call(() -> store.findIdempotency(owner, action, key)
        .map(row -> {
          if (!row.requestHash().equals(fingerprint)) {
            throw new PaymentException(
                PaymentException.Kind.IDEMPOTENCY_CONFLICT, "Idempotency-Key was reused with a different payload");
          }
          return new IdempotentResponse(row.responseStatus(), row.responseBody());
        })
        .orElse(null));
  }

  private PaymentStore.PaymentRow lockOwned(OwnerId owner, UUID id) {
    PaymentStore.PaymentRow row = store.lock(id)
        .orElseThrow(() -> new PaymentException(PaymentException.Kind.NOT_FOUND, "Payment was not found"));
    if (!row.ownerId().equals(owner.value())) {
      throw new PaymentException(PaymentException.Kind.NOT_FOUND, "Payment was not found");
    }
    return row;
  }

  private PaymentStore.PaymentRow reload(UUID id) {
    return store.find(id)
        .orElseThrow(() -> new PaymentException(PaymentException.Kind.NOT_FOUND, "Payment was not found"));
  }

  private PaymentStore.PaymentRow withStatus(PaymentStore.PaymentRow row, PaymentStatus status, Instant now) {
    return new PaymentStore.PaymentRow(
        row.id(),
        row.ownerId(),
        status,
        row.currency(),
        row.amountMinor(),
        row.capturedMinor(),
        row.refundedMinor(),
        row.version() + 1,
        row.reconcileAttempts(),
        row.manualReview(),
        row.createdAt(),
        now);
  }

  private void writeEvent(PaymentStore.PaymentRow payment, String type, Instant now) {
    PaymentEvent event = new PaymentEvent(
        UUID.randomUUID(), type, PaymentEvent.VERSION, payment.id(), payment.status().name(), now);
    store.insertOutbox(
        new PaymentStore.OutboxRow(
            event.eventId(), event.eventType(), event.eventVersion(), payment.id(), payment.id().toString(), write(event)),
        now);
  }

  private PaymentView toView(PaymentStore.PaymentRow row) {
    return new PaymentView(
        row.id(),
        row.ownerId(),
        row.status().name(),
        row.currency(),
        row.amountMinor(),
        row.capturedMinor(),
        row.refundedMinor(),
        row.version(),
        row.manualReview(),
        row.createdAt(),
        row.updatedAt());
  }

  private String write(Object value) {
    try {
      return mapper.writeValueAsString(value);
    } catch (Exception ex) {
      throw new IllegalStateException("JSON write failed", ex);
    }
  }

  private JsonNode read(String body) {
    try {
      return mapper.readTree(body);
    } catch (Exception ex) {
      throw new PaymentException(PaymentException.Kind.INVALID_REQUEST, "Payload is invalid");
    }
  }

  private static String required(JsonNode node, String field) {
    JsonNode value = node.get(field);
    if (value == null || value.asText().isBlank()) {
      throw new PaymentException(PaymentException.Kind.INVALID_REQUEST, "Payload is invalid");
    }
    return value.asText();
  }

  private static PaymentStatus parseStatus(String value) {
    try {
      return PaymentStatus.valueOf(value);
    } catch (RuntimeException ex) {
      throw new PaymentException(PaymentException.Kind.INVALID_REQUEST, "Status is invalid");
    }
  }

  private static String eventType(PaymentStatus status) {
    return switch (status) {
      case AUTHORIZED -> PaymentEvent.AUTHORIZED;
      case CAPTURED -> PaymentEvent.CAPTURED;
      case DECLINED -> PaymentEvent.DECLINED;
      case UNKNOWN -> PaymentEvent.UNKNOWN;
      case REFUNDED -> PaymentEvent.REFUNDED;
      case CREATED -> PaymentEvent.CREATED;
      case AUTH_PENDING -> PaymentEvent.CREATED;
    };
  }

  public record Diagnostics(int unpublishedEvents, int unknownPayments, int providerEffects, int inboxEvents) {}
}
