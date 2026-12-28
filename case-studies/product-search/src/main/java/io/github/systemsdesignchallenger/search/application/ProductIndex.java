package io.github.systemsdesignchallenger.search.application;

import io.github.systemsdesignchallenger.search.domain.SearchCursor;
import io.github.systemsdesignchallenger.search.domain.TenantId;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface ProductIndex {
  void ensureAlias();

  void upsert(CatalogStore.StoredProduct product);

  void delete(UUID productId);

  IndexedSearch search(
      TenantId tenant, String query, String category, SearchCursor cursor, int limit);

  String createIndex(String indexName);

  void bulkIndex(String indexName, List<CatalogStore.StoredProduct> products);

  void swapAlias(String newIndex);

  boolean available();

  record IndexedSearch(List<SearchHit> hits, SearchCursor next, Map<String, Long> facets, String pitId) {}
}
