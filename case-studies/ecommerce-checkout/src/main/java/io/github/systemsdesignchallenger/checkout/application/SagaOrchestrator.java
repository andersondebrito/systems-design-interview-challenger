package io.github.systemsdesignchallenger.checkout.application;

import io.github.systemsdesignchallenger.checkout.domain.CheckoutEvent;
import io.github.systemsdesignchallenger.checkout.domain.CheckoutLifecycle;
import io.github.systemsdesignchallenger.checkout.domain.CheckoutStatus;
import io.github.systemsdesignchallenger.checkout.domain.PaymentOutcome;
import io.github.systemsdesignchallenger.checkout.domain.SagaStep;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.ObjectMapper;

public final class SagaOrchestrator {
  private static final Logger log = LoggerFactory.getLogger(SagaOrchestrator.class);

  private final CheckoutStore store;
  private final InventoryPort inventory;
  private final PaymentPort payment;
  private final UnitOfWork unitOfWork;
  private final Clock clock;
  private final ObjectMapper mapper;
  private final CheckoutMetrics metrics;
  private final Duration paymentTimeout;

  public SagaOrchestrator(
      CheckoutStore store,
      InventoryPort inventory,
      PaymentPort payment,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      CheckoutMetrics metrics,
      Duration paymentTimeout) {
    this.store = store;
    this.inventory = inventory;
    this.payment = payment;
    this.unitOfWork = unitOfWork;
    this.clock = clock;
    this.mapper = mapper;
    this.metrics = metrics;
    this.paymentTimeout = paymentTimeout;
  }

  public int advanceDue(int batchSize) {
    int advanced = 0;
    for (CheckoutRecord checkout : store.claimActive(batchSize)) {
      if (advance(checkout.id())) {
        advanced++;
      }
    }
    return advanced;
  }

  public boolean advance(UUID checkoutId) {
    CheckoutRecord current = store.findCheckout(checkoutId).orElse(null);
    if (current == null || current.status().terminal() || current.status() == CheckoutStatus.RECONCILIATION_REQUIRED) {
      return false;
    }
    return switch (current.status()) {
      case NEW, RESERVING -> reserve(current);
      case RESERVED -> markPaymentPending(current);
      case PAYMENT_PENDING -> charge(current);
      case COMPENSATING -> compensate(current);
      default -> false;
    };
  }

  private boolean reserve(CheckoutRecord current) {
    Instant now = clock.instant();
    if (current.status() == CheckoutStatus.NEW) {
      boolean moved = unitOfWork.call(() -> {
        boolean updated = store.updateStatus(current.id(), CheckoutStatus.NEW, CheckoutStatus.RESERVING, now, null);
        if (updated) {
          store.upsertSagaStep(current.id(), SagaStep.RESERVE, SagaIds.reserve(current.id()), "STARTED", now);
        }
        return updated;
      });
      if (!moved) {
        return false;
      }
    }
    InventoryPort.ReserveResult result = inventory.reserve(
        SagaIds.reserve(current.id()), current.id(), current.lines());
    Instant after = clock.instant();
    if (result == InventoryPort.ReserveResult.INSUFFICIENT) {
      unitOfWork.call(() -> {
        if (store.updateStatus(current.id(), CheckoutStatus.RESERVING, CheckoutStatus.FAILED, after, null)) {
          store.upsertSagaStep(current.id(), SagaStep.RESERVE, SagaIds.reserve(current.id()), "FAILED", after);
          writeEvent(reload(current.id()), CheckoutEvent.FAILED, after);
        }
        return null;
      });
      metrics.record("reserve", "insufficient");
      log.info("Checkout reserve failed checkout={}", current.id());
      return true;
    }
    unitOfWork.call(() -> {
      if (store.updateStatus(current.id(), CheckoutStatus.RESERVING, CheckoutStatus.RESERVED, after, null)) {
        store.upsertSagaStep(current.id(), SagaStep.RESERVE, SagaIds.reserve(current.id()), "SUCCEEDED", after);
        writeEvent(reload(current.id()), CheckoutEvent.RESERVED, after);
      }
      return null;
    });
    metrics.record("reserve", "reserved");
    return markPaymentPending(reload(current.id()));
  }

