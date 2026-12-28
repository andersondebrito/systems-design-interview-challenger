package io.github.systemsdesignchallenger.search;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.systemsdesignchallenger.search.application.OutboxRelay;
import io.github.systemsdesignchallenger.search.application.ProductIndex;
import io.github.systemsdesignchallenger.search.application.ReindexService;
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
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class OpenSearchOutageIT {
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
  private JdbcClient jdbc;

  @Autowired
  private OutboxRelay relay;

  @Autowired
  private ProductIndex index;

  @Autowired
  private ReindexService reindex;

  @BeforeEach
  void reset() {
    jdbc.sql("DELETE FROM dead_letters").update();
    jdbc.sql("DELETE FROM consumer_inbox").update();
    jdbc.sql("DELETE FROM outbox").update();
    jdbc.sql("DELETE FROM projection_state").update();
    jdbc.sql("DELETE FROM product_idempotency").update();
    jdbc.sql("DELETE FROM products").update();
    index.ensureAlias();
  }

  @Test
  void writesSurviveSearchOutageAndReindexRepairs() throws Exception {
    mockMvc.perform(post("/api/v1/products")
            .with(httpBasic("editor-a", "test-editor-a-password"))
            .header("Idempotency-Key", "sku-outage-1")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"sku":"SKU-OUT1","name":"Outage lamp","description":"repair lamp","category":"office","priceCents":799,"visibility":"PUBLIC"}
                """))
        .andExpect(status().isCreated());
    relay.publishBatch();
    awaitConsumed();
    mockMvc.perform(get("/api/v1/search?q=outage").with(httpBasic("reader-a", "test-reader-a-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.hits.length()").value(1));

    opensearch.getDockerClient().pauseContainerCmd(opensearch.getContainerId()).exec();
    try {
      mockMvc.perform(post("/api/v1/products")
              .with(httpBasic("editor-a", "test-editor-a-password"))
              .header("Idempotency-Key", "sku-outage-2")
              .contentType(MediaType.APPLICATION_JSON)
              .content("""
                  {"sku":"SKU-OUT2","name":"Outage mug","description":"repair mug","category":"kitchen","priceCents":399,"visibility":"PUBLIC"}
                  """))
          .andExpect(status().isCreated());
      mockMvc.perform(get("/api/v1/search?q=outage").with(httpBasic("reader-a", "test-reader-a-password")))
          .andExpect(status().isServiceUnavailable());
    } finally {
      opensearch.getDockerClient().unpauseContainerCmd(opensearch.getContainerId()).exec();
    }

    awaitAvailable();
    reindex.reindex();
    mockMvc.perform(get("/api/v1/search?q=outage").with(httpBasic("reader-a", "test-reader-a-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.hits.length()").value(2));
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

  private void awaitAvailable() {
    long deadline = System.nanoTime() + 20_000_000_000L;
    while (System.nanoTime() < deadline) {
      if (index.available()) {
        index.ensureAlias();
        return;
      }
      LockSupport.parkNanos(100_000_000L);
    }
    throw new AssertionError("OpenSearch did not recover");
  }
}
