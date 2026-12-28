package io.github.systemsdesignchallenger.scheduler;

import io.github.systemsdesignchallenger.scheduler.application.BacklogView;
import io.github.systemsdesignchallenger.scheduler.application.EffectSink;
import io.github.systemsdesignchallenger.scheduler.application.JobStore;
import io.github.systemsdesignchallenger.scheduler.application.StoredResponse;
import io.github.systemsdesignchallenger.scheduler.application.UnitOfWork;
import io.github.systemsdesignchallenger.scheduler.domain.Job;
import io.github.systemsdesignchallenger.scheduler.domain.JobEvent;
import io.github.systemsdesignchallenger.scheduler.domain.JobRun;
import io.github.systemsdesignchallenger.scheduler.domain.JobStatus;
import io.github.systemsdesignchallenger.scheduler.domain.OwnerId;
import io.github.systemsdesignchallenger.scheduler.domain.RunStatus;
import io.github.systemsdesignchallenger.scheduler.domain.SinkDecision;
import io.github.systemsdesignchallenger.scheduler.domain.WorkerId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

final class DirectUnitOfWork implements UnitOfWork {
  @Override
  public <T> T call(Supplier<T> work) {
    return work.get();
  }
}

final class InMemoryJobStore implements JobStore {
  private final Map<UUID, Job> jobs = new ConcurrentHashMap<>();
  private final Map<UUID, JobRun> runs = new ConcurrentHashMap<>();
  private final Map<String, StoredResponse> idempotency = new ConcurrentHashMap<>();
  private final List<JobEvent> events = new ArrayList<>();
  private final Map<UUID, String> effects = new ConcurrentHashMap<>();

  @Override
  public synchronized void insert(Job job) {
    jobs.put(job.id(), job);
  }

  @Override
  public synchronized void update(Job job) {
    jobs.put(job.id(), job);
  }

  @Override
  public synchronized Optional<Job> find(UUID id) {
    return Optional.ofNullable(jobs.get(id));
  }

  @Override
  public synchronized List<Job> lockDueJobs(Instant now, int limit) {
    return jobs.values().stream()
        .filter(job -> job.status() == JobStatus.ACTIVE && job.nextDue() != null && !now.isBefore(job.nextDue()))
        .sorted((a, b) -> a.nextDue().compareTo(b.nextDue()))
        .limit(limit)
        .toList();
  }

  @Override
  public synchronized void insertRun(JobRun run) {
    boolean duplicate = runs.values().stream()
        .anyMatch(existing -> existing.jobId().equals(run.jobId()) && existing.scheduledFor().equals(run.scheduledFor()));
    if (!duplicate) {
      runs.put(run.id(), run);
    }
  }

  @Override
  public synchronized void updateRun(JobRun run) {
    runs.put(run.id(), run);
  }

  @Override
  public synchronized Optional<JobRun> findRun(UUID id) {
    return Optional.ofNullable(runs.get(id));
  }

  @Override
  public synchronized Optional<JobRun> lockRun(UUID id) {
    return findRun(id);
  }

  @Override
  public synchronized List<JobRun> runsFor(UUID jobId) {
    return runs.values().stream()
        .filter(run -> run.jobId().equals(jobId))
        .sorted((a, b) -> Integer.compare(a.occurrenceNumber(), b.occurrenceNumber()))
        .toList();
  }

  @Override
  public synchronized List<UUID> lockClaimable(Instant now, int limit) {
    return runs.values().stream()
        .filter(run -> {
          Job job = jobs.get(run.jobId());
          if (job == null) {
            return false;
          }
          if (run.status() == RunStatus.RUNNING && run.leaseExpiresAt() != null && !now.isBefore(run.leaseExpiresAt())) {
            return true;
          }
          return job.status() != JobStatus.PAUSED && run.claimable(now);
        })
        .sorted((a, b) -> a.scheduledFor().compareTo(b.scheduledFor()))
        .limit(limit)
        .map(JobRun::id)
        .toList();
  }

  @Override
  public synchronized Optional<StoredResponse> findIdempotency(OwnerId owner, String action, String key) {
    return Optional.ofNullable(idempotency.get(owner.value() + "|" + action + "|" + key));
  }

  @Override
  public synchronized void saveIdempotency(OwnerId owner, String action, String key, StoredResponse response, Instant now) {
    idempotency.put(owner.value() + "|" + action + "|" + key, response);
  }

  @Override
  public synchronized void insertEvent(JobEvent event) {
    events.add(event);
  }

  @Override
  public synchronized BacklogView backlog(Instant now) {
    Map<String, Long> jobCounts = new LinkedHashMap<>();
    Map<String, Long> runCounts = new LinkedHashMap<>();
    jobs.values().forEach(job -> jobCounts.merge(job.status().name(), 1L, Long::sum));
    runs.values().forEach(run -> runCounts.merge(run.status().name(), 1L, Long::sum));
    long due = jobs.values().stream()
        .filter(job -> job.status() == JobStatus.ACTIVE && job.nextDue() != null && !now.isBefore(job.nextDue()))
        .count();
    return new BacklogView(jobCounts, runCounts, due, lockClaimable(now, 100).size());
  }

  @Override
  public synchronized int effectCount(UUID runId) {
    return effects.containsKey(runId) ? 1 : 0;
  }

  @Override
  public synchronized int runCount(UUID jobId) {
    return (int) runs.values().stream().filter(run -> run.jobId().equals(jobId)).count();
  }

  synchronized SinkDecision applyEffect(UUID runId, WorkerId workerId, long generation, Instant now, String digest) {
    JobRun run = runs.get(runId);
    if (run == null) {
      return SinkDecision.REJECTED_STALE;
    }
    try {
      run.requireLease(workerId, generation, now);
    } catch (RuntimeException ex) {
      return SinkDecision.REJECTED_STALE;
    }
    if (effects.containsKey(runId)) {
      return SinkDecision.ALREADY_APPLIED;
    }
    effects.put(runId, digest);
    return SinkDecision.APPLIED;
  }
}

final class InMemoryEffectSink implements EffectSink {
  private final InMemoryJobStore store;

  InMemoryEffectSink(InMemoryJobStore store) {
    this.store = store;
  }

  @Override
  public SinkDecision apply(UUID runId, WorkerId workerId, long generation, Instant now, String digest) {
    return store.applyEffect(runId, workerId, generation, now, digest);
  }
}

final class NoopMetrics implements io.github.systemsdesignchallenger.scheduler.application.SchedulerMetrics {
  @Override
  public void record(String action, String outcome) {}

  @Override
  public void refreshBacklog(BacklogView backlog) {}
}
