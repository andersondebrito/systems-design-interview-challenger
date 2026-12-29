package io.github.systemsdesignchallenger.checkout.application;

import io.github.systemsdesignchallenger.checkout.domain.CatalogPrice;
import io.github.systemsdesignchallenger.checkout.domain.CheckoutEvent;
import io.github.systemsdesignchallenger.checkout.domain.CheckoutException;
import io.github.systemsdesignchallenger.checkout.domain.CheckoutLifecycle;
import io.github.systemsdesignchallenger.checkout.domain.CheckoutStatus;
import io.github.systemsdesignchallenger.checkout.domain.IdempotencyKey;
import io.github.systemsdesignchallenger.checkout.domain.Money;
import io.github.systemsdesignchallenger.checkout.domain.OwnerId;
import io.github.systemsdesignchallenger.checkout.domain.PaymentOutcome;
import io.github.systemsdesignchallenger.checkout.domain.Quantity;
import io.github.systemsdesignchallenger.checkout.domain.RequestFingerprint;
import io.github.systemsdesignchallenger.checkout.domain.SagaStep;
import io.github.systemsdesignchallenger.checkout.domain.Sku;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import tools.jackson.databind.ObjectMapper;

public final class CheckoutService {
  private final CheckoutStore store;
  private final InventoryPort inventory;
  private final PaymentPort payment;
  private final UnitOfWork unitOfWork;
  private final Clock clock;
  private final ObjectMapper mapper;
  private final CheckoutMetrics metrics;
  private final RollbackSwitch rollbackSwitch;
  private final SagaOrchestrator saga;

  public CheckoutService(
      CheckoutStore store,
      InventoryPort inventory,
      PaymentPort payment,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      CheckoutMetrics metrics,
      RollbackSwitch rollbackSwitch,
      SagaOrchestrator saga) {
    this.store = store;
    this.inventory = inventory;
    this.payment = payment;
    this.unitOfWork = unitOfWork;
    this.clock = clock;
    this.mapper = mapper;
    this.metrics = metrics;
    this.rollbackSwitch = rollbackSwitch;
    this.saga = saga;
  }

  public CommandResult create(OwnerId owner, IdempotencyKey key, List<LineRequest> lines, Long clientTotalMinor) {
    if (lines == null || lines.isEmpty() || lines.size() > 10) {
      throw new CheckoutException(CheckoutException.Kind.INVALID_REQUEST, "Checkout needs between 1 and 10 lines");
    }
    String fingerprint = RequestFingerprint.of(canonical(lines, clientTotalMinor));
    return unitOfWork.call(() -> {
      var existing = store.findIdempotency(owner, "CREATE", key.value());
      if (existing.isPresent()) {
        if (!existing.get().requestHash().equals(fingerprint)) {
          throw new CheckoutException(CheckoutException.Kind.IDEMPOTENCY_CONFLICT, "Idempotency-Key was reused with a different payload");
        }
        metrics.record("create", "replay");
        return new CommandResult(existing.get().status(), existing.get().body(), true);
      }
      List<CheckoutLine> priced = price(lines);
      Money total = priced.stream().map(CheckoutLine::lineTotal).reduce(Money.ofMinor(0), Money::plus);
      if (total.minorUnits() <= 0) {
        throw new CheckoutException(CheckoutException.Kind.INVALID_REQUEST, "Checkout total must be positive");
      }
      CatalogPrice.rejectTampered(total, clientTotalMinor);
      Instant now = clock.instant();
      UUID id = UUID.randomUUID();
      CheckoutRecord checkout = new CheckoutRecord(
          id, owner, CheckoutStatus.NEW, total, 0, now, now, null, priced);
      store.insertCheckout(checkout);
      store.upsertSagaStep(id, SagaStep.RESERVE, SagaIds.reserve(id), "PENDING", now);
      store.upsertSagaStep(id, SagaStep.CHARGE, SagaIds.charge(id), "PENDING", now);
      writeEvent(checkout, CheckoutEvent.ACCEPTED, now);
      if (rollbackSwitch.consume()) {
        throw new IllegalStateException("Injected failure before commit");
      }
      CheckoutView view = toView(checkout);
      String body = write(view);
      store.saveIdempotency(owner, "CREATE", key.value(), new StoredResponse(fingerprint, 201, body), now);
      metrics.record("create", "accepted");
      return new CommandResult(201, body, false);
    });
  }

