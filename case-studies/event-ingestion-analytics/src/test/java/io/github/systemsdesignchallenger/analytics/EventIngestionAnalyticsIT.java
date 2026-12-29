package io.github.systemsdesignchallenger.analytics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.systemsdesignchallenger.analytics.application.AggregationConsumer;
import io.github.systemsdesignchallenger.analytics.application.ConsumerCrashSwitch;
import io.github.systemsdesignchallenger.analytics.application.OutboxRelay;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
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
class EventIngestionAnalyticsIT {
  @Container
  @ServiceConnection
  static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.7");

  @Container
  @ServiceConnection
  static final KafkaContainer kafka = new KafkaContainer("apache/kafka:4.4.0");

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private JdbcClient jdbc;

  @Autowired
  private OutboxRelay relay;

  @Autowired
  private AggregationConsumer consumer;

  @Autowired
  private ConsumerCrashSwitch crashSwitch;

  @Autowired
  private KafkaTemplate<String, String> kafkaTemplate;

  @BeforeEach
  void reset() {
    jdbc.sql("""
            TRUNCATE late_events, dead_letters, consumer_inbox, window_aggregates,
                     partition_watermarks, outbox, accepted_events
            """).update();
  }

  @Test
  void ingestPublishConsumeAndOpenApi() throws Exception {
    Instant occurred = baseTime();
    UUID eventId = UUID.randomUUID();
    accept("producer-north", eventId, "CLICK", occurred);
    drainAndApply(eventId);
    mockMvc.perform(get("/api/v1/metrics")
            .with(httpBasic("reader-north", password("reader-north")))
            .param("from", occurred.minusSeconds(60).toString())
            .param("to", occurred.plusSeconds(120).toString())
            .param("bucket", "1m")
            .param("type", "CLICK"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.windows[0].count").value(1));
    mockMvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/v1/events']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/metrics']").exists());
  }

  @Test
  void replaySameEventDoesNotIncrement() throws Exception {
    Instant occurred = baseTime();
    UUID eventId = UUID.randomUUID();
    accept("producer-north", eventId, "PAGE_VIEW", occurred);
    String payload = drainAndApply(eventId);
    assertEquals(AggregationConsumer.ApplyResult.DUPLICATE, consumer.applyEvent(payload, 0));
    assertEquals(1, count("tenant-north"));
  }

  @Test
  void duplicateAfterRestartDoesNotIncrement() throws Exception {
    Instant occurred = baseTime();
    UUID eventId = UUID.randomUUID();
    accept("producer-north", eventId, "PURCHASE", occurred);
    String payload = drainAndApply(eventId);
    AggregationConsumer restarted = consumer;
    assertEquals(AggregationConsumer.ApplyResult.DUPLICATE, restarted.applyEvent(payload, 0));
    assertEquals(1, count("tenant-north"));
  }

  @Test
  void outOfOrderWithinLatenessUpdatesEarlierWindow() throws Exception {
    Instant base = baseTime();
    UUID later = UUID.randomUUID();
    UUID earlier = UUID.randomUUID();
    accept("producer-north", later, "CLICK", base.plusSeconds(90));
    drainAndApply(later);
    accept("producer-north", earlier, "CLICK", base.plusSeconds(30));
    drainAndApply(earlier);
    assertEquals(1, countWindow("tenant-north", base));
    assertEquals(1, countWindow("tenant-north", base.plusSeconds(60)));
    assertEquals(0, lateCount());
  }

  @Test
  void beyondLatenessIsQuarantined() throws Exception {
    Instant base = baseTime();
    UUID recent = UUID.randomUUID();
    UUID late = UUID.randomUUID();
    accept("producer-north", recent, "CLICK", base.plusSeconds(180));
    relay.publishBatch();
    ConsumerRecord<String, String> recentRecord = awaitRecord(recent);
    consumer.applyEvent(recentRecord.value(), recentRecord.partition());
    accept("producer-north", late, "CLICK", base.plusSeconds(30));
    relay.publishBatch();
    ConsumerRecord<String, String> lateRecord = awaitRecord(late);
    assertEquals(
        AggregationConsumer.ApplyResult.LATE,
        consumer.applyEvent(lateRecord.value(), lateRecord.partition()));
    assertEquals(1, count("tenant-north"));
    assertEquals(1, lateCount());
  }

  @Test
  void rollbackBeforeAckLeavesNoAggregate() throws Exception {
    Instant occurred = baseTime();
    UUID eventId = UUID.randomUUID();
    accept("producer-north", eventId, "CLICK", occurred);
    relay.publishBatch();
    String payload = payloadFor(eventId);
    crashSwitch.failNextBeforeCommit();
    assertThrows(IllegalStateException.class, () -> consumer.applyEvent(payload, 0));
    assertEquals(0, count("tenant-north"));
    assertEquals(0, jdbc.sql("SELECT count(*) FROM consumer_inbox").query(Integer.class).single());
    assertEquals(AggregationConsumer.ApplyResult.APPLIED, consumer.applyEvent(payload, 0));
    assertEquals(1, count("tenant-north"));
  }

  @Test
  void crashAfterCommitBeforeAckDoesNotDoubleCount() throws Exception {
    Instant occurred = baseTime();
    UUID eventId = UUID.randomUUID();
    accept("producer-north", eventId, "CLICK", occurred);
    relay.publishBatch();
    String payload = payloadFor(eventId);
    crashSwitch.failNextAfterCommit();
    assertThrows(IllegalStateException.class, () -> consumer.applyEvent(payload, 0));
    assertEquals(1, count("tenant-north"));
    assertEquals(AggregationConsumer.ApplyResult.DUPLICATE, consumer.applyEvent(payload, 0));
    assertEquals(1, count("tenant-north"));
  }

  @Test
  void poisonEventIsDeadLettered() {
    kafkaTemplate.send("analytics.events", "tenant-north", "{not-json").join();
    assertEquals(AggregationConsumer.ApplyResult.INVALID, consumer.applyEvent("{not-json", 0));
    assertEquals(1, jdbc.sql("SELECT count(*) FROM dead_letters").query(Integer.class).single());
    assertEquals(0, count("tenant-north"));
  }

  @Test
  void tenantIsolationHidesForeignMetrics() throws Exception {
    Instant occurred = baseTime();
    UUID north = UUID.randomUUID();
    UUID south = UUID.randomUUID();
    accept("producer-north", north, "CLICK", occurred);
    accept("producer-south", south, "CLICK", occurred);
    drainAndApply(north);
    drainAndApply(south);
    mockMvc.perform(get("/api/v1/metrics")
            .with(httpBasic("reader-south", password("reader-south")))
            .header("X-Tenant-Id", "tenant-north")
            .param("from", occurred.minusSeconds(60).toString())
            .param("to", occurred.plusSeconds(120).toString())
            .param("bucket", "1m"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.tenantId").value("tenant-south"))
        .andExpect(jsonPath("$.windows.length()").value(1));
    mockMvc.perform(post("/api/v1/events")
            .with(httpBasic("producer-north", password("producer-north")))
            .contentType(MediaType.APPLICATION_JSON)
            .content(eventJson(UUID.randomUUID(), "tenant-south", "CLICK", occurred)))
        .andExpect(status().isForbidden());
  }

  @Test
  void timestampsAtWindowBoundaries() throws Exception {
    Instant base = baseTime();
    UUID lastTick = UUID.randomUUID();
    UUID nextWindow = UUID.randomUUID();
    accept("producer-north", lastTick, "CLICK", base.plusMillis(59_999));
    accept("producer-north", nextWindow, "CLICK", base.plusSeconds(60));
    drainAndApply(lastTick);
    drainAndApply(nextWindow);
    assertEquals(1, countWindow("tenant-north", base));
    assertEquals(1, countWindow("tenant-north", base.plusSeconds(60)));
  }

  @Test
  void concurrentDuplicateIngestAcceptsOnce() throws Exception {
    Instant occurred = baseTime();
    UUID eventId = UUID.randomUUID();
    int clients = 8;
    ExecutorService pool = Executors.newFixedThreadPool(clients);
    CountDownLatch start = new CountDownLatch(1);
    AtomicInteger accepted = new AtomicInteger();
    try {
      List<Future<?>> futures = new ArrayList<>();
      for (int i = 0; i < clients; i++) {
        futures.add(pool.submit(() -> {
          start.await(2, TimeUnit.SECONDS);
          mockMvc.perform(post("/api/v1/events")
                  .with(httpBasic("producer-north", password("producer-north")))
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(eventJson(eventId, null, "CLICK", occurred)))
              .andExpect(status().isAccepted());
          accepted.incrementAndGet();
          return null;
        }));
      }
      start.countDown();
      for (Future<?> future : futures) {
        future.get(10, TimeUnit.SECONDS);
      }
    } finally {
      pool.shutdownNow();
    }
    assertEquals(clients, accepted.get());
    assertEquals(1, jdbc.sql("SELECT count(*) FROM accepted_events").query(Integer.class).single());
    assertEquals(1, jdbc.sql("SELECT count(*) FROM outbox").query(Integer.class).single());
  }

  private void accept(String user, UUID eventId, String type, Instant occurredAt) throws Exception {
    mockMvc.perform(post("/api/v1/events")
            .with(httpBasic(user, password(user)))
            .contentType(MediaType.APPLICATION_JSON)
            .content(eventJson(eventId, null, type, occurredAt)))
        .andExpect(status().isAccepted());
  }

  private String drainAndApply(UUID eventId) {
    relay.publishBatch();
    ConsumerRecord<String, String> record = awaitRecord(eventId);
    consumer.applyEvent(record.value(), record.partition());
    return record.value();
  }

  private ConsumerRecord<String, String> awaitRecord(UUID eventId) {
    Properties props = new Properties();
    props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers());
    props.put(ConsumerConfig.GROUP_ID_CONFIG, "it-" + UUID.randomUUID());
    props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
    props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
    props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
    long deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
    try (KafkaConsumer<String, String> kafkaConsumer = new KafkaConsumer<>(props)) {
      kafkaConsumer.subscribe(List.of("analytics.events"));
      while (System.nanoTime() < deadline) {
        relay.publishBatch();
        ConsumerRecords<String, String> records = kafkaConsumer.poll(Duration.ofMillis(200));
        for (ConsumerRecord<String, String> record : records) {
          if (record.value() != null && record.value().contains(eventId.toString())) {
            return record;
          }
        }
        LockSupport.parkNanos(Duration.ofMillis(20).toNanos());
      }
    }
    throw new AssertionError("Kafka record not found for " + eventId);
  }

  private String payloadFor(UUID eventId) {
    return jdbc.sql("SELECT payload FROM outbox WHERE event_id = :id")
        .param("id", eventId)
        .query(String.class)
        .single();
  }

  private int count(String tenant) {
    Integer value = jdbc.sql("SELECT coalesce(sum(event_count),0) FROM window_aggregates WHERE tenant_id = :tenant")
        .param("tenant", tenant)
        .query(Integer.class)
        .single();
    return value == null ? 0 : value;
  }

  private int countWindow(String tenant, Instant windowStart) {
    Integer value = jdbc.sql("""
            SELECT coalesce(sum(event_count),0) FROM window_aggregates
            WHERE tenant_id = :tenant AND window_start = :start
            """)
        .param("tenant", tenant)
        .param("start", java.sql.Timestamp.from(windowStart))
        .query(Integer.class)
        .single();
    return value == null ? 0 : value;
  }

  private int lateCount() {
    return jdbc.sql("SELECT count(*) FROM late_events").query(Integer.class).single();
  }

  private static Instant baseTime() {
    return Instant.now().truncatedTo(ChronoUnit.MINUTES).minus(Duration.ofMinutes(10));
  }

  private static String eventJson(UUID eventId, String tenant, String type, Instant occurredAt) {
    String tenantField = tenant == null ? "" : ",\"tenant\":\"" + tenant + "\"";
    return "{\"eventId\":\"" + eventId + "\",\"eventType\":\"" + type + "\",\"occurredAt\":\"" + occurredAt + "\""
        + tenantField + "}";
  }

  private static String password(String user) {
    return "test-" + user + "-password";
  }
}