  private boolean markPaymentPending(CheckoutRecord current) {
    Instant now = clock.instant();
    Instant deadline = now.plus(paymentTimeout);
    boolean moved = unitOfWork.call(() -> {
      boolean updated = store.updateStatus(
          current.id(), CheckoutStatus.RESERVED, CheckoutStatus.PAYMENT_PENDING, now, deadline);
      if (updated) {
        store.upsertSagaStep(current.id(), SagaStep.CHARGE, SagaIds.charge(current.id()), "STARTED", now);
        writeEvent(reload(current.id()), CheckoutEvent.PAYMENT_PENDING, now);
      }
      return updated;
    });
    if (!moved && store.findCheckout(current.id()).map(CheckoutRecord::status).orElse(null) != CheckoutStatus.PAYMENT_PENDING) {
      return false;
    }
    return charge(reload(current.id()));
  }

  private boolean charge(CheckoutRecord current) {
    Instant now = clock.instant();
    if (current.paymentDeadline() != null && now.isAfter(current.paymentDeadline())) {
      return reconcileTimeout(current);
    }
    PaymentOutcome outcome = payment.charge(SagaIds.charge(current.id()), current.id(), current.total().minorUnits());
    Instant after = clock.instant();
    if (outcome == PaymentOutcome.AMBIGUOUS) {
      unitOfWork.call(() -> {
        if (store.updateStatus(
            current.id(), CheckoutStatus.PAYMENT_PENDING, CheckoutStatus.RECONCILIATION_REQUIRED, after, current.paymentDeadline())) {
          writeEvent(reload(current.id()), CheckoutEvent.RECONCILIATION_REQUIRED, after);
        }
        return null;
      });
      metrics.record("charge", "ambiguous");
      log.info("Checkout payment ambiguous checkout={}", current.id());
      return true;
    }
    if (outcome == PaymentOutcome.DECLINED) {
      unitOfWork.call(() -> {
        if (store.updateStatus(
            current.id(), CheckoutStatus.PAYMENT_PENDING, CheckoutStatus.COMPENSATING, after, current.paymentDeadline())) {
          store.upsertSagaStep(current.id(), SagaStep.CHARGE, SagaIds.charge(current.id()), "FAILED", after);
          writeEvent(reload(current.id()), CheckoutEvent.COMPENSATING, after);
        }
        return null;
      });
      metrics.record("charge", "declined");
      return compensate(reload(current.id()));
    }
    unitOfWork.call(() -> {
      if (store.updateStatus(current.id(), CheckoutStatus.PAYMENT_PENDING, CheckoutStatus.COMPLETED, after, null)) {
        store.upsertSagaStep(current.id(), SagaStep.CHARGE, SagaIds.charge(current.id()), "SUCCEEDED", after);
        writeEvent(reload(current.id()), CheckoutEvent.COMPLETED, after);
      }
      return null;
    });
    metrics.record("charge", "captured");
    return true;
  }

  private boolean reconcileTimeout(CheckoutRecord current) {
    PaymentOutcome outcome = payment.lookup(SagaIds.charge(current.id()));
    Instant now = clock.instant();
    if (outcome == PaymentOutcome.CAPTURED) {
      unitOfWork.call(() -> {
        if (store.updateStatus(current.id(), CheckoutStatus.PAYMENT_PENDING, CheckoutStatus.COMPLETED, now, null)) {
          store.upsertSagaStep(current.id(), SagaStep.CHARGE, SagaIds.charge(current.id()), "SUCCEEDED", now);
          writeEvent(reload(current.id()), CheckoutEvent.COMPLETED, now);
        }
        return null;
      });
      metrics.record("charge", "timeout-captured");
      return true;
    }
    unitOfWork.call(() -> {
      if (store.updateStatus(
          current.id(), CheckoutStatus.PAYMENT_PENDING, CheckoutStatus.RECONCILIATION_REQUIRED, now, current.paymentDeadline())) {
        writeEvent(reload(current.id()), CheckoutEvent.RECONCILIATION_REQUIRED, now);
      }
      return null;
    });
    metrics.record("charge", "timeout-unknown");
    return true;
  }

