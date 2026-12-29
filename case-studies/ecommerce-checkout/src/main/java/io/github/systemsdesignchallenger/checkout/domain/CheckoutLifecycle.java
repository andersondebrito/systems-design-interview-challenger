package io.github.systemsdesignchallenger.checkout.domain;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

public final class CheckoutLifecycle {
  private static final Map<CheckoutStatus, Set<CheckoutStatus>> ALLOWED = Map.of(
      CheckoutStatus.NEW, EnumSet.of(CheckoutStatus.RESERVING, CheckoutStatus.CANCELLED),
      CheckoutStatus.RESERVING, EnumSet.of(CheckoutStatus.RESERVED, CheckoutStatus.FAILED, CheckoutStatus.COMPENSATING),
      CheckoutStatus.RESERVED, EnumSet.of(CheckoutStatus.PAYMENT_PENDING, CheckoutStatus.COMPENSATING),
      CheckoutStatus.PAYMENT_PENDING, EnumSet.of(
          CheckoutStatus.COMPLETED, CheckoutStatus.COMPENSATING, CheckoutStatus.RECONCILIATION_REQUIRED),
      CheckoutStatus.COMPENSATING, EnumSet.of(CheckoutStatus.CANCELLED, CheckoutStatus.FAILED),
      CheckoutStatus.RECONCILIATION_REQUIRED, EnumSet.of(CheckoutStatus.COMPLETED, CheckoutStatus.COMPENSATING),
      CheckoutStatus.COMPLETED, EnumSet.noneOf(CheckoutStatus.class),
      CheckoutStatus.CANCELLED, EnumSet.noneOf(CheckoutStatus.class),
      CheckoutStatus.FAILED, EnumSet.noneOf(CheckoutStatus.class));

  private CheckoutLifecycle() {}

  public static void require(CheckoutStatus from, CheckoutStatus to) {
    if (from == to) {
      return;
    }
    Set<CheckoutStatus> next = ALLOWED.get(from);
    if (next == null || !next.contains(to)) {
      throw new CheckoutException(
          CheckoutException.Kind.ILLEGAL_TRANSITION,
          "Cannot move checkout from " + from + " to " + to);
    }
  }

  public static boolean canApply(CheckoutStatus current, CheckoutStatus proposed) {
    if (current == proposed) {
      return false;
    }
    Set<CheckoutStatus> next = ALLOWED.get(current);
    return next != null && next.contains(proposed);
  }
}
