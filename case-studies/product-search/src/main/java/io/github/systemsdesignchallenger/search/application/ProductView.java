package io.github.systemsdesignchallenger.search.application;

import java.time.Instant;
import java.util.UUID;

public record ProductView(
    UUID id,
    String tenantId,
    String sku,
    String name,
    String description,
    String category,
    int priceCents,
    String visibility,
    long version,
    Instant updatedAt) {}
