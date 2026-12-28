package io.github.systemsdesignchallenger.reservations;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import io.github.systemsdesignchallenger.reservations.application.OutboxRelay;
import io.github.systemsdesignchallenger.reservations.application.ProjectionService;
import io.github.systemsdesignchallenger.reservations.application.RelayCrashSwitch;
import io.github.systemsdesignchallenger.reservations.application.ReservationService;
import io.github.systemsdesignchallenger.reservations.application.ReservationStore;
import io.github.systemsdesignchallenger.reservations.domain.OwnerId;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class AppointmentReservationsIT {
  private static final UUID SLOT_A = UUID.fromString("11111111-1111-1111-1111-111111111111");
  private static final UUID SLOT_B = UUID.fromString("22222222-2222-2222-2222-222222222222");
  private static final UUID SLOT_C = UUID.fromString("33333333-3333-3333-3333-333333333333");
  private static final UUID SLOT_D = UUID.fromString("44444444-4444-4444-4444-444444444444");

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
  private ReservationService reservations;

  @Autowired
  private OutboxRelay relay;

  @Autowired
  private RelayCrashSwitch crashSwitch;

  @Autowired
  private ProjectionService projections;

  @Autowired
  private ReservationStore store;

  @BeforeEach
  void resetMutableState() {
    jdbc.sql("DELETE FROM consumer_inbox").update();
    jdbc.sql("DELETE FROM outbox").update();
    jdbc.sql("DELETE FROM idempotency_records").update();
    jdbc.sql("DELETE FROM reservations").update();
    jdbc.sql("""
            UPDATE slot_projections
            SET reservation_id = NULL, status = 'AVAILABLE',
                last_event_id = '00000000-0000-0000-0000-000000000000'
            """).update();
  }

  @Test
  void twoClientsCanHoldDifferentSlotsAndOpenApiIsPublished() throws Exception {
    MvcResult held = hold("client-a", "test-client-a-password", SLOT_A, "hold-a-1")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("HELD"))
        .andReturn();
    UUID reservationId = UUID.fromString(mapper.readTree(held.getResponse().getContentAsString()).get("id").asText());

    hold("client-b", "test-client-b-password", SLOT_B, "hold-b-1")
        .andExpect(status().isCreated());

    mockMvc.perform(get("/api/v1/reservations/" + reservationId)
            .with(httpBasic("client-b", "test-client-b-password")))
        .andExpect(status().isForbidden());

    mockMvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/v1/slots']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/reservations']").exists());
  }

  @Test
  void parallelHoldsLeaveOneActiveHolder() throws Exception {
    int clients = 8;
    ExecutorService pool = Executors.newFixedThreadPool(clients);
    CountDownLatch start = new CountDownLatch(1);
    AtomicInteger created = new AtomicInteger();
    AtomicInteger conflict = new AtomicInteger();
    try {
      List<Future<?>> futures = new ArrayList<>();
      for (int i = 0; i < clients; i++) {
        int index = i;
        futures.add(pool.submit(() -> {
          start.await(2, TimeUnit.SECONDS);
          int status = mockMvc.perform(post("/api/v1/reservations")
                  .with(httpBasic("client-a", "test-client-a-password"))
                  .header("Idempotency-Key", "race-key-" + index)
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{\"slotId\":\"" + SLOT_C + "\"}"))
              .andReturn()
              .getResponse()
              .getStatus();
          if (status == 201) {
            created.incrementAndGet();
          } else if (status == 409) {
            conflict.incrementAndGet();
          }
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
    assertEquals(1, created.get());
    assertEquals(7, conflict.get());
    Integer active = jdbc.sql("""
            SELECT count(*) FROM reservations
            WHERE slot_id = :slot AND status IN ('HELD', 'CONFIRMED')
            """)
        .param("slot", SLOT_C)
        .query(Integer.class)
        .single();
    assertEquals(1, active);
  }

  @Test
  void idempotencyReplaysAndRejectsChangedPayload() throws Exception {
    MvcResult first = hold("client-a", "test-client-a-password", SLOT_A, "same-key-1")
        .andExpect(status().isCreated())
        .andReturn();
    String body = first.getResponse().getContentAsString();

    MvcResult replay = hold("client-a", "test-client-a-password", SLOT_A, "same-key-1")
        .andExpect(status().isCreated())
        .andReturn();
    assertEquals(body, replay.getResponse().getContentAsString());
    assertEquals("true", replay.getResponse().getHeader("Idempotent-Replay"));

    hold("client-a", "test-client-a-password", SLOT_B, "same-key-1")
        .andExpect(status().isConflict());
  }

  @Test
  void injectedRollbackLeavesNoOutboxOrReservation() {
    try {
      reservations.create(OwnerId.parse("client-a"), SLOT_D, "rollback-1", true);
    } catch (IllegalStateException expected) {
      assertEquals("Injected failure before commit", expected.getMessage());
    }
    Integer reservationsCount = jdbc.sql("SELECT count(*) FROM reservations").query(Integer.class).single();
    Integer outboxCount = jdbc.sql("SELECT count(*) FROM outbox").query(Integer.class).single();
    assertEquals(0, reservationsCount);
    assertEquals(0, outboxCount);
  }

  @Test
  void expirationDoesNotCancelAConfirmedReservation() throws Exception {
    MvcResult held = hold("client-a", "test-client-a-password", SLOT_A, "confirm-key-1")
        .andExpect(status().isCreated())
        .andReturn();
    UUID id = UUID.fromString(mapper.readTree(held.getResponse().getContentAsString()).get("id").asText());

    mockMvc.perform(post("/api/v1/reservations/" + id + "/confirm")
            .with(httpBasic("client-a", "test-client-a-password"))
            .header("Idempotency-Key", "confirm-key-2"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CONFIRMED"));

    jdbc.sql("UPDATE reservations SET expires_at = created_at - interval '1 second' WHERE id = :id")
        .param("id", id)
        .update();
    assertEquals(0, reservations.expireDue(20));

    mockMvc.perform(get("/api/v1/reservations/" + id)
            .with(httpBasic("client-a", "test-client-a-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CONFIRMED"));
  }

  @Test
  void expiryAndConfirmRaceLeavesOneTerminalState() throws Exception {
    MvcResult held = hold("client-a", "test-client-a-password", SLOT_B, "race-confirm-1")
        .andExpect(status().isCreated())
        .andReturn();
    UUID id = UUID.fromString(mapper.readTree(held.getResponse().getContentAsString()).get("id").asText());
    jdbc.sql("UPDATE reservations SET expires_at = created_at - interval '1 second' WHERE id = :id")
        .param("id", id)
        .update();

    ExecutorService pool = Executors.newFixedThreadPool(2);
    CountDownLatch start = new CountDownLatch(1);
    try {
      Future<Integer> confirm = pool.submit(() -> {
        start.await(2, TimeUnit.SECONDS);
        return mockMvc.perform(post("/api/v1/reservations/" + id + "/confirm")
                .with(httpBasic("client-a", "test-client-a-password"))
                .header("Idempotency-Key", "race-confirm-2"))
            .andReturn()
            .getResponse()
            .getStatus();
      });
      Future<Integer> expire = pool.submit(() -> {
        start.await(2, TimeUnit.SECONDS);
        return reservations.expireDue(20);
      });
      start.countDown();
      int confirmStatus = confirm.get(5, TimeUnit.SECONDS);
      expire.get(5, TimeUnit.SECONDS);
      String status = jdbc.sql("SELECT status FROM reservations WHERE id = :id")
          .param("id", id)
          .query(String.class)
          .single();
      assertEquals("EXPIRED", status);
      assertTrue(confirmStatus == 409 || confirmStatus == 200);
      if (confirmStatus == 200) {
        throw new AssertionError("Expired hold was confirmed");
      }
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void duplicateEventsDoNotRepeatProjectionAndCrashBeforeMarkRepublishes() throws Exception {
    MvcResult held = hold("client-a", "test-client-a-password", SLOT_A, "outbox-key-1")
        .andExpect(status().isCreated())
        .andReturn();
    JsonNode body = mapper.readTree(held.getResponse().getContentAsString());
    UUID reservationId = UUID.fromString(body.get("id").asText());

    crashSwitch.failNextPublish();
    relay.publishBatch();
    Integer unpublished = jdbc.sql("SELECT count(*) FROM outbox WHERE published_at IS NULL")
        .query(Integer.class)
        .single();
    assertEquals(1, unpublished);

    awaitProjection(SLOT_A, "HELD", reservationId);

    relay.publishBatch();
    Integer stillUnpublished = jdbc.sql("SELECT count(*) FROM outbox WHERE published_at IS NULL")
        .query(Integer.class)
        .single();
    assertEquals(0, stillUnpublished);

    String payload = jdbc.sql("SELECT payload FROM outbox LIMIT 1").query(String.class).single();
    assertTrue(projections.apply(payload) == false);
    Integer inbox = jdbc.sql("SELECT count(*) FROM consumer_inbox").query(Integer.class).single();
    assertEquals(1, inbox);
    awaitProjection(SLOT_A, "HELD", reservationId);
  }

  private org.springframework.test.web.servlet.ResultActions hold(
      String user, String password, UUID slotId, String key) throws Exception {
    return mockMvc.perform(post("/api/v1/reservations")
        .with(httpBasic(user, password))
        .header("Idempotency-Key", key)
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"slotId\":\"" + slotId + "\"}"));
  }

  private void awaitProjection(UUID slotId, String status, UUID reservationId) throws InterruptedException {
    long deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos();
    while (System.nanoTime() < deadline) {
      var projection = store.findProjection(slotId);
      if (projection.isPresent()
          && status.equals(projection.get().status())
          && reservationId.equals(projection.get().reservationId())) {
        return;
      }
      java.util.concurrent.locks.LockSupport.parkNanos(Duration.ofMillis(50).toNanos());
    }
    throw new AssertionError("Projection did not reach " + status + " for slot " + slotId);
  }
}
