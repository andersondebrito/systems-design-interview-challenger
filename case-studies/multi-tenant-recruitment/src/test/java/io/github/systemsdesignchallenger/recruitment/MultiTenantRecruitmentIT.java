package io.github.systemsdesignchallenger.recruitment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.systemsdesignchallenger.recruitment.application.NotificationConsumer;
import io.github.systemsdesignchallenger.recruitment.application.OutboxRelay;
import io.github.systemsdesignchallenger.recruitment.application.RelayCrashSwitch;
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
import org.springframework.dao.DataAccessException;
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
class MultiTenantRecruitmentIT {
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
  private NotificationConsumer consumer;

  @Autowired
  private RelayCrashSwitch crashSwitch;

  @BeforeEach
  void reset() {
    jdbc.sql("TRUNCATE notifications, consumer_inbox, outbox, idempotency_records, application_history, applications, jobs, audit_log")
        .update();
  }

  @Test
  void createApplyTransitionHistoryAndOpenApi() throws Exception {
    UUID jobId = createJob("recruiter-north", "job-key-01", "synthetic-backend");
    UUID applicationId = apply("recruiter-north", jobId, "apply-key-01", "cand-north-01");
    mockMvc.perform(patch("/api/v1/applications/" + applicationId + "/status")
            .with(httpBasic("recruiter-north", password("recruiter-north")))
            .header("If-Match", "1")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"status\":\"REVIEW\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("REVIEW"))
        .andExpect(jsonPath("$.version").value(2));
    mockMvc.perform(get("/api/v1/applications/" + applicationId + "/history")
            .with(httpBasic("manager-north", password("manager-north"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.entries.length()").value(2))
        .andExpect(jsonPath("$.entries[1].toStatus").value("REVIEW"));
    mockMvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/v1/jobs']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/applications']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/applications/{id}/history']").exists());
    mockMvc.perform(get("/api/v1/ops/audit").with(httpBasic("admin-north", password("admin-north"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.entries.length()").value(3));
  }

  @Test
  void crossTenantListGetUpdateAndHistoryAreDenied() throws Exception {
    UUID jobId = createJob("recruiter-north", "job-key-02", "synthetic-backend");
    UUID applicationId = apply("recruiter-north", jobId, "apply-key-02", "cand-north-01");
    mockMvc.perform(get("/api/v1/applications")
            .with(httpBasic("recruiter-south", password("recruiter-south")))
            .header("X-Tenant-Id", "tenant-north"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.tenantCount").value(0))
        .andExpect(jsonPath("$.items.length()").value(0));
    mockMvc.perform(get("/api/v1/applications/" + applicationId + "/history")
            .with(httpBasic("recruiter-south", password("recruiter-south"))))
        .andExpect(status().isNotFound());
    mockMvc.perform(patch("/api/v1/applications/" + applicationId + "/status")
            .with(httpBasic("recruiter-south", password("recruiter-south")))
            .header("If-Match", "1")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"status\":\"REVIEW\"}"))
        .andExpect(status().isNotFound());
    mockMvc.perform(post("/api/v1/jobs/" + jobId + "/applications")
            .with(httpBasic("recruiter-south", password("recruiter-south")))
            .header("Idempotency-Key", "apply-south-1")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"candidateCode\":\"cand-south-01\"}"))
        .andExpect(status().isNotFound());
  }

  @Test
  void foreignKeyCannotCrossTenant() throws Exception {
    UUID jobId = createJob("recruiter-north", "job-key-03", "synthetic-backend");
    assertThrows(DataAccessException.class, () -> jdbc.sql("""
            INSERT INTO applications
              (tenant_id, id, job_id, candidate_id, status, version, created_at, updated_at)
            VALUES
              ('tenant-south', :id, :job, 'cand-south-01', 'APPLIED', 1, now(), now())
            """)
        .param("id", UUID.randomUUID())
        .param("job", jobId)
        .update());
  }

  @Test
  void staleVersionAndIllegalTransitionAreRejected() throws Exception {
    UUID jobId = createJob("recruiter-north", "job-key-04", "synthetic-backend");
    UUID applicationId = apply("recruiter-north", jobId, "apply-key-04", "cand-north-01");
    mockMvc.perform(patch("/api/v1/applications/" + applicationId + "/status")
            .with(httpBasic("recruiter-north", password("recruiter-north")))
            .header("If-Match", "9")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"status\":\"REVIEW\"}"))
        .andExpect(status().isPreconditionFailed());
    mockMvc.perform(patch("/api/v1/applications/" + applicationId + "/status")
            .with(httpBasic("recruiter-north", password("recruiter-north")))
            .header("If-Match", "1")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"status\":\"HIRED\"}"))
        .andExpect(status().isConflict());
    mockMvc.perform(patch("/api/v1/applications/" + applicationId + "/status")
            .with(httpBasic("manager-north", password("manager-north")))
            .header("If-Match", "1")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"status\":\"REVIEW\"}"))
        .andExpect(status().isForbidden());
    mockMvc.perform(get("/api/v1/applications/" + applicationId + "/history")
            .with(httpBasic("recruiter-north", password("recruiter-north"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.entries.length()").value(1));
  }

  @Test
  void duplicateApplicationAndIdempotencyAreEnforced() throws Exception {
    UUID jobId = createJob("recruiter-north", "job-key-05", "synthetic-backend");
    MvcResult first = postApply("recruiter-north", jobId, "apply-key-05", "cand-north-01")
        .andExpect(status().isCreated())
        .andReturn();
    postApply("recruiter-north", jobId, "apply-key-05", "cand-north-01")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").value(mapper.readTree(first.getResponse().getContentAsString()).get("id").asText()));
    postApply("recruiter-north", jobId, "apply-key-05", "cand-north-02")
        .andExpect(status().isConflict());
    postApply("recruiter-north", jobId, "apply-key-06", "cand-north-01")
        .andExpect(status().isConflict());
  }

  @Test
  void paginationAndTenantScopedCountStayIsolated() throws Exception {
    UUID northJob = createJob("recruiter-north", "job-key-07", "synthetic-backend");
    apply("recruiter-north", northJob, "apply-key-07", "cand-north-01");
    apply("recruiter-north", northJob, "apply-key-08", "cand-north-02");
    apply("recruiter-north", northJob, "apply-key-09", "cand-north-03");
    UUID southJob = createJob("recruiter-south", "job-key-08", "synthetic-frontend");
    apply("recruiter-south", southJob, "apply-key-10", "cand-south-01");
    MvcResult first = mockMvc.perform(get("/api/v1/applications?limit=2")
            .with(httpBasic("recruiter-north", password("recruiter-north"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.tenantCount").value(3))
        .andExpect(jsonPath("$.items.length()").value(2))
        .andReturn();
    String cursor = mapper.readTree(first.getResponse().getContentAsString()).get("nextCursor").asText();
    mockMvc.perform(get("/api/v1/applications?limit=2&cursor=" + cursor)
            .with(httpBasic("recruiter-north", password("recruiter-north"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items.length()").value(1))
        .andExpect(jsonPath("$.tenantCount").value(3));
    mockMvc.perform(get("/api/v1/applications?status=APPLIED")
            .with(httpBasic("recruiter-south", password("recruiter-south"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.tenantCount").value(1));
  }

  @Test
  void concurrentStatusUpdatesDoNotLoseHistory() throws Exception {
    UUID jobId = createJob("recruiter-north", "job-key-09", "synthetic-backend");
    UUID applicationId = apply("recruiter-north", jobId, "apply-key-11", "cand-north-01");
    int clients = 6;
    ExecutorService pool = Executors.newFixedThreadPool(clients);
    CountDownLatch start = new CountDownLatch(1);
    AtomicInteger ok = new AtomicInteger();
    AtomicInteger stale = new AtomicInteger();
    try {
      List<Future<?>> futures = new ArrayList<>();
      for (int i = 0; i < clients; i++) {
        futures.add(pool.submit(() -> {
          start.await(2, TimeUnit.SECONDS);
          int status = mockMvc.perform(patch("/api/v1/applications/" + applicationId + "/status")
                  .with(httpBasic("recruiter-north", password("recruiter-north")))
                  .header("If-Match", "1")
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{\"status\":\"REVIEW\"}"))
              .andReturn()
              .getResponse()
              .getStatus();
          if (status == 200) {
            ok.incrementAndGet();
          } else if (status == 412) {
            stale.incrementAndGet();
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
    assertEquals(1, ok.get());
    assertEquals(clients - 1, stale.get());
    mockMvc.perform(get("/api/v1/applications/" + applicationId + "/history")
            .with(httpBasic("recruiter-north", password("recruiter-north"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.entries.length()").value(2));
  }

  @Test
  void outboxCrashAfterSendAndInboxDedupStaySafe() throws Exception {
    UUID jobId = createJob("recruiter-north", "job-key-10", "synthetic-backend");
    apply("recruiter-north", jobId, "apply-key-12", "cand-north-01");
    crashSwitch.failNextPublish();
    relay.publishBatch();
    assertTrue(jdbc.sql("SELECT count(*) FROM outbox WHERE published_at IS NULL").query(Integer.class).single() >= 1);
    relay.publishBatch();
    awaitNotifications(1);
    String payload = jdbc.sql("SELECT payload FROM outbox WHERE event_type = 'application.status_changed' LIMIT 1")
        .query(String.class)
        .single();
    assertEquals(false, consumer.applyEvent(payload));
    int notifications = jdbc.sql("SELECT count(*) FROM notifications").query(Integer.class).single();
    consumer.applyEvent(payload);
    assertEquals(notifications, jdbc.sql("SELECT count(*) FROM notifications").query(Integer.class).single());
  }

  @Test
  void retentionDeletesOldRejectedApplicationsForTheAdminTenant() throws Exception {
    UUID jobId = createJob("recruiter-north", "job-key-11", "synthetic-backend");
    UUID applicationId = apply("recruiter-north", jobId, "apply-key-13", "cand-north-01");
    mockMvc.perform(patch("/api/v1/applications/" + applicationId + "/status")
            .with(httpBasic("recruiter-north", password("recruiter-north")))
            .header("If-Match", "1")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"status\":\"REJECTED\"}"))
        .andExpect(status().isOk());
    jdbc.sql("UPDATE applications SET updated_at = now() - interval '40 days' WHERE id = :id")
        .param("id", applicationId)
        .update();
    mockMvc.perform(post("/api/v1/ops/retention").with(httpBasic("recruiter-north", password("recruiter-north"))))
        .andExpect(status().isForbidden());
    mockMvc.perform(post("/api/v1/ops/retention").with(httpBasic("admin-north", password("admin-north"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deletedApplications").value(1));
    mockMvc.perform(get("/api/v1/applications/" + applicationId + "/history")
            .with(httpBasic("recruiter-north", password("recruiter-north"))))
        .andExpect(status().isNotFound());
  }

  private UUID createJob(String user, String key, String title) throws Exception {
    MvcResult result = mockMvc.perform(post("/api/v1/jobs")
            .with(httpBasic(user, password(user)))
            .header("Idempotency-Key", key)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"title\":\"" + title + "\"}"))
        .andExpect(status().isCreated())
        .andReturn();
    return UUID.fromString(mapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
  }

  private UUID apply(String user, UUID jobId, String key, String candidate) throws Exception {
    MvcResult result = postApply(user, jobId, key, candidate).andExpect(status().isCreated()).andReturn();
    JsonNode body = mapper.readTree(result.getResponse().getContentAsString());
    return UUID.fromString(body.get("id").asText());
  }

  private org.springframework.test.web.servlet.ResultActions postApply(
      String user, UUID jobId, String key, String candidate) throws Exception {
    return mockMvc.perform(post("/api/v1/jobs/" + jobId + "/applications")
        .with(httpBasic(user, password(user)))
        .header("Idempotency-Key", key)
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"candidateCode\":\"" + candidate + "\"}"));
  }

  private void awaitNotifications(int minimum) {
    long deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
    while (System.nanoTime() < deadline) {
      relay.publishBatch();
      int count = jdbc.sql("SELECT count(*) FROM notifications").query(Integer.class).single();
      if (count >= minimum) {
        return;
      }
      LockSupport.parkNanos(Duration.ofMillis(50).toNanos());
    }
    throw new AssertionError("Notifications did not reach " + minimum);
  }

  private static String password(String user) {
    return "test-" + user + "-password";
  }
}
