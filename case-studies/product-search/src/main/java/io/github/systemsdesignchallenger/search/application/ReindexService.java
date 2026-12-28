package io.github.systemsdesignchallenger.search.application;

import io.github.systemsdesignchallenger.search.domain.SearchException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ReindexService {
  private static final Logger log = LoggerFactory.getLogger(ReindexService.class);

  private final CatalogStore store;
  private final UnitOfWork unitOfWork;
  private final ProductIndex index;
  private final IndexerService indexer;
  private final OutboxRelay relay;
  private final Clock clock;
  private final SearchMetrics metrics;
  private final String alias;

  public ReindexService(
      CatalogStore store,
      UnitOfWork unitOfWork,
      ProductIndex index,
      IndexerService indexer,
      OutboxRelay relay,
      Clock clock,
      SearchMetrics metrics,
      String alias) {
    this.store = store;
    this.unitOfWork = unitOfWork;
    this.index = index;
    this.indexer = indexer;
    this.relay = relay;
    this.clock = clock;
    this.metrics = metrics;
    this.alias = alias;
  }

  public ReindexResult reindex() {
    if (!index.available()) {
      throw new SearchException(SearchException.Kind.UNAVAILABLE, "Search index is unavailable");
    }
    Instant watermark = clock.instant();
    UUID runId = UUID.randomUUID();
    String target = alias + "-v" + watermark.toEpochMilli();
    unitOfWork.call(() -> {
      store.insertReindexRun(runId, alias, target, watermark, clock.instant());
      return null;
    });
    try {
      index.createIndex(target);
      List<CatalogStore.StoredProduct> live = store.listLiveProducts();
      index.bulkIndex(target, live);
      relay.publishBatch();
      index.swapAlias(target);
      catchUp();
      unitOfWork.call(() -> {
        store.finishReindexRun(runId, "SWAPPED", clock.instant());
        return null;
      });
      metrics.record("reindex", "swapped");
      log.info("Reindex swapped alias={} target={} products={}", alias, target, live.size());
      return new ReindexResult(runId, target, live.size(), watermark);
    } catch (RuntimeException ex) {
      unitOfWork.call(() -> {
        store.finishReindexRun(runId, "FAILED", clock.instant());
        return null;
      });
      metrics.record("reindex", "failed");
      throw ex;
    }
  }

  public void catchUp() {
    relay.publishBatch();
    for (CatalogStore.StoredProduct product : store.listLiveProducts()) {
      CatalogStore.ProjectionRow row = store.findProjection(product.id()).orElse(null);
      if (row == null || row.appliedVersion() < product.version() || row.tombstone()) {
        index.upsert(product);
        unitOfWork.call(() -> {
          store.upsertProjection(product.id(), product.version(), false, clock.instant());
          return null;
        });
      }
    }
  }

  public Diagnostics diagnostics() {
    return new Diagnostics(
        store.unpublishedCount(),
        store.listDeadLetters().size(),
        store.maxCatalogVersion(),
        store.maxIndexedVersion(),
        index.available());
  }

  public record ReindexResult(UUID runId, String targetIndex, int products, Instant watermark) {}

  public record Diagnostics(
      int unpublished, int deadLetters, long catalogVersion, long indexedVersion, boolean searchAvailable) {}
}
