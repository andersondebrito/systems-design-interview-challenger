package io.github.systemsdesignchallenger.messaging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.systemsdesignchallenger.messaging.application.FailSwitch;
import io.github.systemsdesignchallenger.messaging.application.MessagingService;
import io.github.systemsdesignchallenger.messaging.application.MessagingStore;
import io.github.systemsdesignchallenger.messaging.application.OutboxRelay;
import io.github.systemsdesignchallenger.messaging.application.ProjectionService;
import io.github.systemsdesignchallenger.messaging.domain.MemberId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
class PrivateMessagingIT {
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
  private ProjectionService projections;

  @Autowired
  private MessagingStore store;

  @Autowired
  private FailSwitch failSwitch;

  @Autowired
  private MessagingService messaging;

  @BeforeEach
  void reset() {
    failSwitch.disarm();
    jdbc.sql("DELETE FROM delivery_projection").update();
    jdbc.sql("DELETE FROM consumer_inbox").update();
    jdbc.sql("DELETE FROM outbox").update();
    jdbc.sql("DELETE FROM messages").update();
    jdbc.sql("DELETE FROM conversation_members").update();
    jdbc.sql("DELETE FROM conversations").update();
  }

  @Test
  void persistThenProjectDelivery() throws Exception {
    UUID conversationId = createConversation();
    JsonNode sent = send("client-a", conversationId, "client-msg-1", "hello");
    assertEquals("PERSISTED", sent.get("deliveryState").asText());
    relay.publishBatch();
    awaitProjected(UUID.fromString(sent.get("id").asText()));
    mockMvc.perform(get("/api/v1/conversations/" + conversationId + "/messages")
            .with(httpBasic("client-b", "test-client-b-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.messages[0].deliveryState").value("DELIVERED"));
  }

  @Test
  void concurrentSendKeepsUniqueStableOrder() throws Exception {
    UUID conversationId = createConversation();
    CyclicBarrier barrier = new CyclicBarrier(2);
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      Future<Long> first = pool.submit(() -> {
        barrier.await();
        return messaging.send(MemberId.parse("client-a"), conversationId, "client-msg-a1", "one").sequence();
      });
      Future<Long> second = pool.submit(() -> {
        barrier.await();
        return messaging.send(MemberId.parse("client-b"), conversationId, "client-msg-b1", "two").sequence();
      });
      Set<Long> sequences = Set.of(first.get(), second.get());
      assertEquals(Set.of(1L, 2L), sequences);
      assertEquals(2, store.messageCount(conversationId));
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void duplicateRetryDoesNotAddAMessage() throws Exception {
    UUID conversationId = createConversation();
    JsonNode first = send("client-a", conversationId, "client-msg-dup", "same");
    JsonNode retry = send("client-a", conversationId, "client-msg-dup", "same");
    assertEquals(first.get("id").asText(), retry.get("id").asText());
    assertEquals(1, store.messageCount(conversationId));
    mockMvc.perform(post("/api/v1/conversations/" + conversationId + "/messages")
            .with(httpBasic("client-a", "test-client-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"clientMessageId\":\"client-msg-dup\",\"text\":\"changed\"}"))
        .andExpect(status().isConflict());
  }

  @Test
  void readReceiptDoesNotRegress() throws Exception {
    UUID conversationId = createConversation();
    send("client-a", conversationId, "client-msg-r1", "one");
    send("client-a", conversationId, "client-msg-r2", "two");
    mockMvc.perform(post("/api/v1/conversations/" + conversationId + "/read-receipt")
            .with(httpBasic("client-b", "test-client-b-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"sequence\":2}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.readSequence").value(2));
    mockMvc.perform(post("/api/v1/conversations/" + conversationId + "/read-receipt")
            .with(httpBasic("client-b", "test-client-b-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"sequence\":1}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.readSequence").value(2));
  }

  @Test
  void paginationHasNoGapsOrDuplicates() throws Exception {
    UUID conversationId = createConversation();
    for (int i = 1; i <= 5; i++) {
      send("client-a", conversationId, "client-msg-p" + i, "m" + i);
    }
    List<Long> seen = new ArrayList<>();
    String before = null;
    boolean insertedNewer = false;
    for (int page = 0; page < 5; page++) {
      String url = "/api/v1/conversations/" + conversationId + "/messages?limit=2"
          + (before == null ? "" : "&before=" + before);
      MvcResult result = mockMvc.perform(get(url).with(httpBasic("client-a", "test-client-a-password")))
          .andExpect(status().isOk())
          .andReturn();
      JsonNode body = mapper.readTree(result.getResponse().getContentAsString());
      for (JsonNode message : body.get("messages")) {
        seen.add(message.get("sequence").asLong());
      }
      before = body.get("nextBefore").isNull() ? null : body.get("nextBefore").asText();
      if (!insertedNewer) {
        send("client-b", conversationId, "client-msg-p6", "newer");
        insertedNewer = true;
      }
      if (before == null) {
        break;
      }
    }
    assertEquals(List.of(5L, 4L, 3L, 2L, 1L), seen);
    assertEquals(5, new HashSet<>(seen).size());
    mockMvc.perform(get("/api/v1/conversations/" + conversationId + "/messages?limit=1")
            .with(httpBasic("client-a", "test-client-a-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.messages[0].sequence").value(6));
  }

  @Test
  void nonMemberIsHidden() throws Exception {
    UUID conversationId = createConversation();
    mockMvc.perform(get("/api/v1/conversations/" + conversationId + "/messages")
            .with(httpBasic("client-c", "test-client-c-password")))
        .andExpect(status().isNotFound());
    mockMvc.perform(post("/api/v1/conversations/" + conversationId + "/messages")
            .with(httpBasic("client-c", "test-client-c-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"clientMessageId\":\"client-msg-c1\",\"text\":\"nope\"}"))
        .andExpect(status().isNotFound());
  }

  @Test
  void rollbackOnFailureLeavesSequenceUnchanged() throws Exception {
    UUID conversationId = createConversation();
    failSwitch.arm();
    mockMvc.perform(post("/api/v1/conversations/" + conversationId + "/messages")
            .with(httpBasic("client-a", "test-client-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"clientMessageId\":\"client-msg-fail\",\"text\":\"boom\"}"))
        .andExpect(status().is5xxServerError());
    assertEquals(0, store.messageCount(conversationId));
    JsonNode sent = send("client-a", conversationId, "client-msg-ok1", "after");
    assertEquals(1, sent.get("sequence").asLong());
  }

  @Test
  void duplicateProjectionAndReplayStayIdempotent() throws Exception {
    UUID conversationId = createConversation();
    JsonNode sent = send("client-a", conversationId, "client-msg-k1", "kafka");
    String payload = jdbc.sql("SELECT payload FROM outbox").query(String.class).single();
    relay.publishBatch();
    projections.apply(payload);
    projections.apply(payload);
    awaitProjected(UUID.fromString(sent.get("id").asText()));
    Integer inbox = jdbc.sql("SELECT COUNT(*) FROM consumer_inbox").query(Integer.class).single();
    Integer projected = jdbc.sql("SELECT COUNT(*) FROM delivery_projection").query(Integer.class).single();
    assertEquals(1, inbox);
    assertEquals(1, projected);
    assertTrue(store.projected(UUID.fromString(sent.get("id").asText())));
  }

  private UUID createConversation() throws Exception {
    MvcResult result = mockMvc.perform(post("/api/v1/conversations")
            .with(httpBasic("client-a", "test-client-a-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"peerId\":\"client-b\"}"))
        .andExpect(status().isCreated())
        .andReturn();
    return UUID.fromString(mapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
  }

  private JsonNode send(String user, UUID conversationId, String clientMessageId, String text) throws Exception {
    String password = switch (user) {
      case "client-a" -> "test-client-a-password";
      case "client-b" -> "test-client-b-password";
      default -> "test-client-c-password";
    };
    MvcResult result = mockMvc.perform(post("/api/v1/conversations/" + conversationId + "/messages")
            .with(httpBasic(user, password))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"clientMessageId\":\"" + clientMessageId + "\",\"text\":\"" + text + "\"}"))
        .andExpect(status().isCreated())
        .andReturn();
    return mapper.readTree(result.getResponse().getContentAsString());
  }

  private void awaitProjected(UUID messageId) {
    long deadline = System.nanoTime() + 10_000_000_000L;
    while (System.nanoTime() < deadline) {
      if (store.projected(messageId)) {
        return;
      }
      relay.publishBatch();
      LockSupport.parkNanos(50_000_000L);
    }
    throw new AssertionError("Projection did not apply for " + messageId);
  }
}
