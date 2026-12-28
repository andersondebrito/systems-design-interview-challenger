package io.github.systemsdesignchallenger.scheduler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.systemsdesignchallenger.scheduler.adapters.out.handler.SyntheticReportHandler;
import io.github.systemsdesignchallenger.scheduler.application.CommandResult;
import io.github.systemsdesignchallenger.scheduler.application.CrashSwitch;
import io.github.systemsdesignchallenger.scheduler.application.JobService;
import io.github.systemsdesignchallenger.scheduler.application.WorkerService;
import io.github.systemsdesignchallenger.scheduler.domain.JobRun;
import io.github.systemsdesignchallenger.scheduler.domain.OwnerId;
import io.github.systemsdesignchallenger.scheduler.domain.RetryPolicy;
import io.github.systemsdesignchallenger.scheduler.domain.RunStatus;
import io.github.systemsdesignchallenger.scheduler.domain.SchedulerException;
import io.github.systemsdesignchallenger.scheduler.domain.SinkDecision;
import io.github.systemsdesignchallenger.scheduler.domain.WorkerId;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class WorkerClockTest {
  private static final Instant T0 = Instant.parse("2026-12-28T12:00:00Z");

  private MutableClock clock;
  private InMemoryJobStore store;
  private JobService jobs;
  private WorkerService worker;

  @BeforeEach
  void setUp() {
    clock = new MutableClock(T0);
    store = new InMemoryJobStore();
    DirectUnitOfWork unitOfWork = new DirectUnitOfWork();
    jobs = new JobService(store, unitOfWork, clock, JsonMapper.builder().build(), new NoopMetrics());
    worker = new WorkerService(
        store,
        unitOfWork,
        new SyntheticReportHandler(new InMemoryEffectSink(store), clock),
        clock,
        new RetryPolicy(3, Duration.ofSeconds(2), 0),
        Duration.ofSeconds(10),
        10,
        WorkerId.parse("worker-1"),
        2,
        new NoopMetrics(),
        new CrashSwitch());
  }

  @Test
  void dueJobRunsOnceAndTransientFailureRetries() {
    UUID jobId = create("daily", "none", T0);
    worker.poll();
    JobRun run = store.runsFor(jobId).getFirst();
    assertEquals(RunStatus.SUCCEEDED, run.status());
    assertEquals(1, store.effectCount(run.id()));

    UUID retryJob = create("retry", "transient", T0);
    worker.poll();
    JobRun retrying = store.runsFor(retryJob).getFirst();
    assertEquals(RunStatus.RETRY_SCHEDULED, retrying.status());
    clock.advance(Duration.ofSeconds(2));
    worker.poll();
    assertEquals(RunStatus.SUCCEEDED, store.runsFor(retryJob).getFirst().status());
  }

  @Test
  void permanentFailureAndPauseResume() {
    UUID failed = create("perm", "permanent", T0);
    worker.poll();
    assertEquals(RunStatus.FAILED, store.runsFor(failed).getFirst().status());

    UUID paused = create("later", "none", T0.plusSeconds(30));
    jobs.pause(OwnerId.parse("client-a"), paused, "pause-key-1");
    clock.set(T0.plusSeconds(30));
    worker.poll();
    assertEquals(0, store.runCount(paused));
    jobs.resume(OwnerId.parse("client-a"), paused, "resume-key-1");
    worker.poll();
    assertEquals(RunStatus.SUCCEEDED, store.runsFor(paused).getFirst().status());
  }

  @Test
  void oldLeaseCannotWriteAfterRecovery() {
    UUID jobId = create("lease", "none", T0);
    worker.materializeDue();
    JobRun claimed = worker.claimDue().getFirst();
    clock.advance(Duration.ofSeconds(10));
    WorkerService other = new WorkerService(
        store,
        new DirectUnitOfWork(),
        new SyntheticReportHandler(new InMemoryEffectSink(store), clock),
        clock,
        new RetryPolicy(3, Duration.ofSeconds(2), 0),
        Duration.ofSeconds(10),
        10,
        WorkerId.parse("worker-2"),
        2,
        new NoopMetrics(),
        new CrashSwitch());
    JobRun recovered = other.claimDue().getFirst();
    assertEquals(2, recovered.fencingGeneration());
    InMemoryEffectSink sink = new InMemoryEffectSink(store);
    assertEquals(
        SinkDecision.REJECTED_STALE,
        sink.apply(claimed.id(), WorkerId.parse("worker-1"), claimed.fencingGeneration(), clock.instant(), "digest"));
    other.execute(recovered);
    assertEquals(RunStatus.SUCCEEDED, store.findRun(claimed.id()).orElseThrow().status());
    assertEquals(1, store.effectCount(claimed.id()));
    assertThrows(SchedulerException.class, () -> worker.heartbeat(claimed.id(), claimed.fencingGeneration()));
    assertEquals(jobId, claimed.jobId());
  }

  private UUID create(String report, String failMode, Instant runAt) {
    CommandResult result = jobs.create(
        OwnerId.parse("client-a"),
        "SYNTHETIC_REPORT",
        "ONE_TIME",
        runAt,
        null,
        null,
        "COALESCE",
        1,
        Map.of("reportName", report, "failMode", failMode),
        "create-" + report + "-key");
    return UUID.fromString(JsonMapper.builder().build().readTree(result.body()).get("id").asText());
  }
}
