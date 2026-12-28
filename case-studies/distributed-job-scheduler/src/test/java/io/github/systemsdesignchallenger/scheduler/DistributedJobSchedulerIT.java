package io.github.systemsdesignchallenger.scheduler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.systemsdesignchallenger.scheduler.adapters.out.handler.SyntheticReportHandler;
import io.github.systemsdesignchallenger.scheduler.application.BacklogView;
import io.github.systemsdesignchallenger.scheduler.application.CrashSwitch;
import io.github.systemsdesignchallenger.scheduler.application.EffectSink;
import io.github.systemsdesignchallenger.scheduler.application.JobStore;
import io.github.systemsdesignchallenger.scheduler.application.SchedulerMetrics;
import io.github.systemsdesignchallenger.scheduler.application.UnitOfWork;
import io.github.systemsdesignchallenger.scheduler.application.WorkerService;
import io.github.systemsdesignchallenger.scheduler.domain.RetryPolicy;
import io.github.systemsdesignchallenger.scheduler.domain.JobRun;
import io.github.systemsdesignchallenger.scheduler.domain.RunStatus;
import io.github.systemsdesignchallenger.scheduler.domain.SinkDecision;
import io.github.systemsdesignchallenger.scheduler.domain.WorkerId;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class DistributedJobSchedulerIT {
  @Container
  @ServiceConnection
  static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.7");

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private ObjectMapper mapper;

  @Autowired
  private JdbcClient jdbc;

  @Autowired
  private WorkerService worker;

  @Autowired
  private JobStore store;

  @Autowired
  private EffectSink sink;

  @Autowired
  private CrashSwitch crashSwitch;

  @Autowired
  private Clock clock;

  @Autowired
  private UnitOfWork unitOfWork;

  @BeforeEach
  void reset() {
    crashSwitch.disarm();
    jdbc.sql("DELETE FROM job_events").update();
    jdbc.sql("DELETE FROM job_effects").update();
    jdbc.sql("DELETE FROM job_runs").update();
    jdbc.sql("DELETE FROM idempotency_records").update();
    jdbc.sql("DELETE FROM jobs").update();
  }

  @Test
  void createClaimAndSucceed() throws Exception {
    UUID jobId = createJob("client-a", "it-create-1", Instant.now(clock).minusSeconds(1));
    worker.poll();
    JobRun run = store.runsFor(jobId).getFirst();
    assertEquals(RunStatus.SUCCEEDED, run.status());
    assertEquals(1, store.effectCount(run.id()));
  }

  @Test
  void twoCompetingWorkersClaimSameOccurrence() throws Exception {
    UUID jobId = createJob("client-a", "it-compete-1", Instant.now(clock).minusSeconds(1));
    worker.materializeDue();
    WorkerService first = worker;
    WorkerService second = secondWorker("worker-2");
    CyclicBarrier barrier = new CyclicBarrier(2);
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      Future<List<JobRun>> a = pool.submit(() -> {
        barrier.await();
        return first.claimDue();
      });
      Future<List<JobRun>> b = pool.submit(() -> {
        barrier.await();
        return second.claimDue();
      });
      List<JobRun> claimed = new ArrayList<>();
      claimed.addAll(a.get());
      claimed.addAll(b.get());
      assertEquals(1, claimed.size());
      assertEquals(1, store.runCount(jobId));
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void leaseExpiryRecoveryAndStaleSinkRejection() throws Exception {
    UUID jobId = createJob("client-a", "it-lease-1", Instant.now(clock).minusSeconds(1));
    worker.materializeDue();
    JobRun claimed = worker.claimDue().getFirst();
    jdbc.sql("UPDATE job_runs SET lease_expires_at = :expired WHERE id = :id")
        .param("expired", Timestamp.from(Instant.now(clock).minusSeconds(1)))
        .param("id", claimed.id())
        .update();
    WorkerService other = secondWorker("worker-2");
    JobRun recovered = other.claimDue().getFirst();
    assertEquals(2, recovered.fencingGeneration());
    assertEquals(
        SinkDecision.REJECTED_STALE,
        sink.apply(claimed.id(), WorkerId.parse("worker-test"), claimed.fencingGeneration(), clock.instant(), "stale"));
    other.execute(recovered);
    assertEquals(RunStatus.SUCCEEDED, store.findRun(claimed.id()).orElseThrow().status());
    assertEquals(1, store.effectCount(claimed.id()));
    assertEquals(jobId, claimed.jobId());
  }

  @Test
  void duplicateOccurrenceIsDeduplicated() throws Exception {
    UUID jobId = createJob("client-a", "it-dedup-1", Instant.now(clock).minusSeconds(1));
    worker.materializeDue();
    jdbc.sql("UPDATE jobs SET next_due = :due, occurrence_count = 0, status = 'ACTIVE' WHERE id = :id")
        .param("due", Timestamp.from(Instant.now(clock).minusSeconds(1)))
        .param("id", jobId)
        .update();
    worker.materializeDue();
    assertEquals(1, store.runCount(jobId));
  }

  @Test
  void restartRecoversPendingRun() throws Exception {
    UUID jobId = createJob("client-a", "it-restart-1", Instant.now(clock).minusSeconds(1));
    worker.materializeDue();
    assertEquals(RunStatus.PENDING, store.runsFor(jobId).getFirst().status());
    WorkerService restarted = secondWorker("worker-restart");
    restarted.poll();
    assertEquals(RunStatus.SUCCEEDED, store.runsFor(jobId).getFirst().status());
  }

  @Test
  void interruptionBetweenEffectAndCompletionDoesNotDuplicate() throws Exception {
    UUID jobId = createJob("client-a", "it-crash-1", Instant.now(clock).minusSeconds(1));
    worker.materializeDue();
    JobRun claimed = worker.claimDue().getFirst();
    crashSwitch.arm();
    worker.execute(claimed);
    assertEquals(1, store.effectCount(claimed.id()));
    assertEquals(RunStatus.RUNNING, store.findRun(claimed.id()).orElseThrow().status());
    jdbc.sql("UPDATE job_runs SET lease_expires_at = :expired WHERE id = :id")
        .param("expired", Timestamp.from(Instant.now(clock).minusSeconds(1)))
        .param("id", claimed.id())
        .update();
    WorkerService other = secondWorker("worker-2");
    other.poll();
    assertEquals(RunStatus.SUCCEEDED, store.findRun(claimed.id()).orElseThrow().status());
    assertEquals(1, store.effectCount(claimed.id()));
    assertEquals(jobId, claimed.jobId());
  }

  @Test
  void noCrossOwnerReads() throws Exception {
    UUID jobId = createJob("client-a", "it-owner-1", Instant.now(clock).plusSeconds(60));
    mockMvc.perform(get("/api/v1/jobs/" + jobId).with(httpBasic("client-b", "test-client-b-password")))
        .andExpect(status().isForbidden());
    mockMvc.perform(get("/api/v1/jobs/" + jobId + "/runs").with(httpBasic("client-b", "test-client-b-password")))
        .andExpect(status().isForbidden());
    mockMvc.perform(get("/api/v1/jobs/" + jobId).with(httpBasic("client-a", "test-client-a-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("ACTIVE"));
  }

  private WorkerService secondWorker(String id) {
    return new WorkerService(
        store,
        unitOfWork,
        new SyntheticReportHandler(sink, clock),
        clock,
        new RetryPolicy(3, Duration.ofSeconds(2), 0),
        Duration.ofSeconds(10),
        10,
        WorkerId.parse(id),
        2,
        new SchedulerMetrics() {
          @Override
          public void record(String action, String outcome) {}

          @Override
          public void refreshBacklog(BacklogView backlog) {}
        },
        crashSwitch);
  }

  private UUID createJob(String user, String key, Instant runAt) throws Exception {
    String password = user.equals("client-a") ? "test-client-a-password" : "test-client-b-password";
    MvcResult result = mockMvc.perform(post("/api/v1/jobs")
            .with(httpBasic(user, password))
            .header("Idempotency-Key", key)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"jobType":"SYNTHETIC_REPORT","scheduleKind":"ONE_TIME","runAt":"%s","payload":{"reportName":"daily"}}
                """.formatted(runAt.toString())))
        .andExpect(status().isCreated())
        .andReturn();
    JsonNode body = mapper.readTree(result.getResponse().getContentAsString());
    assertTrue(body.get("id").asText().length() > 10);
    return UUID.fromString(body.get("id").asText());
  }
}
