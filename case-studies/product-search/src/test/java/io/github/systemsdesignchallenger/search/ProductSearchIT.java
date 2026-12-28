package io.github.systemsdesignchallenger.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.systemsdesignchallenger.search.application.CatalogStore;
import io.github.systemsdesignchallenger.search.application.IndexerService;
import io.github.systemsdesignchallenger.search.application.OutboxRelay;
import io.github.systemsdesignchallenger.search.application.ProductIndex;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.locks.LockSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.opensearch.testcontainers.OpenSearchContainer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class ProductSearchIT {
  @Container
  @ServiceConnection
  static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.7");

  @Container
  @ServiceConnection
  static final KafkaContainer kafka = new KafkaContainer("apache/kafka:4.4.0");

  @Container
  static final OpenSearchContainer<?> opensearch =
      new OpenSearchContainer<>(DockerImageName.parse("opensearchproject/opensearch:3.10.1"));

  @DynamicPropertySource
  static void openSearchProperties(DynamicPropertyRegistry registry) {
    registry.add("app.opensearch.host", opensearch::getHost);
    registry.add("app.opensearch.port", () -> opensearch.getMappedPort(9200));
    registry.add("app.opensearch.scheme", () -> "http");
  }

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private ObjectMapper mapper;

  @Autowired
  private JdbcClient jdbc;

  @Autowired
  private OutboxRelay relay;

  @Autowired
  private IndexerService indexer;

  @Autowired
  private ProductIndex index;

  @Autowired
  private CatalogStore store;

  @BeforeEach
  void reset() {
    jdbc.sql("DELETE FROM dead_letters").update();
    jdbc.sql("DELETE FROM consumer_inbox").update();
    jdbc.sql("DELETE FROM outbox").update();
    jdbc.sql("DELETE FROM projection_state").update();
    jdbc.sql("DELETE FROM product_idempotency").update();
    jdbc.sql("DELETE FROM products").update();
    jdbc.sql("DELETE FROM reindex_runs").update();
    index.ensureAlias();
  }

  @Test
  void searchFilterAndFacetMatchIndexedProducts() throws Exception {
    JsonNode notebook = create("editor-a", "sku-note-1", "SKU-NOTE", "Studio notebook", "lined notebook", "office", "PUBLIC");
    create("editor-a", "sku-pen-1", "SKU-PEN1", "Studio pen", "black pen", "office", "PUBLIC");
    create("editor-a", "sku-mug-1", "SKU-MUG1", "Travel mug", "steel mug", "kitchen", "PUBLIC");
    drain();
    mockMvc.perform(get("/api/v1/search?q=notebook&category=office&limit=10")
            .with(httpBasic("reader-a", "test-reader-a-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.hits[0].id").value(notebook.get("id").asText()))
        .andExpect(jsonPath("$.facets.office").value(1))
        .andExpect(jsonPath("$.freshness.lagging").value(false));
  }

  @Test
  void staleUpdateAndDuplicateEventAreIgnored() throws Exception {
    JsonNode product = create("editor-a", "sku-stale-1", "SKU-STALE", "Desk lamp", "warm lamp", "office", "PUBLIC");
    drain();
    String created = jdbc.sql("SELECT payload FROM outbox").query(String.class).single();
    mockMvc.perform(patch("/api/v1/products/" + product.get("id").asText())
            .with(httpBasic("editor-a", "test-editor-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\":\"Desk lamp v2\"}"))
        .andExpect(status().isOk());
    drain();
    indexer.apply(created);
    indexer.apply(created);
    mockMvc.perform(get("/api/v1/search?q=lamp").with(httpBasic("reader-a", "test-reader-a-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.hits[0].name").value("Desk lamp v2"))
        .andExpect(jsonPath("$.hits[0].version").value(2));
    assertEquals(2, store.findProjection(UUID.fromString(product.get("id").asText())).orElseThrow().appliedVersion());
  }

  @Test
  void deleteThenOldReplayDoesNotResurrect() throws Exception {
    JsonNode product = create("editor-a", "sku-del-1", "SKU-DEL1", "Paper pack", "a4 paper", "office", "PUBLIC");
    drain();
    String created = jdbc.sql("SELECT payload FROM outbox WHERE payload LIKE '%product.created%'")
        .query(String.class)
        .single();
    mockMvc.perform(delete("/api/v1/products/" + product.get("id").asText())
            .with(httpBasic("editor-a", "test-editor-a-password")))
        .andExpect(status().isNoContent());
    drain();
    indexer.apply(created);
    mockMvc.perform(get("/api/v1/search?q=paper").with(httpBasic("reader-a", "test-reader-a-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.hits.length()").value(0));
    mockMvc.perform(get("/api/v1/products/" + product.get("id").asText())
            .with(httpBasic("reader-a", "test-reader-a-password")))
        .andExpect(status().isNotFound());
  }

  @Test
  void aclCrossTenantAndRevocationAreDenied() throws Exception {
    JsonNode product = create("editor-a", "sku-acl-1", "SKU-ACL1", "Private ledger", "tenant ledger", "office", "TENANT");
    drain();
    mockMvc.perform(get("/api/v1/search?q=ledger").with(httpBasic("reader-b", "test-reader-b-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.hits.length()").value(0));
    mockMvc.perform(get("/api/v1/products/" + product.get("id").asText())
            .with(httpBasic("reader-b", "test-reader-b-password")))
        .andExpect(status().isNotFound());
    mockMvc.perform(patch("/api/v1/products/" + product.get("id").asText())
            .with(httpBasic("editor-a", "test-editor-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"visibility\":\"PUBLIC\"}"))
        .andExpect(status().isOk());
    drain();
    mockMvc.perform(get("/api/v1/search?q=ledger").with(httpBasic("reader-b", "test-reader-b-password")))
        .andExpect(jsonPath("$.hits.length()").value(1));
    mockMvc.perform(patch("/api/v1/products/" + product.get("id").asText())
            .with(httpBasic("editor-a", "test-editor-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"visibility\":\"TENANT\"}"))
        .andExpect(status().isOk());
    mockMvc.perform(get("/api/v1/search?q=ledger").with(httpBasic("reader-b", "test-reader-b-password")))
        .andExpect(jsonPath("$.hits.length()").value(0));
  }

  @Test
  void reindexPreservesSearchResults() throws Exception {
    JsonNode product = create("editor-a", "sku-re-1", "SKU-REI1", "Canvas bag", "cotton bag", "travel", "PUBLIC");
    drain();
    mockMvc.perform(post("/api/v1/ops/reindex").with(httpBasic("operator", "test-operator-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.products").value(1));
    mockMvc.perform(get("/api/v1/search?q=canvas").with(httpBasic("reader-a", "test-reader-a-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.hits[0].id").value(product.get("id").asText()));
  }

  @Test
  void concurrentCreatesKeepDistinctProducts() throws Exception {
    CyclicBarrier barrier = new CyclicBarrier(2);
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      Future<String> first = pool.submit(() -> {
        barrier.await();
        return create("editor-a", "sku-con-1", "SKU-CON1", "Clip one", "steel clip", "office", "PUBLIC")
            .get("id")
            .asText();
      });
      Future<String> second = pool.submit(() -> {
        barrier.await();
        return create("editor-a", "sku-con-2", "SKU-CON2", "Clip two", "steel clip", "office", "PUBLIC")
            .get("id")
            .asText();
      });
      assertFalse(first.get().equals(second.get()));
      Integer count = jdbc.sql("SELECT COUNT(*) FROM products").query(Integer.class).single();
      assertEquals(2, count);
    } finally {
      pool.shutdownNow();
    }
  }

  private JsonNode create(
      String user, String key, String sku, String name, String description, String category, String visibility)
      throws Exception {
    MvcResult result = mockMvc.perform(post("/api/v1/products")
            .with(httpBasic(user, password(user)))
            .header("Idempotency-Key", key)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"sku":"%s","name":"%s","description":"%s","category":"%s","priceCents":499,"visibility":"%s"}
                """.formatted(sku, name, description, category, visibility)))
        .andExpect(status().isCreated())
        .andReturn();
    return mapper.readTree(result.getResponse().getContentAsString());
  }

  private void drain() {
    relay.publishBatch();
    awaitConsumed();
  }

  private void awaitConsumed() {
    long deadline = System.nanoTime() + 15_000_000_000L;
    while (System.nanoTime() < deadline) {
      Integer unpublished = jdbc.sql("SELECT COUNT(*) FROM outbox WHERE published_at IS NULL")
          .query(Integer.class)
          .single();
      Integer events = jdbc.sql("SELECT COUNT(*) FROM outbox").query(Integer.class).single();
      Integer consumed = jdbc.sql("SELECT COUNT(*) FROM consumer_inbox").query(Integer.class).single();
      if ((unpublished == null || unpublished == 0) && events != null && consumed != null && consumed >= events) {
        return;
      }
      relay.publishBatch();
      LockSupport.parkNanos(50_000_000L);
    }
    throw new AssertionError("Events were not consumed");
  }

  private static String password(String user) {
    return switch (user) {
      case "editor-a" -> "test-editor-a-password";
      case "editor-b" -> "test-editor-b-password";
      default -> "test-reader-a-password";
    };
  }
}
