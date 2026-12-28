package io.github.systemsdesignchallenger.notifications;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.systemsdesignchallenger.notifications.application.ChannelProvider;
import io.github.systemsdesignchallenger.notifications.application.DeliveryService;
import io.github.systemsdesignchallenger.notifications.application.OutboxRelay;
import io.github.systemsdesignchallenger.notifications.application.RelayCrashSwitch;
import io.github.systemsdesignchallenger.notifications.application.RetryScheduler;
import java.time.Duration;
import java.util.UUID;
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
class NotificationPlatformIT {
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
  private RelayCrashSwitch crashSwitch;

  @Autowired
  private DeliveryService deliveries;

  @Autowired
  private RetryScheduler retries;

  @Autowired
  private ChannelProvider provider;

  @BeforeEach
  void resetMutableState() {
    jdbc.sql("DELETE FROM retry_audit").update();
    jdbc.sql("DELETE FROM dead_letters").update();
    jdbc.sql("DELETE FROM delivery_attempts").update();
    jdbc.sql("DELETE FROM consumer_inbox").update();
    jdbc.sql("DELETE FROM outbox").update();
    jdbc.sql("DELETE FROM idempotency_records").update();
    jdbc.sql("DELETE FROM notifications").update();
    provider.reset();
  }

  @Test
  void acceptedNotificationIsDeliveredAndOpenApiIsPublished() throws Exception {
    UUID id = accept("client-a", "user-a@example.test", "notify-a-1");
    mockMvc.perform(get("/api/v1/notifications/" + id).with(httpBasic("client-b", "test-client-b-password")))
        .andExpect(status().isForbidden());
    mockMvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/v1/notifications']").exists());

    relay.publishBatch();
    awaitStatus(id, "SENT");
    assertEquals(1, provider.deliveryCount("user-a@example.test"));

    UUID other = accept("client-b", "user-b@example.test", "notify-b-1");
    relay.publishBatch();
    awaitStatus(other, "SENT");
  }

  @Test
  void idempotencyReplaysAndRejectsChangedPayload() throws Exception {
    MvcResult first = create("client-a", "user-a@example.test", "same-key-1", "Ada")
        .andExpect(status().isAccepted())
        .andReturn();
    String body = first.getResponse().getContentAsString();
    MvcResult replay = create("client-a", "user-a@example.test", "same-key-1", "Ada")
        .andExpect(status().isAccepted())
        .andReturn();
    assertEquals(body, replay.getResponse().getContentAsString());
    assertEquals("true", replay.getResponse().getHeader("Idempotent-Replay"));
    create("client-a", "user-a@example.test", "same-key-1", "Grace")
        .andExpect(status().isConflict());
  }

