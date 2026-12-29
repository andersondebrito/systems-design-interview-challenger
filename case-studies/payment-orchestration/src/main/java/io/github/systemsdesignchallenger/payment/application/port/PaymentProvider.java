package io.github.systemsdesignchallenger.payment.application.port;

import io.github.systemsdesignchallenger.payment.domain.ProviderOutcome;
import java.util.UUID;

public interface PaymentProvider {
  record Result(ProviderOutcome outcome, boolean acceptedRemotely) {}

  Result authorize(UUID paymentId, String providerKey, long amountMinor);

  Result capture(UUID paymentId, String providerKey, long amountMinor);

  Result refund(UUID paymentId, String providerKey, long amountMinor);

  Result status(UUID paymentId, String providerKey);

  int effectCount();
}
