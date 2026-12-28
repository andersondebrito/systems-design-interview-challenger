package io.github.systemsdesignchallenger.feed;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.redis.testcontainers.RedisContainer;
import io.github.systemsdesignchallenger.feed.application.FanoutService;
import io.github.systemsdesignchallenger.feed.application.OutboxRelay;
import java.util.concurrent.locks.LockSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class RedisOutageIT {
  @Container
  @ServiceConnection
  static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.7");

  @Container
  @ServiceConnection
  static final KafkaContainer kafka = new KafkaContainer("apache/kafka:4.4.0");

  @Container
  @ServiceConnection
  static final RedisContainer redis = new RedisContainer("redis:8.10.5");

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private OutboxRelay relay;

  @Autowired
  private FanoutService fanout;

  @Autowired
  private JdbcClient jdbc;

  @Test
  void feedFallsBackToPostgresWhenRedisStops() throws Exception {
    mockMvc.perform(post("/api/v1/follows/client-a").with(httpBasic("client-b", "test-client-b-password")))
        .andExpect(status().isCreated());
    mockMvc.perform(post("/api/v1/posts")
            .with(httpBasic("client-a", "test-client-a-password"))
            .header("Idempotency-Key", "post-key-redis")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"text\":\"cached\"}"))
        .andExpect(status().isCreated());
    relay.publishBatch();
    awaitConsumed();
    fanout.processJobs(10);
    mockMvc.perform(get("/api/v1/feed").with(httpBasic("client-b", "test-client-b-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.posts.length()").value(1));

    redis.stop();

    mockMvc.perform(get("/api/v1/feed").with(httpBasic("client-b", "test-client-b-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.posts.length()").value(1));
  }

  private void awaitConsumed() {
    long deadline = System.nanoTime() + 10_000_000_000L;
    while (System.nanoTime() < deadline) {
      Integer consumed = jdbc.sql("SELECT COUNT(*) FROM consumer_inbox").query(Integer.class).single();
      if (consumed != null && consumed > 0) {
        return;
      }
      relay.publishBatch();
      LockSupport.parkNanos(50_000_000L);
    }
    throw new AssertionError("Events were not consumed");
  }
}
