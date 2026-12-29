package io.github.systemsdesignchallenger.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.systemsdesignchallenger.payment.application.OutboxRelay;
import io.github.systemsdesignchallenger.payment.application.PaymentService;
import io.github.systemsdesignchallenger.payment.application.ProviderSwitch;
import io.github.systemsdesignchallenger.payment.application.RelayCrashSwitch;
import io.github.systemsdesignchallenger.payment.application.RollbackSwitch;
import io.github.systemsdesignchallenger.payment.application.port.PaymentProvider;
import io.github.systemsdesignchallenger.payment.domain.IdempotencyKey;
import io.github.systemsdesignchallenger.payment.domain.OwnerId;
import io.github.systemsdesignchallenger.payment.domain.WebhookSignature;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class PaymentOrchestrationIT {
  @Container
  @ServiceConnection
  static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.7");

  @Container
  @ServiceConnection
  static final KafkaContainer kafka = new KafkaContainer("apache/kafka:4.4.0");

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private ObjectMapper mapper;

  @Autowired
  private JdbcClient jdbc;

  @Autowired
  private OutboxRelay relay;

  @Autowired
  private PaymentService payments;

  @Autowired
  private PaymentProvider provider;

  @Autowired
  private ProviderSwitch providerSwitch;

  @Autowired
  private RelayCrashSwitch crashSwitch;

  @Autowired
  private RollbackSwitch rollbackSwitch;

  @Autowired
  private Clock clock;

  @BeforeEach
  void reset() {
    providerSwitch.next(ProviderSwitch.Mode.SUCCESS);
    jdbc.sql("DELETE FROM consumer_inbox").update();
    jdbc.sql("DELETE FROM webhook_receipts").update();
    jdbc.sql("DELETE FROM outbox").update();
    jdbc.sql("DELETE FROM idempotency_records").update();
    jdbc.sql("DELETE FROM payment_attempts").update();
    jdbc.sql("DELETE FROM provider_operations").update();
    jdbc.sql("DELETE FROM payments").update();
  }

  @Test
  void authorizeCapturePartialRefundAndOpenApi() throws Exception {
    UUID id = create("merchant-a", "success-key-1", 1000);
    mockMvc.perform(get("/api/v1/payments/" + id).with(httpBasic("merchant-a", "test-merchant-a-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("AUTHORIZED"));
    mockMvc.perform(get("/api/v1/payments/" + id).with(httpBasic("merchant-b", "test-merchant-b-password")))
        .andExpect(status().isNotFound());
    capture(id, "capture-ok-1").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CAPTURED"));
    refund(id, "refund-part-1", 400)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CAPTURED"))
        .andExpect(jsonPath("$.refundedMinor").value(400));
    refund(id, "refund-rest-1", 600)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("REFUNDED"));
    mockMvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/v1/payments']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/webhooks/provider']").exists());
    assertEquals(4, provider.effectCount());
  }

  @Test
  void identicalIdempotentResponseAndConflictingPayload() throws Exception {
    MvcResult first = postCreate("merchant-a", "dup-key-1", 250)
        .andExpect(status().isCreated())
        .andReturn();
    String body = first.getResponse().getContentAsString();
    MvcResult replay = postCreate("merchant-a", "dup-key-1", 250)
        .andExpect(status().isCreated())
        .andReturn();
    assertEquals(body, replay.getResponse().getContentAsString());
    postCreate("merchant-a", "dup-key-1", 251).andExpect(status().isConflict());
    assertEquals(1, provider.effectCount());
  }

  @Test
  void captureBeforeAuthorizationIsRejected() throws Exception {
    UUID pending = UUID.randomUUID();
    jdbc.sql("""
            INSERT INTO payments
              (id, owner_id, status, currency, amount_minor, captured_minor, refunded_minor,
               version, reconcile_attempts, manual_review, created_at, updated_at)
            VALUES
              (:id, 'merchant-a', 'AUTH_PENDING', 'USD', 250, 0, 0, 0, 0, false, now(), now())
            """)
        .param("id", pending)
        .update();
    capture(pending, "capture-early-1").andExpect(status().isConflict());
    assertEquals(0, provider.effectCount());
  }

  @Test
  void concurrentCaptureAndRefundStayWithinLimits() throws Exception {
    UUID id = create("merchant-a", "race-key-1", 1000);
    int clients = 4;
    ExecutorService pool = Executors.newFixedThreadPool(clients);
    CountDownLatch start = new CountDownLatch(1);
    AtomicInteger captured = new AtomicInteger();
    try {
      List<Future<Integer>> futures = new ArrayList<>();
      for (int i = 0; i < clients; i++) {
        int index = i;
        futures.add(pool.submit(() -> {
          start.await(2, TimeUnit.SECONDS);
          return capture(id, "race-capture-" + index).andReturn().getResponse().getStatus();
        }));
      }
      start.countDown();
      for (Future<Integer> future : futures) {
        if (future.get(10, TimeUnit.SECONDS) == 200) {
          captured.incrementAndGet();
        }
      }
      assertEquals(1, captured.get());
      assertEquals(2, provider.effectCount());
    } finally {
      pool.shutdownNow();
    }

    ExecutorService refunds = Executors.newFixedThreadPool(3);
    CountDownLatch refundStart = new CountDownLatch(1);
    AtomicInteger accepted = new AtomicInteger();
    try {
      List<Future<Integer>> futures = new ArrayList<>();
      for (int i = 0; i < 3; i++) {
        int index = i;
        futures.add(refunds.submit(() -> {
          refundStart.await(2, TimeUnit.SECONDS);
          return refund(id, "race-refund-" + index, 400).andReturn().getResponse().getStatus();
        }));
      }
      refundStart.countDown();
      for (Future<Integer> future : futures) {
        if (future.get(10, TimeUnit.SECONDS) == 200) {
          accepted.incrementAndGet();
        }
      }
      assertEquals(2, accepted.get());
      mockMvc.perform(get("/api/v1/payments/" + id).with(httpBasic("merchant-a", "test-merchant-a-password")))
          .andExpect(jsonPath("$.refundedMinor").value(800))
          .andExpect(jsonPath("$.status").value("CAPTURED"));
    } finally {
      refunds.shutdownNow();
    }
  }

  @Test
  void timeoutAfterAcceptResolvesOnceThroughReconcile() throws Exception {
    providerSwitch.next(ProviderSwitch.Mode.TIMEOUT_AFTER_ACCEPT);
    MvcResult created = postCreate("merchant-a", "ambig-key-1", 700)
        .andExpect(status().isAccepted())
        .andExpect(jsonPath("$.status").value("UNKNOWN"))
        .andReturn();
    UUID id = UUID.fromString(mapper.readTree(created.getResponse().getContentAsString()).get("id").asText());
    assertEquals(1, provider.effectCount());
    postCreate("merchant-a", "ambig-key-1", 700).andExpect(status().isAccepted());
    assertEquals(1, provider.effectCount());
    mockMvc.perform(post("/api/v1/ops/payments/" + id + "/reconcile")
            .with(httpBasic("merchant-a", "test-merchant-a-password")))
        .andExpect(status().isForbidden());
    mockMvc.perform(post("/api/v1/ops/payments/" + id + "/reconcile")
            .with(httpBasic("reviewer", "test-reviewer-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("AUTHORIZED"));
    mockMvc.perform(post("/api/v1/ops/payments/" + id + "/reconcile")
            .with(httpBasic("reviewer", "test-reviewer-password")))
        .andExpect(status().isConflict());
    assertEquals(1, provider.effectCount());
  }

  @Test
  void duplicateAndReorderedCallbacksDoNotDoubleApply() throws Exception {
    providerSwitch.next(ProviderSwitch.Mode.TIMEOUT_AFTER_ACCEPT);
    UUID id = UUID.fromString(mapper.readTree(postCreate("merchant-a", "hook-key-1", 500)
            .andExpect(status().isAccepted())
            .andReturn()
            .getResponse()
            .getContentAsString())
        .get("id")
        .asText());
    UUID callback = UUID.fromString("11111111-1111-1111-1111-111111111111");
    postWebhook(callback, id, "AUTHORIZED").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("AUTHORIZED"));
    postWebhook(callback, id, "AUTHORIZED").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("AUTHORIZED"));
    capture(id, "hook-capture-1").andExpect(status().isOk());
    postWebhook(UUID.fromString("22222222-2222-2222-2222-222222222222"), id, "AUTHORIZED")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CAPTURED"));
    assertEquals(2, provider.effectCount());
  }

  @Test
  void invalidSignatureIsRejected() throws Exception {
    UUID id = create("merchant-a", "sig-key-1", 250);
    mockMvc.perform(post("/api/v1/webhooks/provider")
            .header("X-Webhook-Timestamp", Long.toString(clock.instant().getEpochSecond()))
            .header("X-Webhook-Signature", "00")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"callbackId\":\"33333333-3333-3333-3333-333333333333\",\"paymentId\":\"" + id + "\",\"status\":\"CAPTURED\"}"))
        .andExpect(status().isUnauthorized());
    mockMvc.perform(get("/api/v1/payments/" + id).with(httpBasic("merchant-a", "test-merchant-a-password")))
        .andExpect(jsonPath("$.status").value("AUTHORIZED"));
  }

  @Test
  void outboxRollbackAndDuplicateDeliveryStaySafe() throws Exception {
    rollbackSwitch.failNextWrite();
    try {
      payments.create(OwnerId.parse("merchant-a"), IdempotencyKey.parse("rollback-1"), "USD", 250);
    } catch (IllegalStateException expected) {
      assertEquals("Injected failure before commit", expected.getMessage());
    }
    assertEquals(0, jdbc.sql("SELECT count(*) FROM payments").query(Integer.class).single());
    assertEquals(0, jdbc.sql("SELECT count(*) FROM outbox").query(Integer.class).single());

    UUID id = create("merchant-a", "crash-key-1", 250);
    crashSwitch.failNextPublish();
    relay.publishBatch();
    assertTrue(jdbc.sql("SELECT count(*) FROM outbox WHERE published_at IS NULL").query(Integer.class).single() > 0);
    drain();
    awaitInbox();
    String payload = jdbc.sql("SELECT payload FROM outbox WHERE event_type = 'payment.authorized'")
        .query(String.class)
        .single();
    assertTrue(!payments.applyEvent(payload));
    assertEquals(1, provider.effectCount());
    mockMvc.perform(get("/api/v1/ops/reconciliation").with(httpBasic("reviewer", "test-reviewer-password")))
        .andExpect(status().isOk());
    mockMvc.perform(get("/api/v1/payments/" + id).with(httpBasic("merchant-a", "test-merchant-a-password")))
        .andExpect(jsonPath("$.status").value("AUTHORIZED"));
  }

  private UUID create(String user, String key, long amount) throws Exception {
    MvcResult result = postCreate(user, key, amount)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("AUTHORIZED"))
        .andReturn();
    JsonNode body = mapper.readTree(result.getResponse().getContentAsString());
    return UUID.fromString(body.get("id").asText());
  }

  private org.springframework.test.web.servlet.ResultActions postCreate(String user, String key, long amount)
      throws Exception {
    String password = user.equals("merchant-b") ? "test-merchant-b-password" : "test-merchant-a-password";
    return mockMvc.perform(post("/api/v1/payments")
        .with(httpBasic(user, password))
        .header("Idempotency-Key", key)
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"currency\":\"USD\",\"amountMinor\":" + amount + "}"));
  }

  private org.springframework.test.web.servlet.ResultActions capture(UUID id, String key) throws Exception {
    return mockMvc.perform(post("/api/v1/payments/" + id + "/capture")
        .with(httpBasic("merchant-a", "test-merchant-a-password"))
        .header("Idempotency-Key", key));
  }

  private org.springframework.test.web.servlet.ResultActions refund(UUID id, String key, long amount) throws Exception {
    return mockMvc.perform(post("/api/v1/payments/" + id + "/refund")
        .with(httpBasic("merchant-a", "test-merchant-a-password"))
        .header("Idempotency-Key", key)
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"amountMinor\":" + amount + "}"));
  }

  private org.springframework.test.web.servlet.ResultActions postWebhook(UUID callbackId, UUID paymentId, String status)
      throws Exception {
    String body = "{\"callbackId\":\"" + callbackId + "\",\"paymentId\":\"" + paymentId + "\",\"status\":\"" + status + "\"}";
    String timestamp = Long.toString(clock.instant().getEpochSecond());
    String signature = WebhookSignature.sign("test-webhook-secret", timestamp, body);
    return mockMvc.perform(post("/api/v1/webhooks/provider")
        .header("X-Webhook-Timestamp", timestamp)
        .header("X-Webhook-Signature", signature)
        .contentType(MediaType.APPLICATION_JSON)
        .content(body));
  }

  private void drain() {
    for (int i = 0; i < 12; i++) {
      relay.publishBatch();
    }
  }

  private void awaitInbox() {
    long deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
    while (System.nanoTime() < deadline) {
      drain();
      Integer count = jdbc.sql("SELECT count(*) FROM consumer_inbox").query(Integer.class).single();
      if (count != null && count > 0) {
        return;
      }
      LockSupport.parkNanos(Duration.ofMillis(50).toNanos());
    }
    throw new AssertionError("Inbox did not receive a payment event");
  }
}