  private boolean compensate(CheckoutRecord current) {
    Instant now = clock.instant();
    PaymentOutcome paymentState = payment.lookup(SagaIds.charge(current.id()));
    if (paymentState == PaymentOutcome.CAPTURED) {
      unitOfWork.call(() -> {
        if (store.updateStatus(
            current.id(), CheckoutStatus.COMPENSATING, CheckoutStatus.RECONCILIATION_REQUIRED, now, current.paymentDeadline())) {
          writeEvent(reload(current.id()), CheckoutEvent.RECONCILIATION_REQUIRED, now);
        }
        return null;
      });
      metrics.record("compensate", "payment-captured");
      return true;
    }
    if (paymentState == PaymentOutcome.AMBIGUOUS) {
      unitOfWork.call(() -> {
        if (store.updateStatus(
            current.id(), CheckoutStatus.COMPENSATING, CheckoutStatus.RECONCILIATION_REQUIRED, now, current.paymentDeadline())) {
          writeEvent(reload(current.id()), CheckoutEvent.RECONCILIATION_REQUIRED, now);
        }
        return null;
      });
      metrics.record("compensate", "ambiguous");
      return true;
    }
    inventory.release(SagaIds.reserve(current.id()));
    Instant after = clock.instant();
    unitOfWork.call(() -> {
      if (store.updateStatus(current.id(), CheckoutStatus.COMPENSATING, CheckoutStatus.CANCELLED, after, null)) {
        store.upsertSagaStep(current.id(), SagaStep.RELEASE, SagaIds.reserve(current.id()), "COMPENSATED", after);
        writeEvent(reload(current.id()), CheckoutEvent.CANCELLED, after);
      }
      return null;
    });
    metrics.record("compensate", "cancelled");
    return true;
  }

  public boolean applyEvent(String payload) {
    CheckoutEvent event = read(payload);
    Instant now = clock.instant();
    boolean inserted = unitOfWork.call(() -> store.insertInbox(event.eventId(), now));
    if (!inserted) {
      metrics.record("inbox", "duplicate");
      return false;
    }
    CheckoutRecord current = store.findCheckout(event.checkoutId()).orElse(null);
    if (current != null && !current.status().terminal()) {
      CheckoutStatus proposed = parseStatus(event.status());
      if (proposed != null && current.status() != proposed && !CheckoutLifecycle.canApply(current.status(), proposed)
          && current.status().ordinal() > proposed.ordinal()) {
        metrics.record("inbox", "out-of-order");
      }
      advance(event.checkoutId());
    }
    metrics.record("inbox", "applied");
    return true;
  }

  private CheckoutStatus parseStatus(String status) {
    try {
      return CheckoutStatus.valueOf(status);
    } catch (RuntimeException ex) {
      return null;
    }
  }

  private void writeEvent(CheckoutRecord checkout, String type, Instant now) {
    CheckoutEvent event = new CheckoutEvent(
        UUID.randomUUID(), type, CheckoutEvent.VERSION, checkout.id(), checkout.status().name(), now);
    store.insertOutbox(event, write(event));
  }

  private CheckoutRecord reload(UUID id) {
    return store.findCheckout(id).orElseThrow();
  }

  private CheckoutEvent read(String payload) {
    try {
      return mapper.readValue(payload, CheckoutEvent.class);
    } catch (Exception ex) {
      throw new IllegalArgumentException("Event payload is invalid", ex);
    }
  }

  private String write(Object value) {
    try {
      return mapper.writeValueAsString(value);
    } catch (Exception ex) {
        throw new IllegalStateException("JSON write failed", ex);
    }
  }
}
