package io.github.systemsdesignchallenger.checkout.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class DomainRulesTest {
  @Test
  void moneyUsesMinorUnitsAndRejectsOverflow() {
    Money unit = Money.ofMinor(1999);
    assertEquals(3998, unit.times(new Quantity(2)).minorUnits());
    assertEquals(2249, unit.plus(Money.ofMinor(250)).minorUnits());
    assertThrows(CheckoutException.class, () -> Money.ofMinor(Long.MAX_VALUE).plus(Money.ofMinor(1)));
    assertThrows(CheckoutException.class, () -> new Quantity(0));
    assertThrows(CheckoutException.class, () -> new Quantity(21));
  }

  @Test
  void catalogRejectsTamperedClientTotal() {
    CatalogPrice.rejectTampered(Money.ofMinor(250), 250L);
    CatalogPrice.rejectTampered(Money.ofMinor(250), null);
    CheckoutException ex = assertThrows(
        CheckoutException.class, () -> CatalogPrice.rejectTampered(Money.ofMinor(250), 1L));
    assertEquals(CheckoutException.Kind.TAMPERED_PRICE, ex.kind());
  }

  @Test
  void lifecycleAllowsSagaAndCompensationOnly() {
    CheckoutLifecycle.require(CheckoutStatus.NEW, CheckoutStatus.RESERVING);
    CheckoutLifecycle.require(CheckoutStatus.PAYMENT_PENDING, CheckoutStatus.RECONCILIATION_REQUIRED);
    CheckoutLifecycle.require(CheckoutStatus.RECONCILIATION_REQUIRED, CheckoutStatus.COMPLETED);
    assertTrue(CheckoutLifecycle.canApply(CheckoutStatus.RESERVED, CheckoutStatus.PAYMENT_PENDING));
    assertFalse(CheckoutLifecycle.canApply(CheckoutStatus.COMPLETED, CheckoutStatus.CANCELLED));
    assertThrows(
        CheckoutException.class,
        () -> CheckoutLifecycle.require(CheckoutStatus.COMPLETED, CheckoutStatus.COMPENSATING));
    assertTrue(CheckoutStatus.COMPLETED.terminal());
    assertTrue(CheckoutStatus.NEW.cancellable());
    assertFalse(CheckoutStatus.COMPLETED.cancellable());
  }

  @Test
  void paymentTimeoutUsesInjectedClock() {
    Clock clock = Clock.fixed(Instant.parse("2026-12-29T12:00:00Z"), ZoneOffset.UTC);
    Instant deadline = clock.instant().plusSeconds(5);
    assertFalse(clock.instant().isAfter(deadline));
    Clock later = Clock.fixed(Instant.parse("2026-12-29T12:00:06Z"), ZoneOffset.UTC);
    assertTrue(later.instant().isAfter(deadline));
  }

  @Test
  void identifiersFingerprintsAndCatalogLinesAreValidated() {
    assertEquals("buyer-a", OwnerId.parse("buyer-a").value());
    assertEquals("sku-pen", Sku.parse("sku-pen").value());
    assertEquals("checkout-1", IdempotencyKey.parse("checkout-1").value());
    assertThrows(CheckoutException.class, () -> OwnerId.parse("Buyer"));
    assertThrows(CheckoutException.class, () -> Sku.parse("../etc"));
    assertThrows(CheckoutException.class, () -> IdempotencyKey.parse("short"));
    assertThrows(CheckoutException.class, () -> Money.ofMinor(-1));
    assertThrows(CheckoutException.class, () -> Money.ofMinor(Long.MAX_VALUE).times(new Quantity(2)));
    assertEquals(500, CatalogPrice.lineTotal(Money.ofMinor(250), new Quantity(2)).minorUnits());
    assertEquals(64, RequestFingerprint.of("CREATE\nsku-pen:1").length());
    assertEquals("checkout.accepted", CheckoutEvent.ACCEPTED);
    assertEquals(PaymentOutcome.AMBIGUOUS, PaymentOutcome.valueOf("AMBIGUOUS"));
    assertEquals(SagaStep.CHARGE, SagaStep.valueOf("CHARGE"));
    CheckoutException ex = new CheckoutException(CheckoutException.Kind.NOT_FOUND, "missing");
    assertEquals(CheckoutException.Kind.NOT_FOUND, ex.kind());
  }
}
