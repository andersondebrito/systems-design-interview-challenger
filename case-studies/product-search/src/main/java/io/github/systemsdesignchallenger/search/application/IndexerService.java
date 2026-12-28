package io.github.systemsdesignchallenger.search.application;

import io.github.systemsdesignchallenger.search.domain.ProductEvent;
import io.github.systemsdesignchallenger.search.domain.ProjectionDecision;
import io.github.systemsdesignchallenger.search.domain.ProjectionPolicy;
import io.github.systemsdesignchallenger.search.domain.SearchException;
import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.ObjectMapper;

public final class IndexerService {
  private static final Logger log = LoggerFactory.getLogger(IndexerService.class);

  private final CatalogStore store;
  private final UnitOfWork unitOfWork;
  private final ProductIndex index;
  private final Clock clock;
  private final ObjectMapper mapper;
  private final SearchMetrics metrics;
  private final int maxAttempts;

  public IndexerService(
      CatalogStore store,
      UnitOfWork unitOfWork,
      ProductIndex index,
      Clock clock,
      ObjectMapper mapper,
      SearchMetrics metrics,
      int maxAttempts) {
    this.store = store;
    this.unitOfWork = unitOfWork;
    this.index = index;
    this.clock = clock;
    this.mapper = mapper;
    this.metrics = metrics;
    this.maxAttempts = maxAttempts;
  }

  public void apply(String payload) {
    ProductEvent event;
    try {
      event = mapper.readValue(payload, ProductEvent.class);
    } catch (RuntimeException ex) {
      metrics.record("index", "invalid");
      throw new SearchException(SearchException.Kind.INVALID_REQUEST, "Event is invalid");
    }
    if (store.inboxContains(event.eventId())) {
      metrics.record("index", "duplicate");
      return;
    }
    RuntimeException last = null;
    for (int attempt = 1; attempt <= maxAttempts; attempt++) {
      try {
        applyOnce(event);
        return;
      } catch (RuntimeException ex) {
        last = ex;
        metrics.record("index", "retry");
        log.warn("Index apply failed event={} attempt={}", event.eventId(), attempt);
      }
    }
    unitOfWork.call(() -> {
      store.insertDeadLetter(
          event.eventId(), event.productId(), "index apply exhausted", payload, maxAttempts, clock.instant());
      store.insertInbox(event.eventId(), clock.instant());
      return null;
    });
    metrics.record("index", "dead-letter");
    if (last != null) {
      log.warn("Index event moved to dead letter event={}", event.eventId());
    }
  }

  public void replay(UUID eventId) {
    CatalogStore.DeadLetter letter = store.findDeadLetter(eventId)
        .orElseThrow(() -> new SearchException(SearchException.Kind.NOT_FOUND, "Dead letter not found"));
    apply(letter.payload());
    unitOfWork.call(() -> {
      store.markDeadLetterReplayed(eventId, clock.instant());
      return null;
    });
  }

  private void applyOnce(ProductEvent event) {
    CatalogStore.ProjectionRow current = store.findProjection(event.productId()).orElse(null);
    ProjectionDecision decision = ProjectionPolicy.decide(
        current == null ? null : current.appliedVersion(),
        current != null && current.tombstone(),
        event.productVersion(),
        event.deleted());
    if (decision != ProjectionDecision.APPLY) {
      unitOfWork.call(() -> {
        store.insertInbox(event.eventId(), clock.instant());
        return null;
      });
      metrics.record("index", decision.name().toLowerCase());
      return;
    }
    if (event.deleted()) {
      index.delete(event.productId());
    } else {
      CatalogStore.StoredProduct product = store.findProduct(event.productId())
          .orElseThrow(() -> new SearchException(SearchException.Kind.NOT_FOUND, "Product not found"));
      if (product.deletedAt() != null) {
        index.delete(event.productId());
      } else {
        index.upsert(product);
      }
    }
    unitOfWork.call(() -> {
      store.upsertProjection(event.productId(), event.productVersion(), event.deleted(), clock.instant());
      store.insertInbox(event.eventId(), clock.instant());
      return null;
    });
    metrics.record("index", "applied");
  }
}
