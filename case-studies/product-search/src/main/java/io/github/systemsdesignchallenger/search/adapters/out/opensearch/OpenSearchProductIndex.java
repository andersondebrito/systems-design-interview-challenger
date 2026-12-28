package io.github.systemsdesignchallenger.search.adapters.out.opensearch;

import io.github.systemsdesignchallenger.search.application.CatalogStore;
import io.github.systemsdesignchallenger.search.application.ProductIndex;
import io.github.systemsdesignchallenger.search.application.SearchHit;
import io.github.systemsdesignchallenger.search.domain.SearchCursor;
import io.github.systemsdesignchallenger.search.domain.SearchException;
import io.github.systemsdesignchallenger.search.domain.TenantId;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.opensearch._types.FieldValue;
import org.opensearch.client.opensearch._types.SortOrder;
import org.opensearch.client.opensearch._types.aggregations.StringTermsBucket;
import org.opensearch.client.opensearch._types.query_dsl.BoolQuery;
import org.opensearch.client.opensearch._types.query_dsl.Query;
import org.opensearch.client.opensearch.core.SearchResponse;
import org.opensearch.client.opensearch.core.search.Hit;
import org.opensearch.client.opensearch.core.search.Pit;
import org.opensearch.client.opensearch.indices.IndexSettings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class OpenSearchProductIndex implements ProductIndex {
  private static final Logger log = LoggerFactory.getLogger(OpenSearchProductIndex.class);

  private final OpenSearchClient client;
  private final String alias;
  private final String pitKeepAlive;

  public OpenSearchProductIndex(OpenSearchClient client, String alias, String pitKeepAlive) {
    this.client = client;
    this.alias = alias;
    this.pitKeepAlive = pitKeepAlive;
  }

  @Override
  public void ensureAlias() {
    try {
      boolean aliasExists = client.indices().existsAlias(e -> e.name(alias)).value();
      if (aliasExists) {
        return;
      }
      String index = alias + "-v1";
      if (!client.indices().exists(e -> e.index(index)).value()) {
        createIndex(index);
      }
      client.indices().putAlias(a -> a.index(index).name(alias));
    } catch (Exception ex) {
      throw new SearchException(SearchException.Kind.UNAVAILABLE, "Search index is unavailable");
    }
  }

  @Override
  public void upsert(CatalogStore.StoredProduct product) {
    try {
      client.index(i -> i.index(alias).id(product.id().toString()).document(document(product)).refresh(
          org.opensearch.client.opensearch._types.Refresh.True));
    } catch (Exception ex) {
      throw new SearchException(SearchException.Kind.UNAVAILABLE, "Search index is unavailable");
    }
  }

  @Override
  public void delete(UUID productId) {
    try {
      client.delete(d -> d.index(alias).id(productId.toString()).refresh(
          org.opensearch.client.opensearch._types.Refresh.True));
    } catch (Exception ex) {
      throw new SearchException(SearchException.Kind.UNAVAILABLE, "Search index is unavailable");
    }
  }

  @Override
  public IndexedSearch search(TenantId tenant, String query, String category, SearchCursor cursor, int limit) {
    try {
      String pitId = cursor == null ? createPit() : cursor.pitId();
      SearchResponse<Map> response = client.search(s -> {
        s.pit(Pit.of(p -> p.id(pitId).keepAlive(pitKeepAlive)))
            .size(limit)
            .query(buildQuery(tenant, query, category))
            .sort(so -> so.score(sc -> sc.order(SortOrder.Desc)))
            .sort(so -> so.field(f -> f.field("productId").order(SortOrder.Asc)))
            .aggregations("categories", a -> a.terms(t -> t.field("category").size(20)));
        if (cursor != null) {
          s.searchAfter(List.of(FieldValue.of(cursor.score()), FieldValue.of(cursor.productId())));
        }
        return s;
      }, Map.class);
      List<SearchHit> hits = new ArrayList<>();
      SearchCursor next = null;
      List<Hit<Map>> rawHits = response.hits().hits();
      for (Hit<Map> hit : rawHits) {
        hits.add(toHit(hit));
      }
      if (rawHits.size() == limit) {
        Hit<Map> last = rawHits.get(rawHits.size() - 1);
        double score = last.score() == null ? 0.0 : last.score();
        next = new SearchCursor(response.pitId() == null ? pitId : response.pitId(), score, last.id());
      }
      Map<String, Long> facets = new LinkedHashMap<>();
      if (response.aggregations() != null && response.aggregations().get("categories") != null) {
        for (StringTermsBucket bucket : response.aggregations().get("categories").sterms().buckets().array()) {
          facets.put(bucket.key(), bucket.docCount());
        }
      }
      return new IndexedSearch(hits, next, facets, pitId);
    } catch (SearchException ex) {
      throw ex;
    } catch (Exception ex) {
      log.warn("Search request failed");
      throw new SearchException(SearchException.Kind.UNAVAILABLE, "Search index is unavailable");
    }
  }

  @Override
  public String createIndex(String indexName) {
    try {
      client.indices().create(c -> c.index(indexName)
          .settings(settings())
          .mappings(m -> m
              .properties("productId", p -> p.keyword(k -> k))
              .properties("tenantId", p -> p.keyword(k -> k))
              .properties("sku", p -> p.keyword(k -> k))
              .properties("name", p -> p.text(t -> t.analyzer("product_text")))
              .properties("description", p -> p.text(t -> t.analyzer("product_text")))
              .properties("category", p -> p.keyword(k -> k))
              .properties("priceCents", p -> p.integer(i -> i))
              .properties("visibility", p -> p.keyword(k -> k))
              .properties("version", p -> p.long_(l -> l))));
      return indexName;
    } catch (Exception ex) {
      throw new SearchException(SearchException.Kind.UNAVAILABLE, "Search index is unavailable");
    }
  }

  @Override
  public void bulkIndex(String indexName, List<CatalogStore.StoredProduct> products) {
    try {
      for (CatalogStore.StoredProduct product : products) {
        client.index(i -> i.index(indexName).id(product.id().toString()).document(document(product)));
      }
      client.indices().refresh(r -> r.index(indexName));
    } catch (Exception ex) {
      throw new SearchException(SearchException.Kind.UNAVAILABLE, "Search index is unavailable");
    }
  }

  @Override
  public void swapAlias(String newIndex) {
    try {
      var current = client.indices().getAlias(g -> g.name(alias));
      client.indices().updateAliases(u -> {
        current.result().keySet().forEach(old -> u.actions(a -> a.remove(r -> r.index(old).alias(alias))));
        u.actions(a -> a.add(ad -> ad.index(newIndex).alias(alias)));
        return u;
      });
    } catch (Exception ex) {
      throw new SearchException(SearchException.Kind.UNAVAILABLE, "Search index is unavailable");
    }
  }

  @Override
  public boolean available() {
    try {
      return client.ping().value();
    } catch (Exception ex) {
      return false;
    }
  }

  private String createPit() throws IOException {
    return client.createPit(c -> c.index(alias).keepAlive(t -> t.time(pitKeepAlive))).pitId();
  }

  private Query buildQuery(TenantId tenant, String query, String category) {
    BoolQuery.Builder bool = new BoolQuery.Builder();
    if (query != null && !query.isBlank()) {
      bool.must(m -> m.multiMatch(mm -> mm.query(query).fields("name^2", "description")));
    } else {
      bool.must(m -> m.matchAll(ma -> ma));
    }
    bool.filter(f -> f.bool(acl -> acl
        .should(s -> s.term(t -> t.field("visibility").value(FieldValue.of("PUBLIC"))))
        .should(s -> s.term(t -> t.field("tenantId").value(FieldValue.of(tenant.value()))))
        .minimumShouldMatch("1")));
    if (category != null) {
      bool.filter(f -> f.term(t -> t.field("category").value(FieldValue.of(category))));
    }
    return Query.of(q -> q.bool(bool.build()));
  }

  private IndexSettings settings() {
    return IndexSettings.of(s -> s
        .numberOfShards(1)
        .numberOfReplicas(0)
        .analysis(a -> a
            .analyzer("product_text", an -> an.custom(c -> c.tokenizer("standard").filter("lowercase", "asciifolding")))));
  }

  private static Map<String, Object> document(CatalogStore.StoredProduct product) {
    Map<String, Object> doc = new LinkedHashMap<>();
    doc.put("productId", product.id().toString());
    doc.put("tenantId", product.tenantId());
    doc.put("sku", product.sku());
    doc.put("name", product.name());
    doc.put("description", product.description());
    doc.put("category", product.category());
    doc.put("priceCents", product.priceCents());
    doc.put("visibility", product.visibility());
    doc.put("version", product.version());
    return doc;
  }

  @SuppressWarnings("unchecked")
  private static SearchHit toHit(Hit<Map> hit) {
    Map<String, Object> source = hit.source() == null ? Map.of() : hit.source();
    return new SearchHit(
        UUID.fromString(String.valueOf(source.getOrDefault("productId", hit.id()))),
        String.valueOf(source.getOrDefault("tenantId", "")),
        String.valueOf(source.getOrDefault("sku", "")),
        String.valueOf(source.getOrDefault("name", "")),
        String.valueOf(source.getOrDefault("category", "")),
        ((Number) source.getOrDefault("priceCents", 0)).intValue(),
        String.valueOf(source.getOrDefault("visibility", "")),
        ((Number) source.getOrDefault("version", 0)).longValue(),
        hit.score() == null ? 0.0 : hit.score());
  }
}
