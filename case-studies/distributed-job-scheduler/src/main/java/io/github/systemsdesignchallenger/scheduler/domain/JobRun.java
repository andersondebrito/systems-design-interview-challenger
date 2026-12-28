package io.github.systemsdesignchallenger.scheduler.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

public record JobRun(
    UUID id,
    UUID jobId,
    int occurrenceNumber,
    Instant scheduledFor,
    RunStatus status,
    int attempt,
    long fencingGeneration,
    String leaseOwner,
    Instant leaseExpiresAt,
    Instant nextAttemptAt,
    String lastError,
    Instant createdAt,
    Instant updatedAt) {

  public static JobRun pending(UUID id, UUID jobId, Occurrence occurrence, Instant now) {
    return new JobRun(
        id,
        jobId,
        occurrence.number(),
        occurrence.scheduledFor(),
        RunStatus.PENDING,
        0,
        0,
        null,
        null,
        occurrence.scheduledFor(),
        null,
        now,
        now);
  }

  public boolean claimable(Instant now) {
    if (status == RunStatus.PENDING || status == RunStatus.RETRY_SCHEDULED) {
      return nextAttemptAt == null || !now.isBefore(nextAttemptAt);
    }
    return status == RunStatus.RUNNING && leaseExpiresAt != null && !now.isBefore(leaseExpiresAt);
  }

  public JobRun claim(WorkerId workerId, Instant now, Duration lease) {
    if (!claimable(now)) {
      throw new SchedulerException(SchedulerException.Kind.CONFLICT, "Run is not claimable");
    }
    int nextAttempt = status == RunStatus.RUNNING ? attempt : attempt + 1;
    return new JobRun(
        id,
        jobId,
        occurrenceNumber,
        scheduledFor,
        RunStatus.RUNNING,
        nextAttempt,
        fencingGeneration + 1,
        workerId.value(),
        now.plus(lease),
        nextAttemptAt,
        lastError,
        createdAt,
        now);
  }

  public JobRun heartbeat(WorkerId workerId, long generation, Instant now, Duration lease) {
    requireLease(workerId, generation, now);
    return new JobRun(
        id,
        jobId,
        occurrenceNumber,
        scheduledFor,
        status,
        attempt,
        fencingGeneration,
        leaseOwner,
        now.plus(lease),
        nextAttemptAt,
        lastError,
        createdAt,
        now);
  }

  public JobRun succeed(WorkerId workerId, long generation, Instant now) {
    requireLease(workerId, generation, now);
    return new JobRun(
        id,
        jobId,
        occurrenceNumber,
        scheduledFor,
        RunStatus.SUCCEEDED,
        attempt,
        fencingGeneration,
        null,
        null,
        null,
        null,
        createdAt,
        now);
  }

  public JobRun failOrRetry(WorkerId workerId, long generation, Instant now, RetryPolicy policy, String error, boolean permanent) {
    requireLease(workerId, generation, now);
    if (permanent || policy.exhausted(attempt)) {
      return new JobRun(
          id, jobId, occurrenceNumber, scheduledFor, RunStatus.FAILED, attempt, fencingGeneration,
          null, null, null, error, createdAt, now);
    }
    return new JobRun(
        id,
        jobId,
        occurrenceNumber,
        scheduledFor,
        RunStatus.RETRY_SCHEDULED,
        attempt,
        fencingGeneration,
        null,
        null,
        policy.nextRetryAt(now, attempt, id),
        error,
        createdAt,
        now);
  }

  public FencingToken token() {
    if (status != RunStatus.RUNNING || leaseOwner == null || leaseExpiresAt == null) {
      throw new SchedulerException(SchedulerException.Kind.STALE_LEASE, "Run has no active lease");
    }
    return new FencingToken(fencingGeneration, leaseOwner, leaseExpiresAt);
  }

  public void requireLease(WorkerId workerId, long generation, Instant now) {
    if (status != RunStatus.RUNNING
        || leaseOwner == null
        || !leaseOwner.equals(workerId.value())
        || fencingGeneration != generation
        || leaseExpiresAt == null
        || !now.isBefore(leaseExpiresAt)) {
      throw new SchedulerException(SchedulerException.Kind.STALE_LEASE, "Lease is stale");
    }
  }
}
