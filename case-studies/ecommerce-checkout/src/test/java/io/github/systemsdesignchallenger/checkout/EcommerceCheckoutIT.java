package io.github.systemsdesignchallenger.checkout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.systemsdesignchallenger.checkout.application.InventoryPort;
import io.github.systemsdesignchallenger.checkout.application.OutboxRelay;
import io.github.systemsdesignchallenger.checkout.application.PaymentPort;
import io.github.systemsdesignchallenger.checkout.application.PaymentSwitch;
import io.github.systemsdesignchallenger.checkout.application.RelayCrashSwitch;
import io.github.systemsdesignchallenger.checkout.application.RollbackSwitch;
import io.github.systemsdesignchallenger.checkout.application.SagaIds;
import io.github.systemsdesignchallenger.checkout.application.SagaOrchestrator;
import io.github.systemsdesignchallenger.checkout.domain.OwnerId;
import io.github.systemsdesignchallenger.checkout.domain.PaymentOutcome;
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
import io.github.systemsdesignchallenger.checkout.application.CheckoutService;
import io.github.systemsdesignchallenger.checkout.domain.IdempotencyKey;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class EcommerceCheckoutIT {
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
  private SagaOrchestrator saga;

  @Autowired
  private PaymentSwitch paymentSwitch;

  @Autowired
  private RelayCrashSwitch crashSwitch;

  @Autowired
  private RollbackSwitch rollbackSwitch;

  @Autowired
  private InventoryPort inventory;

  @Autowired
  private PaymentPort payment;

  @Autowired
  private CheckoutService checkouts;

  @BeforeEach
  void reset() {
    paymentSwitch.next(PaymentSwitch.Mode.SUCCESS);
    jdbc.sql("DELETE FROM checkout.consumer_inbox").update();
    jdbc.sql("DELETE FROM checkout.outbox").update();
    jdbc.sql("DELETE FROM checkout.idempotency_records").update();
    jdbc.sql("DELETE FROM checkout.saga_steps").update();
    jdbc.sql("DELETE FROM checkout.checkout_lines").update();
    jdbc.sql("DELETE FROM checkout.checkouts").update();
    jdbc.sql("DELETE FROM inventory.reservation_lines").update();
    jdbc.sql("DELETE FROM inventory.reservations").update();
    jdbc.sql("DELETE FROM payment.intents").update();
    jdbc.sql("UPDATE inventory.items SET available = 10, reserved = 0 WHERE sku = 'sku-notebook'").update();
    jdbc.sql("UPDATE inventory.items SET available = 2, reserved = 0 WHERE sku = 'sku-pen'").update();
    jdbc.sql("UPDATE inventory.items SET available = 5, reserved = 0 WHERE sku = 'sku-mug'").update();
  }

  @Test
  void successPathCompletesAndPublishesOpenApi() throws Exception {
    UUID id = create("buyer-a", "success-key-1", "sku-notebook", 1, 1999);
    drain();
    awaitStatus(id, "COMPLETED");
    mockMvc.perform(get("/api/v1/checkouts/" + id).with(httpBasic("buyer-a", "test-buyer-a-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalMinor").value(1999))
        .andExpect(jsonPath("$.lines[0].unitPriceMinor").value(1999));
    mockMvc.perform(get("/api/v1/checkouts/" + id).with(httpBasic("buyer-b", "test-buyer-b-password")))
        .andExpect(status().isNotFound());
    mockMvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/v1/checkouts']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/checkouts/{id}/cancel']").exists());
    assertEquals(PaymentOutcome.CAPTURED, payment.lookup(SagaIds.charge(id)));
    assertEquals(9, inventory.available("sku-notebook"));
  }

  @Test
  void insufficientStockFailsWithoutCapture() throws Exception {
    UUID id = create("buyer-a", "stock-key-1", "sku-pen", 3, 750);
    drain();
    awaitStatus(id, "FAILED");
    assertEquals(2, inventory.available("sku-pen"));
    assertEquals(0, payment.captureCount());
  }

  @Test
  void declinedPaymentReleasesInventory() throws Exception {
    paymentSwitch.next(PaymentSwitch.Mode.DECLINE);
    UUID id = create("buyer-a", "decline-key-1", "sku-mug", 1, 800);
    drain();
    awaitStatus(id, "CANCELLED");
    assertEquals(5, inventory.available("sku-mug"));
    assertEquals(0, inventory.reserved("sku-mug"));
    assertEquals(PaymentOutcome.DECLINED, payment.lookup(SagaIds.charge(id)));
  }

  @Test
  void duplicateCheckoutAndEventDoNotDoubleCharge() throws Exception {
    MvcResult first = postCheckout("buyer-a", "dup-key-1", "sku-pen", 1, 250)
        .andExpect(status().isCreated())
        .andReturn();
    String body = first.getResponse().getContentAsString();
    MvcResult replay = postCheckout("buyer-a", "dup-key-1", "sku-pen", 1, 250)
        .andExpect(status().isCreated())
        .andReturn();
    assertEquals(body, replay.getResponse().getContentAsString());
    postCheckout("buyer-a", "dup-key-1", "sku-mug", 1, 800)
        .andExpect(status().isConflict());

    UUID id = UUID.fromString(mapper.readTree(body).get("id").asText());
    drain();
    awaitStatus(id, "COMPLETED");
    String payload = jdbc.sql("SELECT payload FROM checkout.outbox WHERE event_type = 'checkout.accepted'")
        .query(String.class)
        .single();
    assertTrue(!saga.applyEvent(payload));
    saga.advance(id);
    payment.charge(SagaIds.charge(id), id, 250);
    var checkout = checkouts.get(OwnerId.parse("buyer-a"), id);
    inventory.reserve(
        SagaIds.reserve(id),
        id,
        List.of(new io.github.systemsdesignchallenger.checkout.application.CheckoutLine(
            1,
            io.github.systemsdesignchallenger.checkout.domain.Sku.parse("sku-pen"),
            new io.github.systemsdesignchallenger.checkout.domain.Quantity(1),
            io.github.systemsdesignchallenger.checkout.domain.Money.ofMinor(250),
            io.github.systemsdesignchallenger.checkout.domain.Money.ofMinor(250))));
    assertEquals("COMPLETED", checkout.status());
    assertEquals(1, payment.captureCount());
    assertEquals(1, inventory.reserved("sku-pen"));
  }

  @Test
  void concurrentLimitedStockDoesNotOvercommit() throws Exception {
    int clients = 4;
    ExecutorService pool = Executors.newFixedThreadPool(clients);
    CountDownLatch start = new CountDownLatch(1);
    AtomicInteger created = new AtomicInteger();
    try {
      List<Future<UUID>> futures = new ArrayList<>();
      for (int i = 0; i < clients; i++) {
        int index = i;
        futures.add(pool.submit(() -> {
          start.await(2, TimeUnit.SECONDS);
          MvcResult result = postCheckout("buyer-a", "race-key-" + index, "sku-pen", 1, 250)
              .andReturn();
          if (result.getResponse().getStatus() == 201) {
            created.incrementAndGet();
            return UUID.fromString(mapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
          }
          return null;
        }));
      }
      start.countDown();
      List<UUID> ids = new ArrayList<>();
      for (Future<UUID> future : futures) {
        UUID id = future.get(10, TimeUnit.SECONDS);
        if (id != null) {
          ids.add(id);
        }
      }
      assertEquals(4, created.get());
      drain();
      int completed = 0;
      int failed = 0;
      for (UUID id : ids) {
        awaitTerminal(id);
        String status = statusOf(id);
        if ("COMPLETED".equals(status)) {
          completed++;
        } else if ("FAILED".equals(status)) {
          failed++;
        }
      }
      assertEquals(2, completed);
      assertEquals(2, failed);
      assertEquals(0, inventory.available("sku-pen"));
      assertEquals(2, inventory.reserved("sku-pen"));
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void outboxRollbackAndCrashAfterSendStaySafe() throws Exception {
    rollbackSwitch.failNextCreate();
    try {
      checkouts.create(
          OwnerId.parse("buyer-a"),
          IdempotencyKey.parse("rollback-1"),
          List.of(new CheckoutService.LineRequest("sku-pen", 1)),
          250L);
    } catch (IllegalStateException expected) {
      assertEquals("Injected failure before commit", expected.getMessage());
    }
    assertEquals(0, jdbc.sql("SELECT count(*) FROM checkout.checkouts").query(Integer.class).single());
    assertEquals(0, jdbc.sql("SELECT count(*) FROM checkout.outbox").query(Integer.class).single());

    UUID id = create("buyer-a", "crash-key-1", "sku-mug", 1, 800);
    crashSwitch.failNextPublish();
    relay.publishBatch();
    assertEquals(1, jdbc.sql("SELECT count(*) FROM checkout.outbox WHERE published_at IS NULL")
        .query(Integer.class)
        .single());
    drain();
    awaitStatus(id, "COMPLETED");
    assertEquals(1, payment.captureCount());
  }

  @Test
  void timeoutAfterAcceptRequiresReconciliationAndDoesNotRefundBlindly() throws Exception {
    paymentSwitch.next(PaymentSwitch.Mode.TIMEOUT_AFTER_ACCEPT);
    UUID id = create("buyer-a", "ambig-key-1", "sku-notebook", 1, 1999);
    drain();
    awaitStatus(id, "RECONCILIATION_REQUIRED");
    assertEquals(PaymentOutcome.CAPTURED, payment.lookup(SagaIds.charge(id)));
    assertEquals(9, inventory.available("sku-notebook"));
    mockMvc.perform(post("/api/v1/checkouts/" + id + "/cancel")
            .with(httpBasic("buyer-a", "test-buyer-a-password"))
            .header("Idempotency-Key", "ambig-cancel-1"))
        .andExpect(status().isConflict());
    mockMvc.perform(post("/api/v1/ops/checkouts/" + id + "/reconcile")
            .with(httpBasic("buyer-a", "test-buyer-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"decision\":\"MARK_PAID\"}"))
        .andExpect(status().isForbidden());
    mockMvc.perform(post("/api/v1/ops/checkouts/" + id + "/reconcile")
            .with(httpBasic("operator", "test-operator-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"decision\":\"MARK_PAID\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMPLETED"));
    assertEquals(1, payment.captureCount());
  }

  @Test
  void concurrentChargeOfSameIntentCapturesOnce() throws Exception {
    UUID checkoutId = UUID.randomUUID();
    UUID intentId = SagaIds.charge(checkoutId);
    int clients = 8;
    ExecutorService pool = Executors.newFixedThreadPool(clients);
    CountDownLatch start = new CountDownLatch(1);
    try {
      List<Future<PaymentOutcome>> futures = new ArrayList<>();
      for (int i = 0; i < clients; i++) {
        futures.add(pool.submit(() -> {
          start.await(2, TimeUnit.SECONDS);
          return payment.charge(intentId, checkoutId, 800);
        }));
      }
      start.countDown();
      for (Future<PaymentOutcome> future : futures) {
        assertEquals(PaymentOutcome.CAPTURED, future.get(10, TimeUnit.SECONDS));
      }
      assertEquals(1, payment.captureCount());
      assertEquals(PaymentOutcome.CAPTURED, payment.lookup(intentId));
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void tamperedPriceIsRejectedBeforeReservation() throws Exception {
    postCheckout("buyer-a", "tamper-key-1", "sku-pen", 1, 1)
        .andExpect(status().isBadRequest());
    assertEquals(2, inventory.available("sku-pen"));
    assertEquals(0, jdbc.sql("SELECT count(*) FROM checkout.checkouts").query(Integer.class).single());
  }

  private UUID create(String user, String key, String sku, int quantity, long total) throws Exception {
    MvcResult result = postCheckout(user, key, sku, quantity, total)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("NEW"))
        .andReturn();
    JsonNode body = mapper.readTree(result.getResponse().getContentAsString());
    return UUID.fromString(body.get("id").asText());
  }

  private org.springframework.test.web.servlet.ResultActions postCheckout(
      String user, String key, String sku, int quantity, long total) throws Exception {
    String password = user.equals("buyer-b") ? "test-buyer-b-password" : "test-buyer-a-password";
    return mockMvc.perform(post("/api/v1/checkouts")
        .with(httpBasic(user, password))
        .header("Idempotency-Key", key)
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"lines\":[{\"sku\":\"" + sku + "\",\"quantity\":" + quantity
            + "}],\"clientTotalMinor\":" + total + "}"));
  }

  private void drain() {
    for (int i = 0; i < 12; i++) {
      relay.publishBatch();
      saga.advanceDue(20);
    }
  }

  private void awaitStatus(UUID id, String expected) {
    long deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
    while (System.nanoTime() < deadline) {
      drain();
      if (expected.equals(statusOf(id))) {
        return;
      }
      LockSupport.parkNanos(Duration.ofMillis(50).toNanos());
    }
    throw new AssertionError("Checkout " + id + " did not reach " + expected + ", was " + statusOf(id));
  }

  private void awaitTerminal(UUID id) {
    long deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
    while (System.nanoTime() < deadline) {
      drain();
      String status = statusOf(id);
      if ("COMPLETED".equals(status) || "FAILED".equals(status) || "CANCELLED".equals(status)) {
        return;
      }
      LockSupport.parkNanos(Duration.ofMillis(50).toNanos());
    }
    throw new AssertionError("Checkout " + id + " did not finish, was " + statusOf(id));
  }

  private String statusOf(UUID id) {
    return jdbc.sql("SELECT status FROM checkout.checkouts WHERE id = :id")
        .param("id", id)
        .query(String.class)
        .single();
  }
}
