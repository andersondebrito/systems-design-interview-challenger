package io.github.systemsdesignchallenger.scheduler.application;

import io.github.systemsdesignchallenger.scheduler.domain.Job;
import io.github.systemsdesignchallenger.scheduler.domain.JobEvent;
import io.github.systemsdesignchallenger.scheduler.domain.JobRun;
import io.github.systemsdesignchallenger.scheduler.domain.MisfirePlan;
import io.github.systemsdesignchallenger.scheduler.domain.Occurrence;
import io.github.systemsdesignchallenger.scheduler.domain.RetryPolicy;
import io.github.systemsdesignchallenger.scheduler.domain.RunStatus;
import io.github.systemsdesignchallenger.scheduler.domain.SchedulerException;
import io.github.systemsdesignchallenger.scheduler.domain.WorkerId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class WorkerService {
  private static final Logger log = LoggerFactory.getLogger(WorkerService.class);

  private final JobStore store;
  private final UnitOfWork unitOfWork;
  private final JobHandler handler;
  private final Clock clock;
  private final RetryPolicy retryPolicy;
  private final Duration leaseDuration;
  private final int batchSize;
  private final WorkerId workerId;
  private final Semaphore pool;
  private final SchedulerMetrics metrics;
  private final CrashSwitch crashSwitch;

  public WorkerService(
      JobStore store,
      UnitOfWork unitOfWork,
      JobHandler handler,
      Clock clock,
      RetryPolicy retryPolicy,
      Duration leaseDuration,
      int batchSize,
      WorkerId workerId,
      int poolLimit,
      SchedulerMetrics metrics,
      CrashSwitch crashSwitch) {
    this.store = store;
    this.unitOfWork = unitOfWork;
    this.handler = handler;
    this.clock = clock;
    this.retryPolicy = retryPolicy;
    this.leaseDuration = leaseDuration;
    this.batchSize = batchSize;
    this.workerId = workerId;
    this.pool = new Semaphore(poolLimit);
    this.metrics = metrics;
    this.crashSwitch = crashSwitch;
  }

  public int materializeDue() {
    Instant now = clock.instant();
    return unitOfWork.call(() -> {
      int created = 0;
      for (Job job : store.lockDueJobs(now, batchSize)) {
        MisfirePlan plan = job.recurrence().plan(job.occurrenceCount(), job.nextDue(), now);
        for (Occurrence occurrence : plan.due()) {
          JobRun run = JobRun.pending(UUID.randomUUID(), job.id(), occurrence, now);
          store.insertRun(run);
          created++;
        }
        if (!plan.due().isEmpty() || plan.completed()) {
          store.update(job.afterMaterialize(plan, now));
        }
      }
      metrics.record("materialize", created == 0 ? "idle" : "created");
      return created;
    });
  }

  public List<JobRun> claimDue() {
    Instant now = clock.instant();
    return unitOfWork.call(() -> {
      List<JobRun> claimed = new ArrayList<>();
      for (UUID id : store.lockClaimable(now, batchSize)) {
        JobRun current = store.lockRun(id).orElseThrow();
        if (!current.claimable(now)) {
          continue;
        }
        Job job = store.find(current.jobId()).orElseThrow();
        if (job.status() == io.github.systemsdesignchallenger.scheduler.domain.JobStatus.PAUSED
            && current.status() != RunStatus.RUNNING) {
          continue;
        }
        JobRun next = current.claim(workerId, now, leaseDuration);
        store.updateRun(next);
        store.insertEvent(JobEvent.of(
            JobEvent.CLAIMED, now, job.correlationId(), job.id(), next.id(), next.status().name()));
        claimed.add(next);
      }
      metrics.record("claim", claimed.isEmpty() ? "idle" : "claimed");
      return claimed;
    });
  }

  public void execute(JobRun claimed) {
    if (!pool.tryAcquire()) {
      metrics.record("execute", "saturated");
      return;
    }
    try {
      Job job = store.find(claimed.jobId()).orElseThrow();
      heartbeat(claimed.id(), claimed.fencingGeneration());
      handler.execute(job, claimed, workerId);
      crashSwitch.tripIfArmed();
      complete(claimed.id(), claimed.fencingGeneration());
    } catch (SchedulerException ex) {
      if (ex.kind() == SchedulerException.Kind.STALE_LEASE) {
        metrics.record("execute", "stale");
        recordStale(claimed);
        return;
      }
      fail(claimed, ex);
    } catch (IllegalStateException ex) {
      metrics.record("execute", "interrupted");
      log.info("Interrupted run id={} after the effect", claimed.id());
    } catch (RuntimeException ex) {
      fail(claimed, new SchedulerException(SchedulerException.Kind.TRANSIENT_FAILURE, "Handler interrupted"));
    } finally {
      pool.release();
    }
  }

  public void poll() {
    materializeDue();
    for (JobRun claimed : claimDue()) {
      execute(claimed);
    }
  }

  public JobRun heartbeat(UUID runId, long generation) {
    Instant now = clock.instant();
    return unitOfWork.call(() -> {
      JobRun run = store.lockRun(runId)
          .orElseThrow(() -> new SchedulerException(SchedulerException.Kind.NOT_FOUND, "Run not found"));
      JobRun renewed = run.heartbeat(workerId, generation, now, leaseDuration);
      store.updateRun(renewed);
      return renewed;
    });
  }

  private void complete(UUID runId, long generation) {
    Instant now = clock.instant();
    unitOfWork.call(() -> {
      JobRun run = store.lockRun(runId)
          .orElseThrow(() -> new SchedulerException(SchedulerException.Kind.NOT_FOUND, "Run not found"));
      JobRun done = run.succeed(workerId, generation, now);
      store.updateRun(done);
      Job job = store.find(run.jobId()).orElseThrow();
      store.insertEvent(JobEvent.of(JobEvent.SUCCEEDED, now, job.correlationId(), job.id(), run.id(), done.status().name()));
      metrics.record("execute", "succeeded");
      log.info("Completed run id={} job={}", run.id(), run.jobId());
      return done;
    });
  }

  private void fail(JobRun claimed, SchedulerException ex) {
    Instant now = clock.instant();
    unitOfWork.call(() -> {
      JobRun run = store.lockRun(claimed.id()).orElse(claimed);
      try {
        boolean permanent = ex.kind() == SchedulerException.Kind.PERMANENT_FAILURE;
        JobRun next = run.failOrRetry(workerId, claimed.fencingGeneration(), now, retryPolicy, safeError(ex), permanent);
        store.updateRun(next);
        Job job = store.find(run.jobId()).orElseThrow();
        String type = next.status() == RunStatus.FAILED ? JobEvent.FAILED : JobEvent.RETRY_SCHEDULED;
        store.insertEvent(JobEvent.of(type, now, job.correlationId(), job.id(), run.id(), next.status().name()));
        metrics.record("execute", next.status().name().toLowerCase());
        return next;
      } catch (SchedulerException stale) {
        metrics.record("execute", "stale");
        return run;
      }
    });
  }

  private void recordStale(JobRun claimed) {
    Instant now = clock.instant();
    unitOfWork.call(() -> {
      Job job = store.find(claimed.jobId()).orElse(null);
      if (job != null) {
        store.insertEvent(JobEvent.of(
            JobEvent.STALE_REJECTED, now, job.correlationId(), job.id(), claimed.id(), "STALE"));
      }
      return null;
    });
  }

  private static String safeError(SchedulerException ex) {
    return ex.kind().name();
  }
}
