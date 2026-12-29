package io.github.systemsdesignchallenger.payment.application;

import java.time.Instant;
import java.util.UUID;

public record PaymentView(
    UUID id,
    String ownerId,
    String status,
    String currency,
    long amountMinor,
    long capturedMinor,
    long refundedMinor,
    long version,
    boolean manualReview,
    Instant createdAt,
    Instant updatedAt) {}