  @Test
  void invalidRecipientTemplateAndOptOutAreRejected() throws Exception {
    mockMvc.perform(post("/api/v1/notifications")
            .with(httpBasic("client-a", "test-client-a-password"))
            .header("Idempotency-Key", "bad-recipient")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"templateId":"welcome","channel":"EMAIL","recipient":"nope","payload":{"name":"Ada"}}
                """))
        .andExpect(status().isBadRequest());
    mockMvc.perform(post("/api/v1/notifications")
            .with(httpBasic("client-a", "test-client-a-password"))
            .header("Idempotency-Key", "bad-template")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"templateId":"missing","channel":"EMAIL","recipient":"user-a@example.test","payload":{"name":"Ada"}}
                """))
        .andExpect(status().isBadRequest());
    mockMvc.perform(post("/api/v1/notifications")
            .with(httpBasic("client-a", "test-client-a-password"))
            .header("Idempotency-Key", "opt-out-key")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"templateId":"welcome","channel":"EMAIL","recipient":"optout@example.test","payload":{"name":"Ada"}}
                """))
        .andExpect(status().isConflict());
  }

  @Test
  void duplicateEventsDoNotRepeatDeliveryAndCrashBeforeMarkRepublishes() throws Exception {
    UUID id = accept("client-a", "user-a@example.test", "outbox-key-1");
    crashSwitch.failNextPublish();
    relay.publishBatch();
    Integer unpublished = jdbc.sql("SELECT count(*) FROM outbox WHERE published_at IS NULL")
        .query(Integer.class)
        .single();
    assertEquals(1, unpublished);
    awaitStatus(id, "SENT");
    relay.publishBatch();
    String payload = jdbc.sql("SELECT payload FROM outbox WHERE event_type = 'notification.accepted'")
        .query(String.class)
        .single();
    Integer inboxBefore = jdbc.sql("SELECT count(*) FROM consumer_inbox").query(Integer.class).single();
    assertTrue(inboxBefore >= 1);
    assertTrue(!deliveries.apply(payload));
    Integer inboxAfter = jdbc.sql("SELECT count(*) FROM consumer_inbox").query(Integer.class).single();
    assertEquals(inboxBefore, inboxAfter);
    assertEquals(1, provider.deliveryCount("user-a@example.test"));
    awaitStatus(id, "SENT");
  }

  @Test
  void timeoutAfterAcceptDoesNotDuplicateWhenProviderHasIdempotency() throws Exception {
    UUID id = accept("client-a", "timeout@example.test", "timeout-key-1");
    relay.publishBatch();
    awaitStatus(id, "RETRY_SCHEDULED");
    assertEquals(1, provider.deliveryCount("timeout@example.test"));
    jdbc.sql("UPDATE notifications SET next_retry_at = created_at - interval '1 second' WHERE id = :id")
        .param("id", id)
        .update();
    retries.publishDue();
    relay.publishBatch();
    awaitStatus(id, "SENT");
    assertEquals(1, provider.deliveryCount("timeout@example.test"));
  }

  @Test
  void smsTimeoutWithoutIdempotencyBecomesUnknown() throws Exception {
    MvcResult created = mockMvc.perform(post("/api/v1/notifications")
            .with(httpBasic("client-a", "test-client-a-password"))
            .header("Idempotency-Key", "sms-timeout-1")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"templateId":"welcome","channel":"SMS","recipient":"+15551999","payload":{"name":"Ada"}}
                """))
        .andExpect(status().isAccepted())
        .andReturn();
    UUID id = idOf(created);
    relay.publishBatch();
    awaitStatus(id, "UNKNOWN");
    assertEquals(1, provider.deliveryCount("+15551999"));
    deliveries.deliver(id);
    assertEquals(1, provider.deliveryCount("+15551999"));
  }

  @Test
  void permanentFailureCanBeRetriedByOperatorAndTransientHonorsMaxAttempts() throws Exception {
    UUID failed = accept("client-a", "permanent@example.test", "perm-key-1");
    relay.publishBatch();
    awaitStatus(failed, "FAILED");
    mockMvc.perform(post("/api/v1/notifications/" + failed + "/retry")
            .with(httpBasic("operator", "test-operator-password"))
            .header("Idempotency-Key", "retry-perm-1"))
        .andExpect(status().isAccepted());
    Integer audits = jdbc.sql("SELECT count(*) FROM retry_audit WHERE notification_id = :id")
        .param("id", failed)
        .query(Integer.class)
        .single();
    assertEquals(1, audits);

    UUID transientId = accept("client-a", "transient@example.test", "trans-key-1");
    relay.publishBatch();
    awaitStatus(transientId, "RETRY_SCHEDULED");
    for (int i = 0; i < 3; i++) {
      jdbc.sql("UPDATE notifications SET next_retry_at = created_at - interval '1 second' WHERE id = :id")
          .param("id", transientId)
          .update();
      retries.publishDue();
      relay.publishBatch();
      String status = statusOf(transientId);
      if ("FAILED".equals(status)) {
        break;
      }
      awaitStatus(transientId, "RETRY_SCHEDULED");
    }
    awaitStatus(transientId, "FAILED");
  }

  private UUID accept(String user, String recipient, String key) throws Exception {
    return idOf(create(user, recipient, key, "Ada").andExpect(status().isAccepted()).andReturn());
  }

  private org.springframework.test.web.servlet.ResultActions create(
      String user, String recipient, String key, String name) throws Exception {
    String password = user.equals("client-b") ? "test-client-b-password" : "test-client-a-password";
    return mockMvc.perform(post("/api/v1/notifications")
        .with(httpBasic(user, password))
        .header("Idempotency-Key", key)
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"templateId\":\"welcome\",\"channel\":\"EMAIL\",\"recipient\":\"" + recipient
            + "\",\"payload\":{\"name\":\"" + name + "\"}}"));
  }

  private UUID idOf(MvcResult result) throws Exception {
    JsonNode body = mapper.readTree(result.getResponse().getContentAsString());
    return UUID.fromString(body.get("id").asText());
  }

  private String statusOf(UUID id) {
    return jdbc.sql("SELECT status FROM notifications WHERE id = :id").param("id", id).query(String.class).single();
  }

  private void awaitStatus(UUID id, String status) {
    long deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos();
    while (System.nanoTime() < deadline) {
      if (status.equals(statusOf(id))) {
        return;
      }
      LockSupport.parkNanos(Duration.ofMillis(50).toNanos());
    }
    throw new AssertionError("Notification " + id + " did not reach " + status + ", was " + statusOf(id));
  }
}
