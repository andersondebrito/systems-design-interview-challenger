package io.github.systemsdesignchallenger.payment.domain;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

public final class PaymentLifecycle {
  private static final Map<PaymentStatus, Set<PaymentStatus>> ALLOWED = Map.of(
      PaymentStatus.CREATED, EnumSet.of(PaymentStatus.AUTH_PENDING),
      PaymentStatus.AUTH_PENDING, EnumSet.of(PaymentStatus.AUTHORIZED, PaymentStatus.DECLINED, PaymentStatus.UNKNOWN),
      PaymentStatus.AUTHORIZED, EnumSet.of(PaymentStatus.CAPTURED, PaymentStatus.UNKNOWN),
      PaymentStatus.CAPTURED, EnumSet.of(PaymentStatus.REFUNDED, PaymentStatus.UNKNOWN, PaymentStatus.CAPTURED),
      PaymentStatus.UNKNOWN, EnumSet.of(
          PaymentStatus.AUTHORIZED, PaymentStatus.CAPTURED, PaymentStatus.DECLINED, PaymentStatus.REFUNDED, PaymentStatus.UNKNOWN),
      PaymentStatus.DECLINED, EnumSet.noneOf(PaymentStatus.class),
      PaymentStatus.REFUNDED, EnumSet.noneOf(PaymentStatus.class));

  private PaymentLifecycle() {}

  public static void require(PaymentStatus from, PaymentStatus to) {
    if (from == to) {
      return;
    }
    Set<PaymentStatus> next = ALLOWED.get(from);
    if (next == null || !next.contains(to)) {
      throw new PaymentException(
          PaymentException.Kind.ILLEGAL_TRANSITION,
          "Cannot move payment from " + from + " to " + to);
    }
  }

  public static boolean canApply(PaymentStatus current, PaymentStatus proposed) {
    if (current == proposed) {
      return false;
    }
    Set<PaymentStatus> next = ALLOWED.get(current);
    return next != null && next.contains(proposed);
  }

  public static void requireCaptureAllowed(PaymentStatus status) {
    if (status != PaymentStatus.AUTHORIZED) {
      throw new PaymentException(PaymentException.Kind.ILLEGAL_TRANSITION, "Capture requires AUTHORIZED");
    }
  }

  public static void requireRefundAllowed(PaymentStatus status, long captured, long refunded, long amount) {
    if (status != PaymentStatus.CAPTURED) {
      throw new PaymentException(PaymentException.Kind.ILLEGAL_TRANSITION, "Refund requires CAPTURED");
    }
    if (amount < 1 || refunded + amount > captured) {
      throw new PaymentException(PaymentException.Kind.CONFLICT, "Refund exceeds captured amount");
    }
  }
}
