package io.github.systemsdesignchallenger.search.application;

import java.util.UUID;

public record SearchHit(
    UUID id,
    String tenantId,
    String sku,
    String name,
    String category,
    int priceCents,
    String visibility,
    long version,
    double score) {}
