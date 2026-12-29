package io.github.systemsdesignchallenger.checkout.application;

import io.github.systemsdesignchallenger.checkout.domain.PaymentOutcome;
import java.util.UUID;

public interface PaymentPort {
  PaymentOutcome charge(UUID intentId, UUID checkoutId, long amountMinor);

  PaymentOutcome voidPayment(UUID intentId);

  PaymentOutcome lookup(UUID intentId);

  int captureCount();
}