  public CheckoutView get(OwnerId owner, UUID id) {
    CheckoutRecord checkout = store.findCheckout(id)
        .orElseThrow(() -> new CheckoutException(CheckoutException.Kind.NOT_FOUND, "Checkout was not found"));
    if (!checkout.ownerId().equals(owner)) {
      throw new CheckoutException(CheckoutException.Kind.NOT_FOUND, "Checkout was not found");
    }
    return toView(checkout);
  }

  public CommandResult cancel(OwnerId owner, UUID id, IdempotencyKey key) {
    String fingerprint = RequestFingerprint.of("CANCEL\n" + id);
    CommandResult result = unitOfWork.call(() -> {
      var existing = store.findIdempotency(owner, "CANCEL", key.value());
      if (existing.isPresent()) {
        if (!existing.get().requestHash().equals(fingerprint)) {
          throw new CheckoutException(CheckoutException.Kind.IDEMPOTENCY_CONFLICT, "Idempotency-Key was reused with a different payload");
        }
        return new CommandResult(existing.get().status(), existing.get().body(), true);
      }
      CheckoutRecord checkout = store.lockCheckout(id)
          .orElseThrow(() -> new CheckoutException(CheckoutException.Kind.NOT_FOUND, "Checkout was not found"));
      if (!checkout.ownerId().equals(owner)) {
        throw new CheckoutException(CheckoutException.Kind.NOT_FOUND, "Checkout was not found");
      }
      Instant now = clock.instant();
      if (checkout.status() == CheckoutStatus.CANCELLED) {
        String body = write(toView(checkout));
        store.saveIdempotency(owner, "CANCEL", key.value(), new StoredResponse(fingerprint, 200, body), now);
        return new CommandResult(200, body, false);
      }
      if (checkout.status() == CheckoutStatus.COMPLETED || checkout.status() == CheckoutStatus.FAILED) {
        throw new CheckoutException(CheckoutException.Kind.ILLEGAL_TRANSITION, "Completed or failed checkout cannot be cancelled");
      }
      if (checkout.status() == CheckoutStatus.RECONCILIATION_REQUIRED) {
        throw new CheckoutException(CheckoutException.Kind.CONFLICT, "Ambiguous payment requires operator reconciliation");
      }
      if (checkout.status() == CheckoutStatus.NEW) {
        CheckoutLifecycle.require(checkout.status(), CheckoutStatus.CANCELLED);
        store.updateStatus(id, CheckoutStatus.NEW, CheckoutStatus.CANCELLED, now, null);
        CheckoutRecord cancelled = reload(id);
        writeEvent(cancelled, CheckoutEvent.CANCELLED, now);
        String body = write(toView(cancelled));
        store.saveIdempotency(owner, "CANCEL", key.value(), new StoredResponse(fingerprint, 200, body), now);
        metrics.record("cancel", "cancelled");
        return new CommandResult(200, body, false);
      }
      if (!checkout.status().cancellable() && checkout.status() != CheckoutStatus.COMPENSATING) {
        throw new CheckoutException(CheckoutException.Kind.ILLEGAL_TRANSITION, "Checkout cannot be cancelled");
      }
      if (checkout.status() != CheckoutStatus.COMPENSATING) {
        CheckoutLifecycle.require(checkout.status(), CheckoutStatus.COMPENSATING);
        store.updateStatus(id, checkout.status(), CheckoutStatus.COMPENSATING, now, checkout.paymentDeadline());
        writeEvent(reload(id), CheckoutEvent.COMPENSATING, now);
      }
      return null;
    });
    if (result != null) {
      return result;
    }
    saga.advance(id);
    CheckoutView view = get(owner, id);
    String body = write(view);
    unitOfWork.call(() -> {
      store.saveIdempotency(owner, "CANCEL", key.value(), new StoredResponse(fingerprint, 200, body), clock.instant());
      return null;
    });
    metrics.record("cancel", view.status().toLowerCase());
    return new CommandResult(200, body, false);
  }

