package io.github.systemsdesignchallenger.checkout.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CheckoutView(
    UUID id,
    String ownerId,
    String status,
    String currency,
    long totalMinor,
    Instant createdAt,
    Instant updatedAt,
    List<LineView> lines) {
  public record LineView(String sku, int quantity, long unitPriceMinor, long lineTotalMinor) {}
}
