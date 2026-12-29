package io.github.systemsdesignchallenger.checkout.application;

import io.github.systemsdesignchallenger.checkout.domain.CheckoutStatus;
import io.github.systemsdesignchallenger.checkout.domain.Money;
import io.github.systemsdesignchallenger.checkout.domain.OwnerId;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CheckoutRecord(
    UUID id,
    OwnerId ownerId,
    CheckoutStatus status,
    Money total,
    long version,
    Instant createdAt,
    Instant updatedAt,
    Instant paymentDeadline,
    List<CheckoutLine> lines) {}
