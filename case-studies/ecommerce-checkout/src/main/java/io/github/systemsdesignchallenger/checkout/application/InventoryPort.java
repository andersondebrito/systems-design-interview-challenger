package io.github.systemsdesignchallenger.checkout.application;

import java.util.List;
import java.util.UUID;

public interface InventoryPort {
  enum ReserveResult {
    RESERVED,
    ALREADY_RESERVED,
    INSUFFICIENT
  }

  ReserveResult reserve(UUID reservationId, UUID checkoutId, List<CheckoutLine> lines);

  void release(UUID reservationId);

  int available(String sku);

  int reserved(String sku);
}
