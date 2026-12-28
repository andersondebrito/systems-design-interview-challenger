package io.github.systemsdesignchallenger.scheduler.application;

import io.github.systemsdesignchallenger.scheduler.domain.JobRun;
import java.time.Instant;
import java.util.UUID;

public record RunView(
    UUID id,
    UUID jobId,
    int occurrenceNumber,
    Instant scheduledFor,
    String status,
    int attempt,
    long fencingGeneration,
    String leaseOwner,
    Instant leaseExpiresAt,
    Instant nextAttemptAt) {

  public static RunView from(JobRun run) {
    return new RunView(
        run.id(),
        run.jobId(),
        run.occurrenceNumber(),
        run.scheduledFor(),
        run.status().name(),
        run.attempt(),
        run.fencingGeneration(),
        run.leaseOwner(),
        run.leaseExpiresAt(),
        run.nextAttemptAt());
  }
}
