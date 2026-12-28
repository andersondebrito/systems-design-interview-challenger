package io.github.systemsdesignchallenger.search.application;

import io.github.systemsdesignchallenger.search.domain.AclPolicy;
import io.github.systemsdesignchallenger.search.domain.Category;
import io.github.systemsdesignchallenger.search.domain.PageLimit;
import io.github.systemsdesignchallenger.search.domain.SearchCursor;
import io.github.systemsdesignchallenger.search.domain.SearchException;
import io.github.systemsdesignchallenger.search.domain.SearchQuery;
import io.github.systemsdesignchallenger.search.domain.TenantId;
import io.github.systemsdesignchallenger.search.domain.Visibility;
import java.util.ArrayList;
import java.util.List;

public final class SearchService {
  public static final String FRESHNESS_POLICY =
      "Search is a derived projection. Writes commit to PostgreSQL first. Hits can lag until the indexer applies the event. Permission checks run again against the catalog.";

  private final CatalogStore store;
  private final CatalogService catalog;
  private final ProductIndex index;
  private final SearchMetrics metrics;

  public SearchService(CatalogStore store, CatalogService catalog, ProductIndex index, SearchMetrics metrics) {
    this.store = store;
    this.catalog = catalog;
    this.index = index;
    this.metrics = metrics;
  }

  public SearchPage search(String username, String queryRaw, String categoryRaw, String cursorRaw, Integer limitRaw) {
    Account account = catalog.requireAccount(username);
    SearchQuery query = new SearchQuery(queryRaw);
    String category = categoryRaw == null || categoryRaw.isBlank() ? null : Category.parse(categoryRaw).value();
    PageLimit limit = PageLimit.parse(limitRaw);
    SearchCursor cursor = cursorRaw == null || cursorRaw.isBlank() ? null : SearchCursor.parse(cursorRaw);
    if (!index.available()) {
      metrics.record("search", "unavailable");
      throw new SearchException(SearchException.Kind.UNAVAILABLE, "Search index is unavailable");
    }
    ProductIndex.IndexedSearch indexed;
    try {
      indexed = index.search(TenantId.parse(account.tenantId()), query.value(), category, cursor, limit.value());
    } catch (SearchException ex) {
      throw ex;
    } catch (RuntimeException ex) {
      metrics.record("search", "unavailable");
      throw new SearchException(SearchException.Kind.UNAVAILABLE, "Search index is unavailable");
    }
    List<SearchHit> authorized = new ArrayList<>();
    for (SearchHit hit : indexed.hits()) {
      store.findProduct(hit.id()).ifPresent(product -> {
        if (AclPolicy.canRead(
            TenantId.parse(account.tenantId()),
            TenantId.parse(product.tenantId()),
            Visibility.parse(product.visibility()),
            product.deletedAt() != null)) {
          authorized.add(new SearchHit(
              product.id(),
              product.tenantId(),
              product.sku(),
              product.name(),
              product.category(),
              product.priceCents(),
              product.visibility(),
              product.version(),
              hit.score()));
        }
      });
    }
    long catalogVersion = store.maxCatalogVersion();
    long indexedVersion = store.maxIndexedVersion();
    metrics.record("search", "ok");
    return new SearchPage(
        authorized,
        indexed.next() == null ? null : indexed.next().encode(),
        indexed.facets(),
        new SearchPage.Freshness(FRESHNESS_POLICY, catalogVersion, indexedVersion, catalogVersion > indexedVersion));
  }
}