  public CheckoutView reconcile(UUID id, String decision) {
    if (decision == null || (!decision.equals("MARK_PAID") && !decision.equals("VOID_AND_RELEASE"))) {
      throw new CheckoutException(CheckoutException.Kind.INVALID_REQUEST, "Decision must be MARK_PAID or VOID_AND_RELEASE");
    }
    CheckoutRecord checkout = unitOfWork.call(() -> store.lockCheckout(id)
        .orElseThrow(() -> new CheckoutException(CheckoutException.Kind.NOT_FOUND, "Checkout was not found")));
    if (checkout.status() != CheckoutStatus.RECONCILIATION_REQUIRED) {
      throw new CheckoutException(CheckoutException.Kind.CONFLICT, "Checkout is not waiting for reconciliation");
    }
    PaymentOutcome outcome = payment.lookup(SagaIds.charge(id));
    Instant now = clock.instant();
    if ("MARK_PAID".equals(decision)) {
      if (outcome != PaymentOutcome.CAPTURED) {
        throw new CheckoutException(CheckoutException.Kind.CONFLICT, "Provider lookup is not captured");
      }
      unitOfWork.call(() -> {
        store.updateStatus(id, CheckoutStatus.RECONCILIATION_REQUIRED, CheckoutStatus.COMPLETED, now, null);
        store.upsertSagaStep(id, SagaStep.CHARGE, SagaIds.charge(id), "SUCCEEDED", now);
        writeEvent(reload(id), CheckoutEvent.COMPLETED, now);
        return null;
      });
      metrics.record("reconcile", "paid");
    } else {
      if (outcome == PaymentOutcome.CAPTURED) {
        payment.voidPayment(SagaIds.charge(id));
      } else if (outcome == PaymentOutcome.AMBIGUOUS) {
        throw new CheckoutException(CheckoutException.Kind.CONFLICT, "Provider outcome is still unknown");
      }
      unitOfWork.call(() -> {
        store.updateStatus(id, CheckoutStatus.RECONCILIATION_REQUIRED, CheckoutStatus.COMPENSATING, now, null);
        writeEvent(reload(id), CheckoutEvent.COMPENSATING, now);
        return null;
      });
      saga.advance(id);
      metrics.record("reconcile", "released");
    }
    return toView(reload(id));
  }

  public Diagnostics diagnostics() {
    return new Diagnostics(store.unpublishedCount(), payment.captureCount(), inventory.available("sku-pen"));
  }

  public CheckoutView toView(CheckoutRecord checkout) {
    List<CheckoutView.LineView> lines = checkout.lines().stream()
        .map(line -> new CheckoutView.LineView(
            line.sku().value(),
            line.quantity().value(),
            line.unitPrice().minorUnits(),
            line.lineTotal().minorUnits()))
        .toList();
    return new CheckoutView(
        checkout.id(),
        checkout.ownerId().value(),
        checkout.status().name(),
        "USD",
        checkout.total().minorUnits(),
        checkout.createdAt(),
        checkout.updatedAt(),
        lines);
  }

  private List<CheckoutLine> price(List<LineRequest> requests) {
    Map<String, Integer> merged = new LinkedHashMap<>();
    for (LineRequest request : requests) {
      Sku sku = Sku.parse(request.sku());
      Quantity quantity = new Quantity(request.quantity());
      merged.merge(sku.value(), quantity.value(), Integer::sum);
    }
    List<CheckoutLine> lines = new ArrayList<>();
    int lineNo = 1;
    for (Map.Entry<String, Integer> entry : merged.entrySet()) {
      Sku sku = Sku.parse(entry.getKey());
      Quantity quantity = new Quantity(entry.getValue());
      CatalogItem item = store.findCatalog(sku)
          .orElseThrow(() -> new CheckoutException(CheckoutException.Kind.INVALID_REQUEST, "SKU is not in the catalog"));
      Money lineTotal = CatalogPrice.lineTotal(item.unitPrice(), quantity);
      lines.add(new CheckoutLine(lineNo++, sku, quantity, item.unitPrice(), lineTotal));
    }
    return lines;
  }

  private void writeEvent(CheckoutRecord checkout, String type, Instant now) {
    CheckoutEvent event = new CheckoutEvent(
        UUID.randomUUID(), type, CheckoutEvent.VERSION, checkout.id(), checkout.status().name(), now);
    store.insertOutbox(event, write(event));
  }

  private CheckoutRecord reload(UUID id) {
    return store.findCheckout(id)
        .orElseThrow(() -> new CheckoutException(CheckoutException.Kind.NOT_FOUND, "Checkout was not found"));
  }

  private String canonical(List<LineRequest> lines, Long clientTotalMinor) {
    StringBuilder builder = new StringBuilder("CREATE");
    for (LineRequest line : lines) {
      builder.append('\n').append(line.sku()).append(':').append(line.quantity());
    }
    builder.append('\n').append(clientTotalMinor == null ? "" : clientTotalMinor);
    return builder.toString();
  }

  private String write(Object value) {
    try {
      return mapper.writeValueAsString(value);
    } catch (Exception ex) {
      throw new IllegalStateException("JSON write failed", ex);
    }
  }

  public record LineRequest(String sku, int quantity) {}

  public record Diagnostics(int unpublishedEvents, int capturedPayments, int penAvailable) {}
}
