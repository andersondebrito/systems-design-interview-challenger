package io.github.systemsdesignchallenger.search.domain;

import java.time.Instant;
import java.util.UUID;

public record ProductEvent(
    UUID eventId,
    String eventType,
    int eventVersion,
    Instant occurredAt,
    String correlationId,
    UUID productId,
    String tenantId,
    long productVersion,
    boolean tombstone) {

  public ProductEvent {
    if (eventId == null || productId == null || occurredAt == null) {
      throw new SearchException(SearchException.Kind.INVALID_REQUEST, "Event is invalid");
    }
    if (eventVersion != 1) {
      throw new SearchException(SearchException.Kind.INVALID_REQUEST, "Event version is unsupported");
    }
    if (!"product.created".equals(eventType)
        && !"product.updated".equals(eventType)
        && !"product.deleted".equals(eventType)) {
      throw new SearchException(SearchException.Kind.INVALID_REQUEST, "Event type is invalid");
    }
    TenantId.parse(tenantId);
    if (productVersion < 1) {
      throw new SearchException(SearchException.Kind.INVALID_REQUEST, "Product version is invalid");
    }
  }

  public boolean deleted() {
    return tombstone || "product.deleted".equals(eventType);
  }
}
